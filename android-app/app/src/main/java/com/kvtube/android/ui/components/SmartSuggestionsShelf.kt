package com.kvtube.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kvtube.android.data.model.VideoData
import com.kvtube.android.ui.adaptive.LocalWidthClass
import com.kvtube.android.ui.theme.LocalAstryx

@Composable
fun SmartSuggestionsShelf(
    suggestions: List<VideoData>,
    onVideoClick: (String) -> Unit,
    onChannelClick: ((String) -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (suggestions.isEmpty()) return

    val isWide = LocalWidthClass.current.isWide
    val cardWidth = if (isWide) 264.dp else 276.dp
    val tokens = LocalAstryx.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = if (isWide) 6.dp else 8.dp)
    ) {
        AppleSectionHeader(
            title = "Recommended for You",
            subtitle = "Based on your watch history",
            modifier = Modifier.padding(horizontal = 16.dp),
            leadingBadge = {
                AppleIconBadge(
                    icon = Icons.Default.AutoAwesome,
                    tint = tokens.accentCrimsonTint,
                    containerColor = tokens.accentCrimsonTint.copy(alpha = 0.14f),
                    size = 32.dp,
                    iconSize = 18.dp
                )
            },
            trailing = if (onRefresh != null) {
                {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh suggestions",
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else null
        )

        Spacer(modifier = Modifier.height(6.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = suggestions,
                key = { "smart-${it.id}" }
            ) { video ->
                VideoCard(
                    video = video,
                    onVideoClick = onVideoClick,
                    onChannelClick = onChannelClick,
                    showChannelAvatar = true,
                    compactLayout = true,
                    modifier = Modifier.width(cardWidth)
                )
            }
        }
    }
}
