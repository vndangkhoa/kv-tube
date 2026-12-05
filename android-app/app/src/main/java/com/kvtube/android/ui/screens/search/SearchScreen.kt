package com.kvtube.android.ui.screens.search

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.kvtube.android.ui.components.AppleEmptyState
import com.kvtube.android.ui.components.CenteredContent
import com.kvtube.android.ui.components.SearchBar
import com.kvtube.android.ui.components.VideoCard
import com.kvtube.android.ui.components.VideoGridSkeleton
import com.kvtube.android.ui.components.gridHorizontalSpacing
import com.kvtube.android.ui.components.gridVerticalSpacing
import com.kvtube.android.ui.components.rememberVideoGridCells
import com.kvtube.android.ui.navigation.Screen
import com.kvtube.android.ui.theme.LocalGlassChromeInsets

@Composable
fun SearchScreen(
    query: String,
    navController: NavController,
    viewModel: SearchViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val chromeInsets = LocalGlassChromeInsets.current

    fun openYouTubeSearch() {
        val q = uiState.query.ifBlank { query }.trim()
        if (q.isBlank()) return
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))
        )
        runCatching { context.startActivity(intent) }
    }

    LaunchedEffect(query) {
        if (query.isNotBlank() && !uiState.hasSearched) {
            viewModel.searchImmediate(query)
        }
    }

    CenteredContent {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = chromeInsets.calculateTopPadding())
        ) {
            SearchBar(
                query = uiState.query,
                onQueryChange = { viewModel.onQueryChanged(it) },
                onSearch = { viewModel.searchImmediate(uiState.query) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            when {
                uiState.isLoading -> VideoGridSkeleton()

                uiState.error != null -> {
                    AppleEmptyState(
                        icon = Icons.Outlined.CloudOff,
                        title = "Search failed",
                        subtitle = uiState.error ?: "Unable to reach search backend.",
                        primaryActionLabel = "Search on YouTube",
                        onPrimaryAction = { openYouTubeSearch() },
                        modifier = Modifier.padding(bottom = chromeInsets.calculateBottomPadding())
                    )
                }

                uiState.hasSearched && uiState.results.isEmpty() -> {
                    AppleEmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = "No results found",
                        subtitle = "Try another keyword or search directly on YouTube.",
                        primaryActionLabel = "Search on YouTube",
                        onPrimaryAction = { openYouTubeSearch() },
                        modifier = Modifier.padding(bottom = chromeInsets.calculateBottomPadding())
                    )
                }

                else -> {
                    LazyVerticalGrid(
                        columns = rememberVideoGridCells(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 6.dp,
                            end = 16.dp,
                            bottom = chromeInsets.calculateBottomPadding() + 16.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(gridHorizontalSpacing()),
                        verticalArrangement = Arrangement.spacedBy(gridVerticalSpacing())
                    ) {
                        items(
                            items = uiState.results,
                            key = { it.id }
                        ) { video ->
                            VideoCard(
                                video = video,
                                onVideoClick = { id ->
                                    navController.navigate(Screen.Watch.createRoute(id))
                                },
                                onChannelClick = { channelId ->
                                    navController.navigate(Screen.Channel.createRoute(channelId))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
