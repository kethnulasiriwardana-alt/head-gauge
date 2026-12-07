package com.fortechz.apexdrive.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.fortechz.apexdrive.R

/** All colours for one look. Day = black with white gauges; Night = dimmed, red-lit. */
data class DashPalette(
    val isNight: Boolean,
    val bg: Color,
    val tileTop: Color,
    val tileBottom: Color,
    val tileBorder: Color,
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
    tileTop = Color(0xFF1A1A1A),
    tileBottom = Color(0xFF050505),
    tileBorder = Color(0xFF3A3A3A),
    track = Color(0xFF141414),
    fill = listOf(Color(0xFF5A5A5A), Color(0xFFD9D9D9), Color(0xFFFFFFFF)),
    pointer = Color(0xFFFFFFFF),
    tick = Color(0xFFFFFFFF),
    label = Color(0xFFFFFFFF),
    value = Color(0xFFFFFFFF),
    unit = Color(0xFFBDBDBD),
    title = Color(0xFFFFFFFF),
    text = Color(0xFFFFFFFF),
    muted = Color(0xFF9A9A9A),
    accent = Color(0xFFFF2A2A),
    red = Color(0xFFFF2A2A),
    yellow = Color(0xFFFFC21A),
    green = Color(0xFF22D36B),
    barUp = Color(0xFFFFFFFF),
    barDown = Color(0xFFBDBDBD),
    pillBorder = Color(0xFF3C3C3C),
    glow = null,
)

val NightPalette = DashPalette(
    isNight = true,
    bg = Color(0xFF000000),
    tileTop = Color(0xFF0E0708),
    tileBottom = Color(0xFF030102),
    tileBorder = Color(0xFF2A1214),
    track = Color(0xFF0D0607),
    fill = listOf(Color(0xFF3A0507), Color(0xFFA5121A), Color(0xFFE8323A)),
    pointer = Color(0xFFF0D6D8),
    tick = Color(0xFF8A6A6D),
    label = Color(0xFFA88A8D),
    value = Color(0xFFEFD9DA),
    unit = Color(0xFF8A6A6D),
    title = Color(0xFFB8999C),
    text = Color(0xFFE6C9CB),
    muted = Color(0xFF7A5A5D),
    accent = Color(0xFFE0262C),
    red = Color(0xFFE0262C),
    yellow = Color(0xFFC99A1C),
    green = Color(0xFF1FA85A),
    barUp = Color(0xFFC0393F),
    barDown = Color(0xFF7E2A2E),
    pillBorder = Color(0xFF2E1618),
    glow = Color(0x8CE0262C),
)

val LocalPalette = staticCompositionLocalOf { DayPalette }

val Anton = FontFamily(Font(R.font.anton))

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
