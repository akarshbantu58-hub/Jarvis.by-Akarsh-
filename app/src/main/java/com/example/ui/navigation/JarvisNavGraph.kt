package com.example.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.JarvisViewModel
import com.example.ui.components.AvatarShape
import com.example.ui.components.AvatarSize
import com.example.ui.components.FloatingBouncingAvatarOverlay
import com.example.ui.components.GlassNavDestination
import com.example.ui.components.GlassNavigationBar
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.SiriEdgeGlowFrame
import com.example.ui.screens.AboutJarvisScreen
import com.example.ui.screens.AccessibilitySetupScreen
import com.example.ui.screens.AgentDashboardScreen
import com.example.ui.screens.AppsIntegrationScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CloudControlCenterScreen
import com.example.ui.screens.CreativeStudioScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ElevenLabsVoiceScreen
import com.example.ui.screens.JarvisAppConnectScreen
import com.example.ui.screens.JarvisConnectOAuthScreen
import com.example.ui.screens.MemoryManagerScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.OverlaySetupScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.PremiumChatScreen
import com.example.ui.screens.SettingsHubScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TaskDashboardScreen
import com.example.ui.screens.TaskDetailScreen
import com.example.ui.screens.TaskHistoryScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.screens.VoiceModelCenterScreen
import kotlinx.serialization.Serializable

sealed interface JarvisRoute {
    @Serializable data object Splash : JarvisRoute
    @Serializable data object Onboarding : JarvisRoute
    @Serializable data object Dashboard : JarvisRoute
    @Serializable data object Voice : JarvisRoute
    @Serializable data object Chat : JarvisRoute
    @Serializable data object Tasks : JarvisRoute
    @Serializable data object TaskHistory : JarvisRoute
    @Serializable data object Tools : JarvisRoute
    @Serializable data object Settings : JarvisRoute
    @Serializable data object Permissions : JarvisRoute
    @Serializable data object AccessibilitySetup : JarvisRoute
    @Serializable data object OverlaySetup : JarvisRoute
    @Serializable data object AppsIntegration : JarvisRoute
    @Serializable data object OAuthAccounts : JarvisRoute
    @Serializable data object MemoryManager : JarvisRoute
    @Serializable data object VoiceModelCenter : JarvisRoute
    @Serializable data object Notifications : JarvisRoute
    @Serializable data object AboutJarvis : JarvisRoute
    @Serializable data object CloudControlCenter : JarvisRoute
    @Serializable data object ElevenLabsVoice : JarvisRoute
    @Serializable data object CreativeStudio : JarvisRoute
    @Serializable data object TaskDetail : JarvisRoute
}

private data class TopTabItem(
    val id: String,
    val route: JarvisRoute,
    val label: String,
    val icon: ImageVector
)

private val topTabs = listOf(
    TopTabItem("home", JarvisRoute.Dashboard, "Home", Icons.Default.Home),
    TopTabItem("chat", JarvisRoute.Chat, "Chat", Icons.Default.Forum),
    TopTabItem("automations", JarvisRoute.Tasks, "Auto", Icons.Default.AutoAwesome),
    TopTabItem("apps", JarvisRoute.AppsIntegration, "Apps", Icons.Default.Apps),
    TopTabItem("settings", JarvisRoute.Settings, "Settings", Icons.Default.Settings)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisRootApp(viewModel: JarvisViewModel) {
    val navController = rememberNavController()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val coreState by viewModel.coreState.collectAsStateWithLifecycle()
    val avatarMood by viewModel.avatarMood.collectAsStateWithLifecycle()
    val lastReactionText by viewModel.lastReactionText.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val isListening by viewModel.isVoiceListening.collectAsStateWithLifecycle()
    val voiceRms by viewModel.voiceRmsLevel.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val openChatRequest by viewModel.openChatRequest.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    LaunchedEffect(openChatRequest) {
        if (openChatRequest) {
            navController.navigate(JarvisRoute.Chat) {
                launchSingleTop = true
            }
            viewModel.consumeOpenChatRequest()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val isFullBleedIntro = currentDest?.hasRoute<JarvisRoute.Splash>() == true ||
        currentDest?.hasRoute<JarvisRoute.Onboarding>() == true

    val isTopTab = topTabs.any { tab -> currentDest?.hasRoute(tab.route::class) == true }
    val selectedTabId = topTabs.firstOrNull { tab -> currentDest?.hasRoute(tab.route::class) == true }?.id ?: "home"

    LiquidGlassBackdrop(intensity = settings.animationIntensity) {
        SiriEdgeGlowFrame(
            coreState = coreState,
            intensity = settings.animationIntensity
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        if (!isFullBleedIntro) {
                            TopAppBar(
                                title = {
                                    Text(
                                        text = "J.A.R.V.I.S. AI",
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                },
                                navigationIcon = {
                                    if (!isTopTab) {
                                        IconButton(onClick = { navController.popBackStack() }) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = "Navigate back"
                                            )
                                        }
                                    }
                                },
                                actions = {
                                    IconButton(onClick = {
                                        navController.navigate(JarvisRoute.Notifications) { launchSingleTop = true }
                                    }) {
                                        Icon(Icons.Default.Notifications, contentDescription = "Open Notifications")
                                    }
                                    IconButton(onClick = {
                                        navController.navigate(JarvisRoute.TaskHistory) { launchSingleTop = true }
                                    }) {
                                        Icon(Icons.Default.History, contentDescription = "Open History")
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = Color.Transparent
                                )
                            )
                        }
                    },
                    bottomBar = {
                        if (!isFullBleedIntro && !useRail) {
                            GlassNavigationBar(
                                items = topTabs.map { GlassNavDestination(it.id, it.label, it.icon) },
                                selectedId = selectedTabId,
                                onSelect = { id ->
                                    val tab = topTabs.firstOrNull { it.id == id } ?: return@GlassNavigationBar
                                    navController.navigate(tab.route) {
                                        popUpTo<JarvisRoute.Dashboard> { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (!isFullBleedIntro && useRail) {
                            Surface(
                                modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 12.dp),
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
                                border = BorderStroke(
                                    1.dp,
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.28f),
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                        )
                                    )
                                )
                            ) {
                                NavigationRail(containerColor = Color.Transparent) {
                                    topTabs.forEach { item ->
                                        val selected = currentDest?.hasRoute(item.route::class) == true
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = {
                                                navController.navigate(item.route) {
                                                    popUpTo<JarvisRoute.Dashboard> { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = { Icon(item.icon, contentDescription = item.label) },
                                            label = { Text(item.label) }
                                        )
                                    }
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            NavHost(
                                navController = navController,
                                startDestination = JarvisRoute.Splash,
                                enterTransition = { fadeIn(tween(240)) },
                                exitTransition = { fadeOut(tween(180)) }
                            ) {
                                composable<JarvisRoute.Splash> {
                                    SplashScreen(
                                        intensity = settings.animationIntensity,
                                        onFinished = {
                                            val next = if (settings.onboardingCompleted) {
                                                JarvisRoute.Dashboard
                                            } else {
                                                JarvisRoute.Onboarding
                                            }
                                            navController.navigate(next) {
                                                popUpTo<JarvisRoute.Splash> { inclusive = true }
                                            }
                                        }
                                    )
                                }
                                composable<JarvisRoute.Onboarding> {
                                    OnboardingScreen(
                                        initialName = settings.preferredName,
                                        onSaveName = { viewModel.setPreferredName(it) },
                                        onOpenPermissions = { navController.navigate(JarvisRoute.Permissions) },
                                        onFinish = {
                                            viewModel.completeOnboarding()
                                            navController.navigate(JarvisRoute.Dashboard) {
                                                popUpTo<JarvisRoute.Onboarding> { inclusive = true }
                                            }
                                        }
                                    )
                                }
                                composable<JarvisRoute.Dashboard> {
                                    DashboardScreen(
                                        viewModel = viewModel,
                                        onOpenVoice = { navController.navigate(JarvisRoute.Voice) },
                                        onOpenChat = { navController.navigate(JarvisRoute.Chat) },
                                        onOpenTasks = { navController.navigate(JarvisRoute.Tasks) },
                                        onOpenTools = { navController.navigate(JarvisRoute.Tools) },
                                        onOpenHistory = { navController.navigate(JarvisRoute.TaskHistory) },
                                        onOpenSettings = { navController.navigate(JarvisRoute.Settings) },
                                        onOpenPermissions = { navController.navigate(JarvisRoute.Permissions) },
                                        onOpenOverlayConfig = { navController.navigate(JarvisRoute.OverlaySetup) },
                                        onOpenAccessibilitySetup = { navController.navigate(JarvisRoute.AccessibilitySetup) },
                                        onOpenAppConnect = { navController.navigate(JarvisRoute.AppsIntegration) }
                                    )
                                }
                                composable<JarvisRoute.Voice> { VoiceAssistantScreen(viewModel) }
                                composable<JarvisRoute.Chat> {
                                    PremiumChatScreen(
                                        viewModel = viewModel,
                                        onOpenVoiceSetup = { navController.navigate(JarvisRoute.VoiceModelCenter) },
                                        onOpenSettings = { navController.navigate(JarvisRoute.Settings) }
                                    )
                                }
                                composable<JarvisRoute.Tasks> {
                                    AgentDashboardScreen(
                                        viewModel = viewModel,
                                        onOpenHistory = { navController.navigate(JarvisRoute.TaskHistory) },
                                        onOpenAppConnect = { navController.navigate(JarvisRoute.AppsIntegration) }
                                    )
                                }
                                composable<JarvisRoute.TaskHistory> { TaskHistoryScreen(viewModel) }
                                composable<JarvisRoute.Tools> { ToolsScreen(viewModel) }
                                composable<JarvisRoute.Settings> {
                                    SettingsHubScreen(
                                        viewModel = viewModel,
                                        onOpenPermissions = { navController.navigate(JarvisRoute.Permissions) },
                                        onOpenMemory = { navController.navigate(JarvisRoute.MemoryManager) },
                                        onOpenApps = { navController.navigate(JarvisRoute.AppsIntegration) },
                                        onOpenAccessibility = { navController.navigate(JarvisRoute.AccessibilitySetup) },
                                        onOpenOverlay = { navController.navigate(JarvisRoute.OverlaySetup) },
                                        onOpenVoiceSetup = { navController.navigate(JarvisRoute.VoiceModelCenter) },
                                        onOpenOAuth = { navController.navigate(JarvisRoute.OAuthAccounts) },
                                        onOpenNotifications = { navController.navigate(JarvisRoute.Notifications) },
                                        onOpenAbout = { navController.navigate(JarvisRoute.AboutJarvis) },
                                        onOpenCloudControl = { navController.navigate(JarvisRoute.CloudControlCenter) },
                                        onOpenElevenLabs = { navController.navigate(JarvisRoute.ElevenLabsVoice) },
                                        onOpenCreativeStudio = { navController.navigate(JarvisRoute.CreativeStudio) },
                                        onOpenTaskDetail = { navController.navigate(JarvisRoute.TaskDetail) }
                                    )
                                }
                                composable<JarvisRoute.Permissions> { PermissionsScreen(viewModel) }
                                composable<JarvisRoute.AccessibilitySetup> { AccessibilitySetupScreen(viewModel) }
                                composable<JarvisRoute.OverlaySetup> { OverlaySetupScreen(viewModel) }
                                composable<JarvisRoute.AppsIntegration> {
                                    JarvisAppConnectScreen(
                                        viewModel = viewModel,
                                        onOpenOAuth = { navController.navigate(JarvisRoute.OAuthAccounts) }
                                    )
                                }
                                composable<JarvisRoute.OAuthAccounts> { JarvisConnectOAuthScreen(viewModel) }
                                composable<JarvisRoute.MemoryManager> { MemoryManagerScreen(viewModel) }
                                composable<JarvisRoute.VoiceModelCenter> { VoiceModelCenterScreen(viewModel) }
                                composable<JarvisRoute.Notifications> {
                                    NotificationsScreen(
                                        viewModel = viewModel,
                                        onOpenTasks = { navController.navigate(JarvisRoute.Tasks) },
                                        onOpenPermissions = { navController.navigate(JarvisRoute.Permissions) },
                                        onOpenHistory = { navController.navigate(JarvisRoute.TaskHistory) }
                                    )
                                }
                                composable<JarvisRoute.AboutJarvis> {
                                    AboutJarvisScreen(
                                        viewModel = viewModel,
                                        onOpenOAuth = { navController.navigate(JarvisRoute.OAuthAccounts) },
                                        onOpenPermissions = { navController.navigate(JarvisRoute.Permissions) }
                                    )
                                }
                                composable<JarvisRoute.CloudControlCenter> { CloudControlCenterScreen(viewModel) }
                                composable<JarvisRoute.ElevenLabsVoice> { ElevenLabsVoiceScreen(viewModel) }
                                composable<JarvisRoute.CreativeStudio> {
                                    CreativeStudioScreen(
                                        viewModel = viewModel,
                                        onOpenTaskDetail = { navController.navigate(JarvisRoute.TaskDetail) }
                                    )
                                }
                                composable<JarvisRoute.TaskDetail> { TaskDetailScreen(viewModel) }
                            }

                            val isChatScreen = currentDest?.hasRoute<JarvisRoute.Chat>() == true
                            if (!isFullBleedIntro && !isChatScreen) {
                                FloatingBouncingAvatarOverlay(
                                    mood = avatarMood,
                                    reactionText = lastReactionText,
                                    audioLevel = when {
                                        isListening -> voiceRms
                                        isSpeaking -> 0.55f
                                        else -> 0f
                                    },
                                    avatarSize = AvatarSize.MD,
                                    avatarShape = AvatarShape.SQUIRCLE,
                                    draggable = true,
                                    onAvatarTap = {
                                        navController.navigate(JarvisRoute.Chat) {
                                            launchSingleTop = true
                                        }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 16.dp, bottom = 14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
