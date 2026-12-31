package com.kvtube.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import com.kvtube.android.ui.navigation.Screen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.kvtube.android.BuildConfig
import com.kvtube.android.data.api.KVApi
import com.kvtube.android.data.api.PairApi
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.adaptive.WidthClass
import com.kvtube.android.ui.adaptive.WindowState
import com.kvtube.android.ui.components.AppleGroupedCard
import com.kvtube.android.ui.components.AppleIconBadge
import com.kvtube.android.ui.components.AppleInsetDivider
import com.kvtube.android.ui.components.AppleSheetHeader
import com.kvtube.android.ui.components.CenteredContent
import com.kvtube.android.ui.components.MaxReadableWidthDp
import com.kvtube.android.ui.components.appleModalWidthModifier
import com.kvtube.android.ui.theme.AstryxRadius
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.LocalGlassChromeInsets
import com.kvtube.android.ui.theme.appleHoverFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private data class RegionEntry(
    val code: String,
    val label: String,
    val flag: String
)

private val regions = listOf(
    RegionEntry("GLOBAL", "Global", "🌍"),
    RegionEntry("US", "United States", "🇺🇸"),
    RegionEntry("VN", "Vietnam", "🇻🇳"),
    RegionEntry("JP", "Japan", "🇯🇵"),
    RegionEntry("KR", "South Korea", "🇰🇷"),
    RegionEntry("IN", "India", "🇮🇳"),
    RegionEntry("GB", "United Kingdom", "🇬🇧"),
    RegionEntry("DE", "Germany", "🇩🇪"),
    RegionEntry("FR", "France", "🇫🇷"),
    RegionEntry("BR", "Brazil", "🇧🇷"),
    RegionEntry("TH", "Thailand", "🇹🇭"),
    RegionEntry("ID", "Indonesia", "🇮🇩"),
)

enum class SettingsPane(val label: String, val subtitle: String, val icon: ImageVector) {
    ServerSync("Google Account", "YouTube sign-in for anti-bot checks", Icons.Default.VerifiedUser),
    Appearance("Appearance", "Theme & color mode", Icons.Default.Palette),
    Preferences("Preferences & Storage", "Region & cache", Icons.Default.Tune),
    About("About & Updates", "Version & updates", Icons.Default.SystemUpdate),
}

private fun cleanDomain(url: String): String {
    return url.trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .trimEnd('/')
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
        else -> "$bytes B"
    }
}

@Composable
fun SettingsScreen(
    navController: NavController,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val authState by viewModel.authState.collectAsState()
    val scope = rememberCoroutineScope()
    val windowState = LocalWindowState.current

    var showRegionSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.saveMessage) {
        if (uiState.saveMessage != null) {
            delay(3000)
            viewModel.clearSaveMessage()
        }
    }

    SettingsScreenContent(
        uiState = uiState,
        windowState = windowState,
        authState = authState,
        onOpenGoogleLogin = { navController.navigate(Screen.GoogleLogin.route) { launchSingleTop = true } },
        onSignOutGoogle = { viewModel.signOutGoogle() },
        onOpenServerSheet = { navController.navigate(Screen.GoogleLogin.route) { launchSingleTop = true } },
        onOpenDeviceSyncSheet = { navController.navigate(Screen.GoogleLogin.route) { launchSingleTop = true } },
        onOpenRegionSheet = { showRegionSheet = true },
        onThemeSelected = { mode -> scope.launch { viewModel.setThemeMode(mode) } },
        onClearCache = { viewModel.clearCache() },
        onCheckForUpdate = { viewModel.checkForUpdate() },
        onDownloadUpdate = { viewModel.downloadUpdate() }
    )

    if (showRegionSheet) {
        RegionPickerBottomSheet(
            currentRegionCode = uiState.region,
            onRegionSelected = { code ->
                scope.launch { viewModel.setRegion(code) }
                showRegionSheet = false
            },
            onDismiss = { showRegionSheet = false }
        )
    }
}

@Composable
fun SettingsScreenContent(
    uiState: SettingsUiState,
    windowState: WindowState,
    initialPane: SettingsPane = SettingsPane.ServerSync,
    authState: com.kvtube.android.data.auth.YouTubeAuthState = com.kvtube.android.data.auth.YouTubeAuthState(),
    onOpenGoogleLogin: () -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
    onOpenServerSheet: () -> Unit,
    onOpenDeviceSyncSheet: () -> Unit,
    onOpenRegionSheet: () -> Unit,
    onThemeSelected: (String) -> Unit,
    onClearCache: () -> Unit,
    onCheckForUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit
) {
    val chromeInsets = LocalGlassChromeInsets.current
    val tokens = LocalAstryx.current
    val useSplitSettings = windowState.widthClass == WidthClass.Expanded
    var selectedPane by rememberSaveable { mutableStateOf(initialPane) }

    if (useSplitSettings) {
        // Tablet & Desktop 2-pane Apple System Settings
        CenteredContent(maxWidth = 1040.dp) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        top = chromeInsets.calculateTopPadding() + 12.dp,
                        bottom = chromeInsets.calculateBottomPadding() + 24.dp
                    ),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // Leading Category Pane
                Column(
                    modifier = Modifier
                        .width(272.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                ) {
                    AppleGroupedCard(modifier = Modifier.fillMaxWidth()) {
                        val panes = SettingsPane.entries
                        panes.forEachIndexed { idx, pane ->
                            val isSelected = pane == selectedPane
                            val badgeBg = when (pane) {
                                SettingsPane.ServerSync -> tokens.info
                                SettingsPane.Appearance -> Color(0xFF5E5CE6)
                                SettingsPane.Preferences -> tokens.warning
                                SettingsPane.About -> tokens.success
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 54.dp)
                                    .background(
                                        if (isSelected) tokens.backgroundElevated else Color.Transparent
                                    )
                                    .appleHoverFocus(RoundedCornerShape(0.dp))
                                    .clickable { selectedPane = pane }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppleIconBadge(
                                    icon = pane.icon,
                                    tint = Color.White,
                                    containerColor = badgeBg,
                                    size = 30.dp,
                                    iconSize = 17.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pane.label,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = tokens.textPrimary
                                    )
                                }
                            }
                            if (idx < panes.lastIndex) {
                                AppleInsetDivider(startIndent = 56.dp)
                            }
                        }
                    }
                }

                // Trailing Detail Pane
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = selectedPane.label,
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = selectedPane.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )

                    SaveMessageBanner(uiState.saveMessage)

                    when (selectedPane) {
                        SettingsPane.ServerSync -> {
                            GoogleAccountCard(
                                authState = authState,
                                onSignIn = onOpenGoogleLogin,
                                onSignOut = onSignOutGoogle
                            )
                        }

                        SettingsPane.Appearance -> {
                            AppearanceSegmentedControl(
                                themeMode = uiState.themeMode,
                                onThemeSelected = onThemeSelected
                            )
                        }

                        SettingsPane.Preferences -> {
                            PreferencesGroupCard(
                                regionCode = uiState.region,
                                cacheSizeBytes = uiState.cacheSizeBytes,
                                onOpenRegionSheet = onOpenRegionSheet,
                                onClearCache = onClearCache
                            )
                        }

                        SettingsPane.About -> {
                            AboutUpdatesCard(
                                uiState = uiState,
                                onCheckForUpdate = onCheckForUpdate,
                                onDownloadUpdate = onDownloadUpdate
                            )
                        }
                    }
                }
            }
        }
    } else {
        // Mobile & Foldable single-column Inset Grouped Settings
        CenteredContent(maxWidth = MaxReadableWidthDp.dp) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = 16.dp,
                        top = chromeInsets.calculateTopPadding() + 8.dp,
                        end = 16.dp,
                        bottom = chromeInsets.calculateBottomPadding() + 28.dp
                    )
            ) {
                Text(
                    text = "Google account, appearance, region & updates",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    modifier = Modifier.padding(bottom = 14.dp, start = 4.dp)
                )

                SaveMessageBanner(uiState.saveMessage)

                GoogleAccountCard(
                    authState = authState,
                    onSignIn = onOpenGoogleLogin,
                    onSignOut = onSignOutGoogle
                )

                Spacer(modifier = Modifier.height(22.dp))

                SettingsGroupLabel("APPEARANCE")
                AppearanceSegmentedControl(
                    themeMode = uiState.themeMode,
                    onThemeSelected = onThemeSelected
                )

                Spacer(modifier = Modifier.height(22.dp))

                SettingsGroupLabel("PREFERENCES & STORAGE")
                PreferencesGroupCard(
                    regionCode = uiState.region,
                    cacheSizeBytes = uiState.cacheSizeBytes,
                    onOpenRegionSheet = onOpenRegionSheet,
                    onClearCache = onClearCache
                )

                Spacer(modifier = Modifier.height(22.dp))

                SettingsGroupLabel("ABOUT & UPDATES")
                AboutUpdatesCard(
                    uiState = uiState,
                    onCheckForUpdate = onCheckForUpdate,
                    onDownloadUpdate = onDownloadUpdate
                )
            }
        }
    }
}

@Composable
private fun GoogleAccountCard(
    authState: com.kvtube.android.data.auth.YouTubeAuthState,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit
) {
    val tokens = LocalAstryx.current
    AppleGroupedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (authState.signedIn) Icons.Default.CheckCircle else Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = if (authState.signedIn) tokens.success else tokens.accentCrimsonTint,
                    modifier = Modifier.size(32.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (authState.signedIn) {
                            authState.profile?.name?.ifBlank { "YouTube Account" } ?: "YouTube Account"
                        } else {
                            "Not signed in"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.textPrimary
                    )
                    Text(
                        text = if (authState.signedIn) {
                            "Standalone YouTube Innertube • Anti-bot check active"
                        } else {
                            "Sign in via Google Device Login to bypass YouTube anti-bot checks"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onSignIn,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accentCrimsonFill),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (authState.signedIn) "Re-authenticate" else "Sign in with Google")
                }
                if (authState.signedIn) {
                    OutlinedButton(onClick = onSignOut) {
                        Text("Sign out")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupLabel(text: String) {
    val tokens = LocalAstryx.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.1.sp
        ),
        color = tokens.textTertiary,
        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
    )
}

@Composable
private fun SaveMessageBanner(message: String?) {
    val tokens = LocalAstryx.current
    if (message == null) return
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        shape = RoundedCornerShape(AstryxRadius.container),
        color = tokens.success.copy(alpha = 0.14f),
        border = BorderStroke(0.5.dp, tokens.success.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = tokens.success,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = tokens.success
            )
        }
    }
}

@Composable
private fun DeviceSyncCard(onClick: () -> Unit) {
    val tokens = LocalAstryx.current
    AppleGroupedCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleIconBadge(
                icon = Icons.Default.Tv,
                tint = Color.White,
                containerColor = tokens.info,
                size = 38.dp,
                iconSize = 20.dp
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Device Sync",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary
                )
                Text(
                    text = "Sync with Android TV or Web player",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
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
}

@Composable
private fun AppearanceSegmentedControl(
    themeMode: String,
    onThemeSelected: (String) -> Unit
) {
    val tokens = LocalAstryx.current
    val themeOptions = listOf(
        Triple("dark", "Dark", Icons.Default.DarkMode),
        Triple("amoled", "AMOLED", Icons.Default.Contrast),
        Triple("light", "Light", Icons.Default.LightMode),
        Triple("system", "System", Icons.Default.PhoneAndroid),
    )

    AppleGroupedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AstryxRadius.container)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            themeOptions.forEach { (mode, label, icon) ->
                val isSelected = themeMode == mode
                val itemShape = RoundedCornerShape(AstryxRadius.element)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(itemShape)
                        .appleHoverFocus(itemShape)
                        .clickable { onThemeSelected(mode) },
                    shape = itemShape,
                    color = if (isSelected) tokens.accent else Color.Transparent
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (isSelected) tokens.onAccent else tokens.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) tokens.onAccent else tokens.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreferencesGroupCard(
    regionCode: String,
    cacheSizeBytes: Long,
    onOpenRegionSheet: () -> Unit,
    onClearCache: () -> Unit
) {
    val tokens = LocalAstryx.current
    val currentRegion = regions.find { it.code == regionCode } ?: regions.first()

    AppleGroupedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(onClick = onOpenRegionSheet)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleIconBadge(
                icon = Icons.Default.Public,
                tint = Color.White,
                containerColor = Color(0xFF0A84FF),
                size = 34.dp,
                iconSize = 18.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Content Region",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary
                )
                Text(
                    text = "${currentRegion.label} (${currentRegion.code})",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = tokens.textTertiary,
                modifier = Modifier.size(20.dp)
            )
        }

        AppleInsetDivider(startIndent = 62.dp)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleIconBadge(
                icon = Icons.Default.Delete,
                tint = Color.White,
                containerColor = tokens.error,
                size = 34.dp,
                iconSize = 18.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Temporary Cache",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary
                )
                Text(
                    text = "${formatFileSize(cacheSizeBytes)} cached thumbnails & streams",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = tokens.textSecondary
                )
            }
            OutlinedButton(
                onClick = onClearCache,
                shape = CircleShape,
                border = BorderStroke(0.5.dp, tokens.borderEmphasized),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text(
                    text = "Clear",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary
                )
            }
        }
    }
}

@Composable
private fun AboutUpdatesCard(
    uiState: SettingsUiState,
    onCheckForUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit
) {
    val tokens = LocalAstryx.current
    AppleGroupedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppleIconBadge(
                    icon = Icons.Default.Info,
                    tint = tokens.textPrimary,
                    containerColor = tokens.backgroundElevated,
                    size = 36.dp,
                    iconSize = 20.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "KV-Tube Android",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Version v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = tokens.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            when {
                uiState.isCheckingUpdate -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Checking for updates…",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }

                uiState.isDownloading -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Downloading update…",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { uiState.downloadProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = tokens.accentCrimsonTint,
                            trackColor = tokens.backgroundElevated
                        )
                        Text(
                            text = "${(uiState.downloadProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = tokens.textSecondary,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }

                uiState.updateInfo != null -> {
                    val info = uiState.updateInfo
                    if (info.hasUpdate) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(AstryxRadius.element),
                            color = tokens.info.copy(alpha = 0.12f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "New version available: ${info.latestVersion}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.info
                                )
                                if (info.changelog.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = info.changelog,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textSecondary,
                                        maxLines = 4
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onDownloadUpdate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            )
                        ) {
                            Text("Download & Install", style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = tokens.success,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "You are using the latest version",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.success
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onCheckForUpdate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp),
                            shape = CircleShape,
                            border = BorderStroke(0.5.dp, tokens.borderEmphasized)
                        ) {
                            Text(
                                text = "Check Again",
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.textPrimary
                            )
                        }
                    }
                }

                else -> {
                    if (uiState.updateError != null) {
                        Text(
                            text = uiState.updateError,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.error
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    OutlinedButton(
                        onClick = onCheckForUpdate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                        shape = CircleShape,
                        border = BorderStroke(0.5.dp, tokens.borderEmphasized)
                    ) {
                        Text(
                            text = "Check for Updates",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.textPrimary
                        )
                    }
                }
            }
        }
    }
}

// ── Hero Server Status Card ──────────────────────────────────────────────────

@Composable
private fun ServerHeroCard(
    serverUrl: String,
    invidiousToken: String,
    isTesting: Boolean,
    testSuccess: Boolean?,
    latencyMs: Long?,
    testStatus: String?,
    onClick: () -> Unit
) {
    val isConfigured = serverUrl.isNotBlank()
    val domain = if (isConfigured) cleanDomain(serverUrl) else "No Server Configured"
    val tokens = LocalAstryx.current

    AppleGroupedCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                AppleIconBadge(
                    icon = Icons.Default.Cloud,
                    tint = Color.White,
                    containerColor = when (testSuccess) {
                        true -> tokens.success
                        false -> tokens.error
                        else -> tokens.info
                    },
                    size = 44.dp,
                    iconSize = 22.dp
                )

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = domain,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (!isConfigured) {
                            "Tap to set up Invidious instance"
                        } else if (invidiousToken.isNotBlank()) {
                            "Token active • Subscriptions enabled"
                        } else {
                            "Invidious backend • No token"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        maxLines = 1
                    )
                }

                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Edit server",
                    tint = tokens.textTertiary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(AstryxRadius.element),
                color = when {
                    isTesting -> tokens.backgroundElevated
                    testSuccess == true -> tokens.success.copy(alpha = 0.14f)
                    testSuccess == false -> tokens.error.copy(alpha = 0.12f)
                    else -> tokens.backgroundElevated
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Checking connection…",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    } else if (testSuccess == true) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = tokens.success,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Connected",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.success
                        )
                        if (latencyMs != null) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "• ${latencyMs}ms",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = tokens.success.copy(alpha = 0.85f)
                            )
                        }
                    } else if (testSuccess == false) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = tokens.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = testStatus?.take(38) ?: "Connection error",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.error,
                            maxLines = 1
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Tap to configure & test server",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            }
        }
    }
}

// ── Server Config Bottom Sheet ────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServerConfigBottomSheet(
    uiState: SettingsUiState,
    onSaveAndConnect: (String, String) -> Unit,
    onSaveAnyway: (String, String) -> Unit,
    onHelpClick: () -> Unit,
    onDismiss: () -> Unit
) {
    var serverUrl by remember(uiState.serverUrl) { mutableStateOf(uiState.serverUrl) }
    var token by remember(uiState.invidiousToken) { mutableStateOf(uiState.invidiousToken) }
    var tokenVisible by remember { mutableStateOf(false) }
    val tokens = LocalAstryx.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.backgroundCard,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = appleModalWidthModifier()
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState())
        ) {
            AppleSheetHeader(
                title = "Server & Account",
                subtitle = "Connect to your self-hosted Invidious or KV-Tube instance.",
                onClose = onDismiss
            )

            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                if (uiState.testStatus != null || uiState.isTestingConnection) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp),
                        shape = RoundedCornerShape(AstryxRadius.element),
                        color = when {
                            uiState.isTestingConnection -> tokens.backgroundElevated
                            uiState.testSuccess == true -> tokens.success.copy(alpha = 0.12f)
                            else -> tokens.error.copy(alpha = 0.12f)
                        },
                        border = BorderStroke(
                            0.5.dp,
                            when {
                                uiState.isTestingConnection -> tokens.border
                                uiState.testSuccess == true -> tokens.success.copy(alpha = 0.35f)
                                else -> tokens.error.copy(alpha = 0.35f)
                            }
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (uiState.isTestingConnection) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        imageVector = if (uiState.testSuccess == true) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                        contentDescription = null,
                                        tint = if (uiState.testSuccess == true) tokens.success else tokens.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (uiState.isTestingConnection) "Testing connection…" else (uiState.testStatus ?: ""),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = when {
                                        uiState.isTestingConnection -> tokens.textPrimary
                                        uiState.testSuccess == true -> tokens.success
                                        else -> tokens.error
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                if (uiState.testLatencyMs != null && uiState.testSuccess == true) {
                                    Text(
                                        text = "${uiState.testLatencyMs} ms",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = tokens.success,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            if (!uiState.testTroubleshootTip.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = tokens.textSecondary,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(14.dp)
                                    )
                                    Text(
                                        text = uiState.testTroubleshootTip,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("Server Address") },
                    placeholder = { Text("https://your-instance.domain.com") },
                    singleLine = true,
                    trailingIcon = {
                        if (serverUrl.isNotBlank()) {
                            IconButton(
                                onClick = { serverUrl = "" },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AstryxRadius.element)
                )

                if (uiState.savedServerUrls.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Saved:",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary
                        )
                        uiState.savedServerUrls.forEach { savedUrl ->
                            val selected = KVApi.normalizeUrl(serverUrl) == savedUrl
                            Surface(
                                shape = CircleShape,
                                color = if (selected) tokens.info.copy(alpha = 0.14f) else tokens.backgroundElevated,
                                border = BorderStroke(
                                    0.5.dp,
                                    if (selected) tokens.info.copy(alpha = 0.45f) else tokens.border
                                ),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { serverUrl = savedUrl }
                            ) {
                                Text(
                                    text = cleanDomain(savedUrl),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) tokens.info else tokens.textPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Invidious Token (optional)") },
                    placeholder = { Text("SID cookie value or JSON token") },
                    singleLine = true,
                    visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { tokenVisible = !tokenVisible },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = if (tokenVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (tokenVisible) "Hide token" else "Show token",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AstryxRadius.element)
                )

                Text(
                    text = "Paste your Invidious session token to sync subscriptions. Found in Preferences → Tokens on your Invidious instance.",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textSecondary,
                    modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onHelpClick,
                        modifier = Modifier.heightIn(min = 44.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = tokens.info
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Why can't I connect?",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.info
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = { onSaveAndConnect(serverUrl, token) },
                    enabled = !uiState.isTestingConnection && serverUrl.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = tokens.onAccent
                    )
                ) {
                    if (uiState.isTestingConnection) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = tokens.onAccent
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Save & Connect", style = MaterialTheme.typography.labelLarge)
                }

                if (uiState.testSuccess == false && !uiState.isTestingConnection && serverUrl.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onSaveAnyway(serverUrl, token) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = CircleShape,
                        border = BorderStroke(0.5.dp, tokens.borderEmphasized)
                    ) {
                        Text(
                            "Save anyway for next time",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.textPrimary
                        )
                    }
                }
            }
        }
    }
}

// ── Device Sync Bottom Sheet ────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceSyncBottomSheet(
    onPairThisDevice: () -> Unit,
    onSendToDevice: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalAstryx.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.backgroundCard,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = appleModalWidthModifier()
                .padding(bottom = 28.dp)
        ) {
            AppleSheetHeader(
                title = "Device Sync",
                subtitle = "Sync your server connection and token across devices.",
                onClose = onDismiss
            )

            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppleGroupedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AstryxRadius.container),
                    onClick = {
                        onDismiss()
                        onPairThisDevice()
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppleIconBadge(
                            icon = Icons.Default.Link,
                            tint = Color.White,
                            containerColor = tokens.info,
                            size = 36.dp,
                            iconSize = 20.dp
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pair this device",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Show a pairing code to receive settings from TV or browser",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = tokens.textTertiary
                        )
                    }
                }

                AppleGroupedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AstryxRadius.container),
                    onClick = {
                        onDismiss()
                        onSendToDevice()
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppleIconBadge(
                            icon = Icons.Default.Send,
                            tint = Color.White,
                            containerColor = tokens.success,
                            size = 36.dp,
                            iconSize = 18.dp
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Send to device",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Push your saved server and token to an Android TV or web player",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = tokens.textTertiary
                        )
                    }
                }
            }
        }
    }
}

// ── Region Picker Bottom Sheet ───────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegionPickerBottomSheet(
    currentRegionCode: String,
    onRegionSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val tokens = LocalAstryx.current
    val filteredRegions = remember(searchQuery) {
        if (searchQuery.isBlank()) regions
        else regions.filter {
            it.label.contains(searchQuery, ignoreCase = true) ||
                it.code.contains(searchQuery, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.backgroundCard,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = appleModalWidthModifier()
                .padding(bottom = 28.dp)
        ) {
            AppleSheetHeader(
                title = "Select Content Region",
                onClose = onDismiss
            )

            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search country or code…") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape
                )

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                ) {
                    items(filteredRegions, key = { it.code }) { region ->
                        val isSelected = region.code == currentRegionCode
                        val rowShape = RoundedCornerShape(AstryxRadius.element)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clip(rowShape)
                                .clickable { onRegionSelected(region.code) },
                            shape = rowShape,
                            color = if (isSelected) tokens.info.copy(alpha = 0.14f) else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = region.flag, fontSize = 22.sp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = region.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) tokens.info else tokens.textPrimary
                                    )
                                    Text(
                                        text = region.code,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.textSecondary
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = tokens.info,
                                        modifier = Modifier.size(18.dp)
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

// ── Connection Troubleshooting Guide Dialog ──────────────────────────────────

@Composable
private fun ConnectionHelpDialog(onDismiss: () -> Unit) {
    val tokens = LocalAstryx.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(AstryxRadius.card),
            color = tokens.backgroundCard,
            border = BorderStroke(0.5.dp, tokens.border),
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.HelpOutline,
                        contentDescription = null,
                        tint = tokens.info,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Connection Troubleshooting",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                HelpSection(
                    title = "1. Works on 4G but not home Wi-Fi?",
                    body = "Many home routers do not support NAT Loopback (hairpinning). When you are connected to home Wi-Fi and query your public domain (*.myds.me), the router drops the connection.\n\nFix: Set up a local DNS record on your router/NAS pointing your domain to the NAS local IP, or use your local NAS IP (e.g. http://192.168.1.10:3241) while at home."
                )

                HelpSection(
                    title = "2. HTTP 502 / 504 Bad Gateway",
                    body = "The Synology Reverse Proxy is answering, but the backend Docker container is unreachable.\n\nFix: Open Container Manager in DSM and make sure all containers (Invidious, Invidious-DB, Invidious-COMPANION, and Invidious-Materialious-UI) are running and healthy. Note that Invidious takes up to 60s to boot."
                )

                HelpSection(
                    title = "3. SSL Certificate / Handshake Error",
                    body = "Android strictly validates certificates and rejects self-signed certs.\n\nFix: In DSM Control Panel → Security → Certificate → Settings, verify that your domain is mapped to a valid Let's Encrypt certificate, not the default Synology certificate."
                )

                HelpSection(
                    title = "4. Connecting via Local LAN IP",
                    body = "You can connect without HTTPS using your local NAS IP address (e.g. http://192.168.1.50:3241 or http://192.168.1.50:7601). Cleartext HTTP is permitted on local networks."
                )

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = tokens.onAccent
                    )
                ) {
                    Text("Got It", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun HelpSection(title: String, body: String) {
    val tokens = LocalAstryx.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(AstryxRadius.element),
        color = tokens.backgroundElevated
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.info
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.labelMedium.copy(lineHeight = 17.sp),
                color = tokens.textSecondary
            )
        }
    }
}

// ── Pairing dialogs ──────────────────────────────────────────────────────────

@Composable
private fun ReceivePairingDialog(
    viewModel: SettingsViewModel,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf<String?>(null) }
    var phase by remember { mutableStateOf("loading") }
    val tokens = LocalAstryx.current

    LaunchedEffect(Unit) {
        var localCode: String? = null
        val deadline = System.currentTimeMillis() + 10 * 60_000L
        while (System.currentTimeMillis() < deadline && phase != "paired") {
            try {
                if (localCode == null) {
                    localCode = viewModel.createPairCode()
                    code = localCode
                    phase = "waiting"
                } else {
                    when (val s = viewModel.checkPairStatus(localCode)) {
                        is PairApi.Status.Paired -> {
                            viewModel.applyPairedCredentials(s.instanceUrl, s.token)
                            phase = "paired"
                            return@LaunchedEffect
                        }
                        PairApi.Status.Expired -> localCode = null
                        PairApi.Status.Waiting -> Unit
                    }
                }
            } catch (_: Exception) {
            }
            delay(3000)
        }
        if (phase != "paired") phase = "failed"
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(AstryxRadius.card),
            color = tokens.backgroundCard,
            border = BorderStroke(0.5.dp, tokens.border),
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Pair this device",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = tokens.textPrimary
                )

                when (phase) {
                    "loading" -> {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                        Text(
                            text = "Generating code…",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                    "waiting" -> {
                        Text(
                            text = code ?: "",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 6.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = tokens.info,
                            modifier = Modifier
                                .background(tokens.backgroundElevated, RoundedCornerShape(AstryxRadius.container))
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                        )
                        Text(
                            text = "On your TV, in Web → Settings → “Pair Android TV”, or on another phone → Settings → “Send to device”, enter this code.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Waiting for link…",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                        }
                    }
                    "paired" -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = tokens.success,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Paired! You're signed in.",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.success
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = "Could not reach the pairing service.\nMake sure this device points at your KV-Tube web frontend (Server Address).",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.error,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = tokens.onAccent
                    )
                ) {
                    Text(if (phase == "paired") "Done" else "Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SendPairingDialog(
    viewModel: SettingsViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    val sent = resultMessage != null && !isError
    val tokens = LocalAstryx.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(AstryxRadius.card),
            color = tokens.backgroundCard,
            border = BorderStroke(0.5.dp, tokens.border),
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Send to another device",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = tokens.textPrimary
                )
                Text(
                    text = "Enter the 6-character code shown on your TV (“Pair device”) or in Web → Settings. Your saved server address and token will be sent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )

                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(8)
                    },
                    label = { Text("Pairing code") },
                    placeholder = { Text("e.g. K7M2XQ") },
                    singleLine = true,
                    enabled = !sending && !sent,
                    isError = isError,
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 20.sp,
                        letterSpacing = 4.sp,
                        color = tokens.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AstryxRadius.element)
                )

                resultMessage?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) tokens.error else tokens.success
                    )
                }

                Button(
                    onClick = {
                        sending = true
                        resultMessage = null
                        scope.launch {
                            when (val r = viewModel.sendPairing(code)) {
                                is PairApi.SendResult.Ok -> {
                                    isError = false
                                    resultMessage = "Sent! The other device is now signed in."
                                }
                                is PairApi.SendResult.Error -> {
                                    isError = true
                                    resultMessage = r.message
                                }
                            }
                            sending = false
                        }
                    },
                    enabled = !sending && code.trim().length >= 4 && !sent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = tokens.onAccent
                    )
                ) {
                    Text(if (sending) "Sending…" else "Send", style = MaterialTheme.typography.labelLarge)
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                ) {
                    Text(
                        if (sent) "Done" else "Cancel",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textPrimary
                    )
                }
            }
        }
    }
}
