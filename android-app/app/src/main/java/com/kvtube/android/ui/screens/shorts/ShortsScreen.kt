package com.kvtube.android.ui.screens.shorts

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.kvtube.android.data.model.ExtractedStream
import com.kvtube.android.data.model.VideoData
import com.kvtube.android.data.net.KvHttp
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.adaptive.WidthClass
import com.kvtube.android.ui.components.AppleEmptyState
import com.kvtube.android.ui.components.ApplePreviewThumbnailArt
import com.kvtube.android.ui.components.AppleSheetHeader
import com.kvtube.android.ui.components.ChannelAvatar
import com.kvtube.android.ui.components.appleModalWidthModifier
import com.kvtube.android.ui.navigation.Screen
import com.kvtube.android.ui.navigation.TabReselect
import com.kvtube.android.ui.screens.watch.CommentItem
import com.kvtube.android.ui.theme.LiquidGlassVariant
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.LocalGlassChromeInsets
import com.kvtube.android.ui.theme.LocalReduceMotion
import com.kvtube.android.ui.theme.YTBrandRed
import com.kvtube.android.ui.theme.appleHoverFocus
import com.kvtube.android.ui.theme.liquidGlassFloating
import kotlinx.coroutines.launch
import java.io.File

private const val SHORTS_CACHE_BYTES = 40L * 1024L * 1024L
private const val SHORTS_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

@androidx.annotation.OptIn(UnstableApi::class)
private object ShortsMediaCache {
    @Volatile
    private var cache: SimpleCache? = null

    fun dataSourceFactory(context: android.content.Context): DataSource.Factory {
        val appCtx = context.applicationContext
        val simpleCache = cache ?: synchronized(this) {
            cache ?: SimpleCache(
                File(appCtx.cacheDir, "shorts_media_cache"),
                LeastRecentlyUsedCacheEvictor(SHORTS_CACHE_BYTES),
                StandaloneDatabaseProvider(appCtx)
            ).also { cache = it }
        }
        val upstream = OkHttpDataSource.Factory(KvHttp.client)
            .setUserAgent(SHORTS_USER_AGENT)
        return CacheDataSource.Factory()
            .setCache(simpleCache)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }
}

@Composable
fun ShortsScreen(
    navController: NavController,
    onOpenSearch: () -> Unit = {},
    viewModel: ShortsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val commentsState by viewModel.commentsState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.onShortsVisible()
    }

    ShortsScreenContent(
        uiState = uiState,
        commentsState = commentsState,
        onOpenSearch = onOpenSearch,
        onRefresh = { viewModel.refresh() },
        onLoadMore = { viewModel.loadMoreShorts() },
        onPrefetch = { id -> viewModel.prefetchStream(id) },
        onPrewarm = { id -> viewModel.prewarmShortOnServer(id) },
        onDirectFailed = { id -> viewModel.markDirectFailed(id) },
        onGetStream = { id -> viewModel.getStream(id) },
        onOpenComments = { id -> viewModel.openComments(id) },
        onCloseComments = { viewModel.closeComments() },
        onLoadMoreComments = { viewModel.loadMoreComments() },
        onChannelClick = { channelId -> navController.navigate(Screen.Channel.createRoute(channelId)) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortsScreenContent(
    uiState: ShortsUiState,
    commentsState: ShortsCommentsState,
    onOpenSearch: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onLoadMore: () -> Unit = {},
    onPrefetch: (String) -> Unit = {},
    onPrewarm: (String) -> Unit = {},
    onDirectFailed: (String) -> Unit = {},
    onGetStream: suspend (String) -> ExtractedStream = { ExtractedStream("") },
    onOpenComments: (String) -> Unit = {},
    onCloseComments: () -> Unit = {},
    onLoadMoreComments: () -> Unit = {},
    onChannelClick: (String) -> Unit = {},
    previewPosterOnly: Boolean = LocalInspectionMode.current
) {
    val tokens = LocalAstryx.current
    val windowState = LocalWindowState.current
    val chromeInsets = LocalGlassChromeInsets.current
    val scope = rememberCoroutineScope()
    val isWideTheater = windowState.widthClass == WidthClass.Expanded

    if (uiState.isLoading && uiState.videos.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = YTBrandRed)
        }
        return
    }

    if (uiState.videos.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AppleEmptyState(
                icon = Icons.Outlined.VideoLibrary,
                title = "No Shorts available",
                subtitle = "Pull to refresh or check your server connection.",
                primaryActionLabel = "Refresh",
                onPrimaryAction = onRefresh
            )
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { uiState.videos.size })
    var activePageReady by remember { mutableStateOf(false) }

    if (!previewPosterOnly) {
        LaunchedEffect(Unit) {
            TabReselect.events.collect { route ->
                if (route == Screen.Shorts.route) pagerState.scrollToPage(0)
            }
        }

        // Gate adjacent page pre-buffering behind the active Short's first frame (1s cap)
        LaunchedEffect(pagerState.currentPage) {
            activePageReady = false
            kotlinx.coroutines.delay(1_000L)
            activePageReady = true
        }

        LaunchedEffect(pagerState.currentPage) {
            if (commentsState.isSheetOpen) {
                onCloseComments()
            }
        }

        // Infinite scroll & prefetching: auto load more when near end, prewarm +2 on gateway
        LaunchedEffect(pagerState.currentPage, uiState.videos.size, activePageReady) {
            if (uiState.videos.isNotEmpty() && pagerState.currentPage >= uiState.videos.size - 3) {
                onLoadMore()
            }
            val cur = pagerState.currentPage
            if (activePageReady) {
                if (cur + 1 < uiState.videos.size) onPrefetch(uiState.videos[cur + 1].id)
                if (cur + 2 < uiState.videos.size) onPrewarm(uiState.videos[cur + 2].id)
            }
        }
    }

    var externalActionState by remember { mutableStateOf(Pair(false, false)) } // liked, disliked

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isWideTheater) tokens.backgroundBody else Color.Black)
    ) {
        if (isWideTheater) {
            // Tablet & Desktop Cinema Theater Frame: centered 9:16 rounded video + Clear Liquid Glass action rail outside frame
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = chromeInsets.calculateTopPadding() + 10.dp,
                        bottom = 24.dp,
                        start = 24.dp,
                        end = 24.dp
                    )
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                val frameHeight = maxHeight.coerceAtMost(760.dp)
                val frameWidth = (frameHeight * 9f / 16f).coerceAtMost(maxWidth - 108.dp)
                val currentVideo = uiState.videos[pagerState.currentPage.coerceIn(0, uiState.videos.lastIndex)]
                val context = LocalContext.current

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    val frameShape = RoundedCornerShape(24.dp)
                    Box(
                        modifier = Modifier
                            .width(frameWidth)
                            .height(frameHeight)
                            .clip(frameShape)
                            .background(Color.Black)
                            .border(0.5.dp, tokens.border, frameShape)
                    ) {
                        VerticalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            val video = uiState.videos[page]
                            val isCurrentPage = pagerState.currentPage == page
                            val isPreload = page == pagerState.currentPage + 1 && activePageReady
                            ShortVideoItem(
                                video = video,
                                isCurrentPage = isCurrentPage,
                                isPreload = isPreload,
                                onFirstFrameRendered = {
                                    if (page == pagerState.currentPage) {
                                        activePageReady = true
                                    }
                                },
                                onDirectFailed = { onDirectFailed(video.id) },
                                previewPosterOnly = previewPosterOnly,
                                showInlineActionRail = false,
                                externalLiked = externalActionState.first,
                                externalDisliked = externalActionState.second,
                                onToggleLike = {
                                    externalActionState = !externalActionState.first to false
                                },
                                onToggleDislike = {
                                    externalActionState = false to !externalActionState.second
                                },
                                onGetStream = { onGetStream(video.id) },
                                onCommentsClick = { onOpenComments(video.id) },
                                onChannelClick = onChannelClick
                            )
                        }
                    }

                    // Detached Desktop / Tablet Side Action Column + Up/Down Navigators
                    Column(
                        modifier = Modifier.height(frameHeight),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Pager arrows for mouse/trackpad ergonomics
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ShortSideActionButton(
                                icon = Icons.Filled.KeyboardArrowUp,
                                label = "Prev",
                                active = false,
                                enabled = pagerState.currentPage > 0,
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                                    }
                                }
                            )
                            ShortSideActionButton(
                                icon = Icons.Filled.KeyboardArrowDown,
                                label = "Next",
                                active = false,
                                enabled = pagerState.currentPage < uiState.videos.lastIndex,
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(
                                            (pagerState.currentPage + 1).coerceAtMost(uiState.videos.lastIndex)
                                        )
                                    }
                                }
                            )
                        }

                        // Engagement stack beside frame
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ShortSideActionButton(
                                icon = if (externalActionState.first) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                label = if (externalActionState.first) "Liked" else "Like",
                                active = externalActionState.first,
                                onClick = { externalActionState = !externalActionState.first to false }
                            )
                            ShortSideActionButton(
                                icon = if (externalActionState.second) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                                label = "Dislike",
                                active = externalActionState.second,
                                onClick = { externalActionState = false to !externalActionState.second }
                            )
                            ShortSideActionButton(
                                icon = Icons.AutoMirrored.Filled.Comment,
                                label = "Comments",
                                active = false,
                                onClick = { onOpenComments(currentVideo.id) }
                            )
                            ShortSideActionButton(
                                icon = Icons.Default.Share,
                                label = "Share",
                                active = false,
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, currentVideo.title)
                                        putExtra(Intent.EXTRA_TEXT, "https://youtube.com/shorts/${currentVideo.id}")
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Short"))
                                }
                            )
                        }
                    }
                }
            }
        } else {
            // Mobile & Foldable vertical immersive pager
            val shortsColumnModifier = if (windowState.isWide) {
                Modifier
                    .align(Alignment.Center)
                    .aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                    .fillMaxHeight()
            } else {
                Modifier.fillMaxSize()
            }

            Box(modifier = shortsColumnModifier) {
                VerticalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val video = uiState.videos[page]
                    val isCurrentPage = pagerState.currentPage == page
                    val isPreload = page == pagerState.currentPage + 1 && activePageReady

                    ShortVideoItem(
                        video = video,
                        isCurrentPage = isCurrentPage,
                        isPreload = isPreload,
                        onFirstFrameRendered = {
                            if (page == pagerState.currentPage) {
                                activePageReady = true
                            }
                        },
                        onDirectFailed = { onDirectFailed(video.id) },
                        previewPosterOnly = previewPosterOnly,
                        showInlineActionRail = true,
                        externalLiked = externalActionState.first,
                        externalDisliked = externalActionState.second,
                        onToggleLike = { externalActionState = !externalActionState.first to false },
                        onToggleDislike = { externalActionState = false to !externalActionState.second },
                        onGetStream = { onGetStream(video.id) },
                        onCommentsClick = { onOpenComments(video.id) },
                        onChannelClick = onChannelClick
                    )
                }

                // Clear Liquid Glass top-right search button on Mobile/Foldable
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .size(46.dp)
                        .liquidGlassFloating(
                            shape = CircleShape,
                            variant = LiquidGlassVariant.Clear,
                            enableRefraction = false
                        )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Search",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        // Shorts Comments Modal Sheet
        if (commentsState.isSheetOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
            ModalBottomSheet(
                onDismissRequest = onCloseComments,
                sheetState = sheetState,
                containerColor = tokens.backgroundCard,
                contentColor = tokens.textPrimary
            ) {
                Column(
                    modifier = appleModalWidthModifier()
                        .fillMaxHeight(0.72f)
                        .padding(bottom = 16.dp)
                ) {
                    val countText = commentsState.commentsCount?.let { " ($it)" }
                        ?: if (commentsState.comments.isNotEmpty()) " (${commentsState.comments.size})" else ""
                    AppleSheetHeader(
                        title = "Comments$countText",
                        onClose = onCloseComments
                    )

                    when {
                        commentsState.isLoading && commentsState.comments.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = YTBrandRed, modifier = Modifier.size(32.dp))
                            }
                        }

                        commentsState.error != null && commentsState.comments.isEmpty() -> {
                            AppleEmptyState(
                                icon = Icons.AutoMirrored.Filled.Comment,
                                title = "Couldn't load comments",
                                subtitle = commentsState.error ?: "Try again in a moment.",
                                primaryActionLabel = "Retry",
                                onPrimaryAction = { commentsState.videoId?.let(onOpenComments) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        commentsState.comments.isEmpty() -> {
                            AppleEmptyState(
                                icon = Icons.AutoMirrored.Filled.Comment,
                                title = "No comments yet",
                                subtitle = "Comments on this Short will appear here.",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                items(
                                    commentsState.comments,
                                    key = { it.id.ifEmpty { it.hashCode().toString() } }
                                ) { comment ->
                                    CommentItem(comment = comment)
                                }

                                if (!commentsState.continuation.isNullOrBlank()) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (commentsState.isLoadingMore) {
                                                CircularProgressIndicator(
                                                    color = YTBrandRed,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            } else {
                                                TextButton(onClick = onLoadMoreComments) {
                                                    Text(
                                                        text = "Load more comments",
                                                        color = tokens.info,
                                                        style = MaterialTheme.typography.labelLarge
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun ShortSideActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val tokens = LocalAstryx.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .appleHoverFocus(CircleShape)
                .clickable(enabled = enabled, onClick = onClick),
            shape = CircleShape,
            color = if (active) tokens.accentCrimsonFill else tokens.backgroundCard,
            border = BorderStroke(0.5.dp, tokens.border)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = when {
                        !enabled -> tokens.textDisabled
                        active -> Color.White
                        else -> tokens.textPrimary
                    },
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) tokens.textSecondary else tokens.textDisabled
        )
    }
}

@Composable
private fun ShortVideoItem(
    video: VideoData,
    isCurrentPage: Boolean,
    isPreload: Boolean = false,
    onFirstFrameRendered: () -> Unit = {},
    onDirectFailed: () -> Unit = {},
    previewPosterOnly: Boolean,
    showInlineActionRail: Boolean,
    externalLiked: Boolean,
    externalDisliked: Boolean,
    onToggleLike: () -> Unit,
    onToggleDislike: () -> Unit,
    onGetStream: suspend () -> ExtractedStream,
    onCommentsClick: () -> Unit,
    onChannelClick: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val reduceMotion = LocalReduceMotion.current

    var isPlaying by remember { mutableStateOf(true) }
    var showPauseIcon by remember { mutableStateOf(false) }
    var isVideoReady by remember { mutableStateOf(false) }
    var isPlaybackFailed by remember { mutableStateOf(false) }
    var isStreamResolving by remember { mutableStateOf(false) }
    var retryTrigger by remember { mutableIntStateOf(0) }
    var preparedVideoId by remember { mutableStateOf<String?>(null) }
    var triedFallback by remember { mutableStateOf(false) }

    var showHeartAnim by remember { mutableStateOf(false) }
    val heartScale = remember { Animatable(0f) }

    val discRotation = if (reduceMotion || previewPosterOnly) {
        0f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "discRotation")
        val anim by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(4000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "discAngle"
        )
        anim
    }

    val mediaDataSourceFactory = remember(context) {
        if (previewPosterOnly) null else ShortsMediaCache.dataSourceFactory(context)
    }

    val exoPlayer = if (!previewPosterOnly && mediaDataSourceFactory != null) {
        remember {
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(
                    androidx.media3.exoplayer.source.DefaultMediaSourceFactory(mediaDataSourceFactory)
                )
                .setLoadControl(
                    DefaultLoadControl.Builder()
                        .setBufferDurationsMs(
                            /* minBufferMs = */ 6_000,
                            /* maxBufferMs = */ 15_000,
                            /* bufferForPlaybackMs = */ 200,
                            /* bufferForPlaybackAfterRebufferMs = */ 500
                        )
                        .setPrioritizeTimeOverSizeThresholds(true)
                        .build()
                )
                .setAudioAttributes(
                    androidx.media3.common.AudioAttributes.Builder()
                        .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                        .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    /* handleAudioFocus = */ true
                )
                .build().apply {
                    repeatMode = Player.REPEAT_MODE_ONE
                }
        }
    } else {
        null
    }

    if (exoPlayer != null && mediaDataSourceFactory != null) {
        DisposableEffect(exoPlayer) {
            val listener = object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    isVideoReady = true
                    isPlaybackFailed = false
                    onFirstFrameRendered()
                }

                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY) {
                        isVideoReady = true
                        isPlaybackFailed = false
                    }
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    android.util.Log.e("ShortsScreen", "Short playback error for ${video.id}: ${error.errorCodeName}", error)
                    if (!triedFallback) {
                        triedFallback = true
                        onDirectFailed()
                        preparedVideoId = null
                        isVideoReady = false
                        isPlaybackFailed = false
                        retryTrigger++
                    } else {
                        isPlaybackFailed = true
                        isStreamResolving = false
                    }
                }
            }
            exoPlayer.addListener(listener)
            onDispose {
                exoPlayer.removeListener(listener)
                exoPlayer.release()
            }
        }

        DisposableEffect(lifecycleOwner, isCurrentPage) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE,
                    Lifecycle.Event.ON_STOP -> exoPlayer.pause()
                    Lifecycle.Event.ON_RESUME -> if (isCurrentPage && isPlaying) exoPlayer.play()
                    else -> {}
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        val shouldPrepare = isCurrentPage || isPreload
        LaunchedEffect(shouldPrepare, retryTrigger, video.id) {
            if (!shouldPrepare) return@LaunchedEffect
            if (preparedVideoId == video.id) return@LaunchedEffect

            isPlaybackFailed = false
            if (isCurrentPage) {
                isVideoReady = false
                isStreamResolving = true
            }
            val stream = onGetStream()
            isStreamResolving = false
            if (stream.videoUrl.isNotBlank()) {
                val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(mediaDataSourceFactory)
                val videoSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(Uri.parse(stream.videoUrl)))
                val mediaSource = if (!stream.audioUrl.isNullOrBlank()) {
                    val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(Uri.parse(stream.audioUrl)))
                    MergingMediaSource(videoSource, audioSource)
                } else {
                    videoSource
                }
                preparedVideoId = video.id
                exoPlayer.volume = if (isCurrentPage) 1f else 0f
                exoPlayer.setMediaSource(mediaSource)
                exoPlayer.prepare()
                exoPlayer.playWhenReady = isCurrentPage
            } else if (isCurrentPage) {
                isPlaybackFailed = true
            }
        }

        LaunchedEffect(isCurrentPage) {
            if (isCurrentPage) {
                isPlaybackFailed = false
                exoPlayer.volume = 1f
                exoPlayer.playWhenReady = true
                exoPlayer.play()
                isPlaying = true
                if (exoPlayer.playbackState == Player.STATE_READY) {
                    isVideoReady = true
                    onFirstFrameRendered()
                }
            } else {
                exoPlayer.pause()
                exoPlayer.playWhenReady = false
                exoPlayer.volume = 0f
                if (!isPreload) {
                    runCatching { exoPlayer.seekTo(0L) }
                    isVideoReady = false
                }
                isStreamResolving = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        exoPlayer?.let { p ->
                            if (isPlaying) {
                                p.pause()
                                isPlaying = false
                            } else {
                                p.play()
                                isPlaying = true
                            }
                            showPauseIcon = true
                            scope.launch {
                                kotlinx.coroutines.delay(900)
                                showPauseIcon = false
                            }
                        }
                    },
                    onDoubleTap = {
                        if (!externalLiked) onToggleLike()
                        showHeartAnim = true
                        scope.launch {
                            heartScale.snapTo(0.4f)
                            heartScale.animateTo(1.35f, animationSpec = tween(280))
                            heartScale.animateTo(1.0f, animationSpec = tween(140))
                            kotlinx.coroutines.delay(350)
                            showHeartAnim = false
                        }
                    }
                )
            }
    ) {
        if (!isVideoReady) {
            if (previewPosterOnly) {
                ApplePreviewThumbnailArt(
                    seed = video.id.ifBlank { video.title },
                    modifier = Modifier.fillMaxSize(),
                    showPlayMark = false
                )
            } else {
                AsyncImage(
                    model = video.displayThumbnail,
                    contentDescription = video.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }

        if (exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        keepScreenOn = isCurrentPage && isPlaying
                    }
                },
                update = { view ->
                    view.keepScreenOn = isCurrentPage && isPlaying
                },
                onRelease = { view ->
                    view.keepScreenOn = false
                    view.player = null
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top & bottom scrim gradient for readable overlay typography
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.32f),
                        0.16f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.88f)
                    )
                )
        )

        if (isStreamResolving && !isVideoReady && !isPlaybackFailed && !previewPosterOnly) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = YTBrandRed, modifier = Modifier.size(44.dp))
            }
        }

        if (isPlaybackFailed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Unable to play video stream",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Surface(
                        shape = CircleShape,
                        color = YTBrandRed,
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .clickable { retryTrigger++ }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Tap to Retry",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showPauseIcon,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.58f),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }
        }

        if (showHeartAnim) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = "Liked",
                tint = YTBrandRed,
                modifier = Modifier
                    .size(96.dp)
                    .align(Alignment.Center)
                    .scale(heartScale.value)
            )
        }

        val chromeInsets = LocalGlassChromeInsets.current
        val bottomOffset = if (showInlineActionRail) 18.dp + chromeInsets.calculateBottomPadding() else 20.dp

        if (showInlineActionRail) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = bottomOffset),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ClearGlassOverlayAction(
                    icon = if (externalLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                    label = if (externalLiked) "Liked" else "Like",
                    tint = if (externalLiked) Color(0xFFFF453A) else Color.White,
                    onClick = onToggleLike
                )
                ClearGlassOverlayAction(
                    icon = if (externalDisliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                    label = "Dislike",
                    tint = if (externalDisliked) Color(0xFFFF453A) else Color.White,
                    onClick = onToggleDislike
                )
                ClearGlassOverlayAction(
                    icon = Icons.AutoMirrored.Filled.Comment,
                    label = "Comments",
                    tint = Color.White,
                    onClick = onCommentsClick
                )
                ClearGlassOverlayAction(
                    icon = Icons.Default.Share,
                    label = "Share",
                    tint = Color.White,
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, video.title)
                            putExtra(Intent.EXTRA_TEXT, "https://youtube.com/shorts/${video.id}")
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Short"))
                    }
                )

                // Sound disc
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .rotate(discRotation)
                ) {
                    if (previewPosterOnly) {
                        ApplePreviewThumbnailArt(
                            seed = "${video.id}_disc",
                            modifier = Modifier.fillMaxSize(),
                            showPlayMark = false
                        )
                    } else {
                        AsyncImage(
                            model = video.displayThumbnail,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }
        }

        // Bottom Left Info Overlay
        val cleanAuthor = video.displayChannelTitle.trim().replace(Regex("\\s+"), " ")
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(if (showInlineActionRail) 0.78f else 0.94f)
                .padding(start = 16.dp, end = 16.dp, bottom = bottomOffset)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { onChannelClick(video.displayChannelId) }
            ) {
                ChannelAvatar(
                    avatarUrl = video.channelThumbnail.ifBlank { null },
                    channelName = cleanAuthor,
                    size = 34.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "@$cleanAuthor",
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    shape = CircleShape,
                    color = Color.White
                ) {
                    Text(
                        text = "Subscribe",
                        color = Color(0xFF0B0B0D),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = video.title,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 19.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.40f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "$cleanAuthor • Original audio",
                    color = Color.White.copy(alpha = 0.92f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ClearGlassOverlayAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .liquidGlassFloating(
                    shape = CircleShape,
                    variant = LiquidGlassVariant.Clear,
                    enableRefraction = false
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(23.dp)
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium)
        )
    }
}
