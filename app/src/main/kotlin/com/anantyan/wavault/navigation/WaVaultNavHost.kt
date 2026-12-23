package com.anantyan.wavault.navigation

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.anantyan.wavault.core.ui.component.EmptyStateView
import com.anantyan.wavault.core.ui.motion.WaVaultMotion
import com.anantyan.wavault.feature.analytics.AnalyticsScreen
import com.anantyan.wavault.feature.chatdetail.AttachmentViewerScreen
import com.anantyan.wavault.feature.chatdetail.ChatDetailScreen
import com.anantyan.wavault.feature.home.HomeScreen
import com.anantyan.wavault.feature.search.SearchScreen
import com.anantyan.wavault.settings.SettingsScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

internal enum class WaVaultBottomTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val route: Any,
    val testTag: String,
) {
    HOME(
        label = "Arsip",
        selectedIcon = Icons.Rounded.Forum,
        unselectedIcon = Icons.Outlined.Forum,
        route = HomeRoute,
        testTag = "bottom_nav_home",
    ),
    SEARCH(
        label = "Cari",
        selectedIcon = Icons.Rounded.Search,
        unselectedIcon = Icons.Outlined.Search,
        route = SearchRoute(roomId = null),
        testTag = "bottom_nav_search",
    ),
    ANALYTICS(
        label = "Analitik",
        selectedIcon = Icons.Rounded.Insights,
        unselectedIcon = Icons.Outlined.Insights,
        route = AnalyticsRoute,
        testTag = "bottom_nav_analytics",
    ),
    SETTINGS(
        label = "Setelan",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        route = SettingsRoute,
        testTag = "bottom_nav_settings",
    ),
}

private fun NavDestination?.isTopLevelTabDestination(): Boolean {
    if (this == null) return false
    return hasRoute<HomeRoute>() ||
        hasRoute<SearchRoute>() ||
        hasRoute<AnalyticsRoute>() ||
        hasRoute<SettingsRoute>()
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun WaVaultNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    onImportUris: (List<Uri>) -> Unit = {},
    importMessages: Flow<String> = emptyFlow(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val activeBottomTab: WaVaultBottomTab? = when {
        currentDestination == null -> WaVaultBottomTab.HOME
        currentDestination.hasRoute<HomeRoute>() -> WaVaultBottomTab.HOME
        currentDestination.hasRoute<SearchRoute>() -> {
            val roomId = runCatching { backStackEntry?.toRoute<SearchRoute>()?.roomId }.getOrNull()
            if (roomId == null) WaVaultBottomTab.SEARCH else null
        }

        currentDestination.hasRoute<AnalyticsRoute>() -> WaVaultBottomTab.ANALYTICS
        currentDestination.hasRoute<SettingsRoute>() -> WaVaultBottomTab.SETTINGS
        else -> null
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (activeBottomTab != null) {
                Column {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp,
                        modifier = Modifier.testTag("bottom_nav_bar"),
                    ) {
                        WaVaultBottomTab.entries.forEach { tab ->
                            val selected = tab == activeBottomTab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            }
        },
    ) { outerPadding ->
        val bottomInset = outerPadding.calculateBottomPadding()
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomInset)
                .consumeWindowInsets(PaddingValues(bottom = bottomInset)),
            color = MaterialTheme.colorScheme.surface,
        ) {
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
                enterTransition = {
                    val isTabSwitch = initialState.destination.isTopLevelTabDestination() &&
                        targetState.destination.isTopLevelTabDestination() &&
                        !(targetState.destination.hasRoute<SearchRoute>() &&
                            runCatching { targetState.toRoute<SearchRoute>().roomId }.getOrNull() != null)
                    if (isTabSwitch) fadeIn(tween(180)) else WaVaultMotion.screenEnterTransition()
                },
                exitTransition = {
                    val isTabSwitch = initialState.destination.isTopLevelTabDestination() &&
                        targetState.destination.isTopLevelTabDestination() &&
                        !(targetState.destination.hasRoute<SearchRoute>() &&
                            runCatching { targetState.toRoute<SearchRoute>().roomId }.getOrNull() != null)
                    if (isTabSwitch) fadeOut(tween(150)) else WaVaultMotion.screenExitTransition()
                },
                popEnterTransition = {
                    val isTabSwitch = initialState.destination.isTopLevelTabDestination() &&
                        targetState.destination.isTopLevelTabDestination() &&
                        !(initialState.destination.hasRoute<SearchRoute>() &&
                            runCatching { initialState.toRoute<SearchRoute>().roomId }.getOrNull() != null)
                    if (isTabSwitch) fadeIn(tween(180)) else WaVaultMotion.screenPopEnterTransition()
                },
                popExitTransition = {
                    val isTabSwitch = initialState.destination.isTopLevelTabDestination() &&
                        targetState.destination.isTopLevelTabDestination() &&
                        !(initialState.destination.hasRoute<SearchRoute>() &&
                            runCatching { initialState.toRoute<SearchRoute>().roomId }.getOrNull() != null)
                    if (isTabSwitch) fadeOut(tween(150)) else WaVaultMotion.screenPopExitTransition()
                },
            ) {
                composable<HomeRoute> {
                    val navigator = rememberListDetailPaneScaffoldNavigator<Long>()
                    val coroutineScope = rememberCoroutineScope()
                    val isSinglePaneLayout = navigator.scaffoldDirective.maxHorizontalPartitions == 1
                    val selectedRoomId = if (isSinglePaneLayout) {
                        null
                    } else {
                        navigator.currentDestination?.contentKey
                    }
                    val isSinglePane = navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Hidden

                    NavigableListDetailPaneScaffold(
                        navigator = navigator,
                        listPane = {
                            AnimatedPane(
                                enterTransition = WaVaultMotion.paneEnterTransition(),
                                exitTransition = WaVaultMotion.paneExitTransition(),
                            ) {
                                HomeScreen(
                                    selectedRoomId = selectedRoomId,
                                    onOpenRoom = { roomId ->
                                        if (isSinglePaneLayout) {
                                            navController.navigate(ChatDetailRoute(roomId = roomId)) {
                                                launchSingleTop = true
                                            }
                                        } else {
                                            coroutineScope.launch {
                                                navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, roomId)
                                            }
                                        }
                                    },
                                    onRoomDeleted = { deletedId ->
                                        if (selectedRoomId == deletedId) {
                                            coroutineScope.launch {
                                                navigator.navigateBack()
                                            }
                                        }
                                    },
                                    onImportUris = onImportUris,
                                    importMessages = importMessages,
                                )
                            }
                        },
                        detailPane = {
                            AnimatedPane(
                                enterTransition = WaVaultMotion.paneEnterTransition(),
                                exitTransition = WaVaultMotion.paneExitTransition(),
                            ) {
                                val roomId = navigator.currentDestination?.contentKey
                                if (roomId != null) {
                                    ChatDetailScreen(
                                        roomId = roomId,
                                        showBackButton = isSinglePane,
                                        onOpenSearch = { activeRoomId ->
                                            navController.navigate(SearchRoute(roomId = activeRoomId)) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenAttachment = { kind, file, sender ->
                                            navController.navigate(
                                                AttachmentViewerRoute(
                                                    kind = kind,
                                                    filePath = file.absolutePath,
                                                    sender = sender,
                                                ),
                                            )
                                        },
                                        onNavigateBack = {
                                            coroutineScope.launch {
                                                navigator.navigateBack()
                                            }
                                        },
                                    )
                                } else {
                                    EmptyDetailPanePlaceholder()
                                }
                            }
                        },
                    )
                }

                composable<ChatDetailRoute> { backStack ->
                    val route = backStack.toRoute<ChatDetailRoute>()
                    ChatDetailScreen(
                        roomId = route.roomId,
                        targetMessageId = route.targetMessageId,
                        showBackButton = true,
                        onOpenSearch = { activeRoomId ->
                            navController.navigate(SearchRoute(roomId = activeRoomId)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenAttachment = { kind, file, sender ->
                            navController.navigate(
                                AttachmentViewerRoute(
                                    kind = kind,
                                    filePath = file.absolutePath,
                                    sender = sender,
                                ),
                            )
                        },
                        onNavigateBack = { navController.popBackStack() },
                    )
                }

                composable<AttachmentViewerRoute> { backStack ->
                    val route = backStack.toRoute<AttachmentViewerRoute>()
                    AttachmentViewerScreen(
                        kind = route.kind,
                        filePath = route.filePath,
                        sender = route.sender,
                        onNavigateBack = { navController.popBackStack() },
                    )
                }

                composable<SearchRoute> { backStack ->
                    val route = backStack.toRoute<SearchRoute>()
                    SearchScreen(
                        showBackButton = route.roomId != null,
                        onNavigateBack = { navController.popBackStack() },
                        onResultClick = { roomId, messageId ->
                            navController.navigate(
                                ChatDetailRoute(
                                    roomId = roomId,
                                    targetMessageId = messageId,
                                ),
                            )
                        },
                    )
                }

                composable<AnalyticsRoute> {
                    AnalyticsScreen(
                        showBackButton = false,
                        onNavigateBack = { navController.popBackStack() },
                        onOpenMessage = { roomId, messageId ->
                            navController.navigate(
                                ChatDetailRoute(
                                    roomId = roomId,
                                    targetMessageId = messageId,
                                ),
                            ) {
                                launchSingleTop = true
                            }
                        },
                    )
                }

                composable<SettingsRoute> {
                    SettingsScreen(
                        showBackButton = false,
                        onNavigateBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyDetailPanePlaceholder() {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            EmptyStateView(
                icon = Icons.Rounded.Forum,
                title = "Pilih arsip obrolan",
                description = "Pilih percakapan WhatsApp yang telah diimpor dari daftar untuk membacanya.",
            )
        }
    }
}
