package com.kvtube.android.ui.screens.watch

import android.app.PictureInPictureParams
import android.content.Intent
import android.util.Rational
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.kvtube.android.data.local.ThumbnailRouter
import com.kvtube.android.data.model.Comment
import com.kvtube.android.data.model.QualityTier
import com.kvtube.android.data.model.VideoData
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.adaptive.WindowState
import com.kvtube.android.ui.adaptive.findActivity
import com.kvtube.android.ui.components.AppleEmptyState
import com.kvtube.android.ui.components.AppleGroupedCard
import com.kvtube.android.ui.components.AppleInsetDivider
import com.kvtube.android.ui.components.ApplePreviewThumbnailArt
import com.kvtube.android.ui.components.AppleSectionHeader
import com.kvtube.android.ui.components.ChannelAvatar
import com.kvtube.android.ui.components.CompactVideoRow
import com.kvtube.android.ui.components.CompactVideoRowSkeleton
import com.kvtube.android.ui.components.DownloadBottomSheet
import com.kvtube.android.ui.components.LoadingSpinner
import com.kvtube.android.ui.components.ShimmerEffect
import com.kvtube.android.ui.components.SubscribeButton
import com.kvtube.android.ui.navigation.Screen
import com.kvtube.android.ui.theme.AstryxRadius
import com.kvtube.android.ui.theme.LiquidGlassVariant
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.YTBrandRed
import com.kvtube.android.ui.theme.appleHoverFocus
import com.kvtube.android.ui.theme.liquidGlassFloating

@Composable
fun WatchScreen(
    videoId: String,
    navController: NavController,
    viewModel: WatchViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val activity = context.findActivity()
    val windowState = LocalWindowState.current

    var showDownloadSheet by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var isTheater by rememberSaveable { mutableStateOf(false) }
    var dismissedTabletop by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(windowState.isTabletop) {
        if (windowState.isTabletop) dismissedTabletop = false
    }

    val canToggleTheater = windowState.isLandscapeTwoPaneWatch && !windowState.isTabletop
    val theaterMode = isTheater && canToggleTheater

    DisposableEffect(activity) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            val prevLight = controller.isAppearanceLightStatusBars
            @Suppress("DEPRECATION")
            val prevStatusColor = window.statusBarColor
            controller.isAppearanceLightStatusBars = false
            @Suppress("DEPRECATION")
            window.statusBarColor = android.graphics.Color.BLACK
            onDispose {
                controller.isAppearanceLightStatusBars = prevLight
                @Suppress("DEPRECATION")
                window.statusBarColor = prevStatusColor
            }
        } else {
            onDispose {}
        }
    }

    LaunchedEffect(isFullscreen) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (isFullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                window.attributes.layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (!windowState.isWide) {
                activity.requestedOrientation =
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation =
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        viewModel.setPlayerFullscreen(isFullscreen)
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.setPlayerFullscreen(false)
            activity?.requestedOrientation =
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    BackHandler(enabled = isFullscreen) {
        isFullscreen = false
    }

    val pipAction: (() -> Unit)? =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            {
                activity?.let { act ->
                    (act as? com.kvtube.android.MainActivity)?.setPipVideo(
                        videoUrl = uiState.selectedUrl.orEmpty(),
                        audioUrl = uiState.audioUrl
                    )
                    val params = PictureInPictureParams.Builder()
                        .setAspectRatio(Rational(16, 9))
                        .build()
                    act.enterPictureInPictureMode(params)
                }
            }
        } else null

    if (isFullscreen) {
        if (uiState.useIframeFallback) {
            Box(modifier = Modifier.fillMaxSize()) {
                YouTubeIframePlayer(
                    videoId = videoId,
                    modifier = Modifier.fillMaxSize(),
                    onBackClick = { isFullscreen = false }
                )
            }
        } else {
            uiState.selectedUrl?.let { url ->
                Box(modifier = Modifier.fillMaxSize()) {
                    ExoPlayerView(
                        videoUrl = url,
                        audioUrl = uiState.audioUrl,
                        sharedPlayer = viewModel.playbackManagerRef.player,
                        isFullscreen = true,
                        onFullscreenToggle = { isFullscreen = false },
                        onStall = { viewModel.onBufferingStall() },
                        onError = { viewModel.fallbackToIframe() },
                        onEnterPip = pipAction,
                        onBackClick = { isFullscreen = false },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    } else {
        WatchScreenContent(
            videoId = videoId,
            uiState = uiState,
            windowState = windowState,
            theaterMode = theaterMode,
            dismissedTabletop = dismissedTabletop,
            onBackClick = { navController.popBackStack() },
            onRetry = { viewModel.retry() },
            onSignInClick = { navController.navigate(Screen.GoogleLogin.route) { launchSingleTop = true } },
            onToggleSubscription = { viewModel.toggleSubscription() },
            onTierSelected = { tier -> viewModel.selectQualityTier(tier) },
            onDownloadClick = { showDownloadSheet = true },
            onShareClick = {
                val video = uiState.video ?: return@WatchScreenContent
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, video.title)
                    val base = uiState.serverBaseUrl.ifBlank { "https://youtube.com" }
                    putExtra(Intent.EXTRA_TEXT, "$base/watch?v=$videoId")
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share video"))
            },
            onChannelClick = { channelId ->
                navController.navigate(Screen.Channel.createRoute(channelId))
            },
            onToggleComments = { viewModel.toggleComments() },
            onLoadMoreComments = { viewModel.loadMoreComments() },
            onRelatedClick = { id ->
                navController.navigate(Screen.Watch.createRoute(id))
            },
            onRestoreTabletop = { dismissedTabletop = false },
            playerSlot = { playerModifier, fillAvailable, hideOverlay ->
                if (uiState.useIframeFallback) {
                    YouTubeIframePlayer(
                        videoId = videoId,
                        modifier = if (fillAvailable) playerModifier else playerModifier.aspectRatio(16f / 9f),
                        onBackClick = { navController.popBackStack() }
                    )
                } else {
                    val selectedUrl = uiState.selectedUrl
                    if (selectedUrl != null) {
                        ExoPlayerView(
                            videoUrl = selectedUrl,
                            audioUrl = uiState.audioUrl,
                            sharedPlayer = viewModel.playbackManagerRef.player,
                            isFullscreen = false,
                            onFullscreenToggle = { isFullscreen = true },
                            onStall = { viewModel.onBufferingStall() },
                            onError = { viewModel.fallbackToIframe() },
                            onEnterPip = pipAction,
                            onTheaterToggle = if (canToggleTheater) {
                                { isTheater = !isTheater }
                            } else null,
                            isTheater = theaterMode,
                            cornerRadius = if (windowState.isLandscapeTwoPaneWatch && !theaterMode) 16.dp else 0.dp,
                            fillAvailableSpace = fillAvailable,
                            hideOverlayControls = hideOverlay,
                            onBackClick = { navController.popBackStack() },
                            modifier = playerModifier
                        )
                    } else {
                        WatchPosterPlaceholder(
                            videoId = videoId,
                            thumbnail = uiState.video?.displayThumbnail,
                            title = uiState.video?.title,
                            fillAvailable = fillAvailable,
                            onBackClick = { navController.popBackStack() },
                            modifier = playerModifier
                        )
                    }
                }
            },
            tabletopControlsSlot = {
                TabletopVideoControls(
                    player = viewModel.playbackManagerRef.player,
                    title = uiState.video?.title.orEmpty(),
                    channelName = uiState.video?.displayChannelTitle.orEmpty(),
                    hasNext = uiState.relatedVideos.isNotEmpty(),
                    onPrevious = { navController.popBackStack() },
                    onNext = {
                        uiState.relatedVideos.firstOrNull()?.let { next ->
                            navController.navigate(Screen.Watch.createRoute(next.id))
                        }
                    },
                    onFullscreen = { isFullscreen = true },
                    onClose = { dismissedTabletop = true },
                    modifier = Modifier.fillMaxSize()
                )
            }
        )
    }

    if (showDownloadSheet) {
        val video = uiState.video
        val progress = viewModel.activeDownloads.collectAsState(initial = emptyMap()).value[videoId]

        DownloadBottomSheet(
            videoId = videoId,
            videoTitle = video?.title ?: "",
            progress = progress,
            onStartDownload = { quality ->
                viewModel.startDownload(
                    context = context,
                    videoId = videoId,
                    title = video?.title ?: "",
                    thumbnail = video?.displayThumbnail ?: "",
                    channelTitle = video?.displayChannelTitle ?: "",
                    duration = video?.duration ?: "",
                    quality = quality
                )
            },
            onCancel = {
                viewModel.cancelDownload(context, videoId)
                showDownloadSheet = false
            },
            onDismiss = { showDownloadSheet = false }
        )
    }
}

@Composable
fun WatchPosterPlaceholder(
    videoId: String,
    thumbnail: String?,
    title: String?,
    fillAvailable: Boolean,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    showSpinner: Boolean = true
) {
    val posterModifier = if (fillAvailable) {
        modifier.background(Color.Black)
    } else {
        modifier
            .aspectRatio(16f / 9f)
            .background(Color.Black)
    }
    Box(modifier = posterModifier) {
        if (LocalInspectionMode.current) {
            ApplePreviewThumbnailArt(
                seed = videoId,
                modifier = Modifier.fillMaxSize(),
                showPlayMark = !showSpinner
            )
        } else {
            AsyncImage(
                model = thumbnail?.ifBlank { ThumbnailRouter.video(videoId) } ?: ThumbnailRouter.video(videoId),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
        )
        IconButton(
            onClick = onBackClick,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .size(44.dp)
                .liquidGlassFloating(
                    shape = CircleShape,
                    variant = LiquidGlassVariant.Clear,
                    enableRefraction = false
                )
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = Color.White
            )
        }
        if (showSpinner) {
            CircularProgressIndicator(
                color = YTBrandRed,
                strokeWidth = 2.5.dp,
                modifier = Modifier
                    .size(34.dp)
                    .align(Alignment.Center)
            )
        }
    }
}

@Composable
fun WatchScreenContent(
    videoId: String,
    uiState: WatchUiState,
    windowState: WindowState,
    theaterMode: Boolean,
    dismissedTabletop: Boolean,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onSignInClick: () -> Unit = {},
    onToggleSubscription: () -> Unit,
    onTierSelected: (QualityTier) -> Unit,
    onDownloadClick: () -> Unit,
    onShareClick: () -> Unit,
    onChannelClick: (String) -> Unit,
    onToggleComments: () -> Unit,
    onLoadMoreComments: () -> Unit,
    onRelatedClick: (String) -> Unit,
    onRestoreTabletop: () -> Unit,
    playerSlot: @Composable (Modifier, Boolean, Boolean) -> Unit,
    tabletopControlsSlot: @Composable () -> Unit
) {
    val tokens = LocalAstryx.current

    if (uiState.isLoading) {
        LoadingSpinner(
            fullScreen = true,
            text = "Loading video…",
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.backgroundBody)
                .statusBarsPadding()
                .navigationBarsPadding()
        )
        return
    }

    if (uiState.error != null && uiState.selectedUrl.isNullOrBlank() && !uiState.useIframeFallback) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.backgroundBody)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            AppleEmptyState(
                icon = Icons.Outlined.CloudOff,
                title = if (uiState.loginRequired) "Sign in required" else "Unable to play video",
                subtitle = uiState.error ?: "Check your connection or sign in with Google.",
                primaryActionLabel = if (uiState.loginRequired) "Sign in with Google" else "Retry",
                onPrimaryAction = {
                    if (uiState.loginRequired) {
                        onSignInClick()
                    } else {
                        onRetry()
                    }
                },
                secondaryActionLabel = if (uiState.loginRequired) "Retry" else "Go Back",
                onSecondaryAction = {
                    if (uiState.loginRequired) onRetry() else onBackClick()
                }
            )
        }
        return
    }

    val infoSectionBlock: @Composable () -> Unit = {
        uiState.video?.let { video ->
            VideoInfoSection(
                video = video,
                tierDescriptions = uiState.tierDescriptions,
                selectedTier = uiState.selectedTier,
                selectedQualityLabel = uiState.selectedQualityLabel,
                isSubscribed = uiState.isSubscribed,
                onSubscribeClick = onToggleSubscription,
                onTierSelected = onTierSelected,
                onDownloadClick = onDownloadClick,
                onShareClick = onShareClick,
                onChannelClick = onChannelClick
            )
        }
    }

    val commentsHeaderBlock: @Composable () -> Unit = {
        CommentsPreviewCard(
            uiState = uiState,
            onToggle = onToggleComments
        )
    }

    val commentsFooterBlock: @Composable () -> Unit = {
        CommentsLoadMoreFooter(
            isLoadingMore = uiState.isLoadingMoreComments,
            onLoadMore = onLoadMoreComments
        )
    }

    val infoItems: LazyListScope.() -> Unit = {
        item { infoSectionBlock() }
        item { commentsHeaderBlock() }
        if (uiState.showComments) {
            if (uiState.isLoadingComments && uiState.comments.isEmpty()) {
                item { CommentsLoadingIndicator() }
            } else if (uiState.comments.isEmpty()) {
                item { CommentsEmptyText() }
            } else {
                itemsIndexed(
                    uiState.comments,
                    key = { idx, comment -> "c_${idx}_${comment.id}" }
                ) { _, comment ->
                    CommentItem(comment = comment)
                }
                if (!uiState.commentsContinuation.isNullOrBlank()) {
                    item { commentsFooterBlock() }
                }
            }
        }
    }

    val gridInfoItems: LazyGridScope.() -> Unit = {
        item(span = { GridItemSpan(maxLineSpan) }) { infoSectionBlock() }
        item(span = { GridItemSpan(maxLineSpan) }) { commentsHeaderBlock() }
        if (uiState.showComments) {
            if (uiState.isLoadingComments && uiState.comments.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { CommentsLoadingIndicator() }
            } else if (uiState.comments.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { CommentsEmptyText() }
            } else {
                gridItemsIndexed(
                    uiState.comments,
                    key = { idx, comment -> "gc_${idx}_${comment.id}" },
                    span = { _, _ -> GridItemSpan(maxLineSpan) }
                ) { _, comment ->
                    CommentItem(comment = comment)
                }
                if (!uiState.commentsContinuation.isNullOrBlank()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { commentsFooterBlock() }
                }
            }
        }
    }

    val relatedCardPadding = Modifier.padding(horizontal = 16.dp, vertical = 3.dp)

    val relatedItems: LazyListScope.() -> Unit = {
        item {
            RelatedSectionHeader(
                horizontalPadding = if (windowState.isCompact) 16.dp else 4.dp
            )
        }
        if (uiState.isLoadingRelated && uiState.relatedVideos.isEmpty()) {
            items(5, key = { "rel_skel_$it" }) {
                CompactVideoRowSkeleton(
                    modifier = if (windowState.isCompact) relatedCardPadding else Modifier
                )
            }
        } else {
            itemsIndexed(
                uiState.relatedVideos,
                key = { idx, item -> "${item.id}_$idx" }
            ) { _, related ->
                CompactVideoRow(
                    video = related,
                    onClick = onRelatedClick,
                    modifier = if (windowState.isCompact) relatedCardPadding else Modifier
                )
            }
        }
    }

    when {
        windowState.isTabletop -> {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                val topPaneHeight = if (windowState.hingeTopDp > 120f) {
                    windowState.hingeTopDp.dp
                } else {
                    maxHeight * 0.5f
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(topPaneHeight)
                            .background(Color.Black)
                            .statusBarsPadding()
                    ) {
                        playerSlot(Modifier.fillMaxSize(), true, !dismissedTabletop)
                    }
                    if (windowState.hingeHeightDp > 0f) {
                        Spacer(modifier = Modifier.height(windowState.hingeHeightDp.dp))
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        if (!dismissedTabletop) {
                            tabletopControlsSlot()
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(tokens.backgroundBody)
                                    .navigationBarsPadding()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = tokens.backgroundCard,
                                        border = BorderStroke(0.5.dp, tokens.border),
                                        modifier = Modifier
                                            .heightIn(min = 44.dp)
                                            .clip(CircleShape)
                                            .clickable(onClick = onRestoreTabletop)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Tune,
                                                contentDescription = null,
                                                tint = tokens.textPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Show video controls",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.textPrimary
                                            )
                                        }
                                    }
                                }
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentPadding = PaddingValues(bottom = 16.dp)
                                ) {
                                    gridInfoItems()
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        RelatedSectionHeader()
                                    }
                                    gridItemsIndexed(
                                        uiState.relatedVideos,
                                        key = { idx, item -> "t_${item.id}_$idx" }
                                    ) { idx, related ->
                                        CompactVideoRow(
                                            video = related,
                                            onClick = onRelatedClick,
                                            modifier = Modifier.padding(
                                                start = if (idx % 2 == 0) 16.dp else 6.dp,
                                                end = if (idx % 2 == 0) 6.dp else 16.dp
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        windowState.isFoldablePortraitWatch -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tokens.backgroundBody)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                )
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val playerHeight = min(maxWidth * 9f / 16f, maxHeight * 0.54f)
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(playerHeight)
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            playerSlot(Modifier.fillMaxSize(), true, false)
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .navigationBarsPadding(),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            gridInfoItems()
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                RelatedSectionHeader(horizontalPadding = 16.dp)
                            }
                            gridItemsIndexed(
                                uiState.relatedVideos,
                                key = { idx, item -> "fp_${item.id}_$idx" }
                            ) { idx, related ->
                                CompactVideoRow(
                                    video = related,
                                    onClick = onRelatedClick,
                                    modifier = Modifier.padding(
                                        start = if (idx % 2 == 0) 16.dp else 6.dp,
                                        end = if (idx % 2 == 0) 6.dp else 16.dp
                                    )
                                )
                            }
                            if (uiState.isLoadingRelated && uiState.relatedVideos.isEmpty()) {
                                items(4) { idx ->
                                    CompactVideoRowSkeleton(
                                        modifier = Modifier.padding(
                                            start = if (idx % 2 == 0) 16.dp else 6.dp,
                                            end = if (idx % 2 == 0) 6.dp else 16.dp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        windowState.isLandscapeTwoPaneWatch -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tokens.backgroundBody)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (theaterMode) Color.Black else tokens.backgroundBody)
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                )
                if (theaterMode) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        val playerHeight = min(maxWidth * 9f / 16f, maxHeight * 0.72f)
                        val playerWidth = playerHeight * 16f / 9f
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(playerHeight)
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                playerSlot(
                                    Modifier
                                        .width(playerWidth)
                                        .fillMaxHeight(),
                                    true,
                                    false
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(0.64f)
                                        .fillMaxHeight()
                                ) {
                                    infoItems()
                                }
                                AppleGroupedCard(
                                    modifier = Modifier
                                        .weight(0.36f)
                                        .fillMaxHeight(),
                                    shape = RoundedCornerShape(AstryxRadius.card)
                                ) {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        relatedItems()
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Default 2-pane landscape (Tablet / Desktop / Book): rounded 16dp Cinema frame + Up Next panel
                    val useHingeSplit = windowState.isBook && windowState.hingeStartDp > 200f
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(
                                start = if (useHingeSplit) 0.dp else 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = 12.dp
                            ),
                        horizontalArrangement = Arrangement.spacedBy(if (useHingeSplit) 0.dp else 18.dp)
                    ) {
                        val leftModifier = if (useHingeSplit) {
                            Modifier.width(windowState.hingeStartDp.dp)
                        } else {
                            Modifier.weight(0.65f)
                        }
                        BoxWithConstraints(modifier = leftModifier.fillMaxHeight()) {
                            val playerHeight = min(maxWidth * 9f / 16f, maxHeight * 0.64f)
                            val frameShape = RoundedCornerShape(16.dp)
                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(playerHeight)
                                        .clip(frameShape)
                                        .background(Color.Black)
                                        .border(0.5.dp, tokens.border, frameShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    playerSlot(Modifier.fillMaxSize(), true, false)
                                }
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) {
                                    infoItems()
                                }
                            }
                        }
                        if (useHingeSplit && windowState.hingeWidthDp > 0f) {
                            Spacer(modifier = Modifier.width(windowState.hingeWidthDp.dp))
                        }
                        val rightModifier = if (useHingeSplit) {
                            Modifier.weight(1f)
                        } else {
                            Modifier.weight(0.35f)
                        }
                        AppleGroupedCard(
                            modifier = rightModifier.fillMaxHeight(),
                            shape = RoundedCornerShape(AstryxRadius.card)
                        ) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                relatedItems()
                            }
                        }
                    }
                }
            }
        }

        else -> {
            // Compact phones (< 600dp)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tokens.backgroundBody)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                )
                playerSlot(Modifier.fillMaxWidth(), false, false)
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    infoItems()
                    relatedItems()
                }
            }
        }
    }
}

@Composable
private fun VideoInfoSection(
    video: VideoData,
    tierDescriptions: Map<QualityTier, String>,
    selectedTier: QualityTier,
    selectedQualityLabel: String?,
    isSubscribed: Boolean,
    onSubscribeClick: () -> Unit,
    onTierSelected: (QualityTier) -> Unit,
    onDownloadClick: () -> Unit,
    onShareClick: () -> Unit,
    onChannelClick: (String) -> Unit
) {
    var showFormats by remember { mutableStateOf(false) }
    var isLiked by remember { mutableStateOf(false) }
    var isDisliked by remember { mutableStateOf(false) }
    val tokens = LocalAstryx.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            if (video.title.isBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                ) {
                    ShimmerEffect(modifier = Modifier.fillMaxSize())
                }
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.58f)
                        .height(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                ) {
                    ShimmerEffect(modifier = Modifier.fillMaxSize())
                }
            } else {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 26.sp
                    ),
                    color = tokens.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            val metaString = buildString {
                if (video.viewCountFormatted.isNotBlank()) append(video.viewCountFormatted)
                if (video.publishedAt.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(video.publishedAt)
                }
            }
            if (metaString.isNotBlank()) {
                Text(
                    text = metaString,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = tokens.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            val hasChannelInfo = video.channelTitle.isNotBlank() || video.uploader.isNotBlank()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (hasChannelInfo || video.title.isNotBlank()) {
                    ChannelAvatar(
                        avatarUrl = video.channelThumbnail.ifBlank { null },
                        channelName = video.displayChannelTitle,
                        size = 40.dp,
                        onClick = { onChannelClick(video.displayChannelId) }
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onChannelClick(video.displayChannelId) }
                    ) {
                        Text(
                            text = video.displayChannelTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (video.subscriberCount.isNotBlank()) {
                            Text(
                                text = video.subscriberCount,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = tokens.textSecondary
                            )
                        }
                    }
                    SubscribeButton(
                        isSubscribed = isSubscribed,
                        onToggle = onSubscribeClick
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                    ) {
                        ShimmerEffect(modifier = Modifier.fillMaxSize())
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .width(130.dp)
                            .height(15.dp)
                            .clip(RoundedCornerShape(4.dp))
                    ) {
                        ShimmerEffect(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Apple pill action bar (44dp min height touch targets)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = tokens.backgroundCard,
                border = BorderStroke(0.5.dp, tokens.border)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .appleHoverFocus(CircleShape)
                            .clickable {
                                isLiked = !isLiked
                                if (isLiked) isDisliked = false
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                            contentDescription = "Like",
                            tint = if (isLiked) tokens.accentCrimsonTint else tokens.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isLiked) "Liked" else "Like",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            color = tokens.textPrimary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .height(20.dp)
                            .background(tokens.borderEmphasized)
                    )

                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .appleHoverFocus(CircleShape)
                            .clickable {
                                isDisliked = !isDisliked
                                if (isDisliked) isLiked = false
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isDisliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                            contentDescription = "Dislike",
                            tint = if (isDisliked) tokens.accentCrimsonTint else tokens.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            ActionPillButton(
                icon = Icons.Filled.Share,
                label = "Share",
                onClick = onShareClick
            )

            ActionPillButton(
                icon = Icons.Filled.Download,
                label = "Download",
                onClick = onDownloadClick
            )

            val compactQuality = selectedQualityLabel?.takeIf { it.isNotBlank() }?.let {
                "${selectedTier.label} • $it"
            } ?: selectedTier.label
            ActionPillButton(
                icon = Icons.Filled.Settings,
                label = compactQuality,
                onClick = { showFormats = !showFormats }
            )
        }

        if (showFormats && tierDescriptions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            AppleGroupedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(AstryxRadius.container)
            ) {
                val entries = QualityTier.entries
                entries.forEachIndexed { idx, tier ->
                    val isSelected = tier == selectedTier
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                onTierSelected(tier)
                                showFormats = false
                            }
                            .padding(vertical = 12.dp, horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tierDescriptions[tier] ?: tier.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = tokens.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Selected",
                                tint = tokens.info,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (idx < entries.lastIndex) {
                        AppleInsetDivider(startIndent = 16.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val tokens = LocalAstryx.current
    Surface(
        shape = CircleShape,
        color = tokens.backgroundCard,
        border = BorderStroke(0.5.dp, tokens.border),
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .appleHoverFocus(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tokens.textPrimary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = tokens.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RelatedSectionHeader(horizontalPadding: Dp = 16.dp) {
    AppleSectionHeader(
        title = "Up Next",
        modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 6.dp)
    )
}

@Composable
private fun CommentsPreviewCard(
    uiState: WatchUiState,
    onToggle: () -> Unit
) {
    val tokens = LocalAstryx.current
    AppleGroupedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(AstryxRadius.card),
        onClick = onToggle
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val countLabel = uiState.commentsCount?.let { " ($it)" }
                    ?: if (uiState.comments.isNotEmpty()) " (${uiState.comments.size})" else ""
                Text(
                    text = "Comments$countLabel",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (uiState.showComments) "Hide" else "Show",
                        color = tokens.textSecondary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = if (uiState.showComments) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (!uiState.showComments && uiState.comments.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                val topComment = uiState.comments.first()
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChannelAvatar(
                        avatarUrl = topComment.authorThumbnail.ifBlank { null },
                        channelName = topComment.author,
                        size = 24.dp
                    )
                    Text(
                        text = topComment.text,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = tokens.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentsLoadingIndicator() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
    }
}

@Composable
private fun CommentsEmptyText() {
    val tokens = LocalAstryx.current
    Text(
        text = "No comments available",
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textSecondary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun CommentsLoadMoreFooter(
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit
) {
    val tokens = LocalAstryx.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoadingMore) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            TextButton(
                onClick = onLoadMore,
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text(
                    text = "Load more comments",
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.info
                )
            }
        }
    }
}

@Composable
internal fun CommentItem(
    comment: Comment,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAstryx.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ChannelAvatar(
            avatarUrl = comment.authorThumbnail.ifBlank { null },
            channelName = comment.author,
            size = 34.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.author,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = comment.displayTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textTertiary
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                color = tokens.textPrimary,
                maxLines = 6
            )
            if (comment.likes > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ThumbUp,
                        contentDescription = null,
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = comment.likes.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = tokens.textSecondary
                    )
                }
            }
        }
    }
}

/**
 * Always-works fallback player: the official YouTube embed iframe rendered in a WebView.
 */
@Composable
fun YouTubeIframePlayer(
    videoId: String,
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit = {}
) {
    val embedUrl = remember(videoId) {
        "https://www.youtube.com/embed/$videoId?autoplay=1&playsinline=1"
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                webChromeClient = WebChromeClient()
                setOnKeyListener { _, keyCode, _ ->
                    if (keyCode == android.view.KeyEvent.KEYCODE_BACK) {
                        if (canGoBack()) {
                            goBack()
                        } else {
                            onBackClick()
                        }
                        true
                    } else false
                }
                loadUrl(embedUrl)
            }
        },
        modifier = modifier
    )
}
