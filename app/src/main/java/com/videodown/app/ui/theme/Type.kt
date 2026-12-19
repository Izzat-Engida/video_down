package com.videodown.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.videodown.app.R

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
)

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = Inter,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = tracking.em,
)

// Type scale from the design (PLAN.md, Step 0).
val AppTypography = Typography(
    displaySmall = style(32, 40, FontWeight.ExtraBold, -0.02),   // "Downloads" header
    headlineSmall = style(22, 28, FontWeight.Bold, -0.01),       // page / video titles
    titleMedium = style(18, 24, FontWeight.Bold),                // section headers ("Saved")
    titleSmall = style(16, 24, FontWeight.SemiBold),             // list item titles
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),               // secondary lines
    labelLarge = style(16, 24, FontWeight.Bold),                 // big buttons
    labelMedium = style(14, 20, FontWeight.SemiBold),            // links, chips
    labelSmall = style(12, 16, FontWeight.SemiBold),             // badges, durations
)
