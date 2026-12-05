package com.kvtube.android.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kvtube.android.R

/**
 * Apple Dynamic Type proportions paired with Figtree (with Roboto per-glyph
 * fallback for Vietnamese diacritics).
 *
 * Enforces an 11sp floor across every scale role and SF-Pro optical tracking.
 */
val FigtreeFamily = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold)
)

@Suppress("unused")
val RobotoFamily = FigtreeFamily // legacy alias used across the app

private fun style(
    size: Double,
    weight: FontWeight,
    line: Double,
    tracking: Double = 0.0
) = TextStyle(
    fontFamily = FigtreeFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp
)

val Typography = Typography(
    displayLarge = style(34.0, FontWeight.Bold, 41.0, tracking = -0.40),
    displayMedium = style(28.0, FontWeight.Bold, 34.0, tracking = -0.35),
    displaySmall = style(22.0, FontWeight.Bold, 28.0, tracking = -0.26),
    headlineLarge = style(34.0, FontWeight.Bold, 41.0, tracking = -0.40),
    headlineMedium = style(28.0, FontWeight.Bold, 34.0, tracking = -0.35),
    headlineSmall = style(22.0, FontWeight.Bold, 28.0, tracking = -0.26),
    titleLarge = style(22.0, FontWeight.Bold, 28.0, tracking = -0.26),
    titleMedium = style(17.0, FontWeight.SemiBold, 22.0, tracking = -0.30),
    titleSmall = style(15.0, FontWeight.SemiBold, 20.0, tracking = -0.20),
    bodyLarge = style(17.0, FontWeight.Normal, 22.0, tracking = -0.30),
    bodyMedium = style(15.0, FontWeight.Normal, 20.0, tracking = -0.20),
    bodySmall = style(13.0, FontWeight.Normal, 18.0, tracking = -0.08),
    labelLarge = style(15.0, FontWeight.SemiBold, 20.0, tracking = -0.15),
    labelMedium = style(12.0, FontWeight.Medium, 16.0, tracking = 0.0),
    labelSmall = style(11.0, FontWeight.Medium, 14.0, tracking = 0.06)
)
