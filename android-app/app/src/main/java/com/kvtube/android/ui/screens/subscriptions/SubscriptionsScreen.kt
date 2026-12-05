package com.kvtube.android.ui.screens.subscriptions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.adaptive.NavigationLayout
import com.kvtube.android.ui.components.AppleEmptyState
import com.kvtube.android.ui.components.AppleLargeTitleHeader
import com.kvtube.android.ui.components.CenteredContent
import com.kvtube.android.ui.components.ChannelAvatar
import com.kvtube.android.ui.components.LoadingSpinner
import com.kvtube.android.ui.components.VideoCard
import com.kvtube.android.ui.components.gridHorizontalSpacing
import com.kvtube.android.ui.components.gridVerticalSpacing
import com.kvtube.android.ui.components.rememberVideoGridCells
import com.kvtube.android.ui.navigation.Screen
import com.kvtube.android.ui.theme.AstryxRadius
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.LocalGlassChromeInsets
import com.kvtube.android.ui.theme.appleHoverFocus
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@Composable
fun SubscriptionsScreen(
    navController: NavController,
    viewModel: SubscriptionsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()

    LaunchedEffect(Unit) { viewModel.refresh() }

    val currentState by rememberUpdatedState(uiState)
    if (!uiState.isLoading && (uiState.subscriptions.isNotEmpty() || uiState.feedVideos.isNotEmpty())) {
        LaunchedEffect(gridState) {
            snapshotFlow {
                val info = gridState.layoutInfo
                val total = info.totalItemsCount
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                val nearBottom = total > 0 && lastVisible >= total - 4
                nearBottom && currentState.hasMore && !currentState.isLoading && !currentState.isLoadingMore
            }
                .distinctUntilChanged()
                .filter { it }
                .collect {
                    viewModel.loadMore()
                }
        }
    }

    SubscriptionsScreenContent(
        uiState = uiState,
        gridState = gridState,
        onRefresh = { viewModel.refresh() },
        onLoadMore = { viewModel.loadMore() },
        onVideoClick = { id -> navController.navigate(Screen.Watch.createRoute(id)) },
        onChannelClick = { channelId -> navController.navigate(Screen.Channel.createRoute(channelId)) },
        onOpenSettings = { navController.navigate(Screen.Settings.route) }
    )
}

@Composable
fun SubscriptionsScreenContent(
    uiState: SubscriptionsUiState,
    gridState: LazyGridState = rememberLazyGridState(),
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val chromeInsets = LocalGlassChromeInsets.current
    val windowState = LocalWindowState.current
    val tokens = LocalAstryx.current
    val showLargeTitle = windowState.navigationLayout != NavigationLayout.CollapsibleSidebar

    CenteredContent {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = chromeInsets.calculateTopPadding())
        ) {
            when {
                uiState.isLoading -> {
                    LoadingSpinner(
                        fullScreen = true,
                        text = "Loading subscriptions feed…",
                        modifier = Modifier.padding(bottom = chromeInsets.calculateBottomPadding())
                    )
                }

                uiState.subscriptions.isEmpty() && uiState.feedVideos.isEmpty() -> {
                    val isUnreachable = !uiState.needsAuth && uiState.error?.startsWith("Couldn't reach") == true
                    AppleEmptyState(
                        icon = if (isUnreachable) Icons.Outlined.CloudOff else Icons.Outlined.Subscriptions,
                        title = when {
                            uiState.needsAuth -> "Sync your subscriptions"
                            uiState.error != null -> "Couldn't load subscriptions"
                            else -> "No subscriptions yet"
                        },
                        subtitle = uiState.error
                            ?: "Subscribe to channels from search or any video page — their latest uploads will appear here.",
                        primaryActionLabel = if (uiState.needsAuth || uiState.error != null) "Open Settings" else null,
                        onPrimaryAction = if (uiState.needsAuth || uiState.error != null) onOpenSettings else null,
                        secondaryActionLabel = "Retry",
                        onSecondaryAction = onRefresh,
                        modifier = Modifier.padding(bottom = chromeInsets.calculateBottomPadding())
                    )
                }

                else -> {
                    if (showLargeTitle) {
                        AppleLargeTitleHeader(
                            title = "Subscriptions",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }

                    // Elevated grouped channel strip + 44dp refresh button
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(AstryxRadius.card),
                        color = tokens.backgroundCard,
                        border = BorderStroke(0.5.dp, tokens.border)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LazyRow(
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(start = 12.dp, end = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(uiState.subscriptions, key = { it.channelId }) { sub ->
                                    Column(
                                        modifier = Modifier
                                            .width(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .appleHoverFocus(RoundedCornerShape(12.dp))
                                            .clickable { onChannelClick(sub.channelId) }
                                            .padding(vertical = 4.dp, horizontal = 2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        ChannelAvatar(
                                            avatarUrl = sub.channelAvatar,
                                            channelName = sub.channelName,
                                            size = 46.dp
                                        )
                                        Spacer(modifier = Modifier.height(5.dp))
                                        Text(
                                            text = sub.channelName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = onRefresh,
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(44.dp)
                                    .appleHoverFocus(CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Refresh subscriptions",
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    LazyVerticalGrid(
                        columns = rememberVideoGridCells(),
                        state = gridState,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = chromeInsets.calculateBottomPadding() + 16.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(gridHorizontalSpacing()),
                        verticalArrangement = Arrangement.spacedBy(gridVerticalSpacing())
                    ) {
                        items(uiState.feedVideos, key = { it.id }) { video ->
                            VideoCard(
                                video = video,
                                onVideoClick = onVideoClick,
                                onChannelClick = onChannelClick
                            )
                        }

                        if (uiState.isLoadingMore) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                LoadingSpinner(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    size = 28.dp,
                                    text = "Loading older videos…"
                                )
                            }
                        }

                        if (!uiState.isLoadingMore && uiState.hasMore && uiState.feedVideos.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    OutlinedButton(
                                        onClick = onLoadMore,
                                        shape = CircleShape,
                                        modifier = Modifier.heightIn(min = 44.dp)
                                    ) {
                                        Text(
                                            text = "Show more videos",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = tokens.textPrimary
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
