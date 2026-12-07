package com.fortechz.apexdrive.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fortechz.apexdrive.R
import com.fortechz.apexdrive.tracking.SatInfo
import kotlinx.coroutines.delay
import com.fortechz.apexdrive.ui.theme.DashFont
import com.fortechz.apexdrive.ui.theme.LocalPalette

@Composable
fun Label(text: String, color: Color? = null, size: TextUnit = 12.sp, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Text(
        text, modifier = modifier, color = color ?: p.muted,
        style = TextStyle(fontSize = size, fontWeight = FontWeight.Medium, letterSpacing = 1.sp),
    )
}

@Composable
fun Big(text: String, color: Color? = null, size: TextUnit = 28.sp, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Text(text, modifier = modifier, color = color ?: p.value, style = TextStyle(fontFamily = DashFont, fontWeight = FontWeight.Medium, fontSize = size))
}

@Composable
fun Body(text: String, color: Color? = null, size: TextUnit = 14.sp, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Text(text, modifier = modifier, color = color ?: p.text, style = TextStyle(fontSize = size, fontWeight = FontWeight.SemiBold))
}

/** Rounded pill button; [on] rings it in the accent colour. */
@Composable
fun Pill(text: String, on: Boolean = false, color: Color? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    val accent = color ?: p.accent
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .background(Brush.verticalGradient(listOf(p.tileTop, p.tileBottom)), shape)
            .border(if (on) 2.dp else 1.dp, if (on) accent else p.pillBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = if (on) p.text else p.muted,
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp),
        )
    }
}

@Composable
fun Dot(color: Color, blink: Boolean = false) {
    Box(Modifier.size(9.dp).alpha(blinkAlpha(blink)).background(color, CircleShape))
}

/** GPS crosshair icon for the GPS signal light. Blinks while there's no GPS signal. */
@Composable
fun GpsIcon(color: Color, blink: Boolean = false) {
    Icon(
        painter = painterResource(R.drawable.ic_gps),
        contentDescription = if (blink) "No GPS signal" else "GPS connected",
        tint = color,
        modifier = Modifier.size(20.dp).alpha(blinkAlpha(blink)),
    )
}

/**
 * GPS reception next to the GPS light: four rising bars, the number of satellites used for
 * the position, and how many speed readings a second the GPS chip is delivering. Weak reception (one bar or none) shows in amber.
 */
@Composable
fun SatSignal(sats: SatInfo) {
    val p = LocalPalette.current
    val lit = if (sats.bars <= 1) p.yellow else p.text
    val off = p.muted.copy(alpha = 0.3f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = 20.dp, height = 16.dp)) {
            val gap = size.width / 13f
            val w = gap * 2f
            for (i in 0 until 4) {
                val h = size.height * (i + 1) / 4f
                drawRect(
                    if (i < sats.bars) lit else off,
                    topLeft = Offset(i * (w + gap), size.height - h),
                    size = Size(w, h),
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        val rate = if (sats.hz > 0) " · ${sats.hz} HZ" else ""
        Label("${sats.used} SAT$rate", if (sats.bars <= 1) p.yellow else p.muted)
    }
}

/**
 * 1 when steady; when [blink] is on, switches on and off twice a second.
 * A simple on/off step (not a smooth fade) so a slow head unit only redraws twice a second.
 */
@Composable
private fun blinkAlpha(blink: Boolean): Float {
    if (!blink) return 1f
    var on by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            on = !on
        }
    }
    return if (on) 1f else 0.15f
}

/** Card used on the list screens. */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Tile(modifier) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Label(title)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, decimal: Boolean = true) {
    AppField(label, value, onChange, modifier, if (decimal) KeyboardType.Decimal else KeyboardType.Number)
}

@Composable
fun AppField(
    label: String, value: String, onChange: (String) -> Unit,
    modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text,
) {
    val p = LocalPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = modifier,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = p.accent,
            unfocusedBorderColor = p.tileBorder,
            focusedLabelColor = p.accent,
            unfocusedLabelColor = p.muted,
            cursorColor = p.accent,
            focusedTextColor = p.text,
            unfocusedTextColor = p.text,
        ),
    )
}

/** Thin progress bar used for reminders. */
@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(modifier.height(5.dp).background(p.track, RoundedCornerShape(3.dp))) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(5.dp)
                .background(color, RoundedCornerShape(3.dp))
        )
    }
}

fun String.toDoubleOrNullSafe(): Double? = replace(",", "").trim().toDoubleOrNull()
