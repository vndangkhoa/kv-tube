package com.kvtube.android.ui.screens.history

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.kvtube.android.data.model.VideoData
import com.kvtube.android.ui.adaptive.LocalWidthClass
import com.kvtube.android.ui.components.AppleEmptyState
import com.kvtube.android.ui.components.AppleGroupedCard
import com.kvtube.android.ui.components.AppleInsetDivider
import com.kvtube.android.ui.components.ApplePreviewThumbnailArt
import com.kvtube.android.ui.components.CenteredContent
import com.kvtube.android.ui.components.DurationBadge
import com.kvtube.android.ui.components.rememberRowGridCells
import com.kvtube.android.ui.navigation.Screen
import com.kvtube.android.ui.theme.AstryxRadius
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.LocalGlassChromeInsets
import com.kvtube.android.ui.theme.appleHoverFocus

@Composable
fun HistoryScreen(
    navController: NavController,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val history by viewModel.history.collectAsState()
    HistoryScreenContent(
        history = history,
        onVideoClick = { id -> navController.navigate(Screen.Watch.createRoute(id)) },
        onRemove = { id -> viewModel.remove(id) },
        onClearAll = { viewModel.clearAll() }
    )
}

@Composable
fun HistoryScreenContent(
    history: List<VideoData>,
    onVideoClick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val chromeInsets = LocalGlassChromeInsets.current
    val tokens = LocalAstryx.current
    val isCompact = LocalWidthClass.current.isCompact
    var showClearDialog by remember { mutableStateOf(false) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = tokens.backgroundCard,
            titleContentColor = tokens.textPrimary,
            textContentColor = tokens.textSecondary,
            title = {
                Text(
                    text = "Clear watch history?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    text = "This removes all ${history.size} watched video entries from this device.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAll()
                    }
                ) {
                    Text(
                        text = "Clear All",
                        color = tokens.error,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(
                        text = "Cancel",
                        color = tokens.textPrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }

    CenteredContent {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = chromeInsets.calculateTopPadding())
        ) {
            if (history.isEmpty()) {
                AppleEmptyState(
                    icon = Icons.Default.History,
                    title = "No watch history yet",
                    subtitle = "Videos you watch will show up here for easy resuming.",
                    modifier = Modifier.padding(bottom = chromeInsets.calculateBottomPadding())
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${history.size} watched video${if (history.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = tokens.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.heightIn(min = 44.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = null,
                            tint = tokens.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Clear all",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.error
                        )
                    }
                }

                LazyVerticalGrid(
                    columns = rememberRowGridCells(),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = if (isCompact) 0.dp else 16.dp,
                        end = if (isCompact) 0.dp else 16.dp,
                        top = 6.dp,
                        bottom = chromeInsets.calculateBottomPadding() + 16.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isCompact) 0.dp else 10.dp)
                ) {
                    items(history, key = { it.id }) { video ->
                        if (isCompact) {
                            Column {
                                HistoryRow(
                                    video = video,
                                    onClick = { onVideoClick(video.id) },
                                    onRemove = { onRemove(video.id) },
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                )
                                AppleInsetDivider(startIndent = 168.dp)
                            }
                        } else {
                            AppleGroupedCard(
                                shape = RoundedCornerShape(AstryxRadius.container),
                                onClick = { onVideoClick(video.id) }
                            ) {
                                HistoryRow(
                                    video = video,
                                    onClick = { onVideoClick(video.id) },
                                    onRemove = { onRemove(video.id) },
                                    modifier = Modifier.padding(12.dp)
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
private fun HistoryRow(
    video: VideoData,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAstryx.current
    val thumbShape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .then(modifier),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(142.dp)
                .aspectRatio(16f / 9f)
                .clip(thumbShape)
                .background(tokens.backgroundCard)
                .border(0.5.dp, tokens.border, thumbShape)
        ) {
            if (LocalInspectionMode.current) {
                ApplePreviewThumbnailArt(
                    seed = video.id.ifBlank { video.title },
                    modifier = Modifier.fillMaxSize(),
                    showPlayMark = false
                )
            } else {
                AsyncImage(
                    model = video.displayThumbnail,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (video.duration.isNotBlank()) {
                DurationBadge(
                    duration = video.duration,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title.ifBlank { "Untitled" },
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 19.sp
                ),
                color = tokens.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (video.displayChannelTitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = video.displayChannelTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            watchedAtLabel(video.watchedAt)?.let { label ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textTertiary
                )
            }
        }

        IconButton(
            onClick = onRemove,
            modifier = Modifier
                .size(44.dp)
                .appleHoverFocus(CircleShape)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Remove from history",
                tint = tokens.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** Formats the stored epoch-millis string as a relative "x hours ago" label. */
private fun watchedAtLabel(watchedAt: String): String? {
    val millis = watchedAt.toLongOrNull() ?: return null
    val now = System.currentTimeMillis()
    if (now - millis < 60_000L) return "Just now"
    return DateUtils.getRelativeTimeSpanString(
        millis,
        now,
        DateUtils.MINUTE_IN_MILLIS
    ).toString()
}
