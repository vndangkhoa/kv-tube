package com.kvtube.android.ui.theme

import androidx.compose.ui.graphics.Color

/*
 * Semantic color aliases resolved from the Apple HIG Cinema Obsidian / Alabaster palette
 * (see Astryx.kt) so existing references adopt the new appearance seamlessly.
 */

// Dark
val YTBackgroundDark = AstryxDark.backgroundBody
val YTSurfaceDark = AstryxDark.backgroundCard
val YTHoverDark = AstryxDark.backgroundElevated
val YTActiveDark = AstryxDark.accentMuted
val YTBorderDark = AstryxDark.borderEmphasized
val YTTextPrimaryDark = AstryxDark.textPrimary
val YTTextSecondaryDark = AstryxDark.textSecondary
val YTSearchBgDark = AstryxDark.backgroundElevated
val YTSearchBorderDark = AstryxDark.borderEmphasized
val YTSearchBtnDark = AstryxDark.backgroundElevated

// Light
val YTBackgroundLight = AstryxLight.backgroundBody
val YTSurfaceLight = AstryxLight.backgroundCard
val YTHoverLight = AstryxLight.backgroundElevated
val YTActiveLight = AstryxLight.accentMuted
val YTBorderLight = AstryxLight.borderEmphasized
val YTTextPrimaryLight = AstryxLight.textPrimary
val YTTextSecondaryLight = AstryxLight.textSecondary
val YTSearchBgLight = AstryxLight.backgroundElevated
val YTSearchBorderLight = AstryxLight.borderEmphasized
val YTSearchBtnLight = AstryxLight.backgroundElevated

/** Accessible Crimson Cinema fill (5.6:1 contrast with white text). */
val YTBrandRed = Color(0xFFD70015)

/** High-legibility Crimson Cinema tint for dark surfaces (5.8:1 on #0B0B0D). */
val YTBrandRedTintDark = Color(0xFFFF453A)

/** Info blue (Apple systemBlue). */
val YTBlue = AstryxDark.info

// Skeleton
val SkeletonDark = AstryxDark.skeleton
val SkeletonHighlightDark = AstryxDark.accentMuted
val SkeletonLight = AstryxLight.skeleton
val SkeletonHighlightLight = AstryxLight.backgroundBody
