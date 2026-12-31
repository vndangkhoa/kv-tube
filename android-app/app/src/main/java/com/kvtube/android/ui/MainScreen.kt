package com.kvtube.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.media3.common.Player
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kvtube.android.R
import com.kvtube.android.player.NowPlaying
import com.kvtube.android.player.PlaybackManager
import com.kvtube.android.ui.adaptive.LocalSidebarWidthDp
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.adaptive.NavigationLayout
import com.kvtube.android.ui.adaptive.WidthClass
import com.kvtube.android.ui.components.AppleEmptyState
import com.kvtube.android.ui.components.FloatingMiniPlayer
import com.kvtube.android.ui.components.LoadingSpinner
import com.kvtube.android.ui.components.MiniPlayer
import com.kvtube.android.ui.components.NavRailWidthDp
import com.kvtube.android.ui.components.SidebarExpandedWidthDp
import com.kvtube.android.ui.components.VideoCard
import com.kvtube.android.ui.components.gridHorizontalSpacing
import com.kvtube.android.ui.components.gridVerticalSpacing
import com.kvtube.android.ui.components.rememberVideoGridCells
import com.kvtube.android.ui.navigation.AppNavigationRailContent
import com.kvtube.android.ui.navigation.AppNavigationSidebarContent
import com.kvtube.android.ui.navigation.BottomNavBarContent
import com.kvtube.android.ui.navigation.NavGraph
import com.kvtube.android.ui.navigation.Screen
import com.kvtube.android.ui.navigation.handleNavTabClick
import com.kvtube.android.ui.notifications.NotificationsUiState
import com.kvtube.android.ui.notifications.NotificationsViewModel
import com.kvtube.android.ui.screens.search.SearchUiState
import com.kvtube.android.ui.screens.search.SearchViewModel
import com.kvtube.android.ui.theme.AstryxRadius
import com.kvtube.android.ui.theme.LiquidGlassBackdropState
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.LocalGlassChromeInsets
import com.kvtube.android.ui.theme.LocalLiquidGlassBackdrop
import com.kvtube.android.ui.theme.LocalLiquidGlassLightAngle
import com.kvtube.android.ui.theme.appleHoverFocus
import com.kvtube.android.ui.theme.liquidGlassBackdropSource
import com.kvtube.android.ui.theme.liquidGlassEdgeFade
import com.kvtube.android.ui.theme.liquidGlassFloating
import com.kvtube.android.ui.theme.rememberLiquidGlassLightAngle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import javax.inject.Inject

/** Thin wrapper so composables can grab the singleton PlaybackManager. */
@HiltViewModel
class PlaybackViewModel @Inject constructor(
    val playbackManager: PlaybackManager,
    val fullscreenController: FullscreenController,
    val authManager: com.kvtube.android.data.auth.YouTubeAuthManager
) : ViewModel()

internal fun shouldShowSearchOverlay(
    isSearchActive: Boolean,
    originEntryId: String?,
    currentEntryId: String?
): Boolean = isSearchActive && (originEntryId == null || originEntryId == currentEntryId)

@Composable
fun MainScreen() {
    val navController = rememberNavController()
    val searchViewModel: SearchViewModel = hiltViewModel()

    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    var searchOriginEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    val searchGridState = rememberLazyGridState()
    val searchUiState by searchViewModel.uiState.collectAsState()
    val activeDownloadsCount by searchViewModel.activeDownloadsCount.collectAsState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val currentEntryId = navBackStackEntry?.id

    val isSearchOverlayVisible = shouldShowSearchOverlay(
        isSearchActive = isSearchActive,
        originEntryId = searchOriginEntryId,
        currentEntryId = currentEntryId
    )

    val playbackViewModel: PlaybackViewModel = hiltViewModel()
    val playbackManager = playbackViewModel.playbackManager
    val nowPlaying by playbackManager.nowPlaying.collectAsState()

    val notifViewModel: NotificationsViewModel = hiltViewModel()
    val notifUiState by notifViewModel.uiState.collectAsState()
    var isNotificationsOpen by remember { mutableStateOf(false) }
    var highlightNewIds by remember { mutableStateOf(setOf<String>()) }

    val isPlayerFullscreen by playbackViewModel.fullscreenController.isFullscreen.collectAsState()
    val authState by playbackViewModel.authManager.authState.collectAsState()

    LaunchedEffect(authState.loaded, authState.signedIn, authState.skipped) {
        if (authState.loaded && !authState.signedIn && !authState.skipped &&
            currentRoute != Screen.GoogleLogin.route &&
            currentRoute != Screen.Settings.route
        ) {
            navController.navigate(Screen.GoogleLogin.route) {
                launchSingleTop = true
            }
        }
    }

    val showMiniPlayer = remember(nowPlaying, currentRoute) {
        nowPlaying != null &&
            currentRoute?.startsWith("watch/") != true &&
            currentRoute?.startsWith("localWatch") != true
    }

    LaunchedEffect(currentRoute) {
        if (currentRoute == Screen.Shorts.route) {
            playbackManager.pause()
        }
    }

    // Compact search: the page below stays visible until results are ready,
    // then search takes over the full content area.
    BackHandler(enabled = isSearchOverlayVisible) {
        isSearchActive = false
        searchOriginEntryId = null
        searchViewModel.onQueryChanged("")
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    BackHandler(enabled = isNotificationsOpen) {
        isNotificationsOpen = false
    }

    LaunchedEffect(isSearchOverlayVisible) {
        if (isSearchOverlayVisible && searchUiState.query.isEmpty() && !searchUiState.hasSearched) {
            try {
                delay(100)
                focusRequester.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    val onNavTabClick: (String) -> Unit = {
        isSearchActive = false
        searchOriginEntryId = null
        isNotificationsOpen = false
        searchViewModel.onQueryChanged("")
        focusManager.clearFocus()
    }

    AppChromeShell(
        currentRoute = currentRoute,
        activeDownloadsCount = activeDownloadsCount,
        isPlayerFullscreen = isPlayerFullscreen,
        nowPlaying = if (showMiniPlayer) nowPlaying else null,
        player = playbackManager.player,
        isSearchActive = isSearchOverlayVisible,
        searchUiState = searchUiState,
        searchGridState = searchGridState,
        searchFocusRequester = focusRequester,
        isNotificationsOpen = isNotificationsOpen,
        notifUiState = notifUiState,
        highlightNewIds = highlightNewIds,
        onNavigateTab = { route ->
            handleNavTabClick(navController, route, currentRoute, onNavTabClick)
        },
        onBackClick = { navController.popBackStack() },
        onOpenSettingsShortcut = {
            isSearchActive = false
            searchOriginEntryId = null
            isNotificationsOpen = false
            navController.navigate(Screen.Settings.route) {
                launchSingleTop = true
            }
        },
        onSearchActivate = {
            isNotificationsOpen = false
            isSearchActive = true
            searchOriginEntryId = currentEntryId
        },
        onSearchDismiss = {
            isSearchActive = false
            searchOriginEntryId = null
            searchViewModel.onQueryChanged("")
            focusManager.clearFocus()
            keyboardController?.hide()
        },
        onSearchQueryChange = { query ->
            if (!isSearchOverlayVisible && query.isNotEmpty()) {
                isSearchActive = true
                searchOriginEntryId = currentEntryId
            }
            searchViewModel.onQueryChanged(query)
        },
        onSearchSubmit = {
            searchViewModel.searchImmediate(searchUiState.query)
            focusManager.clearFocus()
            keyboardController?.hide()
        },
        onSearchRetry = { searchViewModel.retry() },
        onNotificationsToggle = {
            val next = !isNotificationsOpen
            isNotificationsOpen = next
            if (next) {
                isSearchActive = false
                searchOriginEntryId = null
                focusManager.clearFocus()
                highlightNewIds = notifUiState.unseenIds
                notifViewModel.markAllSeen()
                notifViewModel.refresh()
            }
        },
        onNotificationsDismiss = { isNotificationsOpen = false },
        onOpenVideo = { videoId ->
            isNotificationsOpen = false
            focusManager.clearFocus()
            keyboardController?.hide()
            navController.navigate(Screen.Watch.createRoute(videoId)) {
                launchSingleTop = true
            }
        },
        onOpenChannel = { channelId ->
            isNotificationsOpen = false
            focusManager.clearFocus()
            keyboardController?.hide()
            navController.navigate(Screen.Channel.createRoute(channelId))
        },
        onMiniPlayerClose = { playbackManager.stopAndClear() }
    ) {
        NavGraph(
            navController = navController,
            onOpenSearch = {
                isSearchActive = true
                searchOriginEntryId = currentEntryId
                searchViewModel.onQueryChanged("")
            }
        )
    }
}

/**
 * Stateless adaptive shell used by both live [MainScreen] and visual QC previews.
 * Switches between Mobile bottom Liquid Glass dock, Foldable rail, and Tablet/Desktop
 * collapsible sidebar while managing safe-area chrome insets and notifications popovers.
 */
@Composable
fun AppChromeShell(
    currentRoute: String?,
    activeDownloadsCount: Int = 0,
    isPlayerFullscreen: Boolean = false,
    nowPlaying: NowPlaying? = null,
    player: Player? = null,
    isSearchActive: Boolean = false,
    searchUiState: SearchUiState = SearchUiState(),
    searchGridState: LazyGridState = rememberLazyGridState(),
    searchFocusRequester: FocusRequester = remember { FocusRequester() },
    isNotificationsOpen: Boolean = false,
    notifUiState: NotificationsUiState = NotificationsUiState(),
    highlightNewIds: Set<String> = emptySet(),
    initialSidebarExpanded: Boolean? = null,
    onNavigateTab: (String) -> Unit = {},
    onBackClick: () -> Unit = {},
    onOpenSettingsShortcut: () -> Unit = {},
    onSearchActivate: () -> Unit = {},
    onSearchDismiss: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onSearchSubmit: () -> Unit = {},
    onSearchRetry: () -> Unit = {},
    onNotificationsToggle: () -> Unit = {},
    onNotificationsDismiss: () -> Unit = {},
    onOpenVideo: (String) -> Unit = {},
    onOpenChannel: (String) -> Unit = {},
    onMiniPlayerClose: () -> Unit = {},
    content: @Composable () -> Unit
) {
    val windowState = LocalWindowState.current
    val tokens = LocalAstryx.current
    val isWatchRoute = currentRoute?.startsWith("watch/") == true ||
        currentRoute?.startsWith("localWatch") == true ||
        currentRoute == Screen.GoogleLogin.route
    val hideScaffoldChrome = isPlayerFullscreen || isWatchRoute
    val isShortsRoute = currentRoute == Screen.Shorts.route

    var isSidebarExpanded by rememberSaveable(windowState.sidebarExpandedByDefault) {
        mutableStateOf(initialSidebarExpanded ?: windowState.sidebarExpandedByDefault)
    }

    val navLayout = windowState.navigationLayout
    val showSidebar = !hideScaffoldChrome && navLayout == NavigationLayout.CollapsibleSidebar && isSidebarExpanded
    val showRail = !hideScaffoldChrome &&
        (navLayout == NavigationLayout.NavigationRail ||
            (navLayout == NavigationLayout.CollapsibleSidebar && !isSidebarExpanded))
    val showBottomNav = !hideScaffoldChrome && navLayout == NavigationLayout.BottomTabBar
    val showMiniPlayer = nowPlaying != null && !hideScaffoldChrome

    val actualSidebarWidthDp = when {
        showSidebar -> SidebarExpandedWidthDp
        showRail -> NavRailWidthDp
        else -> 0
    }

    val showFullResults = isSearchActive &&
        (searchUiState.hasSearched || searchUiState.results.isNotEmpty())
    val usePopoverNotifications = windowState.widthClass == WidthClass.Expanded

    val showTopFloatingBar = !hideScaffoldChrome &&
        (!isShortsRoute || isSearchActive || navLayout == NavigationLayout.CollapsibleSidebar)

    val backdropLayer = rememberGraphicsLayer()
    val backdropState = remember(backdropLayer) { LiquidGlassBackdropState(backdropLayer) }
    val lightAngle = rememberLiquidGlassLightAngle()

    LaunchedEffect(currentRoute, isSearchActive, isNotificationsOpen, showMiniPlayer, isSidebarExpanded) {
        backdropState.frameTick++
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topChromeDp = if (showTopFloatingBar) statusTop + 66.dp else 0.dp
    val bottomChromeDp = if (!hideScaffoldChrome) {
        val dockHeight = if (showBottomNav) 76.dp else 0.dp
        val miniHeight = if (showMiniPlayer && !windowState.isWide) 72.dp else 0.dp
        navBottom + dockHeight + miniHeight
    } else {
        0.dp
    }
    val chromeInsets = PaddingValues(top = topChromeDp, bottom = bottomChromeDp)

    val rootShortcutModifier = Modifier.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val isCmd = event.isMetaPressed || event.isCtrlPressed
        when {
            isCmd && event.key == Key.K -> {
                onSearchActivate()
                true
            }
            isCmd && event.key == Key.Comma -> {
                onOpenSettingsShortcut()
                true
            }
            event.key == Key.Escape && isSearchActive -> {
                onSearchDismiss()
                true
            }
            event.key == Key.Escape && isNotificationsOpen -> {
                onNotificationsDismiss()
                true
            }
            else -> false
        }
    }

    CompositionLocalProvider(
        LocalLiquidGlassBackdrop provides backdropState,
        LocalLiquidGlassLightAngle provides lightAngle,
        LocalGlassChromeInsets provides chromeInsets,
        LocalSidebarWidthDp provides actualSidebarWidthDp
    ) {
        Row(
            modifier = rootShortcutModifier
                .fillMaxSize()
                .background(tokens.backgroundBody)
        ) {
            if (showSidebar) {
                AppNavigationSidebarContent(
                    currentRoute = currentRoute,
                    activeDownloadsCount = activeDownloadsCount,
                    onNavigate = onNavigateTab,
                    onCollapse = { isSidebarExpanded = false }
                )
            } else if (showRail) {
                AppNavigationRailContent(
                    currentRoute = currentRoute,
                    activeDownloadsCount = activeDownloadsCount,
                    showExpandSidebarButton = navLayout == NavigationLayout.CollapsibleSidebar,
                    onExpandSidebar = { isSidebarExpanded = true },
                    onNavigate = onNavigateTab,
                    onSearchClick = onSearchActivate
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                        if ((showRail || showSidebar) && !hideScaffoldChrome) {
                            Modifier.windowInsetsPadding(
                                WindowInsets.systemBars.only(WindowInsetsSides.End)
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                // Layer 1: Scrollable content captured for live Liquid Glass backdrop sampling.
                // Null out LocalLiquidGlassBackdrop inside Layer 1 so screen-level glass overlays
                // (e.g. Shorts action buttons) never recursively sample the Layer 1 RenderNode.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!hideScaffoldChrome) Modifier.liquidGlassBackdropSource(backdropState)
                            else Modifier
                        )
                ) {
                    CompositionLocalProvider(LocalLiquidGlassBackdrop provides null) {
                        when {
                            showFullResults -> {
                                SearchResultsContent(
                                    uiState = searchUiState,
                                    chromeInsets = chromeInsets,
                                    gridState = searchGridState,
                                    onRetry = onSearchRetry,
                                    onVideoClick = onOpenVideo,
                                    onChannelClick = onOpenChannel
                                )
                            }
                            isNotificationsOpen && !usePopoverNotifications -> {
                                NotificationsPanel(
                                    uiState = notifUiState,
                                    highlightIds = highlightNewIds,
                                    chromeInsets = chromeInsets,
                                    onClose = onNotificationsDismiss,
                                    onVideoClick = onOpenVideo,
                                    onChannelClick = onOpenChannel
                                )
                            }
                            else -> content()
                        }
                    }
                }

                // Layer 2a: Top Floating Liquid Glass Toolbar
                if (showTopFloatingBar) {
                    TopFloatingToolbar(
                        currentRoute = currentRoute,
                        isWideInlineSearch = navLayout == NavigationLayout.CollapsibleSidebar,
                        isDesktop = windowState.isDesktop,
                        isSidebarExpanded = showSidebar,
                        isSearchActive = isSearchActive,
                        searchQuery = searchUiState.query,
                        searchFocusRequester = searchFocusRequester,
                        unseenNotifCount = notifUiState.unseenIds.size,
                        onExpandSidebar = { isSidebarExpanded = true },
                        onBackClick = onBackClick,
                        onSearchActivate = onSearchActivate,
                        onSearchDismiss = onSearchDismiss,
                        onSearchQueryChange = onSearchQueryChange,
                        onSearchSubmit = onSearchSubmit,
                        onNotificationsToggle = onNotificationsToggle,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .zIndex(10f)
                    )
                }

                // Layer 2c: Mobile Bottom Floating Chrome (MiniPlayer stacked cleanly above Tab Dock)
                if (!hideScaffoldChrome && !windowState.isWide && (showMiniPlayer || showBottomNav)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .zIndex(10f)
                    ) {
                        if (!isShortsRoute) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .liquidGlassEdgeFade(toTop = false, midpointAlpha = 0.72f)
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(bottom = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AnimatedVisibility(
                                visible = showMiniPlayer,
                                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                            ) {
                                nowPlaying?.let { np ->
                                    MiniPlayer(
                                        nowPlaying = np,
                                        player = player,
                                        onOpen = { onOpenVideo(np.videoId) },
                                        onClose = onMiniPlayerClose,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            }
                            AnimatedVisibility(
                                visible = showBottomNav,
                                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                            ) {
                                BottomNavBarContent(
                                    currentRoute = currentRoute,
                                    activeDownloadsCount = activeDownloadsCount,
                                    onNavigate = onNavigateTab,
                                    onSearchClick = onSearchActivate
                                )
                            }
                        }
                    }
                }

                // Layer 2d: Foldable / Tablet / Desktop corner floating 16:9 MiniPlayer
                androidx.compose.animation.AnimatedVisibility(
                    visible = showMiniPlayer && windowState.isWide,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
                    exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .zIndex(5f)
                        .padding(end = 16.dp, bottom = 16.dp + navBottom)
                ) {
                    nowPlaying?.let { np ->
                        FloatingMiniPlayer(
                            nowPlaying = np,
                            player = player,
                            onOpen = { onOpenVideo(np.videoId) },
                            onClose = onMiniPlayerClose
                        )
                    }
                }

                // Layer 2b: Desktop/Tablet Notifications Liquid Glass Popover (above FloatingMiniPlayer)
                if (isNotificationsOpen && usePopoverNotifications && !hideScaffoldChrome) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(20f)
                            .background(Color.Black.copy(alpha = 0.18f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onNotificationsDismiss
                            )
                    ) {
                        val reservedBottom = if (showMiniPlayer && windowState.isWide) {
                            316.dp + navBottom
                        } else {
                            24.dp + navBottom
                        }
                        val popoverMaxHeight = (maxHeight - statusTop - 68.dp - reservedBottom)
                            .coerceIn(240.dp, 560.dp)
                        val popoverShape = RoundedCornerShape(AstryxRadius.card)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(
                                    top = statusTop + 68.dp,
                                    end = 16.dp
                                )
                                .width(420.dp)
                                .heightIn(min = 240.dp, max = popoverMaxHeight)
                                .clip(popoverShape)
                                .liquidGlassFloating(shape = popoverShape, blurDp = 30.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                        ) {
                            NotificationsPanel(
                                uiState = notifUiState,
                                highlightIds = highlightNewIds,
                                chromeInsets = PaddingValues(0.dp),
                                onClose = onNotificationsDismiss,
                                onVideoClick = onOpenVideo,
                                onChannelClick = onOpenChannel,
                                compactPopover = true
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopFloatingToolbar(
    currentRoute: String?,
    isWideInlineSearch: Boolean,
    isDesktop: Boolean,
    isSidebarExpanded: Boolean,
    isSearchActive: Boolean,
    searchQuery: String,
    searchFocusRequester: FocusRequester,
    unseenNotifCount: Int,
    onExpandSidebar: () -> Unit,
    onBackClick: () -> Unit,
    onSearchActivate: () -> Unit,
    onSearchDismiss: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onNotificationsToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAstryx.current

    val subRouteTitle = when {
        currentRoute == Screen.History.route -> "Watch History"
        currentRoute == Screen.Subscriptions.route -> "Subscriptions"
        currentRoute == Screen.Library.route -> "Library"
        currentRoute == Screen.Downloads.route -> "Downloads"
        currentRoute == Screen.Settings.route -> "Settings"
        currentRoute == Screen.Shorts.route -> "Shorts"
        currentRoute?.startsWith("channel/") == true -> "Channel"
        else -> null
    }
    val isBackRoute = currentRoute == Screen.History.route ||
        currentRoute == Screen.Downloads.route ||
        currentRoute == Screen.Settings.route ||
        currentRoute?.startsWith("channel/") == true

    Box(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .liquidGlassEdgeFade(toTop = true)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .height(50.dp)
                .animateContentSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!isWideInlineSearch && isSearchActive) {
                // Mobile / Foldable expanded search bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .liquidGlassFloating(shape = CircleShape)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onSearchDismiss,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = tokens.textPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search videos and channels…",
                                color = tokens.textSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = tokens.textPrimary
                            ),
                            cursorBrush = SolidColor(tokens.info),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() })
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                onSearchQueryChange("")
                                searchFocusRequester.requestFocus()
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            } else {
                // Leading brand or sub-route capsule
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .widthIn(max = 280.dp)
                        .liquidGlassFloating(shape = CircleShape)
                        .padding(
                            start = if (isBackRoute || (isWideInlineSearch && !isSidebarExpanded)) 4.dp else 14.dp,
                            end = 16.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isBackRoute) {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier
                                .size(40.dp)
                                .appleHoverFocus(CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = tokens.textPrimary
                            )
                        }
                        Text(
                            text = subRouteTitle ?: "KV-Tube",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (isWideInlineSearch && !isSidebarExpanded) {
                        IconButton(
                            onClick = onExpandSidebar,
                            modifier = Modifier
                                .size(40.dp)
                                .appleHoverFocus(CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = "Show sidebar",
                                tint = tokens.textPrimary
                            )
                        }
                        Text(
                            text = subRouteTitle ?: "Home",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (isWideInlineSearch) {
                        Text(
                            text = subRouteTitle ?: "Home",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.ic_splash_logo),
                            contentDescription = null,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                        Text(
                            text = "KV-Tube",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = tokens.textPrimary,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Tablet / Desktop inline Liquid Glass search field
                if (isWideInlineSearch) {
                    Row(
                        modifier = Modifier
                            .widthIn(min = 240.dp, max = 420.dp)
                            .weight(1f, fill = false)
                            .height(46.dp)
                            .liquidGlassFloating(shape = CircleShape)
                            .appleHoverFocus(CircleShape)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search",
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search videos…",
                                    color = tokens.textSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocusRequester),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    color = tokens.textPrimary
                                ),
                                cursorBrush = SolidColor(tokens.info),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() })
                            )
                        }
                        if (searchQuery.isNotEmpty() || isSearchActive) {
                            IconButton(
                                onClick = onSearchDismiss,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search",
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else if (isDesktop) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = tokens.neutralFill,
                                border = BorderStroke(0.5.dp, tokens.border)
                            ) {
                                Text(
                                    text = "⌘K",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Trailing Notifications Liquid Glass orb (48dp)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .liquidGlassFloating(shape = CircleShape)
                        .appleHoverFocus(CircleShape)
                        .clickable(onClick = onNotificationsToggle),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Notifications,
                        contentDescription = "New subscription videos",
                        tint = tokens.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                    if (unseenNotifCount > 0) {
                        Surface(
                            shape = CircleShape,
                            color = tokens.accentCrimsonFill,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .height(16.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (unseenNotifCount > 99) "99+" else unseenNotifCount.toString(),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultsContent(
    uiState: SearchUiState,
    chromeInsets: PaddingValues,
    gridState: LazyGridState = rememberLazyGridState(),
    onRetry: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit
) {
    val tokens = LocalAstryx.current
    when {
        uiState.isLoading -> {
            LoadingSpinner(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(chromeInsets),
                fullScreen = true,
                text = "Searching videos…"
            )
        }

        uiState.error != null -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(chromeInsets),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = uiState.error ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.error,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onRetry,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        ),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Text("Retry", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        uiState.hasSearched && uiState.results.isEmpty() -> {
            AppleEmptyState(
                icon = Icons.Outlined.SearchOff,
                title = "No results found",
                subtitle = "Try a different keyword or check your spelling.",
                modifier = Modifier.padding(chromeInsets)
            )
        }

        uiState.results.isNotEmpty() -> {
            LazyVerticalGrid(
                state = gridState,
                columns = rememberVideoGridCells(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = chromeInsets.calculateTopPadding() + 8.dp,
                    bottom = chromeInsets.calculateBottomPadding() + 16.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(gridHorizontalSpacing()),
                verticalArrangement = Arrangement.spacedBy(gridVerticalSpacing())
            ) {
                items(uiState.results, key = { it.id }) { video ->
                    VideoCard(
                        video = video,
                        onVideoClick = { onVideoClick(video.id) },
                        onChannelClick = { onChannelClick(video.displayChannelId) }
                    )
                }
            }
        }

        else -> {
            AppleEmptyState(
                icon = Icons.Filled.Search,
                title = "Search KV-Tube",
                subtitle = "Find videos, channels, and playlists on your instance.",
                modifier = Modifier.padding(chromeInsets)
            )
        }
    }
}

/** Panel behind the bell: newest videos from subscriptions, with Crimson "NEW" pills. */
@Composable
private fun NotificationsPanel(
    uiState: NotificationsUiState,
    highlightIds: Set<String>,
    chromeInsets: PaddingValues,
    onClose: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    compactPopover: Boolean = false
) {
    val tokens = LocalAstryx.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = chromeInsets.calculateTopPadding())
                .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "New from Subscriptions",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close",
                    tint = tokens.textSecondary
                )
            }
        }

        HorizontalDivider(
            thickness = 0.5.dp,
            color = tokens.border
        )

        when {
            uiState.isLoading && uiState.latest.isEmpty() -> {
                LoadingSpinner(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = chromeInsets.calculateBottomPadding()),
                    fullScreen = true,
                    text = "Checking for latest uploads…"
                )
            }

            uiState.latest.isEmpty() -> {
                AppleEmptyState(
                    icon = Icons.Outlined.NotificationsNone,
                    title = "You're all caught up",
                    subtitle = if (uiState.hasSubscriptionsHint) {
                        "Subscribe to channels — their newest videos will appear here."
                    } else {
                        "New uploads from channels you subscribe to will appear here."
                    },
                    modifier = Modifier.padding(bottom = chromeInsets.calculateBottomPadding())
                )
            }

            else -> {
                LazyVerticalGrid(
                    columns = if (compactPopover) GridCells.Fixed(1) else rememberVideoGridCells(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 10.dp,
                        bottom = chromeInsets.calculateBottomPadding() + 16.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(gridHorizontalSpacing()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(uiState.latest, key = { it.id }) { video ->
                        Column {
                            if (video.id in highlightIds || video.id in uiState.unseenIds) {
                                Surface(
                                    shape = RoundedCornerShape(AstryxRadius.inner),
                                    color = tokens.accentCrimsonFill,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                ) {
                                    Text(
                                        text = "NEW",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.4.sp
                                        ),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            VideoCard(
                                video = video,
                                onVideoClick = { onVideoClick(video.id) },
                                onChannelClick = { onChannelClick(video.displayChannelId) },
                                compactLayout = compactPopover
                            )
                        }
                    }
                }
            }
        }
    }
}
