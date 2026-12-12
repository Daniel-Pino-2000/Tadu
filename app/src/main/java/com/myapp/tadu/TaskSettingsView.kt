@file:OptIn(ExperimentalMaterial3Api::class)

package com.myapp.tadu

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.myapp.tadu.data.DeleteAccountError
import com.myapp.tadu.ui.theme.LocalDynamicColors
import com.myapp.tadu.ui.theme.getCommonAccentColors
import com.myapp.tadu.notifications.canShowNotifications
import com.myapp.tadu.settings.SettingsViewModel
import com.myapp.tadu.view_model.AuthViewModel
import com.myapp.tadu.view_model.LogoutError

// Helper function to check notification permission
private fun checkNotificationPermission(context: Context): Boolean {
    return canShowNotifications(context)
}

@Composable
fun SettingsScreen(
    navController: NavHostController,
    viewModel: SettingsViewModel,
    authViewModel: AuthViewModel,
) {
    val context = LocalContext.current
    val dynamicColors = LocalDynamicColors.current

    // Collect states from ViewModel
    val currentThemeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val accentColorIndex by viewModel.accentColorIndex.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()

    // Logout states
    val logoutLoading by authViewModel.logoutLoading.collectAsStateWithLifecycle()
    val logoutError by authViewModel.logoutError.collectAsStateWithLifecycle()
    val loggedOut by authViewModel.loggedOut.collectAsStateWithLifecycle()

    // Delete account states
    val accountDeleted by authViewModel.accountDeleted.collectAsStateWithLifecycle()
    val deleteAccountError by authViewModel.deleteAccountError.collectAsStateWithLifecycle()
    val deleteAccountLoading by authViewModel.deleteAccountLoading.collectAsStateWithLifecycle()

    // Current user data. The email is state, so the header follows an account change.
    val currentUser by authViewModel.currentUser.collectAsStateWithLifecycle()
    val userEmail by authViewModel.email.collectAsStateWithLifecycle()

    // Track previous value of clearHistoryEnabled to detect actual changes
    var previousClearHistoryEnabled by remember { mutableStateOf<Boolean?>(null) }

    // Determine current dark theme state in Composable context
    val systemInDarkTheme = isSystemInDarkTheme()
    val isDarkTheme = when (currentThemeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemInDarkTheme
    }

    // The index is shared by both palettes, so the screen derives the colour from the
    // effective theme exactly like MainActivity does.
    val accentColor = remember(accentColorIndex, isDarkTheme) {
        val palette = getCommonAccentColors(isDarkTheme)
        palette[accentColorIndex.coerceIn(0, palette.lastIndex)]
    }

    var backPressed by remember { mutableStateOf(false) }
    var interactionEnabled by remember { mutableStateOf(true) }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showPermissionDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    // Track notification permission status
    var hasNotificationPermission by remember { mutableStateOf(checkNotificationPermission(context)) }
    var shouldShowRationale by remember { mutableStateOf(false) }

    // Permission launcher for notification permission
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotificationPermission = isGranted
        if (isGranted) {
            viewModel.updateNotificationsEnabled(true)
        } else {
            viewModel.updateNotificationsEnabled(false)
            shouldShowRationale = true
            showPermissionDialog = true
        }
    }

    // Function to update permission state and sync with ViewModel
    fun updatePermissionStates() {
        val currentPermissionState = checkNotificationPermission(context)
        hasNotificationPermission = currentPermissionState

        if (!currentPermissionState && notificationsEnabled) {
            viewModel.updateNotificationsEnabled(false)
        }
    }

    // Check permission status when screen is resumed
    LifecycleResumeEffect(Unit) {
        updatePermissionStates()
        onPauseOrDispose { }
    }

    // Initial permission check
    LaunchedEffect(Unit) {
        updatePermissionStates()
        // Load current user data
        authViewModel.loadCurrentUser()
    }

    // The logout sequence ends here, not on the tap: the ViewModel first uploads the
    // local tasks and only then signs out and clears them. A failure keeps this screen.
    DisposableEffect(loggedOut) {
        if (loggedOut) {
            authViewModel.clearLoggedOut()
            try {
                navController.navigate("login") {
                    popUpTo(0) { inclusive = true }
                    launchSingleTop = true
                }
            } catch (e: Exception) {
                android.util.Log.e("SettingsScreen", "Navigation error after logout", e)
            }
        }

        onDispose { }
    }

    // React to accountDeleted immediately, before the screen draws again.
    DisposableEffect(accountDeleted) {
        if (accountDeleted) {
            // Clear the flag immediately
            authViewModel.clearAccountDeleted()

            // Navigate to login with complete stack clear
            try {
                navController.navigate("login") {
                    // Clear all back stack
                    popUpTo(0) { inclusive = true }
                    // Prevent multiple instances
                    launchSingleTop = true
                }
            } catch (e: Exception) {
                // If navigation fails, we're already on login or there's an issue
                android.util.Log.e("SettingsScreen", "Navigation error after account deletion", e)
            }
        }

        onDispose { }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top App Bar
        TopAppBar(
            title = {
                Text(
                    stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    )
                )
            },
            navigationIcon = {
                IconButton(
                    onClick = {
                        if (!backPressed) {
                            backPressed = true
                            interactionEnabled = false
                            navController.popBackStack()
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = dynamicColors.dropMenuIconGray
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { Spacer(modifier = Modifier.height(8.dp)) }

            // User Profile Section
            item {
                UserProfileSection(
                    userName = currentUser?.let { "${it.firstName} ${it.lastName}" },
                    userEmail = userEmail ?: stringResource(R.string.settings_no_email)
                )
            }

            // Theme & Appearance Section
            item {
                SettingsSection(title = stringResource(R.string.settings_appearance)) {
                    // Theme Mode Setting
                    SettingsItem(
                        icon = Icons.Default.Palette,
                        title = stringResource(R.string.settings_theme),
                        subtitle = when (currentThemeMode) {
                            ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                            ThemeMode.DARK -> stringResource(R.string.theme_dark)
                            ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                        },
                        onClick = { if (interactionEnabled) showThemeDialog = true }
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                        thickness = 0.5.dp
                    )

                    // Accent Color Setting
                    SettingsItem(
                        icon = Icons.Default.Palette,
                        title = stringResource(R.string.settings_accent_color),
                        subtitle = stringResource(R.string.settings_accent_color_subtitle),
                        onClick = {if (interactionEnabled) showColorPicker = true },
                        trailingContent = {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(dynamicColors.niceColor)
                                    .padding(2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(dynamicColors.niceColor)
                                )
                            }
                        }
                    )
                }
            }

            // Notifications & Reminders Section
            item {
                SettingsSection(title = stringResource(R.string.settings_notifications)) {
                    SettingsSwitchItem(
                        icon = Icons.Default.Notifications,
                        title = stringResource(R.string.settings_task_notifications),
                        subtitle = getNotificationSubtitle(
                            hasPermission = hasNotificationPermission,
                            isEnabled = notificationsEnabled
                        ),
                        checked = notificationsEnabled && hasNotificationPermission,
                        enabled = interactionEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                if (hasNotificationPermission) {
                                    viewModel.updateNotificationsEnabled(true)
                                } else {
                                    requestNotificationPermission(
                                        context = context,
                                        launcher = notificationPermissionLauncher,
                                        onShowRationale = {
                                            shouldShowRationale = true
                                            showPermissionDialog = true
                                        }
                                    )
                                }
                            } else {
                                viewModel.updateNotificationsEnabled(false)
                            }
                        }
                    )
                }
            }

            // Account Section
            item {
                SettingsSection(title = stringResource(R.string.settings_account)) {
                    SettingsItem(
                        icon = Icons.Default.ExitToApp,
                        title = stringResource(R.string.settings_logout),
                        subtitle = stringResource(R.string.settings_logout_subtitle),
                        onClick = {if (interactionEnabled) showLogoutDialog = true }
                    )
                }
            }

            // Danger Zone Section
            item {
                SettingsSection(title = stringResource(R.string.settings_danger_zone)) {
                    SettingsItem(
                        icon = Icons.Default.Delete,
                        title = stringResource(R.string.settings_delete_account),
                        subtitle = stringResource(R.string.settings_delete_account_subtitle),
                        titleColor = MaterialTheme.colorScheme.error,
                        iconTint = MaterialTheme.colorScheme.error,
                        onClick = {if (interactionEnabled) showDeleteAccountDialog = true }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    // Logout Confirmation Dialog
    if (showLogoutDialog) {
        val logoutErrorMessage = when (logoutError) {
            LogoutError.TASKS_NOT_SYNCED -> stringResource(R.string.logout_error_not_synced)
            LogoutError.SIGN_OUT_FAILED -> stringResource(R.string.logout_error_sign_out_failed)
            null -> null
        }

        AlertDialog(
            onDismissRequest = {
                if (!logoutLoading) {
                    showLogoutDialog = false
                    authViewModel.clearLogoutError()
                }
            },
            icon = {
                Icon(
                    imageVector = Icons.Default.ExitToApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.settings_logout),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    )
                )
            },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.settings_logout_message),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (logoutLoading) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = stringResource(R.string.logout_signing_out),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    if (logoutErrorMessage != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = logoutErrorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { authViewModel.logout() },
                    enabled = !logoutLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(
                        stringResource(R.string.settings_logout),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        authViewModel.clearLogoutError()
                    },
                    enabled = !logoutLoading
                ) {
                    Text(
                        stringResource(R.string.action_cancel),
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            shape = RoundedCornerShape(24.dp)
        )
    }

    // Delete Account Dialog with Password Confirmation
    if (showDeleteAccountDialog) {
        // The ViewModel reports the step that stopped, so the dialog can say what is left.
        val deleteAccountErrorMessage = when (deleteAccountError) {
            DeleteAccountError.EMPTY_PASSWORD -> stringResource(R.string.delete_account_error_empty_password)
            DeleteAccountError.NOT_SIGNED_IN -> stringResource(R.string.delete_account_error_not_signed_in)
            DeleteAccountError.WRONG_PASSWORD -> stringResource(R.string.delete_account_error_wrong_password)
            DeleteAccountError.REAUTHENTICATION_FAILED ->
                stringResource(R.string.delete_account_error_reauthentication_failed)
            DeleteAccountError.PROFILE_UNREADABLE -> stringResource(R.string.delete_account_error_profile_unreadable)
            DeleteAccountError.TASKS -> stringResource(R.string.delete_account_error_tasks)
            DeleteAccountError.PROFILE -> stringResource(R.string.delete_account_error_profile)
            DeleteAccountError.AUTH -> stringResource(R.string.delete_account_error_auth)
            null -> null
        }

        DeleteAccountDialog(
            isLoading = deleteAccountLoading,
            error = deleteAccountErrorMessage,
            onConfirm = { password ->
                authViewModel.deleteUserAccount(password)
            },
            onDismiss = {
                if (!deleteAccountLoading) {
                    showDeleteAccountDialog = false
                    authViewModel.clearDeleteAccountError()
                }
            }
        )
    }

    // Theme Selection Dialog
    if (showThemeDialog) {
        ThemeSelectionDialog(
            currentTheme = currentThemeMode,
            onThemeSelected = { theme ->
                // The palette is chosen from the effective theme, so the stored index
                // already gives the correct dark or light colour.
                viewModel.updateThemeMode(theme)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    // Color Picker Dialog
    if (showColorPicker) {
        ColorPickerDialog(
            currentColor = accentColor,
            isDarkTheme = isDarkTheme,
            onColorSelected = { color ->
                viewModel.updateAccentColor(color)
                showColorPicker = false
            },
            onDismiss = { showColorPicker = false }
        )
    }

    // Permission Dialog
    if (showPermissionDialog) {
        NotificationPermissionDialog(
            shouldShowRationale = shouldShowRationale,
            onDismiss = {
                showPermissionDialog = false
                shouldShowRationale = false
            },
            onOpenSettings = {
                showPermissionDialog = false
                shouldShowRationale = false
                openAppNotificationSettings(context)
            },
            onRetry = {
                showPermissionDialog = false
                shouldShowRationale = false
                requestNotificationPermission(
                    context = context,
                    launcher = notificationPermissionLauncher,
                    onShowRationale = {
                        shouldShowRationale = true
                        showPermissionDialog = true
                    }
                )
            }
        )
    }
}

/**
 * Delete Account Dialog with Password Confirmation
 */
@Composable
private fun DeleteAccountDialog(
    isLoading: Boolean,
    error: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    AlertDialog(
        onDismissRequest = {
            if (!isLoading) {
                onDismiss()
            }
        },
        icon = {
            Icon(
                Icons.Default.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                stringResource(R.string.settings_delete_account),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    stringResource(R.string.settings_delete_account_message),
                    style = MaterialTheme.typography.bodyMedium
                )

                // Password Input Field
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.settings_enter_password)) },
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Default.Visibility
                                } else {
                                    Icons.Default.VisibilityOff
                                },
                                contentDescription = if (passwordVisible) {
                                    stringResource(R.string.auth_hide_password)
                                } else {
                                    stringResource(R.string.auth_show_password)
                                }
                            )
                        }
                    },
                    singleLine = true,
                    enabled = !isLoading,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            if (password.isNotBlank()) {
                                onConfirm(password)
                            }
                        }
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.error,
                        focusedLabelColor = MaterialTheme.colorScheme.error
                    )
                )

                // Show error if there is one
                error?.let { errorMessage ->
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.errorContainer,
                                RoundedCornerShape(8.dp)
                            )
                            .padding(12.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    disabledContainerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                ),
                onClick = {
                    if (password.isNotBlank()) {
                        focusManager.clearFocus()
                        onConfirm(password)
                    }
                },
                enabled = !isLoading && password.isNotBlank()
            ) {
                if (isLoading) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onError,
                            strokeWidth = 2.dp
                        )
                        Text(
                            stringResource(R.string.settings_deleting),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Text(
                        stringResource(R.string.settings_delete_permanently),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isLoading
            ) {
                Text(
                    stringResource(R.string.action_cancel),
                    fontWeight = FontWeight.Medium
                )
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}

/**
 * User Profile Section - Shows user info at the top of settings
 */
@Composable
private fun UserProfileSection(
    userName: String?,
    userEmail: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Profile Avatar
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                // Show first letter of name or default icon
                if (userName != null && userName.isNotBlank()) {
                    Text(
                        text = userName.first().uppercase(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = stringResource(R.string.settings_user_profile),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // User Info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // User Name
                if (userName != null && userName.isNotBlank()) {
                    Text(
                        text = userName,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                // User Email
                Text(
                    text = userEmail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
        }
    }
}

/**
 * Get appropriate subtitle text for notification setting
 */
@Composable
private fun getNotificationSubtitle(hasPermission: Boolean, isEnabled: Boolean): String {
    return when {
        !hasPermission -> stringResource(R.string.settings_notification_permission_needed)
        isEnabled -> stringResource(R.string.settings_notification_on)
        else -> stringResource(R.string.settings_notification_off)
    }
}

/**
 * Request notification permission with proper handling
 */
private fun requestNotificationPermission(
    context: Context,
    launcher: ActivityResultLauncher<String>,
    onShowRationale: () -> Unit
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        if (!checkNotificationPermission(context)) {
            onShowRationale()
        }
    }
}

/**
 * Open app notification settings
 */
private fun openAppNotificationSettings(context: Context) {
    val intent = Intent().apply {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            else -> {
                action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
    }
    context.startActivity(intent)
}

/**
 * Improved notification permission dialog
 */
@Composable
private fun NotificationPermissionDialog(
    shouldShowRationale: Boolean,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Notifications,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (shouldShowRationale) {
                    stringResource(R.string.notification_permission_required_title)
                } else {
                    stringResource(R.string.notification_permission_enable_title)
                },
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold
                )
            )
        },
        text = {
            Text(
                text = if (shouldShowRationale) {
                    stringResource(R.string.notification_permission_required_message)
                } else {
                    stringResource(R.string.notification_permission_allow_message)
                },
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            if (shouldShowRationale) {
                TextButton(onClick = onOpenSettings) {
                    Text(
                        stringResource(R.string.action_open_settings),
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                TextButton(onClick = onRetry) {
                    Text(
                        stringResource(R.string.action_allow),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    stringResource(R.string.action_cancel),
                    fontWeight = FontWeight.Medium
                )
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    trailingContent: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = titleColor
            )
            subtitle?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        trailingContent?.invoke()
    }
}

@Composable
private fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) {
                if (enabled) onCheckedChange(!checked)
            }
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 0.1f else 0.05f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.5f),
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.6f)
            )
            subtitle?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.6f)
                )
            }
        }

        Switch(
            checked = checked,
            onCheckedChange = if (enabled) onCheckedChange else null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.primary,
                checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                disabledCheckedThumbColor = MaterialTheme.colorScheme.outline,
                disabledCheckedTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
            )
        )
    }
}

@Composable
private fun ThemeSelectionDialog(
    currentTheme: ThemeMode,
    onThemeSelected: (ThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.settings_choose_theme),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold
                )
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeMode.values().forEach { theme ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = currentTheme == theme,
                                onClick = { onThemeSelected(theme) },
                                role = Role.RadioButton
                            )
                            .padding(vertical = 12.dp, horizontal = 8.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = currentTheme == theme,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MaterialTheme.colorScheme.primary
                            )
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = when (theme) {
                                ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                                ThemeMode.DARK -> stringResource(R.string.theme_dark)
                                ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                            },
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text(
                    stringResource(R.string.action_done),
                    fontWeight = FontWeight.Medium
                )
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}

@Composable
private fun ColorPickerDialog(
    currentColor: Color,
    isDarkTheme: Boolean,
    onColorSelected: (Color) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedColor by remember { mutableStateOf(currentColor) }

    // Use theme-specific accent colors for optimal visibility
    val predefinedColors = getCommonAccentColors(isDarkTheme)

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.padding(20.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(28.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_choose_accent_color),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                // Color Grid - shows 2 rows with 4 colors each
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    predefinedColors.chunked(4).forEach { rowColors ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            rowColors.forEach { color ->
                                ColorOption(
                                    color = color,
                                    isSelected = selectedColor == color,
                                    onClick = {
                                        selectedColor = color
                                        onColorSelected(color)
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(
                            stringResource(R.string.action_cancel),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorOption(
    color: Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(
                if (isSelected) {
                    color
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                },
                CircleShape
            )
            .clickable { onClick() }
            .padding(if (isSelected) 0.dp else 2.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            // Selected state - full color background with white check
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(color, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = stringResource(R.string.settings_selected),
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        } else {
            // Unselected state - color dot in center
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

enum class ThemeMode {
    LIGHT, DARK, SYSTEM
}