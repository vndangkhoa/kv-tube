package com.kvtube.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.kvtube.tv.data.auth.TvDeviceChallenge
import com.kvtube.tv.data.auth.TvPollResult
import com.kvtube.tv.data.auth.TvYouTubeAuth
import com.kvtube.tv.ui.theme.YTBackground
import com.kvtube.tv.ui.theme.YTBrandRed
import com.kvtube.tv.ui.theme.YTTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun GoogleLoginScreen(onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var challenge by remember { mutableStateOf<TvDeviceChallenge?>(null) }
    var loading by remember { mutableStateOf(true) }
    var statusText by remember { mutableStateOf("Requesting Google device code…") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var signedInName by remember { mutableStateOf<String?>(null) }
    var restartTick by remember { mutableStateOf(0) }

    LaunchedEffect(restartTick) {
        loading = true
        errorText = null
        signedInName = null
        challenge = null
        statusText = "Requesting Google device code…"
        val ch = try {
            TvYouTubeAuth.startDeviceLogin()
        } catch (e: Exception) {
            loading = false
            errorText = e.message ?: "Failed to start Google sign-in"
            statusText = ""
            return@LaunchedEffect
        }
        challenge = ch
        loading = false
        statusText = "Waiting for approval on phone or computer…"

        var intervalMs = ch.intervalSec * 1000L
        val deadline = System.currentTimeMillis() + ch.expiresIn * 1000L
        while (System.currentTimeMillis() < deadline) {
            delay(intervalMs)
            when (val res = runCatching { TvYouTubeAuth.pollDeviceLogin(ch) }.getOrNull()) {
                is TvPollResult.Pending -> Unit
                is TvPollResult.SlowDown -> intervalMs = (intervalMs + 2000L).coerceAtMost(15_000L)
                is TvPollResult.Expired -> {
                    errorText = res.message
                    statusText = ""
                    return@LaunchedEffect
                }
                is TvPollResult.SignedIn -> {
                    signedInName = res.profile.name
                    statusText = "Signed in as ${res.profile.name}"
                    delay(1200)
                    onDone()
                    return@LaunchedEffect
                }
                null -> Unit
            }
        }
        errorText = "Code expired. Generate a new code to try again."
        statusText = ""
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(YTBackground)
            .padding(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                imageVector = if (signedInName != null) Icons.Default.CheckCircle else Icons.Default.VerifiedUser,
                contentDescription = null,
                tint = if (signedInName != null) Color(0xFF30D158) else YTBrandRed,
                modifier = Modifier.size(56.dp),
            )
            Text(
                text = if (signedInName != null) "Signed In" else "Google Sign-In (Anti-Bot Check)",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Standalone YouTube mode — no Invidious server needed. Sign in once to bypass YouTube anti-bot verification.",
                style = MaterialTheme.typography.bodyMedium,
                color = YTTextSecondary,
                textAlign = TextAlign.Center,
            )

            when {
                signedInName != null -> {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color(0xFF30D158),
                    )
                    Button(
                        onClick = onDone,
                        colors = ButtonDefaults.colors(containerColor = YTBrandRed),
                    ) { Text("Continue") }
                }
                loading -> {
                    CircularProgressIndicator(color = YTBrandRed)
                    Text(statusText, color = YTTextSecondary)
                }
                challenge != null -> {
                    val ch = challenge!!
                    Text(
                        text = "On your phone or computer, open:",
                        color = YTTextSecondary,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = ch.verificationUrl.removePrefix("https://"),
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1C1C1E))
                            .border(1.dp, Color(0xFF3A3A3C), RoundedCornerShape(16.dp))
                            .padding(horizontal = 36.dp, vertical = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = ch.userCode,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 6.sp,
                            color = Color.White,
                        )
                    }
                    if (statusText.isNotBlank()) {
                        Text(statusText, color = YTTextSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            errorText?.let {
                Text(it, color = Color(0xFFFF453A), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }

            Spacer(Modifier.height(12.dp))
            if (signedInName == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(
                        onClick = { restartTick++ },
                        colors = ButtonDefaults.colors(containerColor = YTBrandRed),
                    ) { Text("Generate New Code") }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                TvYouTubeAuth.skipLogin()
                                onDone()
                            }
                        },
                    ) { Text("Continue Without Signing In") }
                }
            }
        }
    }
}
