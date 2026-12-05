package com.kvtube.android.ui.screens.library

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.adaptive.NavigationLayout
import com.kvtube.android.ui.adaptive.WidthClass
import com.kvtube.android.ui.components.AppleEmptyState
import com.kvtube.android.ui.components.AppleGroupedCard
import com.kvtube.android.ui.components.AppleIconBadge
import com.kvtube.android.ui.components.AppleInsetDivider
import com.kvtube.android.ui.components.AppleLargeTitleHeader
import com.kvtube.android.ui.components.ApplePreviewThumbnailArt
import com.kvtube.android.ui.components.AppleSectionHeader
import com.kvtube.android.ui.components.CenteredContent
import com.kvtube.android.ui.components.DurationBadge
import com.kvtube.android.ui.components.LoadingSpinner
import com.kvtube.android.ui.components.MaxReadableWidthDp
import com.kvtube.android.ui.components.VideoCard
import com.kvtube.android.ui.navigation.Screen
import com.kvtube.android.ui.navigation.TabReselect
import com.kvtube.android.ui.theme.AstryxRadius
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.LocalGlassChromeInsets
import com.kvtube.android.ui.theme.YTBrandRed
import com.kvtube.android.ui.theme.appleHoverFocus

@Composable
fun LibraryScreen(
    navController: NavController,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        TabReselect.events.collect { route ->
            if (route == Screen.Library.route) listState.scrollToItem(0)
        }
    }

    LibraryScreenContent(
        uiState = uiState,
        onOpenSettings = { navController.navigate(Screen.Settings.route) },
        onOpenHistory = { navController.navigate(Screen.History.route) },
        onOpenSubscriptions = { navController.navigate(Screen.Subscriptions.route) },
        onOpenDownloads = { navController.navigate(Screen.Downloads.route) },
        onVideoClick = { videoId -> navController.navigate(Screen.Watch.createRoute(videoId)) },
        onChannelClick = { channelId -> navController.navigate(Screen.Channel.createRoute(channelId)) }
    )
}

@Composable
fun LibraryScreenContent(
    uiState: LibraryUiState,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenDownloads: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit = {}
) {
    if (uiState.isLoading) {
        LoadingSpinner(fullScreen = true, text = "Loading your library…")
        return
    }

    val windowState = LocalWindowState.current
    val chromeInsets = LocalGlassChromeInsets.current
    val tokens = LocalAstryx.current
    val isTwoPane = windowState.widthClass == WidthClass.Expanded
    val showLargeTitle = windowState.navigationLayout != NavigationLayout.CollapsibleSidebar

    if (isTwoPane) {
        // Tablet & Desktop 2-pane Library: leading account + shortcuts column, trailing history grid
        CenteredContent {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        top = chromeInsets.calculateTopPadding() + 12.dp,
                        bottom = chromeInsets.calculateBottomPadding() + 20.dp
                    ),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .width(340.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AccountStatusHeroCard(
                        serverDomain = uiState.serverDomain,
                        hasToken = uiState.hasToken,
                        onClick = onOpenSettings
                    )
                    LibraryDestinationsGroup(
                        historyCount = uiState.history.size,
                        onOpenHistory = onOpenHistory,
                        onOpenSubscriptions = onOpenSubscriptions,
                        onOpenDownloads = onOpenDownloads,
                        onOpenSettings = onOpenSettings
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    AppleSectionHeader(
                        title = "Recent Watch History",
                        actionLabel = if (uiState.history.isNotEmpty()) "See All" else null,
                        onActionClick = if (uiState.history.isNotEmpty()) onOpenHistory else null
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (uiState.history.isEmpty()) {
                        AppleEmptyState(
                            icon = Icons.Default.History,
                            title = "No watch history yet",
                            subtitle = "Videos you watch will appear here for quick access."
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 240.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(uiState.history.take(12), key = { "lib_grid_${it.id}" }) { video ->
                                VideoCard(
                                    video = video,
                                    onVideoClick = onVideoClick,
                                    onChannelClick = onChannelClick
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        // Mobile & Foldable single-column grouped layout
        CenteredContent(maxWidth = MaxReadableWidthDp.dp) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = chromeInsets.calculateTopPadding() + 8.dp,
                    bottom = chromeInsets.calculateBottomPadding() + 24.dp
                )
            ) {
                if (showLargeTitle) {
                    item {
                        AppleLargeTitleHeader(
                            title = "Library",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    AccountStatusHeroCard(
                        serverDomain = uiState.serverDomain,
                        hasToken = uiState.hasToken,
                        onClick = onOpenSettings,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                if (uiState.history.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(22.dp))
                        AppleSectionHeader(
                            title = "Recent History",
                            actionLabel = "See All",
                            onActionClick = onOpenHistory,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(uiState.history.take(10), key = { "lib_hist_${it.id}" }) { video ->
                                RecentHistoryCard(
                                    video = video,
                                    onClick = { onVideoClick(video.id) }
                                )
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(22.dp))
                    Text(
                        text = "COLLECTION",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.1.sp
                        ),
                        color = tokens.textTertiary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                    LibraryDestinationsGroup(
                        historyCount = uiState.history.size,
                        onOpenHistory = onOpenHistory,
                        onOpenSubscriptions = onOpenSubscriptions,
                        onOpenDownloads = onOpenDownloads,
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountStatusHeroCard(
    serverDomain: String,
    hasToken: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAstryx.current
    AppleGroupedCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = YTBrandRed,
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "Account",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "KV-Tube",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = tokens.textPrimary
                )
                Text(
                    text = serverDomain.ifBlank { "No server configured" },
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = CircleShape,
                    color = if (hasToken) {
                        tokens.success.copy(alpha = 0.14f)
                    } else {
                        tokens.backgroundElevated
                    },
                    border = BorderStroke(
                        0.5.dp,
                        if (hasToken) tokens.success.copy(alpha = 0.38f) else tokens.border
                    )
                ) {
                    Text(
                        text = if (hasToken) "Account synced" else "Guest mode",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (hasToken) tokens.success else tokens.textSecondary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Open Settings",
                tint = tokens.textTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun LibraryDestinationsGroup(
    historyCount: Int,
    onOpenHistory: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAstryx.current
    AppleGroupedCard(modifier = modifier.fillMaxWidth()) {
        LibraryDestinationRow(
            icon = Icons.Default.History,
            badgeTint = Color.White,
            badgeBg = tokens.info,
            title = "Watch History",
            subtitle = if (historyCount == 0) {
                "Videos you watch will appear here"
            } else {
                "$historyCount watched video${if (historyCount == 1) "" else "s"}"
            },
            onClick = onOpenHistory
        )
        AppleInsetDivider()
        LibraryDestinationRow(
            icon = Icons.Default.Subscriptions,
            badgeTint = Color.White,
            badgeBg = tokens.accentCrimsonFill,
            title = "Subscriptions",
            subtitle = "Latest uploads from your channels",
            onClick = onOpenSubscriptions
        )
        AppleInsetDivider()
        LibraryDestinationRow(
            icon = Icons.Default.Download,
            badgeTint = Color.White,
            badgeBg = tokens.success,
            title = "Downloads",
            subtitle = "Watch downloaded videos offline",
            onClick = onOpenDownloads
        )
        AppleInsetDivider()
        LibraryDestinationRow(
            icon = Icons.Default.Settings,
            badgeTint = tokens.textPrimary,
            badgeBg = tokens.backgroundElevated,
            title = "Settings",
            subtitle = "Server, token, region, theme & updates",
            onClick = onOpenSettings
        )
    }
}

@Composable
private fun RecentHistoryCard(
    video: VideoData,
    onClick: () -> Unit
) {
    val tokens = LocalAstryx.current
    val thumbShape = RoundedCornerShape(AstryxRadius.container)
    Column(
        modifier = Modifier
            .width(176.dp)
            .clip(thumbShape)
            .appleHoverFocus(thumbShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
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
                        .padding(6.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = video.title.ifBlank { "Untitled" },
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 18.sp
            ),
            color = tokens.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (video.displayChannelTitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = video.displayChannelTitle,
                style = MaterialTheme.typography.labelMedium,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LibraryDestinationRow(
    icon: ImageVector,
    badgeTint: Color,
    badgeBg: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val tokens = LocalAstryx.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppleIconBadge(
            icon = icon,
            tint = badgeTint,
            containerColor = badgeBg,
            size = 34.dp,
            iconSize = 18.dp,
            contentDescription = title
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = tokens.textTertiary,
            modifier = Modifier.size(20.dp)
        )
    }
}
