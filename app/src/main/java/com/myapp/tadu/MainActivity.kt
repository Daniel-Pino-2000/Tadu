package com.myapp.tadu

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.rememberNavController
import com.google.firebase.auth.FirebaseAuth
import com.myapp.tadu.navigation.Navigation
import com.myapp.tadu.notifications.EXTRA_TASK_ID
import com.myapp.tadu.notifications.NO_TASK_ID
import com.myapp.tadu.ui.theme.MyToDoAppTheme
import com.myapp.tadu.ui.theme.getCommonAccentColors
import com.myapp.tadu.settings.createSettingsRepository
import com.myapp.tadu.settings.SettingsViewModel
import com.myapp.tadu.settings.SettingsViewModelFactory
import com.myapp.tadu.view_model.SyncState
import com.myapp.tadu.view_model.SyncViewModel
import com.myapp.tadu.view_model.SyncViewModelFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    // State for showing battery optimization dialog
    private var showBatteryOptimizationDialog by mutableStateOf(false)

    // A reminder tap names its task here until the Home screen opens the task sheet.
    private val pendingTaskId = MutableStateFlow<Long?>(null)

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingTaskId.value = intent.taskIdOrNull()

        setContent {
            // The activity keeps one SettingsViewModel across configuration changes, so a
            // rotation no longer recreates it and briefly loses the loaded settings.
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = remember {
                    SettingsViewModelFactory(applicationContext.createSettingsRepository())
                }
            )

            // Collect the combined settings state
            val settingsState by settingsViewModel.settingsState.collectAsStateWithLifecycle()
            val openTaskId by pendingTaskId.collectAsStateWithLifecycle()

            // Simplified loading state - single state controls everything
            var showMainContent by remember { mutableStateOf(false) }

            // Determine theme - handle this in Composable context
            val systemInDarkTheme = isSystemInDarkTheme()
            val isDarkTheme = when (settingsState.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> systemInDarkTheme
            }

            // Derive accent color fresh on every recomposition from index + current theme.
            // When the system theme flips, isDarkTheme changes -> this recomputes instantly.
            // No remapping LaunchedEffect needed - zero stale state possible.
            val accentColor = remember(settingsState.accentColorIndex, isDarkTheme) {
                val palette = getCommonAccentColors(isDarkTheme)
                palette[settingsState.accentColorIndex.coerceIn(0, palette.lastIndex)]
            }

            // Streamlined loading sequence
            LaunchedEffect(settingsState.settingsLoaded) {
                if (settingsState.settingsLoaded) {
                    showMainContent = true
                }
            }

            // Apply theme consistently
            MyToDoAppTheme(
                darkTheme = isDarkTheme,
                accentColor = accentColor
            ) {
                SetSystemBarsColor(color = MaterialTheme.colorScheme.background)

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.systemBars)
                    ) {
                        // Loading screen - only shows when main content is hidden
                        if (!showMainContent) {
                            LoadingScreen()
                        }

                        // Main content with smooth fade-in, no overlapping animations
                        AnimatedVisibility(
                            visible = showMainContent,
                            enter = fadeIn(
                                animationSpec = tween(
                                    durationMillis = 300,
                                    easing = FastOutSlowInEasing
                                )
                            )
                        ) {
                            MainContent(
                                settingsViewModel = settingsViewModel,
                                openTaskId = openTaskId,
                                onOpenTaskHandled = { pendingTaskId.value = null },
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun LoadingScreen() {
        // Single smooth rotation animation - no complex overlapping animations
        val infiniteTransition = rememberInfiniteTransition(label = "loading")
        val rotationAngle by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = 1200,
                    easing = LinearEasing
                )
            ),
            label = "rotation"
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(40.dp),
                strokeWidth = 3.dp,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    @Composable
    private fun MainContent(
        settingsViewModel: SettingsViewModel,
        openTaskId: Long?,
        onOpenTaskHandled: () -> Unit,
    ) {
        val navController = rememberNavController()
        val settingsState by settingsViewModel.settingsState.collectAsStateWithLifecycle()

        val syncViewModel: SyncViewModel = viewModel(
            factory = SyncViewModelFactory(Graph.taskRepository)
        )
        val syncState by syncViewModel.syncState.collectAsStateWithLifecycle()
        val snackbarHostState = remember { SnackbarHostState() }
        val syncFailedMessage = stringResource(R.string.sync_failed)
        val retryLabel = stringResource(R.string.action_retry)

        // Check if user is logged in - initialize properly
        var isLoggedIn by remember {
            mutableStateOf(FirebaseAuth.getInstance().currentUser != null)
        }

        // Track if initial auth check is complete
        var authCheckComplete by remember { mutableStateOf(false) }

        DisposableEffect(Unit) {
            val auth = FirebaseAuth.getInstance()
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                isLoggedIn = firebaseAuth.currentUser != null
                authCheckComplete = true // Mark auth check as complete
            }

            auth.addAuthStateListener(listener)

            // Trigger initial check immediately
            isLoggedIn = auth.currentUser != null
            authCheckComplete = true

            onDispose { auth.removeAuthStateListener(listener) }
        }

        // A failed pull keeps the local rows, but the user must see that the cloud copy
        // did not arrive. The snackbar stays until Retry is tapped or the pull succeeds.
        // It is hidden after logout, when there is nothing to sync.
        LaunchedEffect(syncState, isLoggedIn) {
            if (isLoggedIn && syncState == SyncState.Failed) {
                val result = snackbarHostState.showSnackbar(
                    message = syncFailedMessage,
                    actionLabel = retryLabel,
                    withDismissAction = true,
                    duration = SnackbarDuration.Indefinite,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    syncViewModel.sync()
                }
            }
        }

        // Start the pull when the user is present, and stop it on sign-out so the old
        // session cannot keep writing after Room is cleared.
        LaunchedEffect(isLoggedIn) {
            if (isLoggedIn) {
                syncViewModel.sync()
            } else {
                syncViewModel.stop()
            }
        }

        // Rebuild the schedule after a finished pull (including Retry), when the reminder
        // toggle changes, and on sign-out. Waiting for the finished state means a reminder
        // that only exists in the cloud still gets an alarm on this run.
        LaunchedEffect(
            isLoggedIn,
            settingsState.settingsLoaded,
            settingsState.notificationsEnabled,
            syncState,
        ) {
            if (!settingsState.settingsLoaded) return@LaunchedEffect
            if (isLoggedIn && (syncState == SyncState.Idle || syncState == SyncState.Syncing)) {
                return@LaunchedEffect
            }
            Graph.reminderRescheduleManager.rescheduleAll()
        }

        // Check battery optimization ONLY after user is logged in AND notifications are enabled
        LaunchedEffect(isLoggedIn, settingsState.notificationsEnabled) {
            if (isLoggedIn && settingsState.notificationsEnabled) {
                delay(1500)
                if (!isBatteryOptimizationDisabled()) {
                    showBatteryOptimizationDialog = true
                }
            }
        }

        // Show loading until auth check is complete
        if (!authCheckComplete) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                Navigation(
                    navController = navController,
                    isLoggedIn = isLoggedIn,
                    settingsViewModel = settingsViewModel,
                    openTaskId = if (isLoggedIn) openTaskId else null,
                    onOpenTaskHandled = onOpenTaskHandled,
                )

                if (isLoggedIn && syncState == SyncState.Syncing) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                    )
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                // Show battery optimization dialog when needed (only if logged in)
                if (showBatteryOptimizationDialog && isLoggedIn) {
                    PermissionExplanationDialog(
                        onConfirm = {
                            showBatteryOptimizationDialog = false
                            openBatteryOptimizationSettings()
                        },
                        onDismiss = { showBatteryOptimizationDialog = false }
                    )
                }
            }
        }
    }

    /**
     * Request battery optimization exemption - shows explanation dialog
     */
    fun requestBatteryOptimizationExemption() {
        showBatteryOptimizationDialog = true
    }

    /**
     * Open battery optimization settings
     */
    private fun openBatteryOptimizationSettings() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            }
        } catch (e: Exception) {
            // Fallback to battery optimization settings
            try {
                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                startActivity(intent)
            } catch (e: Exception) {
                // Final fallback to general settings
                val intent = Intent(Settings.ACTION_SETTINGS)
                startActivity(intent)
            }
        }
    }

    /**
     * Check if battery optimization is disabled for this app
     */
    fun isBatteryOptimizationDisabled(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val powerManager = getSystemService(POWER_SERVICE) as PowerManager
            powerManager.isIgnoringBatteryOptimizations(packageName)
        } else {
            true // Not applicable for older versions
        }
    }

    /** A running activity receives the notification tap here instead of a restart. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.taskIdOrNull()?.let { pendingTaskId.value = it }
    }

    private fun Intent.taskIdOrNull(): Long? =
        getLongExtra(EXTRA_TASK_ID, NO_TASK_ID).takeIf { it > 0 }

    override fun onResume() {
        super.onResume()

        // The POST_NOTIFICATIONS grant is a system setting, and DataStore does not change
        // when the user returns from the system dialog. Rebuild the schedule here so a
        // reminder created before the grant gets an alarm as soon as the grant exists.
        lifecycleScope.launch {
            runCatching { Graph.reminderRescheduleManager.rescheduleAll() }
        }
    }
}

@Composable
fun PermissionExplanationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Icon
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier
                        .size(64.dp)
                        .padding(bottom = 16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )

                // Title
                Text(
                    text = "Enable Reminders",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // Description
                Text(
                    text = "To receive task reminders, please allow notifications in your device settings.\n\n" +
                            "This helps you:\n" +
                            "• Never miss important tasks\n" +
                            "• Stay organized and productive\n" +
                            "• Get reminded at the perfect time",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                // Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text("Not Now")
                    }

                    Button(
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text("Continue")
                    }
                }
            }
        }
    }
}

@Composable
fun SetSystemBarsColor(color: Color) {
    val view = LocalView.current
    val window = (view.context as ComponentActivity).window
    val useDarkIcons = color.luminance() > 0.5f

    SideEffect {
        val colorArgb = color.toArgb()
        window.statusBarColor = colorArgb
        window.navigationBarColor = colorArgb

        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = useDarkIcons
            isAppearanceLightNavigationBars = useDarkIcons
        }
    }
}