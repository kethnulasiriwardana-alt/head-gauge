package com.fortechz.apexdrive.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/** All colours for one look. Day: factory-style white and grey, red for warnings. Night: all red, BMW-style. */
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

/**
 * Night: everything lit in red, like BMW instrument lighting. Warnings stand out in
 * white (danger) and amber (low), since red is used for everything else.
 */
val NightPalette = DashPalette(
    isNight = true,
    bg = Color(0xFF000000),
    tileTop = Color(0xFF161212),
    tileBottom = Color(0xFF030202),
    tileBorder = Color(0xFF150D0C),
    tileHighlight = Color(0xFF4A1E18),
    track = Color(0xFF0C0605),
    fill = listOf(Color(0xFF2A0804), Color(0xFF9E1E0E), Color(0xFFFF3A1F)),
    pointer = Color(0xFFFF3A1F),
    tick = Color(0xFFE0321A),
    label = Color(0xFFE0321A),
    value = Color(0xFFFF4326),
    unit = Color(0xFFC22C17),
    title = Color(0xFFE0321A),
    text = Color(0xFFFF4326),
    muted = Color(0xFF8E2112),
    accent = Color(0xFFFF3A1F),
    red = Color(0xFFF2F2F2),
    yellow = Color(0xFFFF9A2E),
    green = Color(0xFFE0321A),
    barUp = Color(0xFFE0321A),
    barDown = Color(0xFF8E2112),
    pillBorder = Color(0xFF3A1510),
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
