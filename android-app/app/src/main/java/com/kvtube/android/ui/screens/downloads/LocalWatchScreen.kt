package com.kvtube.android.ui.screens.downloads

import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.navigation.NavController
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.components.AppleEmptyState
import com.kvtube.android.ui.components.AppleGroupedCard
import com.kvtube.android.ui.components.LoadingSpinner
import com.kvtube.android.ui.components.MaxReadableWidthDp
import com.kvtube.android.ui.theme.AstryxRadius
import com.kvtube.android.ui.theme.LiquidGlassVariant
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.liquidGlassFloating
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun LocalWatchScreen(
    videoId: String,
    navController: NavController,
    viewModel: LocalWatchViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val tokens = LocalAstryx.current

    LaunchedEffect(videoId) {
        viewModel.loadVideo(videoId)
    }

    if (uiState.isLoading) {
        LoadingSpinner(fullScreen = true, text = "Loading offline video…")
        return
    }

    val video = uiState.video
    if (video == null) {
        AppleEmptyState(
            icon = Icons.Outlined.VideoLibrary,
            title = "Video not found",
            subtitle = "This downloaded file may have been removed.",
            primaryActionLabel = "Go Back",
            onPrimaryAction = { navController.popBackStack() }
        )
        return
    }

    var isFullscreen by remember { mutableStateOf(false) }
    val isWideWindow = LocalWindowState.current.isWide

    LaunchedEffect(isFullscreen, isWideWindow) {
        @Suppress("DEPRECATION")
        (context as? android.app.Activity)?.requestedOrientation = if (isFullscreen && !isWideWindow)
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.backgroundBody)
            .then(if (isFullscreen) Modifier else Modifier.navigationBarsPadding()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!isFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .statusBarsPadding()
            )
        }
        val videoUri = video.contentUri?.let { Uri.parse(it) }
            ?: Uri.fromFile(File(video.filePath))

        val playerShape = if (isWideWindow && !isFullscreen) RoundedCornerShape(16.dp) else RoundedCornerShape(0.dp)
        Box(
            modifier = Modifier
                .then(
                    if (isWideWindow && !isFullscreen) {
                        Modifier
                            .padding(horizontal = 24.dp, vertical = 16.dp)
                            .widthIn(max = 960.dp)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                )
                .clip(playerShape)
                .then(
                    if (isWideWindow && !isFullscreen) Modifier.border(0.5.dp, tokens.border, playerShape)
                    else Modifier
                )
        ) {
            LocalExoPlayerView(
                videoUri = videoUri,
                isFullscreen = isFullscreen,
                onFullscreenToggle = { isFullscreen = !isFullscreen },
                onBackClick = { navController.popBackStack() },
                onShareClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "video/*"
                        putExtra(Intent.EXTRA_SUBJECT, video.title)
                        putExtra(Intent.EXTRA_STREAM, videoUri)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share video"))
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (!isFullscreen) {
            AppleGroupedCard(
                modifier = Modifier
                    .widthIn(max = MaxReadableWidthDp.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                shape = RoundedCornerShape(AstryxRadius.card)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary,
                        maxLines = 2
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = video.channelTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = tokens.backgroundElevated
                        ) {
                            Text(
                                text = video.quality.ifBlank { "HD" },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = tokens.textPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = formatFileSize(video.fileSize),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = tokens.textSecondary
                        )
                        if (video.duration.isNotBlank()) {
                            Text(
                                text = "• ${video.duration}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalExoPlayerView(
    videoUri: Uri,
    isFullscreen: Boolean,
    onFullscreenToggle: () -> Unit,
    onBackClick: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            prepare()
            playWhenReady = true
        }
    }

    var showControls by remember { mutableStateOf(true) }

    LaunchedEffect(showControls) {
        if (showControls) {
            delay(4000)
            showControls = false
        }
    }

    var isPlaying by remember(exoPlayer) {
        mutableStateOf(exoPlayer.isPlaying || exoPlayer.playWhenReady)
    }

    DisposableEffect(exoPlayer) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isPlaying = exoPlayer.isPlaying ||
                    (playbackState == androidx.media3.common.Player.STATE_BUFFERING && exoPlayer.playWhenReady)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isFullscreen) Modifier.fillMaxSize() else Modifier.aspectRatio(16f / 9f))
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    keepScreenOn = isPlaying
                }
            },
            update = { view ->
                view.player = exoPlayer
                view.keepScreenOn = isPlaying
            },
            onRelease = { view ->
                view.keepScreenOn = false
                view.player = null
            },
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier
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
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = onShareClick,
                modifier = Modifier
                    .size(44.dp)
                    .liquidGlassFloating(
                        shape = CircleShape,
                        variant = LiquidGlassVariant.Clear,
                        enableRefraction = false
                    )
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Share",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        bytes < 1024 * 1024 * 1024 -> String.format("%.1f MB", bytes / (1024f * 1024f))
        else -> String.format("%.1f GB", bytes / (1024f * 1024f * 1024f))
    }
}
