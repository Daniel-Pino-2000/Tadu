package com.myapp.tadu.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** Smallest contrast of text with its background (WCAG AA). */
internal const val MIN_TEXT_CONTRAST = 4.5f

/** Smallest contrast of icons and other graphics with their background (WCAG AA). */
internal const val MIN_ICON_CONTRAST = 3f

private const val BLEND_STEPS = 50

/** The contrast ratio of two opaque colours, from 1 to 21 (WCAG 2). */
internal fun contrastRatio(a: Color, b: Color): Float {
    val first = a.luminance() + 0.05f
    val second = b.luminance() + 0.05f
    return maxOf(first, second) / minOf(first, second)
}

/** White if it reaches [minContrast] on [fill], else black. One of the two always reaches [MIN_TEXT_CONTRAST]. */
internal fun contentColorOn(fill: Color, minContrast: Float = MIN_TEXT_CONTRAST): Color =
    if (contrastRatio(Color.White, fill) >= minContrast) Color.White else Color.Black

/** [color], blended towards [target] only as far as it takes to be readable on every background. */
internal fun readableOn(
    color: Color,
    backgrounds: List<Color>,
    target: Color,
    minContrast: Float = MIN_TEXT_CONTRAST,
): Color =
    (0..BLEND_STEPS).asSequence()
        .map { step -> if (step == 0) color else lerp(color, target, step / BLEND_STEPS.toFloat()) }
        .firstOrNull { candidate -> backgrounds.all { contrastRatio(candidate, it) >= minContrast } }
        ?: target

/** [accent] as text on the app's surfaces, and on its own tints (chips, selected tab, reminder card). */
internal fun readableAccent(accent: Color, isDarkTheme: Boolean): Color {
    val scheme = if (isDarkTheme) DarkColors else LightColors
    fun tint(alpha: Float, surface: Color) = accent.copy(alpha = alpha).compositeOver(surface)
    val backgrounds = listOf(
        tint(0.2f, scheme.background),
        tint(0.1f, scheme.surfaceContainer),
        tint(0.2f, scheme.surfaceContainerLow),
        scheme.surfaceContainerHigh,
        scheme.surfaceBright,
    )
    return readableOn(accent, backgrounds, if (isDarkTheme) Color.White else Color.Black)
}
