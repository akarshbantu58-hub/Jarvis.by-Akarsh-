package com.example.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayCircle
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
import androidx.compose.ui.draw.clip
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
import com.example.ui.components.SiriEdgeGlowFrame
import com.example.ui.screens.AccessibilitySetupScreen
import com.example.ui.screens.AppsIntegrationScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MemoryManagerScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.OverlaySetupScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SettingsHubScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TaskDashboardScreen
import com.example.ui.screens.TaskHistoryScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.VoiceAssistantScreen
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
    @Serializable data object MemoryManager : JarvisRoute
}

private data class TopTabItem(
    val route: JarvisRoute,
    val label: String,
    val icon: ImageVector
)

private val topTabs = listOf(
    TopTabItem(JarvisRoute.Dashboard, "Core", Icons.Default.Hub),
    TopTabItem(JarvisRoute.Voice, "Voice", Icons.Default.Mic),
    TopTabItem(JarvisRoute.Tasks, "Tasks", Icons.Default.PlayCircle),
    TopTabItem(JarvisRoute.Tools, "Tools", Icons.Default.Build),
    TopTabItem(JarvisRoute.Settings, "System", Icons.Default.Settings)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisRootApp(viewModel: JarvisViewModel) {
    val navController = rememberNavController()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val coreState by viewModel.coreState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val isFullBleedIntro = currentDest?.hasRoute<JarvisRoute.Splash>() == true ||
        currentDest?.hasRoute<JarvisRoute.Onboarding>() == true

    val isTopTab = topTabs.any { tab -> currentDest?.hasRoute(tab.route::class) == true }

    SiriEdgeGlowFrame(
        coreState = coreState,
        intensity = settings.animationIntensity
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
        ) {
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
                                    navController.navigate(JarvisRoute.Chat) { launchSingleTop = true }
                                }) {
                                    Icon(Icons.Default.Forum, contentDescription = "Open JARVIS Chat")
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
                        LiquidGlassCapsuleDock(
                            currentDest = currentDest,
                            onSelectTab = { route ->
                                navController.navigate(route) {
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
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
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
                            startDestination = JarvisRoute.Splash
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
                                    onOpenPermissions = { navController.navigate(JarvisRoute.Permissions) },
                                    onOpenOverlayConfig = { navController.navigate(JarvisRoute.OverlaySetup) },
                                    onOpenAccessibilitySetup = { navController.navigate(JarvisRoute.AccessibilitySetup) }
                                )
                            }
                            composable<JarvisRoute.Voice> { VoiceAssistantScreen(viewModel) }
                            composable<JarvisRoute.Chat> { ChatScreen(viewModel) }
                            composable<JarvisRoute.Tasks> {
                                TaskDashboardScreen(
                                    viewModel = viewModel,
                                    onOpenHistory = { navController.navigate(JarvisRoute.TaskHistory) }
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
                                    onOpenOverlay = { navController.navigate(JarvisRoute.OverlaySetup) }
                                )
                            }
                            composable<JarvisRoute.Permissions> { PermissionsScreen(viewModel) }
                            composable<JarvisRoute.AccessibilitySetup> { AccessibilitySetupScreen(viewModel) }
                            composable<JarvisRoute.OverlaySetup> { OverlaySetupScreen(viewModel) }
                            composable<JarvisRoute.AppsIntegration> { AppsIntegrationScreen(viewModel) }
                            composable<JarvisRoute.MemoryManager> { MemoryManagerScreen(viewModel) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassCapsuleDock(
    currentDest: androidx.navigation.NavDestination?,
    onSelectTab: (JarvisRoute) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.74f),
            border = BorderStroke(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.34f),
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                        Color(0xFFA855F7).copy(alpha = 0.22f)
                    )
                )
            ),
            shadowElevation = 12.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.08f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                topTabs.forEach { item ->
                    val selected = currentDest?.hasRoute(item.route::class) == true
                    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                else Color.Transparent
                            )
                            .clickable { onSelectTab(item.route) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint
                        )
                    }
                }
            }
        }
    }
}
