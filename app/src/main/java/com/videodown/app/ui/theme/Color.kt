package com.videodown.app.ui.theme

import androidx.compose.ui.graphics.Color

// "OLED Cinema + lime" palette — the single source of truth for colors.
// Screens never use these directly; they read MaterialTheme.colorScheme / VideoDownTheme.extra.

val Black = Color(0xFF000000)          // background (true black saves power on OLED)
val Surface0C = Color(0xFF0C0C0D)      // cards, sheets
val Surface18 = Color(0xFF181818)      // address bar, chips, icon buttons, dividers
val Outline26 = Color(0xFF26262B)      // card borders, progress track
val Lime = Color(0xFFA3E635)           // primary: main buttons, badges, progress
val OnLime = Color(0xFF0A0A0A)         // text/icons on lime
val LimeContainer = Color(0xFF1F2A12)  // selected chip, active nav item
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)
val IconDefault = Color(0xFFCBD5E1)
val PausedGray = Color(0xFF64748B)
val ErrorRed = Color(0xFFF87171)
