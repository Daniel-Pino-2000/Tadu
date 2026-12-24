// Updated theme.kt file with proper theme handling

package com.myapp.tadu.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

// Create composition locals for dynamic colors
val LocalAccentColor = compositionLocalOf { Color(0xFF0733F5) }
val LocalDynamicColors = compositionLocalOf { DynamicColors() }

/** Behind the white icon while a row is swiped to change its date. The same in both themes. */
internal val SwipeDateBackground = Color(0xFFDC5C3B)

/** The tint behind the time and the label of an expired reminder in the Reminders list. */
internal val ExpiredReminderTint = Color(0xFFEF4444)

data class DynamicColors(
    /** The accent as a fill or a tint. Text and icons on it use [onAccent], next to it [accentText]. */
    var niceColor: Color = Color(0xFF0733F5),
    /** Text and icons placed on [niceColor]. */
    val onAccent: Color = Color.White,
    /** The accent as text or an icon on the app's surfaces and on its own light tint. */
    val accentText: Color = Color(0xFF0733F5),
    /** Reminder card text when a permission is missing. */
    val permissionText: Color = Color(0xFF8A5400),
    /** Reminder card text when the reminder time has passed. */
    val expiredText: Color = Color(0xFFA83A00),
    val lightGray: Color = Color(0xFFF2F3FA),
    val blueToday: Color = Color(0xFF0733F5),
    val redYesterday: Color = Color(0xFFCF0C0C),
    val greenTomorrow: Color = Color(0xFF2E7D32),
    /** Time left, label, and icons of an expired reminder in the Reminders list. */
    val expiredReminderAccent: Color = createExpiredReminderAccent(isDarkTheme = false),
    /** Title, date, and description of an expired reminder in the Reminders list. */
    val expiredReminderText: Color = Color(0xFF991B1B),
    private val priorities: List<PriorityColors> = (1..4).map { createPriorityColors(it, isDarkTheme = false) },
    val dropMenuIconGray: Color = Color(0xFF696766),
    /** Secondary text on the page background. At least 4.5:1 there in both themes. */
    val mutedText: Color = Color(0xFF757575),
) {
    var niceColorState by mutableStateOf(niceColor)

    /** The colours of [priority], from 1 (high) to 4 (normal). Any other value counts as 4. */
    fun priority(priority: Int): PriorityColors = priorities.getOrElse(priority - 1) { priorities.last() }
}

fun getCommonAccentColors(isDarkTheme: Boolean): List<Color> {
    return if (isDarkTheme) {
        // Dark theme colors
        listOf(
            Color(0xFF4285F4), // Your nice blue (brightened for dark theme)
            Color(0xFFBB86FC), // Light Purple
            Color(0xFF03DAC6), // Teal / Cyan
            Color(0xFF4CAF50), // Green
            Color(0xFFFFB300), // Amber / Orange
            Color(0xFFCE93D8), // Lavender Purple
            Color(0xFF80CBC4), // Muted Teal
            Color(0xFFFF5252), // Red
        )
    } else {
        // Light theme colors
        listOf(
            Color(0xFF0733F5), // Your nice blue (original)
            Color(0xFF7B1FA2), // Purple
            Color(0xFF009688), // Teal
            Color(0xFF388E3C), // Green
            Color(0xFFF57C00), // Orange
            Color(0xFF5E35B1), // Deep Purple
            Color(0xFF00838F), // Cyan-ish Teal
            Color(0xFFD32F2F), // Red
        )
    }
}

internal fun getThemeAdjustedAccentColor(color: Color, isDarkTheme: Boolean): Color {
    return if (isDarkTheme) {
        Color(
            red = (color.red + (1f - color.red) * 0.3f).coerceIn(0f, 1f),
            green = (color.green + (1f - color.green) * 0.3f).coerceIn(0f, 1f),
            blue = (color.blue + (1f - color.blue) * 0.3f).coerceIn(0f, 1f),
            alpha = color.alpha
        )
    } else {
        color
    }
}

/** Red that is readable on the card of an expired reminder and on the tints in it. */
private fun createExpiredReminderAccent(isDarkTheme: Boolean): Color {
    val card = (if (isDarkTheme) DarkColors else LightColors).surfaceContainer
    return readableOn(
        color = if (isDarkTheme) Color(0xFFEF5350) else Color(0xFFDC2626),
        backgrounds = listOf(card, ExpiredReminderTint.copy(alpha = 0.15f).compositeOver(card)),
        target = if (isDarkTheme) Color.White else Color.Black,
    )
}

// Updated to accept isDarkTheme parameter instead of using isSystemInDarkTheme()
fun createDynamicColors(accentColor: Color, isDarkTheme: Boolean): DynamicColors {
    val adjustedAccentColor = getThemeAdjustedAccentColor(accentColor, isDarkTheme)

    return DynamicColors(
        niceColor = adjustedAccentColor,
        onAccent = contentColorOn(adjustedAccentColor),
        accentText = readableAccent(adjustedAccentColor, isDarkTheme),
        permissionText = readableAccent(Color(0xFFFFA726), isDarkTheme),
        expiredText = readableAccent(Color(0xFFFF8A50), isDarkTheme),
        lightGray = if (isDarkTheme) Color(0xFF2A2D32) else Color(0xFFF2F3FA),
        blueToday = if (isDarkTheme) Color(0xFF4285F4) else Color(0xFF0733F5),
        redYesterday = if (isDarkTheme) Color(0xFFEF5350) else Color(0xFFCF0C0C),
        greenTomorrow = if (isDarkTheme) Color(0xFF66BB6A) else Color(0xFF2E7D32),
        expiredReminderAccent = createExpiredReminderAccent(isDarkTheme),
        expiredReminderText = if (isDarkTheme) Color(0xFFEF9A9A) else Color(0xFF991B1B),
        priorities = (1..4).map { createPriorityColors(it, isDarkTheme) },
        dropMenuIconGray = if (isDarkTheme) Color(0xFF9E9E9E) else Color(0xFF696766),
        mutedText = if (isDarkTheme) Color(0xFF9E9E9E) else Color(0xFF757575),
    )
}

@Composable
fun ProvideDynamicColors(
    accentColor: Color,
    isDarkTheme: Boolean, // Add this parameter
    content: @Composable () -> Unit
) {
    val dynamicColors = createDynamicColors(accentColor, isDarkTheme)

    CompositionLocalProvider(
        LocalAccentColor provides accentColor,
        LocalDynamicColors provides dynamicColors,
        content = content
    )
}