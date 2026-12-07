package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.model.LanguageMode
import com.example.data.ai.CloudGeminiAiEngine
import com.example.data.ai.OfflineLocalAiEngine
import com.example.data.firebase.FirestoreChatRepository
import com.example.data.firebase.FirestoreMemoryRepository
import com.example.data.firebase.configureAppCheck
import com.example.data.settings.SettingsDataStore
import com.example.platform.android.AndroidDeviceIntegration
import com.example.platform.android.AndroidVoiceEngine
import com.example.platform.android.NetworkMonitor
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.KiaraTheme
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StarlightMuted
import com.example.ui.theme.StarlightWhite
import com.example.ui.viewmodel.KiaraViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_HOME = "home"
const val ROUTE_CHAT = "chat"
const val ROUTE_MEMORY = "memory"
const val ROUTE_SETTINGS = "settings"

private enum class KiaraNavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(ROUTE_HOME, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    CHAT(ROUTE_CHAT, R.string.nav_chat, Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    MEMORY(ROUTE_MEMORY, R.string.nav_memory, Icons.Filled.Psychology, Icons.Outlined.Psychology),
    SETTINGS(ROUTE_SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        // STEP 2: Enable Edge-to-Edge and render Compose UI
        enableEdgeToEdge()
        setContent {
            KiaraTheme {
                KiaraRootApp()
            }
        }
    }
}

@Composable
fun KiaraRootApp(auth: FirebaseAuth = Firebase.auth) {
    var currentUser by remember(auth) { mutableStateOf(auth.currentUser) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }
    val user = currentUser

    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = auth.currentUser
            }
        )
    } else {
        key(user.uid) {
            KiaraAuthenticatedShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName
            )
        }
    }
}

@Composable
fun KiaraAuthenticatedShell(
    currentUserId: String,
    userDisplayName: String?
) {
    val viewModel: KiaraViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                KiaraViewModel(
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    memoryRepository = FirestoreMemoryRepository(db),
                    chatRepository = FirestoreChatRepository(db),
                    settingsRepository = SettingsDataStore(app),
                    cloudEngine = CloudGeminiAiEngine(),
                    localEngine = OfflineLocalAiEngine(),
                    voicePort = AndroidVoiceEngine(app),
                    devicePort = AndroidDeviceIntegration(app),
                    networkMonitor = NetworkMonitor(app)
                )
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_HOME

    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val companionState by viewModel.companionState.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val localModelStatus by viewModel.localModelStatus.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyVoid)
    ) {
        val useNavRail = maxWidth >= 680.dp

        Scaffold(
            containerColor = NavyVoid,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = NavySurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        KiaraNavDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(id = dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(id = dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = NavySurfaceElevated,
                                    unselectedIconColor = StarlightMuted,
                                    unselectedTextColor = StarlightMuted
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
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
                if (useNavRail) {
                    NavigationRail(
                        containerColor = NavySurface
                    ) {
                        KiaraNavDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(id = dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(id = dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = NavySurfaceElevated,
                                    unselectedIconColor = StarlightMuted,
                                    unselectedTextColor = StarlightMuted
                                ),
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_HOME,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_HOME) {
                        val latestKiara = (messagesState as? UiState.Success)?.data
                            ?.lastOrNull { it.role == com.example.core.model.MessageRole.KIARA }
                        HomeScreen(
                            profile = profile,
                            settings = settings,
                            companionState = companionState,
                            audioLevel = audioLevel,
                            partialTranscript = partialTranscript,
                            streamingText = streamingText,
                            latestKiaraMessage = latestKiara,
                            isOnline = isOnline,
                            localModelStatus = localModelStatus,
                            statusBanner = statusBanner,
                            errorBanner = errorBanner,
                            onStartVoice = viewModel::startVoiceListening,
                            onStopVoice = viewModel::stopVoiceListening,
                            onStopSpeaking = viewModel::stopSpeaking,
                            onQuickPrompt = { prompt -> viewModel.sendUserMessage(prompt, autoTriggeredFromVoice = true) },
                            onCycleLanguage = {
                                val next = when (settings.languageMode) {
                                    LanguageMode.AUTO -> LanguageMode.HINDI
                                    LanguageMode.HINDI -> LanguageMode.ENGLISH
                                    LanguageMode.ENGLISH -> LanguageMode.HINGLISH
                                    LanguageMode.HINGLISH -> LanguageMode.AUTO
                                }
                                viewModel.setLanguageMode(next)
                            },
                            onEnableMemoryConsent = { viewModel.setMemoryConsent(true) },
                            onOpenChat = { navigateTo(ROUTE_CHAT) },
                            onToggleVoiceMute = { viewModel.setVoiceOutputEnabled(!settings.voiceOutputEnabled) },
                            onDismissBanner = viewModel::dismissBanners
                        )
                    }

                    composable(ROUTE_CHAT) {
                        ChatScreen(
                            messagesState = messagesState,
                            companionState = companionState,
                            audioLevel = audioLevel,
                            streamingText = streamingText,
                            partialTranscript = partialTranscript,
                            errorBanner = errorBanner,
                            onSendMessage = { text -> viewModel.sendUserMessage(text, autoTriggeredFromVoice = false) },
                            onStartVoice = viewModel::startVoiceListening,
                            onStopVoice = viewModel::stopVoiceListening,
                            onSpeakMessage = viewModel::speakMessage,
                            onStopSpeaking = viewModel::stopSpeaking,
                            onClearChat = viewModel::clearChatHistory
                        )
                    }

                    composable(ROUTE_MEMORY) {
                        MemoryScreen(
                            profile = profile,
                            memoriesState = memoriesState,
                            onToggleConsent = viewModel::setMemoryConsent,
                            onAddMemory = { content, category -> viewModel.addManualMemory(content, category) },
                            onDeleteMemory = viewModel::deleteMemory,
                            onClearAllMemories = viewModel::clearAllMemories
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            localModelStatus = localModelStatus,
                            isOnline = isOnline,
                            onSetLanguageMode = viewModel::setLanguageMode,
                            onSetInferencePreference = viewModel::setInferencePreference,
                            onSetVoiceOutput = viewModel::setVoiceOutputEnabled,
                            onSetAutoSpeak = viewModel::setAutoSpeakReplies,
                            onSetVoicePitch = viewModel::setVoicePitch,
                            onSetSpeechRate = viewModel::setSpeechRate,
                            onTestVoice = viewModel::testVoice,
                            onAttachLocalModelLabel = viewModel::attachLocalModelLabel
                        )
                    }
                }
            }
        }
    }
}
