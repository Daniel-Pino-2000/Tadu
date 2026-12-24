package com.myapp.tadu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myapp.tadu.ui.theme.LocalDynamicColors
import com.myapp.tadu.ui.theme.MyToDoAppTheme

/**
 * The card of a "are you sure?" dialog. The caller provides the window and the backdrop.
 *
 * It uses `surfaceBright` because that role is near white in the light theme and lighter
 * than the page in the dark theme, so the card stands out in both.
 */
@Composable
fun ConfirmationDialogCard(
    title: String,
    message: String,
    confirmText: String,
    confirmColor: Color,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .widthIn(min = 280.dp, max = 320.dp)
            .background(MaterialTheme.colorScheme.surfaceBright, shape = RoundedCornerShape(16.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 24.sp,
        )
        Text(
            text = message,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 20.sp,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        ) {
            TextButton(onClick = onCancel, modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = LocalDynamicColors.current.accentText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            TextButton(onClick = onConfirm, modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = confirmText,
                    color = confirmColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Preview
@Composable
private fun ConfirmationDialogCardLightPreview() {
    ConfirmationDialogCardPreview(darkTheme = false)
}

@Preview
@Composable
private fun ConfirmationDialogCardDarkPreview() {
    ConfirmationDialogCardPreview(darkTheme = true)
}

@Composable
private fun ConfirmationDialogCardPreview(darkTheme: Boolean) {
    MyToDoAppTheme(darkTheme = darkTheme) {
        ConfirmationDialogCard(
            title = stringResource(R.string.delete_task_title),
            message = stringResource(R.string.delete_task_message),
            confirmText = stringResource(R.string.action_delete),
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {},
            onCancel = {},
        )
    }
}
