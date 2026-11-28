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
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import com.adamglin.phosphoricons.Duotone
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.duotone.Code
import com.adamglin.phosphoricons.fill.Folder
import com.adamglin.phosphoricons.regular.ChatsCircle
import com.adamglin.phosphoricons.regular.FileCode
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.GearSix
import com.adamglin.phosphoricons.regular.Wrench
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
        PhosphorIcons.Regular.ChatsCircle,
        PhosphorIcons.Regular.ChatsCircle,
        "nav_chats"
    ),
    TopLevelDestination(
        LocalContextRoute,
        "Context",
        PhosphorIcons.Fill.Folder,
        PhosphorIcons.Regular.Folder,
        "nav_local_context"
    ),
    TopLevelDestination(
        SkillsRoute,
        "Skills",
        PhosphorIcons.Regular.Wrench,
        PhosphorIcons.Regular.Wrench,
        "nav_skills"
    ),
    TopLevelDestination(
        GitHubRoute,
        "GitHub",
        PhosphorIcons.Duotone.Code,
        PhosphorIcons.Regular.FileCode,
        "nav_github"
    ),
    TopLevelDestination(
        SettingsRoute,
        "Settings",
        PhosphorIcons.Regular.GearSix,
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

    LaunchedEffect(Unit) {
        viewModel.openChatEvents.collect {
            navController.navigate(ChatRoute()) {
                launchSingleTop = true
            }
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

    val stagedCount = contextStageState.excerpts.count { it.included }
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
            subtitle = if (settings.rawChatMode) "Zero prior context · Raw Chat" else "Agent Tools & Swarm mode",
            selectedIcon = PhosphorIcons.Regular.ChatsCircle,
            unselectedIcon = PhosphorIcons.Regular.ChatsCircle,
            isSelected = currentDestination?.hasRoute(ChatRoute::class) == true,
            badgeText = if (summaries.isNotEmpty()) "${summaries.size}" else null,
            testTag = "drawer_nav_chats",
            onClick = { closeDrawerAndNavigateTopLevel(ChatRoute()) }
        ),
        GlassDrawerPanelItem(
            id = "local_context",
            label = "Local Context",
            subtitle = "/local_context/ · ${contextFiles.size} Markdown files",
            selectedIcon = PhosphorIcons.Fill.Folder,
            unselectedIcon = PhosphorIcons.Regular.Folder,
            isSelected = currentDestination?.hasRoute(LocalContextRoute::class) == true,
            badgeText = if (stagedCount > 0) "$stagedCount staged" else null,
            testTag = "drawer_nav_local_context",
            onClick = { closeDrawerAndNavigateTopLevel(LocalContextRoute) }
        ),
        GlassDrawerPanelItem(
            id = "skills",
            label = "Skills",
            subtitle = "/skills/ · Modular SKILL.md library",
            selectedIcon = PhosphorIcons.Regular.Wrench,
            unselectedIcon = PhosphorIcons.Regular.Wrench,
            isSelected = currentDestination?.hasRoute(SkillsRoute::class) == true,
            badgeText = "$enabledSkillsCount/${skills.size}",
            testTag = "drawer_nav_skills",
            onClick = { closeDrawerAndNavigateTopLevel(SkillsRoute) }
        ),
        GlassDrawerPanelItem(
            id = "github",
            label = "GitHub",
            subtitle = "Browse repos, PRs & confirmed writes",
            selectedIcon = PhosphorIcons.Duotone.Code,
            unselectedIcon = PhosphorIcons.Regular.FileCode,
            isSelected = currentDestination?.hasRoute(GitHubRoute::class) == true,
            badgeText = githubBadge,
            testTag = "drawer_nav_github",
            onClick = { closeDrawerAndNavigateTopLevel(GitHubRoute) }
        ),
        GlassDrawerPanelItem(
            id = "settings",
            label = "Settings",
            subtitle = "Models, Raw Chat, Glass UI & tools",
            selectedIcon = PhosphorIcons.Regular.GearSix,
            unselectedIcon = PhosphorIcons.Regular.GearSix,
            isSelected = currentDestination?.hasRoute(SettingsRoute::class) == true,
            badgeText = if (settings.rawChatMode) "Raw" else "Tools",
            testTag = "drawer_nav_settings",
            onClick = { closeDrawerAndNavigateTopLevel(SettingsRoute) }
        )
    )

    val drawerUtilities = listOf(
        GlassDrawerUtilityItem(
            label = "AI Providers & Web Auth",
            icon = GlassDrawerIcons.Providers,
            testTag = "drawer_util_auth",
            onClick = { closeDrawerAndPush(AuthRoute) }
        ),
        GlassDrawerUtilityItem(
            label = "Workspace Launchpad",
            icon = GlassDrawerIcons.Workspace,
            testTag = "drawer_util_workspace",
            onClick = { closeDrawerAndPush(WorkspaceRoute) }
        ),
        GlassDrawerUtilityItem(
            label = "Activity & Execution Logs",
            icon = GlassDrawerIcons.Activity,
            testTag = "drawer_util_activity",
            onClick = { closeDrawerAndPush(ActivityRoute) }
        ),
        GlassDrawerUtilityItem(
            label = "Files & Shell Sandbox",
            icon = GlassDrawerIcons.Files,
            testTag = "drawer_util_files",
            onClick = { closeDrawerAndPush(FilesRoute) }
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
            onCloseDrawer = { scope.launch { drawerState.close() } }
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Transparent)
            ) {
                val useRail = maxWidth >= 700.dp

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail && isTopLevel) {
                            GlassBottomNavigationBar(
                                currentDestination = currentDestination,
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
                            NavigationRail(containerColor = tokens.glassSurface(useSurface2 = false)) {
                                topLevelDestinations.forEach { dest ->
                                    val selected = currentDestination?.hasRoute(dest.route::class) == true
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateToTopLevel(dest.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        label = { Text(dest.label, fontSize = 11.sp) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = tokens.primaryAccent,
                                            selectedTextColor = tokens.primaryText,
                                            indicatorColor = tokens.primaryAccent.copy(alpha = 0.16f),
                                            unselectedIconColor = tokens.secondaryText,
                                            unselectedTextColor = tokens.secondaryText
                                        ),
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = ChatRoute(),
                            enterTransition = {
                                fadeIn(tween(SwissMotion.screenDurationMs, easing = SwissMotion.standardEasing))
                            },
                            exitTransition = {
                                fadeOut(tween(SwissMotion.screenDurationMs, easing = SwissMotion.standardEasing))
                            },
                            modifier = Modifier.weight(1f).fillMaxSize()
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
                                LocalContextScreen(viewModel = viewModel)
                            }
                            composable<SkillsRoute> {
                                SkillsScreen(viewModel = viewModel)
                            }
                            composable<GitHubRoute> {
                                GitHubScreen(viewModel = viewModel)
                            }
                            composable<SettingsRoute> {
                                SettingsScreen(
                                    viewModel = viewModel,
                                    onBack = null,
                                    onOpenProviders = { navController.navigate(AuthRoute) },
                                    onOpenWorkspace = { navController.navigate(WorkspaceRoute) },
                                    onOpenActivity = { navController.navigate(ActivityRoute) },
                                    onOpenFiles = { navController.navigate(FilesRoute) },
                                    onOpenMemory = { navController.navigate(MemoryRoute) }
                                )
                            }
                            composable<WorkspaceRoute> {
                                WorkspaceScreen(
                                    viewModel = viewModel,
                                    onOpenChat = { prefill ->
                                        navController.navigate(ChatRoute(prefillPrompt = prefill)) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onNavigateToAuth = { navController.navigate(AuthRoute) },
                                    onNavigateToSettings = { navigateToTopLevel(SettingsRoute) },
                                    onNavigateToActivity = { navController.navigate(ActivityRoute) },
                                    onNavigateToFiles = { navController.navigate(FilesRoute) }
                                )
                            }
                            composable<ActivityRoute> {
                                ActivityScreen(viewModel = viewModel)
                            }
                            composable<MemoryRoute> {
                                MemoryScreen(viewModel = viewModel)
                            }
                            composable<FilesRoute> {
                                FilesAndSandboxScreen(viewModel = viewModel)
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

    htmlPreview?.let { (title, html) ->
        HtmlSandboxPreviewDialog(
            title = title,
            htmlContent = html,
            onDismiss = { viewModel.closeHtmlPreview() }
        )
    }
}

@Composable
private fun GlassBottomNavigationBar(
    currentDestination: androidx.navigation.NavDestination?,
    onSelect: (Any) -> Unit
) {
    val tokens = LocalSwissTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.glassSurface(useSurface2 = false))
            .navigationBarsPadding()
    ) {
        SwissDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(SwissGeometry.bottomNavHeight)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            topLevelDestinations.forEach { dest ->
                val selected = currentDestination?.hasRoute(dest.route::class) == true
                val pillColor by animateColorAsState(
                    targetValue = if (selected) tokens.primaryAccent.copy(alpha = 0.16f) else Color.Transparent,
                    animationSpec = tween(SwissMotion.fadeDurationMs),
                    label = "nav_pill_${dest.label}"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (selected) tokens.primaryAccent else tokens.secondaryText,
                    animationSpec = tween(SwissMotion.fadeDurationMs),
                    label = "nav_tint_${dest.label}"
                )
                val labelColor = if (selected) tokens.primaryText else tokens.secondaryText

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = SwissGeometry.minTouchTarget)
                        .clip(CircleShape)
                        .clickable { onSelect(dest.route) }
                        .padding(vertical = 6.dp)
                        .testTag(dest.testTag)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 3.dp)
                            .width(48.dp)
                            .height(28.dp)
                            .clip(CircleShape)
                            .background(pillColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = dest.label,
                            tint = iconTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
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
