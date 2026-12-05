package com.kvtube.android.ui.preview

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.kvtube.android.data.local.DownloadedVideoEntity
import com.kvtube.android.data.model.ChannelInfo
import com.kvtube.android.data.model.Comment
import com.kvtube.android.data.model.QualityTier
import com.kvtube.android.data.model.SortCriteria
import com.kvtube.android.data.model.Subscription
import com.kvtube.android.data.model.VideoData
import com.kvtube.android.player.NowPlaying
import com.kvtube.android.ui.AppChromeShell
import com.kvtube.android.ui.SettingsPane
import com.kvtube.android.ui.SettingsScreenContent
import com.kvtube.android.ui.SettingsUiState
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.adaptive.ProvideWidthClass
import com.kvtube.android.ui.adaptive.computeWindowState
import com.kvtube.android.ui.navigation.Screen
import com.kvtube.android.ui.notifications.NotificationsUiState
import com.kvtube.android.ui.screens.channel.ChannelScreenContent
import com.kvtube.android.ui.screens.channel.ChannelUiState
import com.kvtube.android.ui.screens.downloads.DownloadsScreenContent
import com.kvtube.android.ui.screens.downloads.DownloadsUiState
import com.kvtube.android.ui.screens.history.HistoryScreenContent
import com.kvtube.android.ui.screens.home.CategorySection
import com.kvtube.android.ui.screens.home.HomeScreenContent
import com.kvtube.android.ui.screens.home.HomeUiState
import com.kvtube.android.ui.screens.library.LibraryScreenContent
import com.kvtube.android.ui.screens.library.LibraryUiState
import com.kvtube.android.ui.screens.search.SearchUiState
import com.kvtube.android.ui.screens.shorts.ShortsCommentsState
import com.kvtube.android.ui.screens.shorts.ShortsScreenContent
import com.kvtube.android.ui.screens.shorts.ShortsUiState
import com.kvtube.android.ui.screens.subscriptions.SubscriptionsScreenContent
import com.kvtube.android.ui.screens.subscriptions.SubscriptionsUiState
import com.kvtube.android.ui.screens.watch.TabletopVideoControlsBody
import com.kvtube.android.ui.screens.watch.WatchPosterPlaceholder
import com.kvtube.android.ui.screens.watch.WatchScreenContent
import com.kvtube.android.ui.screens.watch.WatchUiState
import com.kvtube.android.ui.theme.KVTubeTheme

private val sampleVideos = listOf(
    VideoData(
        id = "vid_1",
        title = "Inside M5 Pro: Silicon Architecture & Unified Memory Deep Dive",
        duration = "18:42",
        views = "412K views",
        published = "3 hours ago",
        channelId = "ch_1",
        channelTitle = "Studio Silicon",
        subscriberCount = "1.4M subscribers",
    ),
    VideoData(
        id = "vid_2",
        title = "Tokyo Rain Walk in 4K HDR — Shinjuku Midnight Ambience",
        duration = "46:15",
        views = "1.2M views",
        published = "2 days ago",
        channelId = "ch_2",
        channelTitle = "Ambient Frames",
        subscriberCount = "890K subscribers",
    ),
    VideoData(
        id = "vid_3",
        title = "LIVE: Launch Day Engineering Stream & Real-Time Q&A",
        duration = "",
        views = "18.4K watching",
        published = "Just now",
        channelId = "ch_3",
        channelTitle = "Systems Weekly",
        isLive = true,
    ),
    VideoData(
        id = "vid_4",
        title = "Designing Fluid Typography & Optical Grids Across Devices",
        duration = "12:08",
        views = "94K views",
        published = "5 days ago",
        channelId = "ch_4",
        channelTitle = "Craft & Interface",
        subscriberCount = "320K subscribers",
    ),
    VideoData(
        id = "vid_5",
        title = "Espresso Calibration: Temperature, Pressure & Extraction Science",
        duration = "09:54",
        views = "285K views",
        published = "1 week ago",
        channelId = "ch_5",
        channelTitle = "Roast Lab",
    ),
    VideoData(
        id = "vid_6",
        title = "Building a Quiet Home Cinema NAS Setup from Scratch",
        duration = "24:19",
        views = "156K views",
        published = "2 weeks ago",
        channelId = "ch_1",
        channelTitle = "Studio Silicon",
    ),
)

private val sampleSubscriptions = listOf(
    Subscription(1, "ch_1", "Studio Silicon", "avatar"),
    Subscription(2, "ch_2", "Ambient Frames", "avatar"),
    Subscription(3, "ch_3", "Systems Weekly", "avatar"),
    Subscription(4, "ch_4", "Craft & Interface", "avatar"),
    Subscription(5, "ch_5", "Roast Lab", "avatar"),
    Subscription(6, "ch_6", "Cinema Craft", "avatar"),
)

private val sampleHistory = sampleVideos.mapIndexed { idx, v ->
    v.copy(watchedAt = (System.currentTimeMillis() - (idx + 1) * 3_600_000L).toString())
}

private val sampleDownloads = listOf(
    DownloadedVideoEntity(
        videoId = "dl_1",
        title = "Inside M5 Pro: Silicon Architecture & Unified Memory Deep Dive",
        quality = "1080p",
        filePath = "/tmp/dl1.mp4",
        fileSize = 342_000_000L,
        duration = "18:42",
        thumbnail = "",
        channelTitle = "Studio Silicon",
    ),
    DownloadedVideoEntity(
        videoId = "dl_2",
        title = "Tokyo Rain Walk in 4K HDR — Shinjuku Midnight Ambience",
        quality = "1080p",
        filePath = "/tmp/dl2.mp4",
        fileSize = 815_000_000L,
        duration = "46:15",
        thumbnail = "",
        channelTitle = "Ambient Frames",
    ),
    DownloadedVideoEntity(
        videoId = "dl_3",
        title = "Designing Fluid Typography & Optical Grids Across Devices",
        quality = "720p",
        filePath = "/tmp/dl3.mp4",
        fileSize = 148_000_000L,
        duration = "12:08",
        thumbnail = "",
        channelTitle = "Craft & Interface",
    ),
)

private val sampleComments = listOf(
    Comment(
        id = "c1",
        text = "The breakdown of memory bandwidth scaling at 08:30 explains everything clearly. Cleanest visual explanation yet.",
        author = "Alex Rivera",
        likes = 128,
        timestamp = "2 hours ago",
    ),
    Comment(
        id = "c2",
        text = "Watched this on my tablet and the pacing + audio mix are super crisp.",
        author = "Minh Tran",
        likes = 42,
        timestamp = "5 hours ago",
    ),
)

private val sampleHomeUiState = HomeUiState(
    videos = sampleVideos,
    categorySections = listOf(
        CategorySection("Trending", sampleVideos.take(4)),
        CategorySection("Tech & Design", sampleVideos.reversed().take(4)),
    ),
    smartSuggestions = sampleVideos.take(4),
    isLoading = false,
    selectedCategory = "All",
    hasMore = true,
)

private val sampleSettingsUiState = SettingsUiState(
    serverUrl = "https://u.khoavo.vndns.net",
    savedServerUrls = listOf("https://u.khoavo.vndns.net", "https://yt.khoavo.vndns.net"),
    invidiousToken = "sample-token",
    themeMode = "dark",
    region = "US",
    testSuccess = true,
    testLatencyMs = 24L,
    testStatus = "Connected",
    cacheSizeBytes = 128_400_000L,
)

@Composable
private fun QcShellHost(
    themeMode: String = "dark",
    currentRoute: String = Screen.Home.route,
    activeDownloadsCount: Int = 2,
    nowPlaying: NowPlaying? = null,
    isSearchActive: Boolean = false,
    searchUiState: SearchUiState = SearchUiState(),
    isNotificationsOpen: Boolean = false,
    notifUiState: NotificationsUiState = NotificationsUiState(
        latest = sampleVideos.take(4),
        unseenIds = setOf("vid_1", "vid_2")
    ),
    content: @Composable () -> Unit
) {
    KVTubeTheme(themeMode = themeMode) {
        ProvideWidthClass {
            Surface(modifier = Modifier.fillMaxSize()) {
                AppChromeShell(
                    currentRoute = currentRoute,
                    activeDownloadsCount = activeDownloadsCount,
                    nowPlaying = nowPlaying,
                    isSearchActive = isSearchActive,
                    searchUiState = searchUiState,
                    isNotificationsOpen = isNotificationsOpen,
                    notifUiState = notifUiState,
                    highlightNewIds = setOf("vid_1"),
                    content = content
                )
            }
        }
    }
}

// ── 1. Home across all 4 form factors + Light Mode ───────────────────────────

@Preview(name = "01 Home Mobile Dark", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun Qc01_Home_MobileDark() = QcShellHost(themeMode = "dark", currentRoute = Screen.Home.route) {
    HomeScreenContent(
        uiState = sampleHomeUiState,
        onCategorySelected = {},
        onVideoClick = {},
        onChannelClick = {},
        onRefresh = {},
        onRefreshSuggestions = {},
        onLoadMore = {}
    )
}

@Preview(name = "02 Home Mobile Light", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun Qc02_Home_MobileLight() = QcShellHost(themeMode = "light", currentRoute = Screen.Home.route) {
    HomeScreenContent(
        uiState = sampleHomeUiState,
        onCategorySelected = {},
        onVideoClick = {},
        onChannelClick = {},
        onRefresh = {},
        onRefreshSuggestions = {},
        onLoadMore = {}
    )
}

@Preview(name = "03 Home Foldable", widthDp = 736, heightDp = 883, showBackground = true)
@Composable
fun Qc03_Home_Foldable() = QcShellHost(themeMode = "dark", currentRoute = Screen.Home.route) {
    HomeScreenContent(
        uiState = sampleHomeUiState,
        onCategorySelected = {},
        onVideoClick = {},
        onChannelClick = {},
        onRefresh = {},
        onRefreshSuggestions = {},
        onLoadMore = {}
    )
}

@Preview(name = "04 Home Tablet", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
fun Qc04_Home_Tablet() = QcShellHost(themeMode = "dark", currentRoute = Screen.Home.route) {
    HomeScreenContent(
        uiState = sampleHomeUiState,
        onCategorySelected = {},
        onVideoClick = {},
        onChannelClick = {},
        onRefresh = {},
        onRefreshSuggestions = {},
        onLoadMore = {}
    )
}

@Preview(name = "05 Home Desktop", widthDp = 1440, heightDp = 900, showBackground = true)
@Composable
fun Qc05_Home_Desktop() = QcShellHost(themeMode = "dark", currentRoute = Screen.Home.route) {
    HomeScreenContent(
        uiState = sampleHomeUiState,
        onCategorySelected = {},
        onVideoClick = {},
        onChannelClick = {},
        onRefresh = {},
        onRefreshSuggestions = {},
        onLoadMore = {}
    )
}

// ── 2. Shorts ────────────────────────────────────────────────────────────────

@Preview(name = "06 Shorts Mobile", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun Qc06_Shorts_Mobile() = QcShellHost(themeMode = "dark", currentRoute = Screen.Shorts.route) {
    ShortsScreenContent(
        uiState = ShortsUiState(videos = sampleVideos, isLoading = false),
        commentsState = ShortsCommentsState(),
        previewPosterOnly = true
    )
}

@Preview(name = "07 Shorts Desktop", widthDp = 1440, heightDp = 900, showBackground = true)
@Composable
fun Qc07_Shorts_Desktop() = QcShellHost(themeMode = "dark", currentRoute = Screen.Shorts.route) {
    ShortsScreenContent(
        uiState = ShortsUiState(videos = sampleVideos, isLoading = false),
        commentsState = ShortsCommentsState(),
        previewPosterOnly = true
    )
}

// ── 3. Subscriptions ─────────────────────────────────────────────────────────

@Preview(name = "08 Subscriptions Mobile", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun Qc08_Subscriptions_Mobile() = QcShellHost(themeMode = "dark", currentRoute = Screen.Subscriptions.route) {
    SubscriptionsScreenContent(
        uiState = SubscriptionsUiState(
            subscriptions = sampleSubscriptions,
            feedVideos = sampleVideos,
            isLoading = false
        ),
        onRefresh = {},
        onLoadMore = {},
        onVideoClick = {},
        onChannelClick = {},
        onOpenSettings = {}
    )
}

@Preview(name = "09 Subscriptions Desktop", widthDp = 1440, heightDp = 900, showBackground = true)
@Composable
fun Qc09_Subscriptions_Desktop() = QcShellHost(themeMode = "dark", currentRoute = Screen.Subscriptions.route) {
    SubscriptionsScreenContent(
        uiState = SubscriptionsUiState(
            subscriptions = sampleSubscriptions,
            feedVideos = sampleVideos,
            isLoading = false
        ),
        onRefresh = {},
        onLoadMore = {},
        onVideoClick = {},
        onChannelClick = {},
        onOpenSettings = {}
    )
}

// ── 4. Library ───────────────────────────────────────────────────────────────

@Preview(name = "10 Library Mobile", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun Qc10_Library_Mobile() = QcShellHost(themeMode = "dark", currentRoute = Screen.Library.route) {
    LibraryScreenContent(
        uiState = LibraryUiState(
            history = sampleHistory,
            serverDomain = "u.khoavo.vndns.net",
            hasToken = true,
            isLoading = false
        ),
        onOpenSettings = {},
        onOpenHistory = {},
        onOpenSubscriptions = {},
        onOpenDownloads = {},
        onVideoClick = {}
    )
}

@Preview(name = "11 Library Desktop", widthDp = 1440, heightDp = 900, showBackground = true)
@Composable
fun Qc11_Library_Desktop() = QcShellHost(themeMode = "dark", currentRoute = Screen.Library.route) {
    LibraryScreenContent(
        uiState = LibraryUiState(
            history = sampleHistory,
            serverDomain = "u.khoavo.vndns.net",
            hasToken = true,
            isLoading = false
        ),
        onOpenSettings = {},
        onOpenHistory = {},
        onOpenSubscriptions = {},
        onOpenDownloads = {},
        onVideoClick = {}
    )
}

// ── 5. History & Downloads ───────────────────────────────────────────────────

@Preview(name = "12 History Mobile", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun Qc12_History_Mobile() = QcShellHost(themeMode = "dark", currentRoute = Screen.History.route) {
    HistoryScreenContent(
        history = sampleHistory,
        onVideoClick = {},
        onRemove = {},
        onClearAll = {}
    )
}

@Preview(name = "13 Downloads Mobile", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun Qc13_Downloads_Mobile() = QcShellHost(themeMode = "dark", currentRoute = Screen.Downloads.route) {
    DownloadsScreenContent(
        uiState = DownloadsUiState(
            downloads = sampleDownloads,
            sortCriteria = SortCriteria.DATE,
            isLoading = false
        ),
        onSearchQueryChanged = {},
        onSortChanged = {},
        onPlay = {},
        onDelete = {},
        onRename = {},
        onCancel = {}
    )
}

@Preview(name = "14 Downloads Tablet", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
fun Qc14_Downloads_Tablet() = QcShellHost(themeMode = "dark", currentRoute = Screen.Downloads.route) {
    DownloadsScreenContent(
        uiState = DownloadsUiState(
            downloads = sampleDownloads,
            sortCriteria = SortCriteria.DATE,
            isLoading = false
        ),
        onSearchQueryChanged = {},
        onSortChanged = {},
        onPlay = {},
        onDelete = {},
        onRename = {},
        onCancel = {}
    )
}

// ── 6. Channel ───────────────────────────────────────────────────────────────

private val sampleChannelUiState = ChannelUiState(
    channel = ChannelInfo(
        id = "ch_1",
        title = "Studio Silicon",
        subscriberCount = 1_420_000,
        avatarUrl = "avatar",
        bannerUrl = "banner",
        description = "Deep-dive engineering teardowns, custom silicon architecture, and display acoustics.",
        videoCount = 184,
    ),
    videos = sampleVideos,
    isSubscribed = true,
    isLoading = false,
)

@Preview(name = "15 Channel Mobile", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun Qc15_Channel_Mobile() = QcShellHost(themeMode = "dark", currentRoute = "channel/ch_1") {
    ChannelScreenContent(
        uiState = sampleChannelUiState,
        onRetry = {},
        onToggleSubscription = {},
        onVideoClick = {}
    )
}

@Preview(name = "16 Channel Tablet", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
fun Qc16_Channel_Tablet() = QcShellHost(themeMode = "dark", currentRoute = "channel/ch_1") {
    ChannelScreenContent(
        uiState = sampleChannelUiState,
        onRetry = {},
        onToggleSubscription = {},
        onVideoClick = {}
    )
}

// ── 7. Watch Page (Mobile, Foldable Portrait, Desktop 2-Pane) ───────────────

private val sampleWatchUiState = WatchUiState(
    video = sampleVideos.first(),
    relatedVideos = sampleVideos.drop(1),
    comments = sampleComments,
    commentsCount = 418,
    selectedTier = QualityTier.AUTO,
    selectedQualityLabel = "1080p",
    tierDescriptions = mapOf(
        QualityTier.AUTO to "Auto • 1080p",
        QualityTier.LOW to "Low • 360p",
        QualityTier.HIGH to "High • 1080p",
        QualityTier.MAXIMUM to "Maximum • 2160p",
    ),
    showComments = true,
    isSubscribed = false,
    isLoadingRelated = false,
)

@Composable
private fun QcWatchPreviewHost(
    widthDp: Int,
    heightDp: Int,
    isTabletop: Boolean = false
) {
    KVTubeTheme(themeMode = "dark") {
        val windowState = computeWindowState(
            widthDp = widthDp,
            heightDp = heightDp,
            isHalfOpened = isTabletop,
            isHorizontalHinge = isTabletop,
            hingeTopDp = if (isTabletop) heightDp * 0.48f else 0f,
            hingeHeightDp = if (isTabletop) 12f else 0f
        )
        Surface(modifier = Modifier.fillMaxSize()) {
            WatchScreenContent(
                videoId = "vid_1",
                uiState = sampleWatchUiState,
                windowState = windowState,
                theaterMode = false,
                dismissedTabletop = false,
                onBackClick = {},
                onRetry = {},
                onToggleSubscription = {},
                onTierSelected = {},
                onDownloadClick = {},
                onShareClick = {},
                onChannelClick = {},
                onToggleComments = {},
                onLoadMoreComments = {},
                onRelatedClick = {},
                onRestoreTabletop = {},
                playerSlot = { mod, fill, _ ->
                    WatchPosterPlaceholder(
                        videoId = "vid_1",
                        thumbnail = null,
                        title = sampleVideos.first().title,
                        fillAvailable = fill,
                        onBackClick = {},
                        showSpinner = false,
                        modifier = mod
                    )
                },
                tabletopControlsSlot = {
                    TabletopVideoControlsBody(
                        title = sampleVideos.first().title,
                        channelName = sampleVideos.first().displayChannelTitle,
                        isPlaying = true,
                        isEnded = false,
                        isMuted = false,
                        hasNext = true,
                        sliderFraction = 0.34f,
                        positionLabel = "06:21 / 18:42",
                        onPrevious = {},
                        onReplay10 = {},
                        onPlayPause = {},
                        onForward10 = {},
                        onNext = {},
                        onScrub = {},
                        onScrubFinished = {},
                        onToggleMute = {},
                        onFullscreen = {},
                        onClose = {}
                    )
                }
            )
        }
    }
}

@Preview(name = "17 Watch Mobile", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun Qc17_Watch_Mobile() = QcWatchPreviewHost(widthDp = 390, heightDp = 844)

@Preview(name = "18 Watch Foldable Portrait", widthDp = 736, heightDp = 883, showBackground = true)
@Composable
fun Qc18_Watch_FoldablePortrait() = QcWatchPreviewHost(widthDp = 736, heightDp = 883)

@Preview(name = "19 Watch Desktop", widthDp = 1440, heightDp = 900, showBackground = true)
@Composable
fun Qc19_Watch_Desktop() = QcWatchPreviewHost(widthDp = 1440, heightDp = 900)

// ── 8. Settings (Mobile, Desktop Dark, Desktop Light) ────────────────────────

@Preview(name = "20 Settings Mobile", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun Qc20_Settings_Mobile() = QcShellHost(themeMode = "dark", currentRoute = Screen.Settings.route) {
    SettingsScreenContent(
        uiState = sampleSettingsUiState,
        windowState = LocalWindowState.current,
        onOpenServerSheet = {},
        onOpenDeviceSyncSheet = {},
        onOpenRegionSheet = {},
        onThemeSelected = {},
        onClearCache = {},
        onCheckForUpdate = {},
        onDownloadUpdate = {}
    )
}

@Preview(name = "21 Settings Desktop Dark", widthDp = 1440, heightDp = 900, showBackground = true)
@Composable
fun Qc21_Settings_DesktopDark() = QcShellHost(themeMode = "dark", currentRoute = Screen.Settings.route) {
    SettingsScreenContent(
        uiState = sampleSettingsUiState,
        windowState = LocalWindowState.current,
        initialPane = SettingsPane.ServerSync,
        onOpenServerSheet = {},
        onOpenDeviceSyncSheet = {},
        onOpenRegionSheet = {},
        onThemeSelected = {},
        onClearCache = {},
        onCheckForUpdate = {},
        onDownloadUpdate = {}
    )
}

@Preview(name = "22 Settings Desktop Light", widthDp = 1440, heightDp = 900, showBackground = true)
@Composable
fun Qc22_Settings_DesktopLight() = QcShellHost(themeMode = "light", currentRoute = Screen.Settings.route) {
    SettingsScreenContent(
        uiState = sampleSettingsUiState.copy(themeMode = "light"),
        windowState = LocalWindowState.current,
        initialPane = SettingsPane.Appearance,
        onOpenServerSheet = {},
        onOpenDeviceSyncSheet = {},
        onOpenRegionSheet = {},
        onThemeSelected = {},
        onClearCache = {},
        onCheckForUpdate = {},
        onDownloadUpdate = {}
    )
}

// ── 9. MiniPlayer + Search & Desktop Notifications Popover ───────────────────

@Preview(name = "23 Search and MiniPlayer Mobile", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun Qc23_SearchAndMiniPlayer_Mobile() = QcShellHost(
    themeMode = "dark",
    currentRoute = Screen.Home.route,
    nowPlaying = NowPlaying(
        videoId = "vid_1",
        title = "Inside M5 Pro: Silicon Architecture",
        channelTitle = "Studio Silicon"
    ),
    isSearchActive = true,
    searchUiState = SearchUiState(
        query = "silicon",
        results = sampleVideos,
        hasSearched = true
    )
) {
    HomeScreenContent(
        uiState = sampleHomeUiState,
        onCategorySelected = {},
        onVideoClick = {},
        onChannelClick = {},
        onRefresh = {},
        onRefreshSuggestions = {},
        onLoadMore = {}
    )
}

@Preview(name = "24 Notifications Popover Desktop", widthDp = 1440, heightDp = 900, showBackground = true)
@Composable
fun Qc24_NotifPopover_Desktop() = QcShellHost(
    themeMode = "dark",
    currentRoute = Screen.Home.route,
    nowPlaying = NowPlaying(
        videoId = "vid_2",
        title = "Tokyo Rain Walk in 4K HDR",
        channelTitle = "Ambient Frames"
    ),
    isNotificationsOpen = true
) {
    HomeScreenContent(
        uiState = sampleHomeUiState,
        onCategorySelected = {},
        onVideoClick = {},
        onChannelClick = {},
        onRefresh = {},
        onRefreshSuggestions = {},
        onLoadMore = {}
    )
}
