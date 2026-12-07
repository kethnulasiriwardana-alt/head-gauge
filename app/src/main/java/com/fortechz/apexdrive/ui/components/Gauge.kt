package com.fortechz.apexdrive.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.fortechz.apexdrive.R
import com.fortechz.apexdrive.ui.theme.DashPalette
import com.fortechz.apexdrive.ui.theme.LocalPalette
import kotlin.math.cos
import kotlin.math.sin

enum class ZoneKind { RED, YELLOW, GREEN }

data class Zone(val from: Double, val to: Double, val kind: ZoneKind)

fun DashPalette.zoneColor(k: ZoneKind): Color = when (k) {
    ZoneKind.RED -> red
    ZoneKind.YELLOW -> yellow
    ZoneKind.GREEN -> green
}

/** Rounded dashboard tile behind every gauge. */
@Composable
fun Tile(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .background(Brush.verticalGradient(listOf(p.tileTop, p.tileBottom)), shape)
            .border(1.5.dp, p.tileBorder, shape),
        content = content,
    )
}

/** Shared paints / typefaces for drawing text on gauges. */
class GaugeFonts(val anton: Typeface, val sans: Typeface)

@Composable
fun rememberGaugeFonts(): GaugeFonts {
    val ctx = LocalContext.current
    return remember {
        GaugeFonts(
            anton = ResourcesCompat.getFont(ctx, R.font.anton) ?: Typeface.DEFAULT_BOLD,
            sans = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD),
        )
    }
}

/**
 * Maps the 392×262 design canvas used in the mockup onto whatever size the tile is,
 * so gauges look the same on 1024×600 and 1280×720 head units.
 */
class Design(scope: DrawScope) {
    val s: Float = minOf(scope.size.width / W, scope.size.height / H)
    private val ox = (scope.size.width - W * s) / 2f
    private val oy = (scope.size.height - H * s) / 2f
    fun x(v: Float) = ox + v * s
    fun y(v: Float) = oy + v * s
    fun pt(cx: Float, cy: Float, r: Float, deg: Float): Offset {
        val a = Math.toRadians(deg.toDouble())
        return Offset(x(cx + r * cos(a).toFloat()), y(cy + r * sin(a).toFloat()))
    }

    companion object {
        const val W = 392f
        const val H = 262f
    }
}

fun DrawScope.text(
    d: Design, str: String, x: Float, y: Float, sizeDesign: Float, color: Color, face: Typeface,
    align: Paint.Align = Paint.Align.CENTER, spacing: Float = 0f, glow: Color? = null,
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        textSize = sizeDesign * d.s
        typeface = face
        textAlign = align
        letterSpacing = spacing
        if (glow != null) setShadowLayer(14f * d.s, 0f, 0f, glow.toArgb())
    }
    drawIntoCanvas { it.nativeCanvas.drawText(str, d.x(x), d.y(y), paint) }
}

/**
 * Round gauge: grey track, gradient fill up to the value, a pointer line, tick marks with
 * coloured zones (red = max limit, yellow = low, green = good), and the reading in the middle.
 */
@Composable
fun Gauge(
    title: String,
    min: Double,
    max: Double,
    value: Double,
    divisions: Int,
    labels: List<String>,
    valueText: String,
    modifier: Modifier = Modifier,
    zones: List<Zone> = emptyList(),
    unit: String? = null,
    sub: String? = null,
    subColor: Color? = null,
    bigSize: Float = 54f,
    ends: Pair<String, String>? = null,
    leftEndColor: Color? = null,
) {
    val p = LocalPalette.current
    val fonts = rememberGaugeFonts()
    Tile(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val d = Design(this)
            val cx = 196f; val cy = 174f; val r1 = 104f; val r0 = 66f
            val a0 = 168f; val sweep = 204f
            fun ang(v: Double) = a0 + sweep * ((v.coerceIn(min, max) - min) / (max - min)).toFloat()

            fun arc(r: Float, start: Float, sw: Float, width: Float, brush: Brush? = null, color: Color = Color.Unspecified) {
                val tl = Offset(d.x(cx - r), d.y(cy - r))
                val sz = Size(2 * r * d.s, 2 * r * d.s)
                val st = Stroke(width = width * d.s, cap = StrokeCap.Butt)
                if (brush != null) drawArc(brush, start, sw, false, tl, sz, style = st)
                else drawArc(color, start, sw, false, tl, sz, style = st)
            }

            val mid = (r0 + r1) / 2f
            // Track
            arc(mid, a0, sweep, r1 - r0, color = p.track)
            // Coloured zone bands just outside the track
            zones.forEach { z ->
                val s0 = ang(z.from)
                arc(r1 + 6f, s0, ang(z.to) - s0, 6f, color = p.zoneColor(z.kind))
            }
            // Value fill
            val fillBrush = Brush.linearGradient(
                p.fill,
                start = Offset(d.x(cx - r1), d.y(cy + r1 * 0.3f)),
                end = Offset(d.x(cx + r1), d.y(cy - r1)),
            )
            val va = ang(value)
            if (va > a0) arc(mid, a0, va - a0, r1 - r0, brush = fillBrush)
            // Pointer
            drawLine(p.pointer, d.pt(cx, cy, r0 - 4f, va), d.pt(cx, cy, r1 + 2f, va),
                strokeWidth = 3.5f * d.s, cap = StrokeCap.Round)

            // Ticks + labels
            val halfSteps = divisions * 2
            for (i in 0..halfSteps) {
                val v = min + (max - min) * i / halfSteps
                val a = ang(v)
                val major = i % 2 == 0
                val zc = zones.firstOrNull { v >= it.from && v <= it.to }?.let { p.zoneColor(it.kind) }
                drawLine(
                    zc ?: p.tick,
                    d.pt(cx, cy, r1 + 12f, a),
                    d.pt(cx, cy, r1 + if (major) 28f else 20f, a),
                    strokeWidth = (if (major) 3.2f else 1.8f) * d.s,
                    cap = StrokeCap.Round,
                )
                if (major) {
                    val lb = labels.getOrNull(i / 2)
                    if (!lb.isNullOrEmpty()) {
                        val o = Offset(cx + (r1 + 40f) * cos(Math.toRadians(a.toDouble())).toFloat(),
                            cy + (r1 + 40f) * sin(Math.toRadians(a.toDouble())).toFloat())
                        text(d, lb, o.x, o.y + 6f, 17f, zc ?: p.label, fonts.anton)
                    }
                }
            }

            // Readout
            if (unit != null) text(d, unit, cx, cy - 48f, 13f, p.unit, fonts.sans, spacing = 0.08f)
            text(d, valueText, cx, cy + 8f, bigSize, p.value, fonts.anton, glow = p.glow)
            if (sub != null) text(d, sub, cx, cy + 34f, 12f, subColor ?: p.muted, fonts.sans, spacing = 0.12f)
            text(d, title, cx, Design.H - 16f, 15f, p.title, fonts.sans, spacing = 0.2f)

            if (ends != null) {
                val l = Offset(cx + (r1 + 16f) * cos(Math.toRadians(a0.toDouble())).toFloat(),
                    cy + (r1 + 16f) * sin(Math.toRadians(a0.toDouble())).toFloat())
                val r = Offset(cx + (r1 + 16f) * cos(Math.toRadians((a0 + sweep).toDouble())).toFloat(),
                    cy + (r1 + 16f) * sin(Math.toRadians((a0 + sweep).toDouble())).toFloat())
                text(d, ends.first, l.x - 6f, l.y + 26f, 18f, leftEndColor ?: p.label, fonts.anton)
                text(d, ends.second, r.x + 6f, r.y + 26f, 18f, p.label, fonts.anton)
            }
        }
    }
}

/** Bar history of acceleration (up) and braking (down) from GPS, with the current g and score. */
@Composable
fun AccelBars(history: List<Double>, currentG: Double, score: Int, scoreColor: Color, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val fonts = rememberGaugeFonts()
    Tile(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val d = Design(this)
            val x0 = 70f; val top = 40f; val bot = 198f; val mid = (top + bot) / 2f
            text(d, "ACC", x0 - 14f, top + 6f, 16f, p.label, fonts.anton, Paint.Align.RIGHT)
            text(d, "BRK", x0 - 14f, bot + 6f, 16f, p.label, fonts.anton, Paint.Align.RIGHT)
            for (i in 0..8) {
                val y = top + (bot - top) * i / 8f
                drawLine(p.tick, Offset(d.x(x0), d.y(y)), Offset(d.x(x0 + if (i % 4 == 0) 18f else 10f), d.y(y)),
                    strokeWidth = (if (i % 4 == 0) 3f else 2f) * d.s)
            }
            drawRect(Color.Black.copy(alpha = 0.35f), Offset(d.x(x0 + 30f), d.y(top)), Size(180f * d.s, (bot - top) * d.s))
            drawRect(p.tileBorder, Offset(d.x(x0 + 30f), d.y(top)), Size(180f * d.s, (bot - top) * d.s),
                style = Stroke(1.5f * d.s))
            drawLine(p.muted, Offset(d.x(x0 + 30f), d.y(mid)), Offset(d.x(x0 + 210f), d.y(mid)), strokeWidth = 1.5f * d.s)

            val bars = history.takeLast(14)
            bars.forEachIndexed { i, g ->
                val h = (kotlin.math.abs(g) / 0.5).coerceAtMost(1.0).toFloat() * (mid - top)
                val x = x0 + 38f + i * 12f
                val color = when {
                    kotlin.math.abs(g) >= 0.35 -> p.red
                    kotlin.math.abs(g) >= 0.25 -> p.yellow
                    g > 0 -> p.barUp
                    else -> p.barDown
                }
                val yTop = if (g > 0) mid - h else mid
                drawRect(color, Offset(d.x(x), d.y(yTop)), Size(8f * d.s, h * d.s))
            }

            text(d, String.format(java.util.Locale.US, "%.2f", kotlin.math.abs(currentG)), x0 + 262f, mid - 6f, 44f,
                p.value, fonts.anton, glow = p.glow)
            text(d, "G", x0 + 262f, mid + 18f, 13f, p.unit, fonts.sans)
            text(d, "SCORE $score", x0 + 262f, mid + 46f, 11f, scoreColor, fonts.sans, spacing = 0.12f)
            text(d, "ACCEL / BRAKE", Design.W / 2f, Design.H - 16f, 15f, p.title, fonts.sans, spacing = 0.2f)
        }
    }
}
