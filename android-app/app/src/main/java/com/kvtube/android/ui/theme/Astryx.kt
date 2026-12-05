package com.kvtube.android.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Apple HIG + Cinema Obsidian design tokens for KV-Tube Android.
 *
 * Keeps the existing [AstryxColors] / [LocalAstryx] / [AstryxRadius] token names
 * intact while upgrading to Apple's two-tier semantic surface hierarchy and
 * WCAG AA/AAA calibrated contrast roles across Dark, AMOLED, and Light modes.
 */

/** Semantic color roles resolved for one color mode. */
@Immutable
data class AstryxColors(
    val backgroundBody: Color,
    val backgroundSurface: Color,
    val backgroundCard: Color,
    val backgroundElevated: Color = backgroundSurface,
    val accent: Color,
    val accentMuted: Color,
    val onAccent: Color,
    /** Crimson Cinema fill for live badges, active progress, and primary crimson CTAs. */
    val accentCrimsonFill: Color = Color(0xFFD70015),
    /** Crimson Cinema tint for icons/text against dark or light surfaces. */
    val accentCrimsonTint: Color = Color(0xFFFF453A),
    /** Translucent fill behind chips / quiet buttons. */
    val neutralFill: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color = textSecondary,
    val textDisabled: Color,
    val iconSecondary: Color,
    val border: Color,
    val borderEmphasized: Color,
    val overlay: Color,
    val overlayHover: Color,
    val overlayPressed: Color,
    val skeleton: Color,
    val info: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val onError: Color,
    val errorMuted: Color,
)

val AstryxLight = AstryxColors(
    backgroundBody = Color(0xFFF2F2F7),
    backgroundSurface = Color(0xFFFFFFFF),
    backgroundCard = Color(0xFFFFFFFF),
    backgroundElevated = Color(0xFFE5E5EA),
    accent = Color(0xFF1D1D1F),
    accentMuted = Color(0xFFD2D2D7),
    onAccent = Color(0xFFFFFFFF),
    accentCrimsonFill = Color(0xFFD70015),
    accentCrimsonTint = Color(0xFFD70015),
    neutralFill = Color(0xFF000000).copy(alpha = 0.06f),
    textPrimary = Color(0xFF1D1D1F),
    textSecondary = Color(0xFF515154),
    textTertiary = Color(0xFF6E6E73),
    textDisabled = Color(0xFF8E8E93),
    iconSecondary = Color(0xFF515154),
    border = Color(0xFF000000).copy(alpha = 0.09f),
    borderEmphasized = Color(0xFFD2D2D7),
    overlay = Color(0xFF000000).copy(alpha = 0.45f),
    overlayHover = Color(0xFF000000).copy(alpha = 0.05f),
    overlayPressed = Color(0xFF000000).copy(alpha = 0.10f),
    skeleton = Color(0xFFE5E5EA),
    info = Color(0xFF0071E3),
    success = Color(0xFF1E8E3E),
    warning = Color(0xFFC97A00),
    error = Color(0xFFD70015),
    onError = Color(0xFFFFFFFF),
    errorMuted = Color(0xFFD70015).copy(alpha = 0.14f),
)

val AstryxDark = AstryxColors(
    backgroundBody = Color(0xFF0B0B0D),
    backgroundSurface = Color(0xFF161619),
    backgroundCard = Color(0xFF161619),
    backgroundElevated = Color(0xFF222226),
    accent = Color(0xFFF5F5F7),
    accentMuted = Color(0xFF2C2C2E),
    onAccent = Color(0xFF0B0B0D),
    accentCrimsonFill = Color(0xFFD70015),
    accentCrimsonTint = Color(0xFFFF453A),
    neutralFill = Color(0xFFFFFFFF).copy(alpha = 0.10f),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFFA1A1A6),
    textTertiary = Color(0xFF7E7E85),
    textDisabled = Color(0xFF5A5A60),
    iconSecondary = Color(0xFFA1A1A6),
    border = Color(0xFFFFFFFF).copy(alpha = 0.10f),
    borderEmphasized = Color(0xFF2C2C2E),
    overlay = Color(0xFF000000).copy(alpha = 0.78f),
    overlayHover = Color(0xFFFFFFFF).copy(alpha = 0.07f),
    overlayPressed = Color(0xFFFFFFFF).copy(alpha = 0.14f),
    skeleton = Color(0xFF222226),
    info = Color(0xFF0A84FF),
    success = Color(0xFF30D158),
    warning = Color(0xFFFF9F0A),
    error = Color(0xFFFF453A),
    onError = Color(0xFF0B0B0D),
    errorMuted = Color(0xFFFF453A).copy(alpha = 0.18f),
)

/** True-black variant for OLED panels. */
val AstryxAmoled = AstryxDark.copy(
    backgroundBody = Color(0xFF000000),
    backgroundSurface = Color(0xFF111113),
    backgroundCard = Color(0xFF111113),
    backgroundElevated = Color(0xFF1C1C1F),
)

/** Apple-calibrated continuous radius tokens. */
object AstryxRadius {
    val inner = 8.dp       // badges, icon tiles, small marks
    val element = 12.dp    // buttons, inputs, chips, compact thumbnails
    val container = 14.dp  // video cards, thumbnails, menus
    val card = 18.dp       // grouped cards, floating panels
    val page = 28.dp       // sheets / hero surfaces
}

/** Motion tokens calibrated to Apple spring/ease timing. */
object AstryxMotion {
    const val FAST_MS = 125
    const val MEDIUM_MS = 280
    const val SLOW_MS = 650
}

/** 4dp-based spacing ramp. */
object AstryxSpacing {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 20.dp
    val s6 = 24.dp
}

val LocalAstryx = staticCompositionLocalOf { AstryxDark }
