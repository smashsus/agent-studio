package com.example.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.fill.ChatsCircle
import com.adamglin.phosphoricons.fill.Code
import com.adamglin.phosphoricons.fill.GearSix
import com.adamglin.phosphoricons.fill.House
import com.adamglin.phosphoricons.regular.ChatsCircle
import com.adamglin.phosphoricons.regular.Code
import com.adamglin.phosphoricons.regular.GearSix
import com.adamglin.phosphoricons.regular.House
import com.example.github.GitHubAuthState
import com.example.ui.MainViewModel
import com.example.ui.components.GlassDrawerIcons
import com.example.ui.components.GlassDrawerPanelItem
import com.example.ui.components.GlassDrawerUtilityItem
import com.example.ui.components.GlassNavigationDrawer
import com.example.ui.components.HtmlSandboxPreviewDialog
import com.example.ui.components.LocalGlassDrawerOpener
import com.example.ui.components.SwissDivider
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.FilesAndSandboxScreen
import com.example.ui.screens.GitHubScreen
import com.example.ui.screens.LocalContextScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SkillsScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry
import com.example.ui.theme.SwissMotion
import com.example.ui.theme.glassChromeBlur
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data class ChatRoute(val prefillPrompt: String = "")
@Serializable data object LocalContextRoute
@Serializable data object SkillsRoute
@Serializable data object GitHubRoute
@Serializable data object SettingsRoute

// Secondary / classic agent views preserved in graph
@Serializable data object WorkspaceRoute
@Serializable data object ActivityRoute
@Serializable data object MemoryRoute
@Serializable data object FilesRoute
@Serializable data object AuthRoute

private data class TopLevelDestination(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val topLevelDestinations = listOf(
    TopLevelDestination(
        ChatRoute(),
        "Chats",
        PhosphorIcons.Fill.ChatsCircle,
        PhosphorIcons.Regular.ChatsCircle,
        "nav_chats"
    ),
    TopLevelDestination(
        WorkspaceRoute,
        "Workspace",
        PhosphorIcons.Fill.House,
        PhosphorIcons.Regular.House,
        "nav_workspace"
    ),
    TopLevelDestination(
        GitHubRoute,
        "GitHub",
        PhosphorIcons.Fill.Code,
        PhosphorIcons.Regular.Code,
        "nav_github"
    ),
    TopLevelDestination(
        SettingsRoute,
        "Settings",
        PhosphorIcons.Fill.GearSix,
        PhosphorIcons.Regular.GearSix,
        "nav_settings"
    )
)

@Composable
fun AgentStudioAppRoot(viewModel: MainViewModel) {
    val tokens = LocalSwissTokens.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val drawerHazeState = remember { HazeState() }
    val navBarHazeState = remember { HazeState() }
    val scope = rememberCoroutineScope()

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val htmlPreview by viewModel.htmlPreviewContent.collectAsStateWithLifecycle()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val summaries by viewModel.conversationSummaries.collectAsStateWithLifecycle()
    val contextStageState by viewModel.contextStageState.collectAsStateWithLifecycle()
    val contextFiles by viewModel.contextFiles.collectAsStateWithLifecycle()
    val skills by viewModel.skills.collectAsStateWithLifecycle()
    val gitHubAuth by viewModel.gitHubAuthState.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeSnackbar()
        }
    }

    val navigateToTopLevel: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openChatEvents.collect {
            navigateToTopLevel(ChatRoute())
        }
    }

    val closeDrawerAndNavigateTopLevel: (Any) -> Unit = { route ->
        scope.launch { drawerState.close() }
        navigateToTopLevel(route)
    }

    val closeDrawerAndPush: (Any) -> Unit = { route ->
        scope.launch { drawerState.close() }
        navController.navigate(route) { launchSingleTop = true }
    }

    val isTopLevel = topLevelDestinations.any { dest ->
        currentDestination?.hasRoute(dest.route::class) == true
    }
    val isChatRoute = currentDestination?.hasRoute(ChatRoute::class) == true

    val stagedCount = contextStageState.includedExcerpts.size
    val enabledSkillsCount = skills.count { it.enabled }
    val githubBadge = when (val auth = gitHubAuth) {
        is GitHubAuthState.Authenticated -> "@${auth.login}"
        is GitHubAuthState.DeviceFlowPending -> "Pending"
        else -> null
    }

    val drawerPanels = listOf(
        GlassDrawerPanelItem(
            id = "chats",
            label = "Chats",
            subtitle = if (settings.rawChatMode) "Raw chat" else "Agent tools and swarm",
            selectedIcon = PhosphorIcons.Fill.ChatsCircle,
            unselectedIcon = PhosphorIcons.Regular.ChatsCircle,
            isSelected = currentDestination?.hasRoute(ChatRoute::class) == true,
            badgeText = if (summaries.isNotEmpty()) "${summaries.size}" else null,
            testTag = "drawer_nav_chats",
            onClick = { closeDrawerAndNavigateTopLevel(ChatRoute()) }
        ),
        GlassDrawerPanelItem(
            id = "workspace",
            label = "Workspace",
            subtitle = "Launchpad and active tasks",
            selectedIcon = PhosphorIcons.Fill.House,
            unselectedIcon = PhosphorIcons.Regular.House,
            isSelected = currentDestination?.hasRoute(WorkspaceRoute::class) == true,
            badgeText = if (stagedCount > 0) "$stagedCount ctx" else null,
            testTag = "drawer_nav_workspace",
            onClick = { closeDrawerAndNavigateTopLevel(WorkspaceRoute) }
        ),
        GlassDrawerPanelItem(
            id = "github",
            label = "GitHub",
            subtitle = "Repositories, branches, and PRs",
            selectedIcon = PhosphorIcons.Fill.Code,
            unselectedIcon = PhosphorIcons.Regular.Code,
            isSelected = currentDestination?.hasRoute(GitHubRoute::class) == true,
            badgeText = githubBadge,
            testTag = "drawer_nav_github",
            onClick = { closeDrawerAndNavigateTopLevel(GitHubRoute) }
        ),
        GlassDrawerPanelItem(
            id = "settings",
            label = "Settings",
            subtitle = "Models, appearance, and tools",
            selectedIcon = PhosphorIcons.Fill.GearSix,
            unselectedIcon = PhosphorIcons.Regular.GearSix,
            isSelected = currentDestination?.hasRoute(SettingsRoute::class) == true,
            badgeText = if (settings.rawChatMode) "Raw" else "Tools",
            testTag = "drawer_nav_settings",
            onClick = { closeDrawerAndNavigateTopLevel(SettingsRoute) }
        )
    )

    val drawerUtilities = listOf(
        GlassDrawerUtilityItem(
            label = "Local Context (${contextFiles.size} files)",
            icon = GlassDrawerIcons.Files,
            testTag = "drawer_util_local_context",
            onClick = { closeDrawerAndPush(LocalContextRoute) }
        ),
        GlassDrawerUtilityItem(
            label = "Skills Library ($enabledSkillsCount/${skills.size})",
            icon = GlassDrawerIcons.Skills,
            testTag = "drawer_util_skills",
            onClick = { closeDrawerAndPush(SkillsRoute) }
        ),
        GlassDrawerUtilityItem(
            label = "Files & Shell Sandbox",
            icon = GlassDrawerIcons.Files,
            testTag = "drawer_util_files",
            onClick = { closeDrawerAndPush(FilesRoute) }
        ),
        GlassDrawerUtilityItem(
            label = "Activity & Execution Logs",
            icon = GlassDrawerIcons.Activity,
            testTag = "drawer_util_activity",
            onClick = { closeDrawerAndPush(ActivityRoute) }
        ),
        GlassDrawerUtilityItem(
            label = "AI Providers & Web Auth",
            icon = GlassDrawerIcons.Providers,
            testTag = "drawer_util_auth",
            onClick = { closeDrawerAndPush(AuthRoute) }
        )
    )

    CompositionLocalProvider(
        LocalGlassDrawerOpener provides {
            scope.launch { drawerState.open() }
        }
    ) {
        GlassNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = isTopLevel,
            panels = drawerPanels,
            utilities = drawerUtilities,
            activeModeLabel = if (settings.rawChatMode) "Raw Chat" else "Agent Tools",
            activeModelLabel = settings.modelId,
            themeLabel = settings.themeMode.label,
            backdropHazeState = drawerHazeState,
            onCloseDrawer = { scope.launch { drawerState.close() } }
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(drawerHazeState)
                    .background(Color.Transparent)
            ) {
                val useRail = maxWidth >= 700.dp

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
                    snackbarHost = {
                        SnackbarHost(snackbarHostState) { data ->
                            Fluent2ToastBar(data = data)
                        }
                    },
                    bottomBar = {
                        if (!useRail && isTopLevel && !isChatRoute) {
                            GlassBottomNavigationBar(
                                currentDestination = currentDestination,
                                hazeState = navBarHazeState,
                                onSelect = navigateToTopLevel
                            )
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    ) {
                        if (useRail && isTopLevel) {
                            Fluent2NavigationRail(
                                currentDestination = currentDestination,
                                onSelect = navigateToTopLevel
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .hazeSource(navBarHazeState)
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = ChatRoute(),
                                enterTransition = {
                                    fadeIn(tween(SwissMotion.screenDurationMs, easing = SwissMotion.standardEasing))
                                },
                                exitTransition = {
                                    fadeOut(tween(SwissMotion.screenDurationMs, easing = SwissMotion.standardEasing))
                                },
                                modifier = Modifier.fillMaxSize()
                            ) {
                            composable<ChatRoute> { entry ->
                                val route = entry.toRoute<ChatRoute>()
                                ChatScreen(
                                    viewModel = viewModel,
                                    initialDraft = route.prefillPrompt,
                                    onBack = null,
                                    onNavigateToAuth = { navController.navigate(AuthRoute) }
                                )
                            }
                            composable<LocalContextRoute> {
                                LocalContextScreen(
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable<SkillsRoute> {
                                SkillsScreen(
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable<GitHubRoute> {
                                GitHubScreen(viewModel = viewModel)
                            }
                            composable<SettingsRoute> {
                                SettingsScreen(
                                    viewModel = viewModel,
                                    onBack = null,
                                    onOpenProviders = { navController.navigate(AuthRoute) },
                                    onOpenWorkspace = { navigateToTopLevel(WorkspaceRoute) },
                                    onOpenActivity = { navController.navigate(ActivityRoute) },
                                    onOpenFiles = { navController.navigate(FilesRoute) },
                                    onOpenMemory = { navController.navigate(MemoryRoute) }
                                )
                            }
                            composable<WorkspaceRoute> {
                                WorkspaceScreen(
                                    viewModel = viewModel,
                                    onOpenChat = { prefill ->
                                        if (prefill.isBlank()) {
                                            navigateToTopLevel(ChatRoute())
                                        } else {
                                            navController.navigate(ChatRoute(prefillPrompt = prefill)) {
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                    onNavigateToAuth = { navController.navigate(AuthRoute) },
                                    onNavigateToSettings = { navigateToTopLevel(SettingsRoute) },
                                    onNavigateToActivity = { navController.navigate(ActivityRoute) },
                                    onNavigateToFiles = { navController.navigate(FilesRoute) }
                                )
                            }
                            composable<ActivityRoute> {
                                ActivityScreen(
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable<MemoryRoute> {
                                MemoryScreen(
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable<FilesRoute> {
                                FilesAndSandboxScreen(
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable<AuthRoute> {
                                AuthScreen(
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() },
                                    onOpenSettings = { navigateToTopLevel(SettingsRoute) }
                                )
                            }
                            }
                        }
                    }
                }
            }
        }
    }

    htmlPreview?.let { (title, html) ->
        HtmlSandboxPreviewDialog(
            title = title,
            htmlContent = html,
            onDismiss = { viewModel.closeHtmlPreview() }
        )
    }
}

@Composable
private fun Fluent2NavigationRail(
    currentDestination: androidx.navigation.NavDestination?,
    onSelect: (Any) -> Unit
) {
    val tokens = LocalSwissTokens.current
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .background(tokens.surface1)
    ) {
        Column(
            modifier = Modifier
                .width(76.dp)
                .fillMaxHeight()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            topLevelDestinations.forEach { dest ->
                val selected = currentDestination?.hasRoute(dest.route::class) == true
                val bgColor by animateColorAsState(
                    targetValue = if (selected) tokens.surface2 else Color.Transparent,
                    animationSpec = tween(SwissMotion.fadeDurationMs),
                    label = "rail_bg_${dest.label}"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (selected) tokens.primaryAccent else tokens.secondaryText,
                    animationSpec = tween(SwissMotion.fadeDurationMs),
                    label = "rail_tint_${dest.label}"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .clip(RoundedCornerShape(SwissGeometry.radiusStandard))
                        .background(bgColor)
                        .clickable { onSelect(dest.route) }
                        .testTag(dest.testTag)
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(3.dp)
                                .height(22.dp)
                                .clip(CircleShape)
                                .background(tokens.primaryAccent)
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = dest.label,
                            tint = iconTint,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) tokens.primaryText else tokens.secondaryText,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        VerticalDivider(thickness = 1.dp, color = tokens.border)
    }
}

@Composable
private fun Fluent2ToastBar(data: SnackbarData) {
    val tokens = LocalSwissTokens.current
    val container = if (tokens.isDark) tokens.surface3 else Color(0xFF242424)
    val content = Color.White
    Surface(
        color = container,
        shape = RoundedCornerShape(SwissGeometry.radiusStandard),
        border = BorderStroke(1.dp, if (tokens.isDark) tokens.border else Color(0xFF383838)),
        shadowElevation = if (tokens.isDark) 0.dp else 10.dp,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .fillMaxWidth()
    ) {
        Text(
            text = data.visuals.message,
            style = MaterialTheme.typography.bodyMedium,
            color = content,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun GlassBottomNavigationBar(
    currentDestination: androidx.navigation.NavDestination?,
    hazeState: HazeState? = null,
    onSelect: (Any) -> Unit
) {
    val tokens = LocalSwissTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassChromeBlur(hazeState = hazeState, useSurface2 = false)
            .navigationBarsPadding()
    ) {
        SwissDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(SwissGeometry.bottomNavHeight)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            topLevelDestinations.forEach { dest ->
                val selected = currentDestination?.hasRoute(dest.route::class) == true
                val iconTint by animateColorAsState(
                    targetValue = if (selected) tokens.primaryAccent else tokens.secondaryText,
                    animationSpec = tween(SwissMotion.fadeDurationMs),
                    label = "fluent_tab_tint_${dest.label}"
                )
                val indicatorColor by animateColorAsState(
                    targetValue = if (selected) tokens.primaryAccent else Color.Transparent,
                    animationSpec = tween(SwissMotion.fadeDurationMs),
                    label = "fluent_tab_bar_${dest.label}"
                )
                val labelColor = if (selected) tokens.primaryAccent else tokens.secondaryText

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = SwissGeometry.minTouchTarget)
                        .clip(RoundedCornerShape(SwissGeometry.radiusStandard))
                        .clickable { onSelect(dest.route) }
                        .testTag(dest.testTag)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 2.dp)
                            .width(24.dp)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(indicatorColor)
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = dest.label,
                            tint = iconTint,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = labelColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
