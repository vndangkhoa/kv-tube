package com.kvtube.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kvtube.android.ui.theme.LocalAstryx
import kotlin.math.abs

@Composable
fun ChannelAvatar(
    avatarUrl: String?,
    channelName: String,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    onClick: (() -> Unit)? = null
) {
    val tokens = LocalAstryx.current
    val clickableMod = if (onClick != null) Modifier.clickable { onClick() } else Modifier
    val inPreview = LocalInspectionMode.current

    if (!avatarUrl.isNullOrBlank() && !inPreview) {
        AsyncImage(
            model = avatarUrl,
            contentDescription = channelName,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .border(0.5.dp, tokens.border, CircleShape)
                .then(clickableMod),
            contentScale = ContentScale.Crop
        )
    } else {
        val monogramColors = listOf(
            Color(0xFF0A84FF),
            Color(0xFF5E5CE6),
            Color(0xFF30D158),
            Color(0xFFFF9F0A),
            Color(0xFFD70015),
            Color(0xFF64D2FF),
        )
        val tintBg = if (inPreview && !avatarUrl.isNullOrBlank()) {
            monogramColors[abs(channelName.hashCode()) % monogramColors.size]
        } else {
            tokens.backgroundElevated
        }
        val textColor = if (inPreview && !avatarUrl.isNullOrBlank()) Color.White else tokens.textSecondary
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(tintBg)
                .border(0.5.dp, tokens.border, CircleShape)
                .then(clickableMod),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = channelName.firstOrNull()?.toString()?.uppercase() ?: "?",
                color = textColor,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}
