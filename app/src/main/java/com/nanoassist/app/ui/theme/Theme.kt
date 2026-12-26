package com.nanoassist.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBg = Color(0xFF0B1020)
val SurfaceDark = Color(0xFF131A2E)
val SurfaceElevated = Color(0xFF1B243E)
val SurfaceBorder = Color(0xFF283457)
val IndigoAccent = Color(0xFF818CF8)
val CyanAccent = Color(0xFF38BDF8)
val AmberTorch = Color(0xFFFBBF24)
val EmeraldOffline = Color(0xFF34D399)
val CoralAlert = Color(0xFFF87171)
val TextPrimary = Color(0xFFF1F5F9)
val TextMuted = Color(0xFF94A3B8)

private val NanoDarkColorScheme = darkColorScheme(
    primary = IndigoAccent,
    onPrimary = Color(0xFF0B1020),
    primaryContainer = Color(0xFF24305A),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = CyanAccent,
    onSecondary = Color(0xFF071928),
    secondaryContainer = Color(0xFF10344A),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = AmberTorch,
    onTertiary = Color(0xFF291A00),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextMuted,
    outline = SurfaceBorder,
    error = CoralAlert
)

@Composable
fun NanoAssistTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NanoDarkColorScheme,
        content = content
    )
}
