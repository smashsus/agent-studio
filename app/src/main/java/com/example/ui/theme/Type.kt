package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

// Static TTFs: map Normal only so Compose FontSynthesis cleanly differentiates SemiBold/Medium weights.
val SpaceGroteskFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal)
)

val InterFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal)
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal)
)

private fun inter(
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    tracking: Double = 0.0
) = TextStyle(
    fontFamily = InterFamily,
    fontWeight = weight,
    fontSynthesis = FontSynthesis.All,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp
)

/**
 * Square-style editorial ramp: a tight, large display face against small
 * wide-tracked labels. Inter throughout, with JetBrains Mono for metadata.
 */
val SwissTypography = Typography(
    displayLarge = inter(34, 38, FontWeight.Bold, -1.2),
    displayMedium = inter(30, 34, FontWeight.Bold, -0.9),
    displaySmall = inter(28, 32, FontWeight.Bold, -0.8),
    headlineLarge = inter(27, 31, FontWeight.Bold, -0.8),
    headlineMedium = inter(23, 28, FontWeight.SemiBold, -0.5),
    headlineSmall = inter(21, 26, FontWeight.SemiBold, -0.4),
    titleLarge = inter(19, 24, FontWeight.SemiBold, -0.3),
    titleMedium = inter(16, 22, FontWeight.Medium, -0.15),
    titleSmall = inter(14, 20, FontWeight.Medium, -0.1),
    bodyLarge = inter(15, 22, FontWeight.Normal),
    bodyMedium = inter(14, 20, FontWeight.Normal),
    bodySmall = inter(13, 18, FontWeight.Normal),
    labelLarge = inter(11, 15, FontWeight.SemiBold, 1.1),
    labelMedium = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Normal,
        fontSynthesis = FontSynthesis.All,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = inter(12, 15, FontWeight.Medium, 0.2)
)
