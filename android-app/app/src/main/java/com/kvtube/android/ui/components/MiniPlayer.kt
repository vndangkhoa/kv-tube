package com.kvtube.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.kvtube.android.player.NowPlaying
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.adaptive.WidthClass
import com.kvtube.android.ui.theme.LiquidGlassVariant
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.LocalIsDarkGlassTheme
import com.kvtube.android.ui.theme.YTBrandRed
import com.kvtube.android.ui.theme.appleHoverFocus
import com.kvtube.android.ui.theme.liquidGlassFloating
import kotlinx.coroutines.delay

/**
 * Compact floating Liquid Glass bar shown above the bottom navigation tab bar
 * while a video plays in the background (never hiding the tab bar).
 */
@Composable
fun MiniPlayer(
    nowPlaying: NowPlaying,
    player: Player?,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    previewProgress: Float = 0.35f,
    previewIsPlaying: Boolean = true
) {
    var isPlaying by remember(player, previewIsPlaying) {
        mutableStateOf(player?.isPlaying ?: previewIsPlaying)
    }
    var progress by remember(player, previewProgress) {
        val initial = if (player != null) {
            val dur = player.duration.coerceAtLeast(1L)
            (player.currentPosition.toFloat() / dur).coerceIn(0f, 1f)
        } else {
            previewProgress
        }
        mutableFloatStateOf(initial)
    }

    if (player != null) {
        DisposableEffect(player) {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }
            }
            player.addListener(listener)
            onDispose { player.removeListener(listener) }
        }

        LaunchedEffect(player, isPlaying) {
            val dur = player.duration.coerceAtLeast(1L)
            progress = (player.currentPosition.toFloat() / dur).coerceIn(0f, 1f)
            while (isPlaying) {
                delay(500)
                val d = player.duration.coerceAtLeast(1L)
                progress = (player.currentPosition.toFloat() / d).coerceIn(0f, 1f)
            }
        }
    }

    MiniPlayerContent(
        nowPlaying = nowPlaying,
        isPlaying = isPlaying,
        progress = progress,
        onTogglePlay = {
            if (player != null) {
                if (isPlaying) player.pause() else player.play()
            } else {
                isPlaying = !isPlaying
            }
        },
        onOpen = onOpen,
        onClose = onClose,
        modifier = modifier
    )
}

@Composable
fun MiniPlayerContent(
    nowPlaying: NowPlaying,
    isPlaying: Boolean,
    progress: Float,
    onTogglePlay: () -> Unit,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAstryx.current
    val cardShape = RoundedCornerShape(20.dp)
    val thumbShape = RoundedCornerShape(10.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .liquidGlassFloating(shape = cardShape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clickable { onOpen() }
                .padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(78.dp)
                    .aspectRatio(16f / 9f)
                    .clip(thumbShape)
                    .background(Color.Black)
                    .border(0.5.dp, tokens.border, thumbShape)
            ) {
                if (LocalInspectionMode.current) {
                    ApplePreviewThumbnailArt(
                        seed = nowPlaying.videoId.ifBlank { nowPlaying.title },
                        modifier = Modifier.fillMaxSize(),
                        showPlayMark = false
                    )
                } else {
                    AsyncImage(
                        model = nowPlaying.thumbnail.ifBlank {
                            com.kvtube.android.data.local.ThumbnailRouter.video(nowPlaying.videoId)
                        },
                        contentDescription = nowPlaying.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = nowPlaying.title.ifBlank { "Now playing" },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (nowPlaying.channelTitle.isNotBlank()) {
                    Text(
                        text = nowPlaying.channelTitle,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .size(44.dp)
                    .appleHoverFocus(CircleShape)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(44.dp)
                    .appleHoverFocus(CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close player",
                    tint = tokens.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Flush Crimson Cinema playback track inside the bottom edge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(tokens.border)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(YTBrandRed)
            )
        }
    }
}

/**
 * Floating 16:9 Liquid Glass picture-in-picture card used on Foldable, Tablet,
 * and Desktop windows, anchored at bottom-end.
 */
@Composable
fun FloatingMiniPlayer(
    nowPlaying: NowPlaying,
    player: Player?,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    previewProgress: Float = 0.42f,
    previewIsPlaying: Boolean = true
) {
    var isPlaying by remember(player, previewIsPlaying) {
        mutableStateOf(player?.isPlaying ?: previewIsPlaying)
    }
    var progress by remember(player, previewProgress) {
        val initial = if (player != null) {
            val dur = player.duration.coerceAtLeast(1L)
            (player.currentPosition.toFloat() / dur).coerceIn(0f, 1f)
        } else {
            previewProgress
        }
        mutableFloatStateOf(initial)
    }

    if (player != null) {
        DisposableEffect(player) {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }
            }
            player.addListener(listener)
            onDispose { player.removeListener(listener) }
        }

        LaunchedEffect(player, isPlaying) {
            val dur = player.duration.coerceAtLeast(1L)
            progress = (player.currentPosition.toFloat() / dur).coerceIn(0f, 1f)
            while (isPlaying) {
                delay(500)
                val d = player.duration.coerceAtLeast(1L)
                progress = (player.currentPosition.toFloat() / d).coerceIn(0f, 1f)
            }
        }
    }

    val windowState = LocalWindowState.current
    val cardWidth = when {
        windowState.isDesktop -> 368.dp
        windowState.widthClass == WidthClass.Expanded -> 348.dp
        else -> 312.dp
    }
    val cardShape = RoundedCornerShape(18.dp)
    val isDarkGlass = LocalIsDarkGlassTheme.current
    val tokens = LocalAstryx.current

    Column(
        modifier = modifier
            .width(cardWidth)
            .clip(cardShape)
            .liquidGlassFloating(shape = cardShape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
                .clickable { onOpen() }
        ) {
            if (LocalInspectionMode.current || player == null) {
                ApplePreviewThumbnailArt(
                    seed = nowPlaying.videoId.ifBlank { nowPlaying.title },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AsyncImage(
                    model = nowPlaying.thumbnail.ifBlank {
                        com.kvtube.android.data.local.ThumbnailRouter.video(nowPlaying.videoId)
                    },
                    contentDescription = nowPlaying.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            setKeepContentOnPlayerReset(true)
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setShowNextButton(false)
                            setShowPreviousButton(false)
                        }
                    },
                    update = { view ->
                        if (view.player !== player) {
                            view.player = player
                        }
                    },
                    onRelease = { view -> view.player = null },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.56f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpen,
                    modifier = Modifier
                        .size(36.dp)
                        .liquidGlassFloating(
                            shape = CircleShape,
                            variant = LiquidGlassVariant.Clear,
                            enableRefraction = false
                        )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fullscreen,
                        contentDescription = "Expand player",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(36.dp)
                        .liquidGlassFloating(
                            shape = CircleShape,
                            variant = LiquidGlassVariant.Clear,
                            enableRefraction = false
                        )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close player",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(tokens.border)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(YTBrandRed)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpen() }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = nowPlaying.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (nowPlaying.channelTitle.isNotBlank()) {
                    Text(
                        text = nowPlaying.channelTitle,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = {
                    if (player != null) {
                        if (isPlaying) player.pause() else player.play()
                    } else {
                        isPlaying = !isPlaying
                    }
                },
                modifier = Modifier
                    .size(44.dp)
                    .appleHoverFocus(CircleShape)
                    .background(
                        if (isDarkGlass) Color.White.copy(alpha = 0.14f)
                        else Color.Black.copy(alpha = 0.08f),
                        CircleShape
                    )
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
