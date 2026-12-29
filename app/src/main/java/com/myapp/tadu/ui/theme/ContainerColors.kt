package com.myapp.tadu.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Backgrounds of dialogs and sheets: the surface with a light tint of the accent colour.
 *
 * Material 3 1.3 and later use the neutral `surfaceContainer` roles by default, which ignore the
 * accent that the user picked. Pass these colours to keep the tint.
 */
val ColorScheme.dialogContainer: Color
    get() = surfaceColorAtElevation(6.dp)

/** See [dialogContainer]. */
val ColorScheme.sheetContainer: Color
    get() = surfaceColorAtElevation(1.dp)

/** Background of dialogs built from an elevated `Card`, which no longer adds the tint itself. */
val ColorScheme.cardDialogContainer: Color
    get() = surfaceColorAtElevation(8.dp)

/** Background of a card that stands out from a sheet in the dark theme. */
val ColorScheme.raisedCardContainer: Color
    get() = surfaceColorAtElevation(3.dp)

/** Background of a disabled filled button. The new Material 3 default is fainter. */
val ColorScheme.disabledButtonContainer: Color
    get() = onSurface.copy(alpha = 0.12f)

/** Text of a disabled filled button. See [disabledButtonContainer]. */
val ColorScheme.disabledButtonContent: Color
    get() = onSurface.copy(alpha = 0.38f)
