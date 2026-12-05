package com.kvtube.android.ui.theme

import android.app.Activity
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private fun AstryxColors.toScheme(dark: Boolean): ColorScheme {
    val fill = neutralFill.compositeOver(backgroundBody)
    val borderSolid = border.compositeOver(backgroundBody)
    return if (dark) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentMuted,
            onPrimaryContainer = textPrimary,
            secondary = textSecondary,
            onSecondary = onAccent,
            tertiary = info,
            background = backgroundBody,
            onBackground = textPrimary,
            surface = backgroundCard,
            onSurface = textPrimary,
            surfaceVariant = backgroundElevated,
            onSurfaceVariant = textSecondary,
            surfaceContainerLowest = backgroundBody,
            surfaceContainerLow = backgroundCard,
            surfaceContainer = backgroundSurface,
            surfaceContainerHigh = backgroundElevated,
            surfaceContainerHighest = fill,
            outline = borderEmphasized,
            outlineVariant = borderSolid,
            error = error,
            onError = onError,
            errorContainer = errorMuted,
            scrim = overlay,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentMuted,
            onPrimaryContainer = textPrimary,
            secondary = textSecondary,
            onSecondary = onAccent,
            tertiary = info,
            background = backgroundBody,
            onBackground = textPrimary,
            surface = backgroundCard,
            onSurface = textPrimary,
            surfaceVariant = backgroundElevated,
            onSurfaceVariant = textSecondary,
            surfaceContainerLowest = backgroundSurface,
            surfaceContainerLow = backgroundCard,
            surfaceContainer = backgroundSurface,
            surfaceContainerHigh = backgroundElevated,
            surfaceContainerHighest = fill,
            outline = borderEmphasized,
            outlineVariant = borderSolid,
            error = error,
            onError = onError,
            errorContainer = errorMuted,
            scrim = overlay,
        )
    }
}

/** Apple continuous radius roles mapped to Material shape tokens. */
val AstryxShapes = Shapes(
    extraSmall = RoundedCornerShape(AstryxRadius.inner),
    small = RoundedCornerShape(AstryxRadius.element),
    medium = RoundedCornerShape(AstryxRadius.container),
    large = RoundedCornerShape(AstryxRadius.card),
    extraLarge = RoundedCornerShape(AstryxRadius.page),
)

@Composable
fun KVTubeTheme(
    themeMode: String = "dark",
    content: @Composable () -> Unit
) {
    val isAmoled = themeMode == "amoled"
    val darkTheme = when (themeMode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }
    val tokens = when {
        isAmoled -> AstryxAmoled
        darkTheme -> AstryxDark
        else -> AstryxLight
    }
    val colorScheme = tokens.toScheme(dark = darkTheme || isAmoled)

    val view = LocalView.current
    val context = LocalContext.current
    val isDarkSurface = darkTheme || isAmoled

    val reduceMotion = remember(context, view.isInEditMode) {
        if (view.isInEditMode) {
            false
        } else {
            runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                ) == 0f
            }.getOrDefault(false)
        }
    }

    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.Transparent.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDarkSurface
                isAppearanceLightNavigationBars = !isDarkSurface
            }
        }
    }

    CompositionLocalProvider(
        LocalAstryx provides tokens,
        LocalIsDarkGlassTheme provides isDarkSurface,
        LocalIsAmoledGlassTheme provides isAmoled,
        LocalReduceMotion provides reduceMotion,
        LocalReduceTransparency provides false,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AstryxShapes,
            content = content
        )
    }
}

/** Convenience accessor for the semantic tokens inside composables. */
val astryx: AstryxColors
    @Composable get() = LocalAstryx.current
