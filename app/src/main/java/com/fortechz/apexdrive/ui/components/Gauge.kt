package com.fortechz.apexdrive.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.dp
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

/** Dashboard tile behind every gauge: dark glossy panel with a light top edge, like a factory display. */
@Composable
fun Tile(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .background(
                Brush.verticalGradient(0f to p.tileTop, 0.45f to p.tileBottom, 1f to p.tileBottom),
                shape,
            )
            .border(1.dp, Brush.verticalGradient(listOf(p.tileHighlight, p.tileBorder, p.tileBorder)), shape),
        content = content,
    )
}

/** Typefaces for drawing text on gauges: medium for readings, regular for scales and titles. */
class GaugeFonts(val num: Typeface, val sans: Typeface)

@Composable
fun rememberGaugeFonts(): GaugeFonts = remember {
    GaugeFonts(
        num = Typeface.create("sans-serif-medium", Typeface.NORMAL),
        sans = Typeface.create("sans-serif", Typeface.NORMAL),
    )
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

private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

fun DrawScope.text(
    d: Design, str: String, x: Float, y: Float, sizeDesign: Float, color: Color, face: Typeface,
    align: Paint.Align = Paint.Align.CENTER, spacing: Float = 0f, glow: Color? = null,
) {
    // One Paint reused for every label (drawing happens on the UI thread only), instead of
    // making ~60 new objects every time the gauges redraw.
    val paint = textPaint.apply {
        this.color = color.toArgb()
        textSize = sizeDesign * d.s
        typeface = face
        textAlign = align
        letterSpacing = spacing
        if (glow != null) setShadowLayer(14f * d.s, 0f, 0f, glow.toArgb()) else clearShadowLayer()
    }
    drawIntoCanvas { it.nativeCanvas.drawText(str, d.x(x), d.y(y), paint) }
}

/**
 * Round gauge in a factory-display style: dark track, white gradient fill up to the value,
 * thin white ticks, red/amber warning strips, and the reading in the middle.
 *
 * Built for smoothness on slow head units:
 *  • With [animate], the needle springs quickly to each new reading instead of jumping once a
 *    second with the GPS. The spring is stiff so it never lags behind the real speed, and only
 *    the speedo uses it, so slow head units aren't redrawing every gauge every frame.
 *    The value is read only while drawing, so each frame just redraws the gauge.
 *  • The gauge is drawn in three layers. The two that don't move (track; ticks, labels and
 *    title) are recorded once and reused, so every frame only draws the fill and the reading.
 *
 * [liveText] formats the animated value for the reading, so the number counts smoothly
 * with the needle; without it [valueText] is shown as given.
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
    liveText: ((Double) -> String)? = null,
    animate: Boolean = false,
) {
    val p = LocalPalette.current
    val fonts = rememberGaugeFonts()
    val geo = remember(min, max) { GaugeGeo(min, max) }
    val target = value.coerceIn(min, max).toFloat()
    // Only the speedo animates, and quickly (~0.1 s), so it stays smooth without trailing
    // the GPS. Slow-changing gauges jump straight to the value: no animation frames at all.
    val needle = if (animate) animateFloatAsState(
        targetValue = target,
        animationSpec = spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium),
        label = "needle",
    ) else rememberUpdatedState(target)

    // Bottom layer: the empty track. Recorded again only if the theme changes.
    val trackLayer = remember(p, geo) {
        Modifier.fillMaxSize().graphicsLayer().drawBehind {
            val d = Design(this)
            with(geo) {
                arc(d, MID, A0, SWEEP, BAND, color = p.track)
                arc(d, R0 - 1f, A0, SWEEP, 1.2f, color = p.tileHighlight.copy(alpha = 0.6f))
            }
        }
    }

    // Top layer: warning strips, ticks, labels, unit and title. Recorded again only if one of them changes.
    val scaleLayer = remember(p, geo, divisions, labels, zones, unit, title, ends, leftEndColor) {
        Modifier.fillMaxSize().graphicsLayer().drawBehind {
            val d = Design(this)
            with(geo) {
                zones.filter { it.kind != ZoneKind.GREEN }.forEach { z ->
                    val s0 = ang(z.from)
                    arc(d, R1 - 5f, s0, ang(z.to) - s0, 10f, color = p.zoneColor(z.kind))
                }
                val halfSteps = divisions * 2
                for (i in 0..halfSteps) {
                    val a = ang(min + (max - min) * i / halfSteps)
                    val major = i % 2 == 0
                    drawLine(
                        p.tick,
                        d.pt(CX, CY, R1 + 8f, a),
                        d.pt(CX, CY, R1 + if (major) 22f else 16f, a),
                        strokeWidth = (if (major) 2.6f else 1.6f) * d.s,
                        cap = StrokeCap.Butt,
                    )
                    if (major) {
                        val lb = labels.getOrNull(i / 2)
                        if (!lb.isNullOrEmpty()) {
                            val rad = Math.toRadians(a.toDouble())
                            text(d, lb, CX + (R1 + 38f) * cos(rad).toFloat(), CY + (R1 + 38f) * sin(rad).toFloat() + 6f,
                                17f, p.label, fonts.sans)
                        }
                    }
                }
                if (unit != null) text(d, unit, CX, CY - 46f, 15f, p.unit, fonts.sans)
                text(d, title, CX, Design.H - 14f, 16f, p.title, fonts.sans, spacing = 0.04f)
                if (ends != null) {
                    val l = Math.toRadians(A0.toDouble())
                    val r = Math.toRadians((A0 + SWEEP).toDouble())
                    text(d, ends.first, CX + (R1 + 16f) * cos(l).toFloat() - 6f, CY + (R1 + 16f) * sin(l).toFloat() + 26f,
                        17f, leftEndColor ?: p.label, fonts.sans)
                    text(d, ends.second, CX + (R1 + 16f) * cos(r).toFloat() + 6f, CY + (R1 + 16f) * sin(r).toFloat() + 26f,
                        17f, p.label, fonts.sans)
                }
            }
        }
    }

    Tile(modifier) {
        Spacer(trackLayer)
        // Middle layer: the only one redrawn while the needle moves.
        Spacer(
            Modifier.fillMaxSize().graphicsLayer().drawBehind {
                val d = Design(this)
                val v = needle.value.toDouble()
                with(geo) {
                    val va = ang(v)
                    if (va > A0 + 0.1f) {
                        val fillBrush = Brush.linearGradient(p.fill, start = d.pt(CX, CY, MID, A0), end = d.pt(CX, CY, MID, va))
                        arc(d, MID, A0, va - A0, BAND, brush = fillBrush)
                    }
                    text(d, liveText?.invoke(v) ?: valueText, CX, CY + 4f, bigSize * 0.8f, p.value, fonts.num)
                    if (sub != null) text(d, sub, CX, CY + 30f, 11f, subColor ?: p.muted, fonts.sans, spacing = 0.06f)
                }
            }
        )
        Spacer(scaleLayer)
    }
}

/** Gauge geometry on the 392×262 design canvas. */
private class GaugeGeo(val min: Double, val max: Double) {
    fun ang(v: Double) = A0 + SWEEP * ((v.coerceIn(min, max) - min) / (max - min)).toFloat()

    fun DrawScope.arc(d: Design, r: Float, start: Float, sw: Float, width: Float, brush: Brush? = null, color: Color = Color.Unspecified) {
        val tl = Offset(d.x(CX - r), d.y(CY - r))
        val sz = Size(2 * r * d.s, 2 * r * d.s)
        val st = Stroke(width = width * d.s, cap = StrokeCap.Butt)
        if (brush != null) drawArc(brush, start, sw, false, tl, sz, style = st)
        else drawArc(color, start, sw, false, tl, sz, style = st)
    }
}

private const val CX = 196f
private const val CY = 174f
private const val R1 = 104f
private const val R0 = 66f
private const val A0 = 168f
private const val SWEEP = 204f
private const val MID = (R0 + R1) / 2f
private const val BAND = R1 - R0

/** Bar history of acceleration (up) and braking (down) from GPS, with the current g and score. */
@Composable
fun AccelBars(history: List<Double>, currentG: Double, score: Int, scoreColor: Color, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val fonts = rememberGaugeFonts()
    // The frame, axis and titles never move: record them once.
    val frame = remember(p) {
        Modifier.fillMaxSize().graphicsLayer().drawBehind {
            val d = Design(this)
            val x0 = 70f; val top = 40f; val bot = 198f; val mid = (top + bot) / 2f
            text(d, "ACC", x0 - 12f, top + 6f, 15f, p.label, fonts.sans, Paint.Align.RIGHT)
            text(d, "BRK", x0 - 12f, bot + 6f, 15f, p.label, fonts.sans, Paint.Align.RIGHT)
            for (i in 0..8) {
                val y = top + (bot - top) * i / 8f
                drawLine(p.tick, Offset(d.x(x0), d.y(y)), Offset(d.x(x0 + if (i % 4 == 0) 16f else 10f), d.y(y)),
                    strokeWidth = (if (i % 4 == 0) 2.4f else 1.6f) * d.s)
            }
            drawRect(Color.Black.copy(alpha = 0.35f), Offset(d.x(x0 + 30f), d.y(top)), Size(180f * d.s, (bot - top) * d.s))
            drawRect(p.tileBorder, Offset(d.x(x0 + 30f), d.y(top)), Size(180f * d.s, (bot - top) * d.s),
                style = Stroke(1.5f * d.s))
            drawLine(p.muted, Offset(d.x(x0 + 30f), d.y(mid)), Offset(d.x(x0 + 210f), d.y(mid)), strokeWidth = 1.5f * d.s)
            text(d, "G", x0 + 262f, mid + 18f, 14f, p.unit, fonts.sans)
            text(d, "ACCEL / BRAKE", Design.W / 2f, Design.H - 14f, 16f, p.title, fonts.sans, spacing = 0.04f)
        }
    }
    Tile(modifier) {
        Spacer(frame)
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val d = Design(this)
            val x0 = 70f; val top = 40f; val bot = 198f; val mid = (top + bot) / 2f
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

            text(d, String.format(java.util.Locale.US, "%.2f", kotlin.math.abs(currentG)), x0 + 262f, mid - 4f, 38f,
                p.value, fonts.num)
            text(d, "SCORE $score", x0 + 262f, mid + 44f, 11f, scoreColor, fonts.sans, spacing = 0.06f)
        }
    }
}
