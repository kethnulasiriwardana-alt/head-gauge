package com.fortechz.apexdrive.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/** All colours for one look: factory-style black, white and grey, with red kept for warnings. */
data class DashPalette(
    val isNight: Boolean,
    val bg: Color,
    val tileTop: Color,
    val tileBottom: Color,
    val tileBorder: Color,
    /** Light edge along the top of each tile, for the glossy bevel. */
    val tileHighlight: Color,
    val track: Color,
    val fill: List<Color>,
    val pointer: Color,
    val tick: Color,
    val label: Color,
    val value: Color,
    val unit: Color,
    val title: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val red: Color,
    val yellow: Color,
    val green: Color,
    val barUp: Color,
    val barDown: Color,
    val pillBorder: Color,
    /** Glow colour behind big numbers, or null for none. */
    val glow: Color?,
)

val DayPalette = DashPalette(
    isNight = false,
    bg = Color(0xFF000000),
    tileTop = Color(0xFF2A2B2D),
    tileBottom = Color(0xFF060606),
    tileBorder = Color(0xFF1E1F21),
    tileHighlight = Color(0xFF707276),
    track = Color(0xFF101011),
    fill = listOf(Color(0xFF2E2F31), Color(0xFF9A9CA0), Color(0xFFFFFFFF)),
    pointer = Color(0xFFFFFFFF),
    tick = Color(0xFFE8E8E8),
    label = Color(0xFFE8E8E8),
    value = Color(0xFFFFFFFF),
    unit = Color(0xFFD0D0D0),
    title = Color(0xFFE8E8E8),
    text = Color(0xFFFFFFFF),
    muted = Color(0xFF8C8E92),
    accent = Color(0xFFE60012),
    red = Color(0xFFE3262B),
    yellow = Color(0xFFE08A2C),
    green = Color(0xFF3FB96B),
    barUp = Color(0xFFE8E8E8),
    barDown = Color(0xFF8C8E92),
    pillBorder = Color(0xFF3A3B3E),
    glow = null,
)

/** Same look, dimmed so it doesn't dazzle at night. */
val NightPalette = DashPalette(
    isNight = true,
    bg = Color(0xFF000000),
    tileTop = Color(0xFF17181A),
    tileBottom = Color(0xFF030303),
    tileBorder = Color(0xFF141415),
    tileHighlight = Color(0xFF3C3D40),
    track = Color(0xFF0A0A0B),
    fill = listOf(Color(0xFF1C1D1F), Color(0xFF606266), Color(0xFFBDBEC0)),
    pointer = Color(0xFFBDBEC0),
    tick = Color(0xFF9A9B9E),
    label = Color(0xFF9A9B9E),
    value = Color(0xFFCFD0D2),
    unit = Color(0xFF8A8B8E),
    title = Color(0xFF9A9B9E),
    text = Color(0xFFC4C5C7),
    muted = Color(0xFF606266),
    accent = Color(0xFFB8101A),
    red = Color(0xFFB8282C),
    yellow = Color(0xFFA8661F),
    green = Color(0xFF2E8A50),
    barUp = Color(0xFF9A9B9E),
    barDown = Color(0xFF55575A),
    pillBorder = Color(0xFF26272A),
    glow = null,
)

val LocalPalette = staticCompositionLocalOf { DayPalette }

/** Clean sans-serif, like a factory display. */
val DashFont = FontFamily.SansSerif

@Composable
fun ApexTheme(palette: DashPalette, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = Color.White,
        secondary = palette.accent,
        background = palette.bg,
        onBackground = palette.text,
        surface = palette.tileTop,
        onSurface = palette.text,
        surfaceVariant = palette.tileTop,
        onSurfaceVariant = palette.muted,
        outline = palette.tileBorder,
    )
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
