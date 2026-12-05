package com.kvtube.android.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kvtube.android.data.model.DownloadProgress
import com.kvtube.android.data.model.DownloadStatus
import com.kvtube.android.data.model.Quality
import com.kvtube.android.ui.theme.AstryxRadius
import com.kvtube.android.ui.theme.LocalAstryx

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadBottomSheet(
    videoId: String,
    videoTitle: String,
    progress: DownloadProgress?,
    onStartDownload: (Quality) -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tokens = LocalAstryx.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.backgroundCard,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = appleModalWidthModifier()
                .padding(bottom = 28.dp)
        ) {
            AppleSheetHeader(
                title = "Download",
                subtitle = videoTitle.ifBlank { null },
                onClose = onDismiss
            )

            Spacer(modifier = Modifier.height(16.dp))

            val isDownloading = progress != null &&
                progress.status != DownloadStatus.COMPLETED &&
                progress.status != DownloadStatus.ERROR &&
                progress.status != DownloadStatus.CANCELLED

            if (!isDownloading) {
                AppleGroupedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    shape = RoundedCornerShape(AstryxRadius.card)
                ) {
                    val entries = Quality.entries
                    entries.forEachIndexed { idx, quality ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .clickable { onStartDownload(quality) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = quality.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.textPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = when (quality) {
                                        Quality.LOW -> "~360p · Small file"
                                        Quality.RECOMMENDED -> "~1080p · Best balance"
                                        Quality.BEST -> "Highest available · Large file"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = tokens.textTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (idx < entries.lastIndex) {
                            AppleInsetDivider(startIndent = 16.dp)
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Text(
                        text = progress.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textPrimary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    LinearProgressIndicator(
                        progress = { (progress.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = tokens.accentCrimsonTint,
                        trackColor = tokens.backgroundElevated
                    )

                    if (progress.speed.isNotBlank() || progress.eta.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = progress.speed,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = tokens.textSecondary
                            )
                            Text(
                                text = progress.eta,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = tokens.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Button(
                        onClick = onCancel,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.errorMuted,
                            contentColor = tokens.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                    ) {
                        Text(
                            text = "Cancel Download",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}
