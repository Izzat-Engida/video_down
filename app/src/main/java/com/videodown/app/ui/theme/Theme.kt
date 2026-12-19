package com.videodown.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ColorScheme = darkColorScheme(
    primary = Lime,
    onPrimary = OnLime,
    primaryContainer = LimeContainer,
    onPrimaryContainer = Lime,
    background = Black,
    onBackground = TextPrimary,
    surface = Surface0C,
    onSurface = TextPrimary,
    surfaceVariant = Surface18,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = Surface0C,
    surfaceContainerHigh = Surface18,
    surfaceContainerHighest = Surface18,
    outline = Outline26,
    outlineVariant = Surface18,
    error = ErrorRed,
    scrim = Color(0xCC000000),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),   // chips, thumbnails
    medium = RoundedCornerShape(20.dp),  // download cards
    large = RoundedCornerShape(24.dp),   // "Video found" card, sheets
)

/** Colors the Material scheme has no slot for. */
@Immutable
data class ExtraColors(
    val icon: Color = IconDefault,
    val paused: Color = PausedGray,
)

val LocalExtraColors = staticCompositionLocalOf { ExtraColors() }

object VideoDownTheme {
    val extra: ExtraColors
        @Composable get() = LocalExtraColors.current
}

@Composable
fun VideoDownTheme(content: @Composable () -> Unit) {
    // Dark only: the design is OLED black. (Light theme can come later if wanted.)
    androidx.compose.runtime.CompositionLocalProvider(LocalExtraColors provides ExtraColors()) {
        MaterialTheme(
            colorScheme = ColorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
