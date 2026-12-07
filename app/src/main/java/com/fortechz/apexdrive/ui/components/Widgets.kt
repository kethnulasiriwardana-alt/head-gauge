package com.fortechz.apexdrive.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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

/** 1 when steady; when [blink] is on, fades on and off about once a second. */
@Composable
private fun blinkAlpha(blink: Boolean): Float {
    if (!blink) return 1f
    val alpha by rememberInfiniteTransition(label = "blink").animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
        label = "blinkAlpha",
    )
    return alpha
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
