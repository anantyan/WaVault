package com.anantyan.wavault.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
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

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun WaVaultNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    onImportUris: (List<Uri>) -> Unit = {},
    importMessages: Flow<String> = emptyFlow(),
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            enterTransition = { WaVaultMotion.screenEnterTransition() },
            exitTransition = { WaVaultMotion.screenExitTransition() },
            popEnterTransition = { WaVaultMotion.screenPopEnterTransition() },
            popExitTransition = { WaVaultMotion.screenPopExitTransition() },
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
                                onOpenSearch = {
                                    navController.navigate(SearchRoute(roomId = null)) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenAnalytics = {
                                    navController.navigate(AnalyticsRoute) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenSettings = {
                                    navController.navigate(SettingsRoute) {
                                        launchSingleTop = true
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

            composable<ChatDetailRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<ChatDetailRoute>()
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

            composable<AttachmentViewerRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<AttachmentViewerRoute>()
                AttachmentViewerScreen(
                    kind = route.kind,
                    filePath = route.filePath,
                    sender = route.sender,
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable<SearchRoute> {
                SearchScreen(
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
                    onNavigateBack = { navController.popBackStack() },
                )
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
