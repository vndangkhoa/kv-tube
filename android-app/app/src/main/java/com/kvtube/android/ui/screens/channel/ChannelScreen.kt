package com.kvtube.android.ui.screens.channel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.components.AppleEmptyState
import com.kvtube.android.ui.components.AppleGroupedCard
import com.kvtube.android.ui.components.ApplePreviewThumbnailArt
import com.kvtube.android.ui.components.AppleSectionHeader
import com.kvtube.android.ui.components.CenteredContent
import com.kvtube.android.ui.components.ChannelAvatar
import com.kvtube.android.ui.components.LoadingSpinner
import com.kvtube.android.ui.components.SubscribeButton
import com.kvtube.android.ui.components.VideoCard
import com.kvtube.android.ui.components.gridHorizontalSpacing
import com.kvtube.android.ui.components.gridVerticalSpacing
import com.kvtube.android.ui.components.rememberVideoGridCells
import com.kvtube.android.ui.navigation.Screen
import com.kvtube.android.ui.theme.AstryxRadius
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.LocalGlassChromeInsets

@Composable
fun ChannelScreen(
    channelId: String,
    navController: NavController,
    viewModel: ChannelViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(channelId) {
        viewModel.loadChannel(channelId)
    }

    ChannelScreenContent(
        uiState = uiState,
        onRetry = { viewModel.loadChannel(channelId) },
        onToggleSubscription = {
            val ch = uiState.channel ?: return@ChannelScreenContent
            viewModel.toggleSubscription(ch.id, ch.title, ch.avatarUrl)
        },
        onVideoClick = { id -> navController.navigate(Screen.Watch.createRoute(id)) }
    )
}

@Composable
fun ChannelScreenContent(
    uiState: ChannelUiState,
    onRetry: () -> Unit,
    onToggleSubscription: () -> Unit,
    onVideoClick: (String) -> Unit
) {
    val chromeInsets = LocalGlassChromeInsets.current
    val tokens = LocalAstryx.current
    val isWide = LocalWindowState.current.isWide

    if (uiState.isLoading) {
        LoadingSpinner(
            fullScreen = true,
            text = "Loading channel & uploads…",
            modifier = Modifier.padding(chromeInsets)
        )
        return
    }

    val channel = uiState.channel
    if (channel == null) {
        AppleEmptyState(
            icon = Icons.Outlined.CloudOff,
            title = "Couldn't load channel",
            subtitle = uiState.error ?: "Check your connection or server and try again.",
            primaryActionLabel = "Retry",
            onPrimaryAction = onRetry,
            modifier = Modifier.padding(chromeInsets)
        )
        return
    }

    val inPreview = LocalInspectionMode.current
    var showBanner by remember(channel.id, inPreview) {
        mutableStateOf(!channel.bannerUrl.isNullOrBlank() || inPreview)
    }
    var descriptionExpanded by remember(channel.id) { mutableStateOf(false) }
    val bannerHeight = if (isWide) 172.dp else 116.dp

    CenteredContent {
        LazyVerticalGrid(
            columns = rememberVideoGridCells(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = chromeInsets.calculateTopPadding() + 8.dp,
                bottom = chromeInsets.calculateBottomPadding() + 16.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(gridHorizontalSpacing()),
            verticalArrangement = Arrangement.spacedBy(gridVerticalSpacing())
        ) {
            if (showBanner) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val bannerShape = RoundedCornerShape(AstryxRadius.card)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(bannerHeight)
                            .clip(bannerShape)
                            .border(0.5.dp, tokens.border, bannerShape)
                    ) {
                        if (LocalInspectionMode.current) {
                            ApplePreviewThumbnailArt(
                                seed = "banner_${channel.id}",
                                modifier = Modifier.fillMaxSize(),
                                showPlayMark = false
                            )
                        } else {
                            AsyncImage(
                                model = channel.bannerUrl,
                                contentDescription = null,
                                onState = { state ->
                                    if (state is AsyncImagePainter.State.Error) {
                                        showBanner = false
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.25f)
                                    )
                                )
                        )
                    }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChannelAvatar(
                        avatarUrl = channel.avatarUrl,
                        channelName = channel.title,
                        size = if (isWide) 68.dp else 56.dp
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = channel.title,
                            style = if (isWide) {
                                MaterialTheme.typography.headlineSmall
                            } else {
                                MaterialTheme.typography.titleLarge
                            },
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val stats = buildString {
                            if (channel.subscriberCount > 0) {
                                val count = channel.subscriberCount
                                val formatted = when {
                                    count >= 1_000_000_000 -> String.format("%.1fB", count / 1_000_000_000f).replace(".0", "")
                                    count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000f).replace(".0", "")
                                    count >= 1_000 -> String.format("%.1fk", count / 1_000f).replace(".0", "")
                                    else -> count.toString()
                                }
                                append("$formatted subscribers")
                            }
                            if (channel.videoCount > 0) {
                                if (isNotEmpty()) append(" · ")
                                append("${channel.videoCount} videos")
                            }
                        }
                        if (stats.isNotBlank()) {
                            Text(
                                text = stats,
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = tokens.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    SubscribeButton(
                        isSubscribed = uiState.isSubscribed,
                        onToggle = onToggleSubscription
                    )
                }
            }

            if (!channel.description.isNullOrBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    AppleGroupedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AstryxRadius.container),
                        onClick = { descriptionExpanded = !descriptionExpanded }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = channel.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary,
                                maxLines = if (descriptionExpanded) 20 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (descriptionExpanded || channel.description.length > 90) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (descriptionExpanded) "Show less" else "More",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.info
                                )
                            }
                        }
                    }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                AppleSectionHeader(
                    title = "Videos",
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (uiState.videos.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AppleEmptyState(
                            icon = Icons.Outlined.VideoLibrary,
                            title = "No videos available",
                            subtitle = "This channel hasn't published videos here yet."
                        )
                    }
                }
            } else {
                items(uiState.videos, key = { it.id }) { video ->
                    VideoCard(
                        video = video,
                        onVideoClick = onVideoClick,
                        showChannelAvatar = false,
                        showChannelName = false
                    )
                }
            }
        }
    }
}
