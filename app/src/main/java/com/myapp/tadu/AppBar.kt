package com.myapp.tadu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.myapp.tadu.navigation.Screen
import com.myapp.tadu.ui.theme.LocalDynamicColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBarView(
    title: String,
    navController: NavHostController
) {
    var expanded by remember { mutableStateOf(false) }


    TopAppBar(
        title = {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 8.dp)
            )

        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        ),
        actions = {
            IconButton(
                onClick = { expanded = true },
                enabled = true
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.action_more_options),
                    tint = MaterialTheme.colorScheme.onSurface // adapts to light/dark theme
                )
            }
            DropDownActionMenu(expanded = expanded, navController, onDismissRequest = { expanded = false })

        },

    )
}

@Composable
fun DropDownActionMenu(expanded: Boolean = true, navController: NavHostController, onDismissRequest: () -> Unit) {

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        Modifier.background(MaterialTheme.colorScheme.background)
        // offset = DpOffset(x = 0.dp, y = 0.dp)
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.history_title)) },
            leadingIcon = {
                Icon(
                    Icons.Outlined.History,
                    contentDescription = null,
                    tint = LocalDynamicColors.current.dropMenuIconGray
                )
            },
            onClick = {
                onDismissRequest()
                navController.navigate(Screen.History.route)
            }
        )

        DropdownMenuItem(
            text = { Text(stringResource(R.string.calendar_title)) },
            leadingIcon = {
                Icon(
                    Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = LocalDynamicColors.current.dropMenuIconGray
                )
            },
            onClick = {
                onDismissRequest()
                navController.navigate(Screen.Calendar.route)
            }
        )

        DropdownMenuItem(
            text = { Text(stringResource(R.string.reminder_title)) },
            leadingIcon = {
                Icon(
                    Icons.Outlined.NotificationsActive,
                    contentDescription = null,
                    tint = LocalDynamicColors.current.dropMenuIconGray
                )
            },
            onClick = {
                onDismissRequest()
                navController.navigate(Screen.Reminders.route)
            }
        )

        DropdownMenuItem(
            text = { Text(stringResource(R.string.settings_title)) },
            leadingIcon = {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = null,
                    tint = LocalDynamicColors.current.dropMenuIconGray
                )
            },
            onClick = {
                onDismissRequest()
                navController.navigate(Screen.Settings.route)
            }
        )

    }
}