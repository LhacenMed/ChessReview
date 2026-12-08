package com.lhacenmed.chessreview.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// The desktop analyzer's palette: graphite neutrals, one amber accent, and its wooden board.
val Background = Color(0xFF141415)
val Surface = Color(0xFF19191B)
val Raised = Color(0xFF232325)
val Hairline = Color(0xFF2B2B2E)
val TextPrimary = Color(0xFFEDEDEF)
val TextSecondary = Color(0xFFA1A1A6)
val TextMuted = Color(0xFF6E6E73)
val Accent = Color(0xFFE8A33D)
val Danger = Color(0xFFE5675C)
val LightSquare = Color(0xFFE6D2B0)
val DarkSquare = Color(0xFFA8805C)

@Composable
fun ChessReviewTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color(0xFF1A1205),
            background = Background,
            onBackground = TextPrimary,
            surface = Surface,
            onSurface = TextPrimary,
            surfaceVariant = Raised,
            onSurfaceVariant = TextSecondary,
            surfaceContainer = Surface,
            surfaceContainerHigh = Raised,
            secondaryContainer = Raised,
            onSecondaryContainer = TextPrimary,
            outline = Hairline,
            outlineVariant = Hairline,
            error = Danger,
        ),
        content = content,
    )
}
