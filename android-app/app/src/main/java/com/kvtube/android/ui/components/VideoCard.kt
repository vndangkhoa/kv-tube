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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kvtube.android.data.model.VideoData
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.adaptive.WidthClass
import com.kvtube.android.ui.theme.AstryxRadius
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.appleHoverFocus

/** Thumbnail — the URL is already Invidious-proxied upstream (see
 *  VideoData.displayThumbnail); nothing here ever touches Google hosts. */
@Composable
private fun VideoThumb(
    video: VideoData,
    modifier: Modifier
) {
    if (LocalInspectionMode.current) {
        ApplePreviewThumbnailArt(seed = video.id.ifBlank { video.title }, modifier = modifier)
    } else {
        AsyncImage(
            model = video.displayThumbnail,
            contentDescription = video.title,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
fun VideoCard(
    video: VideoData,
    onVideoClick: (String) -> Unit,
    onChannelClick: ((String) -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    showChannelAvatar: Boolean = true,
    showChannelName: Boolean = true,
    compactLayout: Boolean = false,
    modifier: Modifier = Modifier
) {
    val widthClass = LocalWindowState.current.widthClass
    val isWide = widthClass.isWide
    val isExpanded = widthClass == WidthClass.Expanded
    val tokens = LocalAstryx.current
    val thumbShape = RoundedCornerShape(AstryxRadius.container)
    val cardShape = RoundedCornerShape(AstryxRadius.card)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .appleHoverFocus(cardShape)
            .clickable { onVideoClick(video.id) }
            .padding(
                bottom = when {
                    compactLayout -> 6.dp
                    isExpanded -> 10.dp
                    isWide -> 12.dp
                    else -> 16.dp
                }
            )
    ) {
        // 16:9 Thumbnail with LIVE / duration badge overlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(thumbShape)
                .background(tokens.backgroundCard)
                .border(0.5.dp, tokens.border, thumbShape)
        ) {
            VideoThumb(
                video = video,
                modifier = Modifier.fillMaxSize()
            )

            when {
                video.isLive -> LiveBadge(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                )
                video.duration.isNotBlank() -> DurationBadge(
                    duration = video.duration,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isExpanded || compactLayout) 8.dp else 10.dp))

        // Information row: Avatar + Title/Channel/Stats + 44dp More button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isExpanded || compactLayout) 10.dp else 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            if (showChannelAvatar) {
                ChannelAvatar(
                    avatarUrl = video.channelThumbnail.ifBlank { null },
                    channelName = video.displayChannelTitle,
                    size = if (isExpanded || compactLayout) 34.dp else 38.dp,
                    onClick = if (onChannelClick != null) {
                        { onChannelClick(video.displayChannelId) }
                    } else null
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp
                    ),
                    color = tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(3.dp))

                if (showChannelName && video.displayChannelTitle.isNotBlank()) {
                    Text(
                        text = video.displayChannelTitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val showPublished = video.publishedAt.isNotBlank() &&
                    !(video.isLive && video.publishedAt.equals("Just now", ignoreCase = true))
                val statsLine = buildString {
                    if (video.viewCountFormatted.isNotBlank()) {
                        append(video.viewCountFormatted)
                    }
                    if (showPublished) {
                        if (isNotEmpty()) append(" • ")
                        append(video.publishedAt)
                    }
                }
                if (statsLine.isNotEmpty()) {
                    Text(
                        text = statsLine,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = tokens.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (onMoreClick != null) {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More options",
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
