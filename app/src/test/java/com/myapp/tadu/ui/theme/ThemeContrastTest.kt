package com.myapp.tadu.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text needs a contrast of 4.5:1 with its background (WCAG AA) in both themes. Icons get the same. */
class ThemeContrastTest {

    private class Theme(val name: String, val scheme: ColorScheme, val colors: DynamicColors)

    private fun theme(dark: Boolean, accent: Color): Theme {
        val scheme = if (dark) createDarkColorScheme(accent) else createLightColorScheme(accent)
        return Theme(if (dark) "dark" else "light", scheme, createDynamicColors(accent, dark))
    }

    private val defaultThemes = listOf(false, true).map { theme(it, getCommonAccentColors(it).first()) }

    private val allThemes = listOf(false, true).flatMap { dark ->
        getCommonAccentColors(dark).map { accent -> theme(dark, accent) }
    }

    private fun Color.tint(alpha: Float, surface: Color) = copy(alpha = alpha).compositeOver(surface)

    private fun assertReadable(what: String, text: Color, background: Color) {
        val ratio = contrastRatio(text.compositeOver(background), background)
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
        assertReadable("${it.name} accent text", it.colors.accentText, page)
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
        assertReadable("${it.name} dialog cancel", it.colors.accentText, card)
        assertReadable("${it.name} dialog delete", it.scheme.error, card)
    }

    @Test
    fun everyAccentIsReadableAsText() = allThemes.forEach {
        val accent = it.colors.niceColor
        val what = "${it.name} $accent"
        // Material components (text buttons, radio buttons, progress) take the accent from primary.
        assertEquals(it.colors.accentText, it.scheme.primary)
        listOf(
            it.scheme.background,
            it.scheme.surfaceContainer,
            it.scheme.surfaceContainerLow,
            it.scheme.surfaceContainerHigh,
            it.scheme.surfaceBright,
        ).forEach { surface -> assertReadable("$what on $surface", it.scheme.primary, surface) }
        assertReadable("$what label chip", it.scheme.primary, accent.tint(0.1f, it.scheme.background))
        assertReadable("$what selected tab", it.scheme.primary, accent.tint(0.2f, it.scheme.background))
        assertReadable("$what task label", it.scheme.primary, accent.tint(0.08f, it.scheme.surfaceContainer))
        assertReadable("$what settings icon", it.scheme.primary, accent.tint(0.1f, it.scheme.surfaceContainer))
    }

    @Test
    fun contentOnEveryAccentIsReadable() = allThemes.forEach {
        val what = "${it.name} ${it.colors.niceColor}"
        // Add and save buttons, selected tab, label count, selected calendar day, profile picture.
        assertReadable("content on $what", it.colors.onAccent, it.colors.niceColor)
        assertReadable("button text on $what", it.scheme.onPrimary, it.scheme.primary)
        val container = it.scheme.primaryContainer
        assertReadable("today and profile on $what", it.scheme.onPrimaryContainer.copy(alpha = 0.8f), container)
        assertReadable("snackbar action $what", it.scheme.inversePrimary, it.scheme.inverseSurface)
    }

    @Test
    fun checkMarkInTheAccentPickerIsReadable() = listOf(false, true).flatMap(::getCommonAccentColors).forEach {
        assertReadable("check mark on $it", contentColorOn(it), it)
    }

    @Test
    fun reminderCardIsReadable() = allThemes.forEach {
        val dark = it.name == "dark"
        val sheet = if (dark) it.scheme.surface else it.scheme.surfaceContainerLow
        val what = "${it.name} ${it.colors.niceColor} reminder"
        fun onCardAndChip(state: String, text: Color, fill: Color) {
            // The strongest tints in ReminderSection.
            val card = fill.tint(if (dark) 0.15f else 0.08f, sheet)
            assertReadable("$what $state", text, card)
            assertReadable("$what $state chip", text, fill.tint(if (dark) 0.15f else 0.12f, card))
        }
        assertReadable("$what off", it.scheme.onSurfaceVariant, Color.Gray.tint(0.03f, sheet))
        onCardAndChip("set", it.colors.accentText, it.colors.niceColor)
        onCardAndChip("without permission", it.colors.permissionText, Color(0xFFFFA726))
        onCardAndChip("expired", it.colors.expiredText, Color(0xFFFF8A50))
    }

    @Test
    fun unselectedTabIsReadable() = defaultThemes.forEach {
        assertReadable("${it.name} unselected tab", it.scheme.onSurfaceVariant, it.scheme.background)
    }

    @Test
    fun accentsThatAreReadableStayAsPicked() {
        // Fills always keep the picked accent, and text changes only when it has to.
        getCommonAccentColors(isDarkTheme = false).forEach { accent ->
            assertEquals(accent, theme(dark = false, accent = accent).colors.niceColor)
        }
        defaultThemes.forEach { assertEquals(it.colors.niceColor, it.colors.accentText) }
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
