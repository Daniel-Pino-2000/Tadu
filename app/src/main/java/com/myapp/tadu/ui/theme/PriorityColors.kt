package com.myapp.tadu.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/** The tint of [PriorityColors.icon] behind the calendar chip. */
internal const val PRIORITY_CHIP_ALPHA = 0.12f

/** The tints of [PriorityColors.fill] behind a card in the Reminders list, and behind the label on it. */
internal const val REMINDER_CARD_ALPHA = 0.04f
internal const val REMINDER_LABEL_ALPHA = 0.15f

/** The colours of one task priority in one theme. */
data class PriorityColors(
    /** Inside of the open checkbox. */
    val fill: Color,
    /** Checkbox ring, flag, and stripe. At least 3:1 on the page, task cards, and the task sheet. */
    val icon: Color,
    /** At least 4.5:1 on the page, task cards, and the tints above. */
    val text: Color,
)

/** The colours of [priority], from 1 (high) to 4 (normal). Any other value counts as 4. */
internal fun createPriorityColors(priority: Int, isDarkTheme: Boolean): PriorityColors {
    val fill = when (priority) {
        1 -> if (isDarkTheme) Color(0xFFFFCDD2) else Color(0xFFDFB3B3)
        2 -> if (isDarkTheme) Color(0xFFFFE0B2) else Color(0xFFDFBCA8)
        3 -> if (isDarkTheme) Color(0xFF90CAF9) else Color(0xFFA3ADF8)
        else -> if (isDarkTheme) Color(0xFF2A2D32) else Color(0xFFF2F3FA)
    }
    val hue = when (priority) {
        1 -> if (isDarkTheme) Color(0xFFEF5350) else Color(0xFFCF0C0C)
        2 -> if (isDarkTheme) Color(0xFFFF8A65) else Color(0xFFF56642)
        3 -> if (isDarkTheme) Color(0xFF4285F4) else Color(0xFF0733F5)
        else -> if (isDarkTheme) Color(0xFFB0BEC5) else Color(0xFF8494AD)
    }
    val scheme = if (isDarkTheme) DarkColors else LightColors
    val target = if (isDarkTheme) Color.White else Color.Black
    val surfaces = listOf(scheme.background, scheme.surfaceContainer, scheme.surfaceContainerLow)
    val icon = readableOn(hue, surfaces, target, MIN_ICON_CONTRAST)
    val calendarChip = icon.copy(alpha = PRIORITY_CHIP_ALPHA).compositeOver(scheme.surfaceContainer)
    val reminderCard = fill.copy(alpha = REMINDER_CARD_ALPHA).compositeOver(scheme.background)
    val reminderLabel = fill.copy(alpha = REMINDER_LABEL_ALPHA).compositeOver(reminderCard)
    return PriorityColors(
        fill = fill,
        icon = icon,
        text = readableOn(hue, surfaces + listOf(calendarChip, reminderCard, reminderLabel), target),
    )
}
