package com.kvtube.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kvtube.android.data.model.VideoData

@Composable
fun VideoGrid(
    videos: List<VideoData>,
    onVideoClick: (String) -> Unit,
    onChannelClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
) {
    LazyVerticalGrid(
        columns = rememberVideoGridCells(),
        modifier = modifier,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(gridHorizontalSpacing()),
        verticalArrangement = Arrangement.spacedBy(gridVerticalSpacing())
    ) {
        items(
            items = videos,
            key = { it.id }
        ) { video ->
            VideoCard(
                video = video,
                onVideoClick = onVideoClick,
                onChannelClick = onChannelClick
            )
        }
    }
}
