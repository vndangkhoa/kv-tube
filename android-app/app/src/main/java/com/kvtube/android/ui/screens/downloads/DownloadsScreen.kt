package com.kvtube.android.ui.screens.downloads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.kvtube.android.data.local.DownloadedVideoEntity
import com.kvtube.android.data.model.DownloadProgress
import com.kvtube.android.data.model.DownloadStatus
import com.kvtube.android.data.model.SortCriteria
import com.kvtube.android.ui.components.AppleEmptyState
import com.kvtube.android.ui.components.AppleGroupedCard
import com.kvtube.android.ui.components.AppleIconBadge
import com.kvtube.android.ui.components.ApplePreviewThumbnailArt
import com.kvtube.android.ui.components.AppleSectionHeader
import com.kvtube.android.ui.components.CenteredContent
import com.kvtube.android.ui.components.DurationBadge
import com.kvtube.android.ui.components.LoadingSpinner
import com.kvtube.android.ui.components.SearchBar
import com.kvtube.android.ui.components.rememberRowGridCells
import com.kvtube.android.ui.navigation.Screen
import com.kvtube.android.ui.theme.AstryxRadius
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.LocalGlassChromeInsets
import com.kvtube.android.ui.theme.appleHoverFocus

@Composable
fun DownloadsScreen(
    navController: NavController,
    viewModel: DownloadsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    uiState.videoToDelete?.let { video ->
        val tokens = LocalAstryx.current
        AlertDialog(
            onDismissRequest = { viewModel.dismissDeleteConfirmation() },
            containerColor = tokens.backgroundCard,
            titleContentColor = tokens.textPrimary,
            textContentColor = tokens.textSecondary,
            title = { Text("Delete download", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    "Delete \"${video.title}\"? This video will be removed from your device.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteVideo(video.videoId) }) {
                    Text("Delete", color = tokens.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDeleteConfirmation() }) {
                    Text("Cancel", color = tokens.textPrimary)
                }
            }
        )
    }

    uiState.videoToRename?.let { video ->
        var newName by remember { mutableStateOf(video.title) }
        val tokens = LocalAstryx.current
        AlertDialog(
            onDismissRequest = { viewModel.dismissRenameDialog() },
            containerColor = tokens.backgroundCard,
            titleContentColor = tokens.textPrimary,
            title = { Text("Rename", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Title") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.renameVideo(video.videoId, newName) }) {
                    Text("Save", fontWeight = FontWeight.Bold, color = tokens.info)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissRenameDialog() }) {
                    Text("Cancel", color = tokens.textPrimary)
                }
            }
        )
    }

    DownloadsScreenContent(
        uiState = uiState,
        onSearchQueryChanged = { viewModel.onSearchQueryChanged(it) },
        onSortChanged = { viewModel.onSortChanged(it) },
        onPlay = { video -> navController.navigate(Screen.LocalWatch.createRoute(video.videoId)) },
        onDelete = { video -> viewModel.showDeleteConfirmation(video) },
        onRename = { video -> viewModel.showRenameDialog(video) },
        onCancel = { video -> viewModel.cancelDownload(video.videoId) }
    )
}

@Composable
fun DownloadsScreenContent(
    uiState: DownloadsUiState,
    onSearchQueryChanged: (String) -> Unit,
    onSortChanged: (SortCriteria) -> Unit,
    onPlay: (DownloadedVideoEntity) -> Unit,
    onDelete: (DownloadedVideoEntity) -> Unit,
    onRename: (DownloadedVideoEntity) -> Unit,
    onCancel: (DownloadedVideoEntity) -> Unit
) {
    val chromeInsets = LocalGlassChromeInsets.current
    val tokens = LocalAstryx.current

    CenteredContent(modifier = Modifier.background(tokens.backgroundBody)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = chromeInsets.calculateTopPadding())
        ) {
            val totalBytes = uiState.downloads.sumOf { it.fileSize }
            val activeCount = uiState.activeProgress.values.count {
                it.status != DownloadStatus.COMPLETED &&
                    it.status != DownloadStatus.ERROR &&
                    it.status != DownloadStatus.CANCELLED
            }

            // Storage summary card
            AppleGroupedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(AstryxRadius.card)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        AppleIconBadge(
                            icon = Icons.Outlined.DownloadForOffline,
                            tint = Color.White,
                            containerColor = tokens.success,
                            size = 34.dp,
                            iconSize = 18.dp
                        )
                        Column {
                            Text(
                                text = if (uiState.downloads.isEmpty()) "No downloaded videos yet"
                                else "${uiState.downloads.size} video${if (uiState.downloads.size == 1) "" else "s"} offline",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = if (activeCount > 0) "$activeCount downloading · ${formatFileSize(totalBytes)}"
                                else "Using ${formatFileSize(totalBytes)} on device",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = tokens.textSecondary
                            )
                        }
                    }

                    if (activeCount > 0) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .size(width = 54.dp, height = 5.dp)
                                .clip(CircleShape),
                            color = tokens.accentCrimsonTint,
                            trackColor = tokens.backgroundElevated
                        )
                    }
                }
            }

            SearchBar(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChanged,
                onSearch = {},
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                placeholder = "Search downloads"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppleSectionHeader(
                    title = "Available Offline",
                    trailing = {
                        SortButton(
                            currentSort = uiState.sortCriteria,
                            ascending = uiState.sortAscending,
                            onSortSelected = onSortChanged
                        )
                    }
                )
            }

            when {
                uiState.isLoading -> {
                    LoadingSpinner(
                        fullScreen = true,
                        text = "Loading downloads…",
                        modifier = Modifier.padding(bottom = chromeInsets.calculateBottomPadding())
                    )
                }

                uiState.downloads.isEmpty() -> {
                    AppleEmptyState(
                        icon = Icons.Outlined.DownloadForOffline,
                        title = if (uiState.searchQuery.isNotBlank()) "No matching downloads"
                        else "No downloaded videos",
                        subtitle = "Videos you save for offline viewing will appear here.",
                        modifier = Modifier.padding(bottom = chromeInsets.calculateBottomPadding())
                    )
                }

                else -> {
                    LazyVerticalGrid(
                        columns = rememberRowGridCells(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 6.dp,
                            bottom = chromeInsets.calculateBottomPadding() + 16.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.downloads, key = { it.videoId }) { video ->
                            DownloadListItem(
                                video = video,
                                progress = uiState.activeProgress[video.videoId],
                                onPlay = { onPlay(video) },
                                onDelete = { onDelete(video) },
                                onRename = { onRename(video) },
                                onCancel = { onCancel(video) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadListItem(
    video: DownloadedVideoEntity,
    progress: DownloadProgress? = null,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onCancel: () -> Unit = {}
) {
    val isDownloading = progress != null &&
        progress.status != DownloadStatus.COMPLETED &&
        progress.status != DownloadStatus.ERROR &&
        progress.status != DownloadStatus.CANCELLED

    val tokens = LocalAstryx.current
    var showMenu by remember { mutableStateOf(false) }
    val cardShape = RoundedCornerShape(AstryxRadius.container)
    val thumbShape = RoundedCornerShape(10.dp)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .appleHoverFocus(cardShape)
            .combinedClickable(
                onClick = { if (!isDownloading) onPlay() },
                onLongClick = { if (!isDownloading) onRename() }
            ),
        shape = cardShape,
        color = tokens.backgroundCard,
        border = BorderStroke(0.5.dp, tokens.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .aspectRatio(16f / 9f)
                    .clip(thumbShape)
                    .background(Color.Black)
                    .border(0.5.dp, tokens.border, thumbShape)
            ) {
                if (LocalInspectionMode.current) {
                    ApplePreviewThumbnailArt(
                        seed = video.videoId.ifBlank { video.title },
                        modifier = Modifier.fillMaxSize(),
                        showPlayMark = false
                    )
                } else {
                    val thumbUrl = when {
                        video.thumbnail.startsWith("http") -> video.thumbnail
                        video.videoId.isNotBlank() -> com.kvtube.android.data.local.ThumbnailRouter.video(video.videoId, "mqdefault")
                        else -> ""
                    }
                    AsyncImage(
                        model = thumbUrl,
                        contentDescription = video.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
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

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 18.sp
                    ),
                    color = tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = video.channelTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(5.dp))

                if (isDownloading && progress != null) {
                    LinearProgressIndicator(
                        progress = { (progress.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape),
                        color = tokens.accentCrimsonTint,
                        trackColor = tokens.backgroundElevated
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${progress.percent}% • ${progress.speed.ifEmpty { "Downloading…" }}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = tokens.accentCrimsonTint
                    )
                } else {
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
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = formatFileSize(video.fileSize),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = tokens.textTertiary
                        )
                    }
                }
            }

            Box {
                if (isDownloading) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .size(44.dp)
                            .appleHoverFocus(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Cancel download",
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier
                            .size(44.dp)
                            .appleHoverFocus(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Options",
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Play offline") },
                            leadingIcon = { Icon(Icons.Filled.PlayArrow, null) },
                            onClick = {
                                showMenu = false
                                onPlay()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null) },
                            onClick = {
                                showMenu = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete from device", color = tokens.error) },
                            leadingIcon = { Icon(Icons.Filled.Delete, null, tint = tokens.error) },
                            onClick = {
                                showMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SortButton(
    currentSort: SortCriteria,
    ascending: Boolean,
    onSortSelected: (SortCriteria) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val tokens = LocalAstryx.current

    Box {
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(CircleShape)
                .appleHoverFocus(CircleShape)
                .clickable { expanded = true },
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = tokens.backgroundCard,
                border = BorderStroke(0.5.dp, tokens.border)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Sort",
                        modifier = Modifier.size(16.dp),
                        tint = tokens.textPrimary
                    )
                    Text(
                        text = currentSort.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.textPrimary
                    )
                }
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            SortCriteria.entries.forEach { criteria ->
                DropdownMenuItem(
                    text = {
                        Row {
                            Text(criteria.label)
                            if (currentSort == criteria) {
                                Text(
                                    text = if (ascending) " ↑" else " ↓",
                                    color = tokens.info,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    },
                    onClick = {
                        onSortSelected(criteria)
                        expanded = false
                    }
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
