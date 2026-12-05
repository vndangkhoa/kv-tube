package com.kvtube.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.appleHoverFocus

@Composable
fun SubscribeButton(
    isSubscribed: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAstryx.current
    if (isSubscribed) {
        Button(
            onClick = onToggle,
            modifier = modifier
                .heightIn(min = 44.dp)
                .appleHoverFocus(CircleShape),
            shape = CircleShape,
            border = BorderStroke(0.5.dp, tokens.borderEmphasized),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = tokens.backgroundElevated,
                contentColor = tokens.textPrimary
            )
        ) {
            Text(
                text = "Subscribed",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            )
        }
    } else {
        Button(
            onClick = onToggle,
            modifier = modifier
                .heightIn(min = 44.dp)
                .appleHoverFocus(CircleShape),
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = tokens.accent,
                contentColor = tokens.onAccent
            )
        ) {
            Text(
                text = "Subscribe",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            )
        }
    }
}
