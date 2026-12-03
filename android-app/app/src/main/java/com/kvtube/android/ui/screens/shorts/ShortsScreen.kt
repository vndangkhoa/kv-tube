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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import com.kvtube.android.ui.screens.watch.CommentItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.kvtube.android.ui.components.ChannelAvatar
import com.kvtube.android.ui.navigation.Screen
import com.kvtube.android.ui.navigation.TabReselect
import com.kvtube.android.ui.theme.LocalGlassChromeInsets
import com.kvtube.android.ui.theme.YTBrandRed
import com.kvtube.android.ui.theme.liquidGlassBorder
import kotlinx.coroutines.launch
import com.kvtube.android.ui.adaptive.LocalWidthClass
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortsScreen(
    navController: NavController,
    onOpenSearch: () -> Unit = {},
    viewModel: ShortsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val commentsState by viewModel.commentsState.collectAsState()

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
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "No Shorts available",
                    color = Color.White,
                    fontSize = 16.sp
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = YTBrandRed,
                    modifier = Modifier.clickable { viewModel.refresh() }
                ) {
                    Text(
                        text = "Refresh",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { uiState.videos.size })
    var activePageReady by remember { mutableStateOf(false) }

    // Pause any background audio/video when entering the Shorts tab
    LaunchedEffect(Unit) {
        viewModel.onShortsVisible()
    }

    // Re-tapping the Shorts tab jumps back to the first short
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

    // Dismiss comments sheet when user swipes away to another Short
    LaunchedEffect(pagerState.currentPage) {
        if (commentsState.isSheetOpen) {
            viewModel.closeComments()
        }
    }

    // Infinite scroll & prefetching: auto load more when near end, prewarm +2 on gateway
    LaunchedEffect(pagerState.currentPage, uiState.videos.size, activePageReady) {
        if (uiState.videos.isNotEmpty() && pagerState.currentPage >= uiState.videos.size - 3) {
            viewModel.loadMoreShorts()
        }
        val cur = pagerState.currentPage
        if (activePageReady) {
            if (cur + 1 < uiState.videos.size) {
                viewModel.prefetchStream(uiState.videos[cur + 1].id)
            }
            if (cur + 2 < uiState.videos.size) {
                viewModel.prewarmShortOnServer(uiState.videos[cur + 2].id)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // On wide windows keep a centred 9:16-style column with black side areas
        // instead of stretching the vertical pager across the whole window.
        val shortsColumnModifier = if (LocalWidthClass.current.isWide) {
            Modifier.align(Alignment.Center).widthIn(max = 480.dp).fillMaxSize()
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
                onDirectFailed = { viewModel.markDirectFailed(video.id) },
                onGetStream = { viewModel.getStream(video.id) },
                onCommentsClick = { viewModel.openComments(video.id) },
                onChannelClick = { channelId ->
                    navController.navigate(Screen.Channel.createRoute(channelId))
                }
            )
        }

        // Chromeless top bar: only a floating search button over the video
        IconButton(
            onClick = onOpenSearch,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .size(40.dp)
                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                .liquidGlassBorder(shape = CircleShape, strokeWidth = 1.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "Search",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
        }

        // Shorts comments bottom sheet
        if (commentsState.isSheetOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
            ModalBottomSheet(
                onDismissRequest = { viewModel.closeComments() },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.7f)
                        .padding(bottom = 16.dp)
                ) {
                    // Sheet Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val countText = commentsState.commentsCount?.let { " ($it)" }
                            ?: if (commentsState.comments.isNotEmpty()) " (${commentsState.comments.size})" else ""
                        Text(
                            text = "Comments$countText",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = { viewModel.closeComments() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    if (commentsState.isLoading && commentsState.comments.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = YTBrandRed, modifier = Modifier.size(32.dp))
                        }
                    } else if (commentsState.error != null && commentsState.comments.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = commentsState.error ?: "Failed to load comments",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = YTBrandRed,
                                    modifier = Modifier.clickable {
                                        commentsState.videoId?.let { viewModel.openComments(it) }
                                    }
                                ) {
                                    Text(
                                        text = "Retry",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    } else if (commentsState.comments.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No comments yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            items(commentsState.comments, key = { it.id.ifEmpty { it.hashCode().toString() } }) { comment ->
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
                                            TextButton(onClick = { viewModel.loadMoreComments() }) {
                                                Text(
                                                    text = "Load more comments",
                                                    color = MaterialTheme.colorScheme.primary,
                                                    style = MaterialTheme.typography.bodySmall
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

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun ShortVideoItem(
    video: VideoData,
    isCurrentPage: Boolean,
    isPreload: Boolean = false,
    onFirstFrameRendered: () -> Unit = {},
    onDirectFailed: () -> Unit = {},
    onGetStream: suspend () -> ExtractedStream,
    onCommentsClick: () -> Unit,
    onChannelClick: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var isLiked by remember { mutableStateOf(false) }
    var isDisliked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var showPauseIcon by remember { mutableStateOf(false) }
    var isVideoReady by remember { mutableStateOf(false) }
    var isPlaybackFailed by remember { mutableStateOf(false) }
    var isStreamResolving by remember { mutableStateOf(false) }
    var retryTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var preparedVideoId by remember { mutableStateOf<String?>(null) }
    var triedFallback by remember { mutableStateOf(false) }

    // Heart animation on double tap
    var showHeartAnim by remember { mutableStateOf(false) }
    val heartScale = remember { Animatable(0f) }

    // Rotating sound disc transition
    val infiniteTransition = rememberInfiniteTransition(label = "discRotation")
    val discRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "discAngle"
    )

    val mediaDataSourceFactory = remember(context) { ShortsMediaCache.dataSourceFactory(context) }

    val exoPlayer = remember {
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

    // Reveal video seamlessly only when first frame is decoded & rendered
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
                    onFirstFrameRendered()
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

    // Lifecycle observer: pause playback when backgrounded, resume when active
    DisposableEffect(lifecycleOwner, isCurrentPage) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    exoPlayer.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (isCurrentPage && isPlaying) {
                        exoPlayer.play()
                    }
                }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        if (isPlaying) {
                            exoPlayer.pause()
                            isPlaying = false
                        } else {
                            exoPlayer.play()
                            isPlaying = true
                        }
                        showPauseIcon = true
                        scope.launch {
                            kotlinx.coroutines.delay(1000)
                            showPauseIcon = false
                        }
                    },
                    onDoubleTap = {
                        isLiked = true
                        isDisliked = false
                        showHeartAnim = true
                        scope.launch {
                            heartScale.snapTo(0.4f)
                            heartScale.animateTo(1.4f, animationSpec = tween(300))
                            heartScale.animateTo(1.0f, animationSpec = tween(150))
                            kotlinx.coroutines.delay(400)
                            showHeartAnim = false
                        }
                    }
                )
            }
    ) {
        // Fallback poster image while stream loads
        if (!isVideoReady) {
            AsyncImage(
                model = video.displayThumbnail,
                contentDescription = video.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        // ExoPlayer Surface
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

        // Gradient Overlay (subtle top protection + dark bottom for text readability)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.35f),
                        0.16f to Color.Transparent,
                        0.58f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.88f)
                    )
                )
        )

        // Loading indicator while resolving stream
        if (isStreamResolving && !isVideoReady && !isPlaybackFailed) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = YTBrandRed, modifier = Modifier.size(44.dp))
            }
        }

        // Retry indicator on failure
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
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = YTBrandRed,
                        modifier = Modifier.clickable { retryTrigger++ }
                    ) {
                        Text(
                            text = "Tap to Retry",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Play/Pause momentary icon indicator
        AnimatedVisibility(
            visible = showPauseIcon,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.6f),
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

        // Double tap Heart indicator
        if (showHeartAnim) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = "Liked",
                tint = YTBrandRed,
                modifier = Modifier
                    .size(100.dp)
                    .align(Alignment.Center)
                    .scale(heartScale.value)
            )
        }

        val chromeInsets = LocalGlassChromeInsets.current

        // Right Action Bar (YouTube Shorts style)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 20.dp + chromeInsets.calculateBottomPadding()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Like
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = {
                        isLiked = !isLiked
                        if (isLiked) isDisliked = false
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                        contentDescription = "Like",
                        tint = if (isLiked) YTBrandRed else Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isLiked) "Liked" else "Like",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Dislike
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = {
                        isDisliked = !isDisliked
                        if (isDisliked) isLiked = false
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (isDisliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                        contentDescription = "Dislike",
                        tint = if (isDisliked) YTBrandRed else Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Dislike",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Comments
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onCommentsClick,
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Comment,
                        contentDescription = "Comments",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Comments",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Share
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, video.title)
                            putExtra(Intent.EXTRA_TEXT, "https://youtube.com/shorts/${video.id}")
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Short"))
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Share",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Rotating sound disc
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .rotate(discRotation)
            ) {
                AsyncImage(
                    model = video.displayThumbnail,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }

        // Bottom Left Info Overlay
        val cleanAuthor = video.displayChannelTitle.trim().replace(Regex("\\s+"), " ")
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(start = 16.dp, bottom = 20.dp + chromeInsets.calculateBottomPadding())
        ) {
            // Channel Info Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { onChannelClick(video.displayChannelId) }
            ) {
                ChannelAvatar(
                    avatarUrl = video.channelThumbnail.ifBlank { null },
                    channelName = cleanAuthor,
                    size = 32.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "@$cleanAuthor",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp))
                ) {
                    Text(
                        text = "Subscribe",
                        color = Color.Black,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Video Title
            Text(
                text = video.title,
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Sound Track Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "$cleanAuthor • Original audio",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
