package com.kvtube.android.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.kvtube.android.data.model.VideoData
import com.kvtube.android.ui.adaptive.LocalWidthClass
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.adaptive.NavigationLayout
import com.kvtube.android.ui.components.AppleEmptyState
import com.kvtube.android.ui.components.AppleLargeTitleHeader
import com.kvtube.android.ui.components.AppleSectionHeader
import com.kvtube.android.ui.components.CategoryPills
import com.kvtube.android.ui.components.CenteredContent
import com.kvtube.android.ui.components.LoadingSpinner
import com.kvtube.android.ui.components.SmartSuggestionsShelf
import com.kvtube.android.ui.components.VideoCard
import com.kvtube.android.ui.components.VideoGridSkeleton
import com.kvtube.android.ui.components.gridHorizontalSpacing
import com.kvtube.android.ui.components.gridVerticalSpacing
import com.kvtube.android.ui.components.rememberVideoGridCells
import com.kvtube.android.ui.navigation.Screen
import com.kvtube.android.ui.navigation.TabReselect
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.LocalGlassChromeInsets
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@Composable
fun HomeScreen(
    navController: NavController,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()

    LaunchedEffect(Unit) {
        TabReselect.events.collect { route ->
            if (route == Screen.Home.route) gridState.scrollToItem(0)
        }
    }

    LaunchedEffect(uiState.selectedCategory) {
        gridState.scrollToItem(0)
    }

    val currentState by rememberUpdatedState(uiState)
    val hasContent = uiState.videos.isNotEmpty() || uiState.categorySections.isNotEmpty()
    if (!(uiState.isLoading && !hasContent) && !(uiState.error != null && !hasContent)) {
        LaunchedEffect(gridState, uiState.selectedCategory) {
            snapshotFlow {
                val info = gridState.layoutInfo
                val total = info.totalItemsCount
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                val nearBottom = total > 0 && lastVisible >= total - 4
                nearBottom &&
                    currentState.hasMore &&
                    !currentState.isLoading &&
                    !currentState.isLoadingMore
            }
                .distinctUntilChanged()
                .filter { it }
                .collect {
                    viewModel.loadMore()
                }
        }
    }

    HomeScreenContent(
        uiState = uiState,
        gridState = gridState,
        onCategorySelected = { viewModel.selectCategory(it) },
        onVideoClick = { videoId -> navController.navigate(Screen.Watch.createRoute(videoId)) },
        onChannelClick = { channelId -> navController.navigate(Screen.Channel.createRoute(channelId)) },
        onRefresh = { viewModel.refresh() },
        onRefreshSuggestions = { viewModel.refreshSuggestions() },
        onLoadMore = { viewModel.loadMore() }
    )
}

@Composable
fun HomeScreenContent(
    uiState: HomeUiState,
    gridState: LazyGridState = rememberLazyGridState(),
    onCategorySelected: (String) -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onRefresh: () -> Unit,
    onRefreshSuggestions: () -> Unit,
    onLoadMore: () -> Unit
) {
    val hasContent = uiState.videos.isNotEmpty() || uiState.categorySections.isNotEmpty()
    val chromeInsets = LocalGlassChromeInsets.current
    val windowState = LocalWindowState.current
    val tokens = LocalAstryx.current
    val showLargeTitle = windowState.navigationLayout != NavigationLayout.CollapsibleSidebar

    CenteredContent {
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                uiState.isLoading && !hasContent -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        CategoryPills(
                            selectedCategory = uiState.selectedCategory,
                            onCategorySelected = onCategorySelected,
                            modifier = Modifier.padding(top = chromeInsets.calculateTopPadding() + 4.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        VideoGridSkeleton()
                    }
                }

                uiState.error != null && !hasContent -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        CategoryPills(
                            selectedCategory = uiState.selectedCategory,
                            onCategorySelected = onCategorySelected,
                            modifier = Modifier.padding(top = chromeInsets.calculateTopPadding() + 4.dp)
                        )
                        AppleEmptyState(
                            icon = Icons.Outlined.CloudOff,
                            title = "Unable to load feed",
                            subtitle = uiState.error ?: "Check your connection or server configuration and try again.",
                            primaryActionLabel = "Try Again",
                            onPrimaryAction = onRefresh,
                            modifier = Modifier.padding(bottom = chromeInsets.calculateBottomPadding())
                        )
                    }
                }

                else -> {
                    LazyVerticalGrid(
                        columns = rememberVideoGridCells(),
                        state = gridState,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = chromeInsets.calculateTopPadding() + 4.dp,
                            bottom = chromeInsets.calculateBottomPadding() + 16.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(gridHorizontalSpacing()),
                        verticalArrangement = Arrangement.spacedBy(gridVerticalSpacing())
                    ) {
                        if (showLargeTitle) {
                            item(
                                key = "home_large_title",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                AppleLargeTitleHeader(
                                    title = "Home",
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }

                        item(
                            key = "home_category_pills",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            CategoryPills(
                                selectedCategory = uiState.selectedCategory,
                                onCategorySelected = onCategorySelected,
                                modifier = Modifier.fullBleedHorizontal(16.dp)
                            )
                        }

                        if (uiState.selectedCategory == "All" && uiState.smartSuggestions.isNotEmpty()) {
                            item(
                                key = "smart_suggestions_shelf",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                SmartSuggestionsShelf(
                                    suggestions = uiState.smartSuggestions,
                                    onVideoClick = onVideoClick,
                                    onChannelClick = onChannelClick,
                                    onRefresh = onRefreshSuggestions,
                                    modifier = Modifier.fullBleedHorizontal(16.dp)
                                )
                            }
                        }

                        if (uiState.selectedCategory == "All" && uiState.categorySections.isNotEmpty()) {
                            uiState.categorySections.forEach { section ->
                                item(
                                    key = "cat_section_${section.category}",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    CategoryShelf(
                                        category = section.category,
                                        videos = section.videos,
                                        onVideoClick = onVideoClick,
                                        onChannelClick = onChannelClick,
                                        onSeeAllClick = { onCategorySelected(section.category) }
                                    )
                                }
                            }

                            if (uiState.videos.isNotEmpty()) {
                                item(
                                    key = "more_videos_header",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    AppleSectionHeader(
                                        title = "More Videos",
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                            }
                        }

                        items(
                            items = uiState.videos,
                            key = { it.id }
                        ) { video ->
                            VideoCard(
                                video = video,
                                onVideoClick = onVideoClick,
                                onChannelClick = onChannelClick
                            )
                        }

                        if (uiState.isLoadingMore) {
                            item(
                                key = "home_loading_more",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                LoadingSpinner(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    size = 28.dp,
                                    text = "Loading more videos…"
                                )
                            }
                        }

                        if (!uiState.isLoadingMore && uiState.hasMore && hasContent) {
                            item(
                                key = "home_show_more_btn",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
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

                        if (!uiState.hasMore && hasContent) {
                            item(
                                key = "home_no_more",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                Text(
                                    text = "You're all caught up",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textTertiary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.fullBleedHorizontal(bleed: Dp): Modifier = layout { measurable, constraints ->
    val bleedPx = bleed.roundToPx()
    val expandedWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + bleedPx * 2 else Constraints.Infinity
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = if (constraints.hasBoundedWidth) expandedWidth else constraints.minWidth,
            maxWidth = expandedWidth
        )
    )
    layout(constraints.maxWidth, placeable.height) {
        placeable.placeRelative(-bleedPx, 0)
    }
}

@Composable
private fun CategoryShelf(
    category: String,
    videos: List<VideoData>,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onSeeAllClick: () -> Unit
) {
    if (videos.isEmpty()) return
    val isWide = LocalWidthClass.current.isWide
    val cardWidth = if (isWide) 264.dp else 276.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
    ) {
        AppleSectionHeader(
            title = category,
            actionLabel = "See All",
            onActionClick = onSeeAllClick
        )

        Spacer(modifier = Modifier.height(6.dp))

        LazyRow(
            modifier = Modifier.fullBleedHorizontal(16.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = videos,
                key = { "shelf-${category}-${it.id}" }
            ) { video ->
                VideoCard(
                    video = video,
                    onVideoClick = onVideoClick,
                    onChannelClick = onChannelClick,
                    compactLayout = true,
                    modifier = Modifier.width(cardWidth)
                )
            }
        }
    }
}
