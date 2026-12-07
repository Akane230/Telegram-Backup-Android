package com.example.telegrambackupandroid.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.telegrambackupandroid.R

internal val NeonTypography = Typography(
    displayLarge = roboto(36, 44, FontWeight.Bold, -.25),
    displayMedium = roboto(36, 44, FontWeight.Bold, -.25),
    displaySmall = roboto(28, 36, FontWeight.Bold, -.25),
    headlineLarge = roboto(24, 32, FontWeight.SemiBold),
    headlineMedium = roboto(22, 28, FontWeight.SemiBold),
    headlineSmall = roboto(22, 28, FontWeight.SemiBold),
    titleLarge = roboto(20, 26, FontWeight.SemiBold),
    titleMedium = roboto(16, 24, FontWeight.SemiBold, .15),
    titleSmall = roboto(14, 20, FontWeight.SemiBold, .1),
    bodyLarge = roboto(16, 24, FontWeight.Normal, .25),
    bodyMedium = roboto(14, 20, FontWeight.Normal, .25),
    bodySmall = roboto(12, 16, FontWeight.Normal, .4),
    labelLarge = roboto(14, 20, FontWeight.SemiBold, .1),
    labelMedium = roboto(12, 16, FontWeight.SemiBold, .5),
    labelSmall = roboto(11, 16, FontWeight.Medium, .5)
)

@OptIn(ExperimentalTextApi::class)
internal val NeonMono = roboto(13, 18, FontWeight.Medium).copy(
    fontFamily = FontFamily(
        Font(
            R.font.roboto_mono,
            weight = FontWeight.Medium,
            variationSettings = FontVariation.Settings(FontVariation.weight(500))
        )
    )
)

private fun roboto(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    fontFeatureSettings = "tnum"
)
