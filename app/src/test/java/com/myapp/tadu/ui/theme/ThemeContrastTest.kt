package com.myapp.tadu.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text needs a contrast of 4.5:1 with its background (WCAG AA) in both themes. */
class ThemeContrastTest {

    private class Theme(val name: String, val scheme: ColorScheme, val colors: DynamicColors)

    private fun theme(dark: Boolean, accent: Color): Theme {
        val scheme = if (dark) createDarkColorScheme(accent) else createLightColorScheme(accent)
        return Theme(if (dark) "dark" else "light", scheme, createDynamicColors(accent, dark))
    }

    private val defaultThemes = listOf(false, true).map { theme(it, getCommonAccentColors(it).first()) }

    private fun contrast(a: Color, b: Color): Float {
        val (darker, lighter) = listOf(a.luminance(), b.luminance()).sorted()
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun assertReadable(what: String, text: Color, background: Color) {
        val ratio = contrast(text.compositeOver(background), background)
        assertTrue("$what has a contrast of $ratio", ratio >= 4.5f)
    }

    @Test
    fun dateTextIsReadableOnTaskCards() = defaultThemes.forEach {
        val card = it.scheme.surfaceContainer
        assertReadable("${it.name} today", it.colors.blueToday, card)
        assertReadable("${it.name} overdue", it.colors.redYesterday, card)
        assertReadable("${it.name} tomorrow", it.colors.greenTomorrow, card)
    }

    @Test
    fun pageTextIsReadable() = defaultThemes.forEach {
        val page = it.scheme.background
        assertReadable("${it.name} muted text", it.colors.mutedText, page)
        assertReadable("${it.name} section title", it.scheme.onSurfaceVariant, page)
        assertReadable("${it.name} overdue header", it.colors.redYesterday, page)
        assertReadable("${it.name} empty state title", it.colors.greenTomorrow, page)
        assertReadable("${it.name} accent text", it.colors.niceColor, page)
        assertReadable("${it.name} label count", it.scheme.surface, it.colors.niceColor)
    }

    @Test
    fun searchHintIsReadable() = defaultThemes.forEach {
        val hint = it.scheme.onSurfaceVariant.copy(alpha = 0.8f)
        assertReadable("${it.name} search hint", hint, it.scheme.surfaceContainer)
        assertReadable("${it.name} focused search hint", hint, it.scheme.surfaceContainerHigh)
    }

    @Test
    fun confirmationDialogsAreReadable() = defaultThemes.forEach {
        val card = it.scheme.surfaceBright
        assertReadable("${it.name} dialog title", it.scheme.onSurface, card)
        assertReadable("${it.name} dialog message", it.scheme.onSurfaceVariant, card)
        assertReadable("${it.name} dialog cancel", it.colors.niceColor, card)
        assertReadable("${it.name} dialog delete", it.scheme.error, card)
    }

    @Test
    fun everyDarkAccentIsReadable() = getCommonAccentColors(isDarkTheme = true).forEach { accent ->
        val dark = theme(dark = true, accent = accent)
        assertReadable("$accent on a dialog", dark.colors.niceColor, dark.scheme.surfaceBright)
        assertReadable("$accent on the page", dark.colors.niceColor, dark.scheme.background)
        assertReadable("label count on $accent", dark.scheme.surface, dark.colors.niceColor)
    }

    @Test
    fun historyPriorityChipIsReadable() = defaultThemes.forEach {
        // priorityCircleShape in PriorityUtils: red_yesterday, orange, nice_color, searchBar_gray
        listOf(0xFFCF0C0C, 0xFFF56642, 0xFF0733F5, 0xFF8494AD).map { argb -> Color(argb) }.forEach { priority ->
            val chip = priority.copy(alpha = 0.2f).compositeOver(it.scheme.background)
            assertReadable("${it.name} chip $priority", lerp(priority, it.scheme.onSurface, 0.5f), chip)
        }
    }
}
