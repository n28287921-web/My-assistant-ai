package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.SettingsRepository
import com.example.data.cloud.JarvisCloudRepository
import com.example.ui.JarvisViewModel
import com.example.ui.components.SecurityConfirmationDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AutomationScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CommandCoreScreen
import com.example.ui.screens.SecurityScreen
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.LocalJarvisHudPalette
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object JarvisRoutes {
    const val CORE = "core"
    const val CHAT = "chat"
    const val AUTOMATE = "automate"
    const val SECURITY = "security"
}

private data class NavTabItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory Step 1: Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val settingsRepo = remember(context) { SettingsRepository(context.applicationContext) }
            val settings by settingsRepo.settingsFlow.collectAsStateWithLifecycle(
                initialValue = com.example.data.JarvisSettings()
            )

            JarvisTheme(darkTheme = settings.darkMode) {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            val authenticatedViewModel: JarvisViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        JarvisViewModel(
                            appContext = app.applicationContext,
                            cloudRepository = JarvisCloudRepository(db),
                            currentUserId = user.uid,
                            userDisplayName = user.displayName ?: "Commander",
                            userEmail = user.email
                        )
                    }
                }
            )
            JarvisRootApp(viewModel = authenticatedViewModel)
        }
    }
}

@Composable
fun JarvisRootApp(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val hud = LocalJarvisHudPalette.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val cloudSyncError by viewModel.cloudSyncError.collectAsStateWithLifecycle()
    val aiUiState by viewModel.aiUiState.collectAsStateWithLifecycle()
    val voicePhase by viewModel.voicePhase.collectAsStateWithLifecycle()
    val voiceRmsDb by viewModel.voiceRmsDb.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val isAccessibilityConnected by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val isAutoScrollRunning by viewModel.isAutoScrollRunning.collectAsStateWithLifecycle()
    val screenSnapshot by viewModel.screenSnapshot.collectAsStateWithLifecycle()
    val pendingSensitiveAction by viewModel.pendingSensitiveAction.collectAsStateWithLifecycle()
    val selectedImageUri by viewModel.selectedImageUri.collectAsStateWithLifecycle()
    val volumePercent by viewModel.volumePercent.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var pendingVoiceAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            pendingVoiceAction?.invoke()
        }
        pendingVoiceAction = null
    }

    fun runWithMicPermission(includeNotifications: Boolean = false, action: () -> Unit) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val needNotifications = includeNotifications &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED

        if (hasMic && !needNotifications) {
            action()
        } else {
            pendingVoiceAction = action
            val perms = buildList {
                if (!hasMic) add(Manifest.permission.RECORD_AUDIO)
                if (needNotifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            micPermissionLauncher.launch(perms)
        }
    }

    LaunchedEffect(statusBanner) {
        val banner = statusBanner
        if (!banner.isNullOrBlank()) {
            snackbarHostState.showSnackbar(banner)
            viewModel.dismissBanner()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: JarvisRoutes.CORE

    if (currentRoute != JarvisRoutes.CORE) {
        BackHandler {
            navController.navigate(JarvisRoutes.CORE) {
                popUpTo(JarvisRoutes.CORE) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    val tabs = remember {
        listOf(
            NavTabItem(
                route = JarvisRoutes.CORE,
                labelRes = R.string.nav_hud,
                selectedIcon = Icons.Rounded.AutoAwesome,
                unselectedIcon = Icons.Outlined.AutoAwesome,
                testTag = "nav_core"
            ),
            NavTabItem(
                route = JarvisRoutes.CHAT,
                labelRes = R.string.nav_chat,
                selectedIcon = Icons.Rounded.Forum,
                unselectedIcon = Icons.Outlined.Forum,
                testTag = "nav_chat"
            ),
            NavTabItem(
                route = JarvisRoutes.AUTOMATE,
                labelRes = R.string.nav_automation,
                selectedIcon = Icons.Rounded.TouchApp,
                unselectedIcon = Icons.Outlined.TouchApp,
                testTag = "nav_automate"
            ),
            NavTabItem(
                route = JarvisRoutes.SECURITY,
                labelRes = R.string.nav_security,
                selectedIcon = Icons.Rounded.Security,
                unselectedIcon = Icons.Outlined.Security,
                testTag = "nav_security"
            )
        )
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(JarvisRoutes.CORE) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.statusBars,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Surface(
                    tonalElevation = 2.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "JARVIS AI",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isAutoScrollRunning) "AUTO-SCROLL ACTIVE" else "CLOUD HUD",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAutoScrollRunning) hud.success else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { viewModel.toggleLanguage() },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("language_toggle_button")
                            ) {
                                Text(
                                    text = settings.language.shortCode,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            IconButton(
                                onClick = { viewModel.toggleDarkMode() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (settings.darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = "Toggle dark or light mode"
                                )
                            }

                            Button(
                                onClick = { viewModel.executeEmergencyStop() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = hud.danger,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("emergency_stop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.StopCircle,
                                    contentDescription = "Emergency Stop",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(
                                    text = stringResource(R.string.emergency_stop),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                AnimatedVisibility(visible = !useNavigationRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = JarvisRoutes.CORE,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    composable(JarvisRoutes.CORE) {
                        CommandCoreScreen(
                            settings = settings,
                            voicePhase = voicePhase,
                            voiceRmsDb = voiceRmsDb,
                            partialTranscript = partialTranscript,
                            aiUiState = aiUiState,
                            latestModelMessage = messages.lastOrNull { it.role == "model" },
                            isAccessibilityConnected = isAccessibilityConnected,
                            isAutoScrollRunning = isAutoScrollRunning,
                            screenSnapshot = screenSnapshot,
                            onMicOrbClick = {
                                runWithMicPermission {
                                    viewModel.startSingleVoiceCommand()
                                }
                            },
                            onToggleWakeWord = { enabled ->
                                if (enabled) {
                                    runWithMicPermission(includeNotifications = true) {
                                        viewModel.setWakeWordEnabled(true)
                                    }
                                } else {
                                    viewModel.setWakeWordEnabled(false)
                                }
                            },
                            onStartAutomation = { viewModel.toggleAutoScroll() },
                            onStopAutomation = { viewModel.executeEmergencyStop() },
                            onSubmitCommand = { cmd -> viewModel.submitCommandOrChat(cmd) },
                            onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings() },
                            onOpenChatTab = { navigateToTab(JarvisRoutes.CHAT) }
                        )
                    }

                    composable(JarvisRoutes.CHAT) {
                        ChatScreen(
                            settings = settings,
                            messages = messages,
                            aiUiState = aiUiState,
                            selectedImageUri = selectedImageUri,
                            onAttachImage = { uri -> viewModel.attachImage(uri) },
                            onSendMessage = { msg -> viewModel.submitCommandOrChat(msg) },
                            onMicClick = {
                                runWithMicPermission {
                                    viewModel.startSingleVoiceCommand()
                                }
                            },
                            onSpeakMessage = { text -> viewModel.speakMessage(text) },
                            onRequestClearHistory = { viewModel.requestClearChatHistory() }
                        )
                    }

                    composable(JarvisRoutes.AUTOMATE) {
                        AutomationScreen(
                            settings = settings,
                            isAccessibilityConnected = isAccessibilityConnected,
                            isAutoScrollRunning = isAutoScrollRunning,
                            volumePercent = volumePercent,
                            screenSnapshot = screenSnapshot,
                            onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings() },
                            onToggleAutoScroll = { viewModel.toggleAutoScroll() },
                            onChangeAutoScrollInterval = { sec -> viewModel.setAutoScrollInterval(sec) },
                            onScrollUp = { viewModel.triggerScrollUp() },
                            onScrollDown = { viewModel.triggerScrollDown() },
                            onPrevVideo = { viewModel.triggerPrevVideo() },
                            onNextVideo = { viewModel.triggerNextVideo() },
                            onMediaCommand = { cmd -> viewModel.sendMediaCommand(cmd) },
                            onVolumeChange = { dir -> viewModel.changeVolume(dir) },
                            onLaunchApp = { app -> viewModel.launchAppShortcut(app) },
                            onSearchWeb = { query -> viewModel.searchInternetShortcut(query) },
                            onOpenSettingsTarget = { target -> viewModel.openSettingsShortcut(target) },
                            onAnalyzeScreen = { viewModel.analyzeActiveScreenWithGemini() },
                            onRequestMediaUpload = { uri, target -> viewModel.requestMediaUploadToExternalApp(uri, target) }
                        )
                    }

                    composable(JarvisRoutes.SECURITY) {
                        SecurityScreen(
                            settings = settings,
                            userDisplayName = viewModel.userDisplayName,
                            userEmail = viewModel.userEmail,
                            cloudSyncError = cloudSyncError,
                            auditLogs = auditLogs,
                            onToggleConfirmSend = { viewModel.setConfirmBeforeSend(it) },
                            onToggleConfirmUpload = { viewModel.setConfirmBeforeUpload(it) },
                            onToggleConfirmCallDelete = { viewModel.setConfirmBeforeCallOrDelete(it) },
                            onToggleSpeakResponses = { viewModel.setSpeakResponses(it) },
                            onSignOut = {
                                viewModel.prepareForSignOut()
                                signOut(credentialManager = credentialManager, scope = scope)
                            }
                        )
                    }
                }
            }
        }
    }

    pendingSensitiveAction?.let { action ->
        SecurityConfirmationDialog(
            action = action,
            onAuthorize = { viewModel.confirmPendingSensitiveAction() },
            onCancel = { viewModel.dismissPendingSensitiveAction() }
        )
    }
}
