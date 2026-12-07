package com.fortechz.apexdrive.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fortechz.apexdrive.logic.fmt0
import com.fortechz.apexdrive.tracking.PerfPhase
import com.fortechz.apexdrive.tracking.PerfRun
import com.fortechz.apexdrive.tracking.PerfState
import com.fortechz.apexdrive.tracking.PerfTest
import com.fortechz.apexdrive.ui.components.Bar
import com.fortechz.apexdrive.ui.components.Big
import com.fortechz.apexdrive.ui.components.Body
import com.fortechz.apexdrive.ui.components.Label
import com.fortechz.apexdrive.ui.components.Pill
import com.fortechz.apexdrive.ui.components.Section
import com.fortechz.apexdrive.ui.components.Tile
import com.fortechz.apexdrive.ui.theme.LocalPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** GPS performance timer: 0–100, 0–60, 80–120, 100–0 braking and 400 m. */
@Composable
fun PerfScreen(
    s: PerfState,
    runs: List<PerfRun>,
    bests: Map<PerfTest, PerfRun>,
    gpsFix: Boolean,
    onSelect: (PerfTest) -> Unit,
    onArm: () -> Unit,
    onCancel: () -> Unit,
    onDelete: (PerfRun) -> Unit,
) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // Test picker and personal bests
        Column(Modifier.width(280.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Section("TEST") {
                val busy = s.phase == PerfPhase.RUNNING
                PerfTest.entries.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { t -> Pill(t.label, on = t == s.test) { if (!busy) onSelect(t) } }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            Section("PERSONAL BESTS", Modifier.weight(1f)) {
                PerfTest.entries.forEach { t ->
                    val b = bests[t]
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Label(t.label, modifier = Modifier.weight(1f))
                        Big(b?.let { secs(it.timeMs) + " s" } ?: "--", size = 20.sp)
                    }
                }
            }
        }

        // The big timer
        Tile(Modifier.weight(1f).fillMaxHeight()) {
            Column(
                Modifier.fillMaxSize().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Label(s.test.title, size = 14.sp)
                Spacer(Modifier.height(8.dp))

                val isBest = s.phase == PerfPhase.DONE && s.last != null && bests[s.test] == s.last
                val clockColor = when {
                    s.phase == PerfPhase.FAILED -> p.muted
                    isBest -> p.accent
                    else -> null
                }
                if (s.phase == PerfPhase.RUNNING) RunningClock(s.startElapsed, clockColor)
                else Big(if (s.phase == PerfPhase.DONE) s.last?.let { secs(it.timeMs) } ?: "0.00" else "0.00", clockColor, 110.sp)
                Label("SECONDS", size = 12.sp)
                Spacer(Modifier.height(14.dp))

                // Progress toward the target
                val frac = progress(s)
                Bar(frac, if (s.phase == PerfPhase.RUNNING) p.accent else p.muted, Modifier.fillMaxWidth(0.7f))
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(0.7f)) {
                    Label("${fmt0(s.speedKmh)} KM/H", p.text, 16.sp)
                    Spacer(Modifier.weight(1f))
                    if (s.test.distanceM != null || s.test.braking) Label("${fmt0(s.distanceM)} M", p.text, 16.sp)
                }
                Spacer(Modifier.height(18.dp))

                val (msg, msgColor) = when (s.phase) {
                    PerfPhase.IDLE -> (if (gpsFix) "TAP START, THEN FOLLOW THE PROMPT" else "WAITING FOR GPS") to p.muted
                    PerfPhase.PREPARE -> s.message to p.yellow
                    PerfPhase.READY -> s.message to p.green
                    PerfPhase.RUNNING -> "GO GO GO" to p.accent
                    PerfPhase.DONE -> s.last?.let { doneText(it, isBest) }.orEmpty() to (if (isBest) p.accent else p.text)
                    PerfPhase.FAILED -> "RUN CANCELLED · ${s.message}" to p.red
                }
                Body(msg, msgColor, 16.sp)
                Spacer(Modifier.height(18.dp))

                when (s.phase) {
                    PerfPhase.IDLE -> Pill("START", on = true, onClick = onArm)
                    PerfPhase.DONE, PerfPhase.FAILED -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pill("GO AGAIN", on = true, onClick = onArm)
                        Pill("DONE", onClick = onCancel)
                    }
                    else -> Pill("CANCEL", onClick = onCancel)
                }
                Spacer(Modifier.height(14.dp))
                Label("GPS TIMED · ABOUT ±0.2 S · ONLY ON A CLOSED ROAD OR TRACK", size = 10.sp)
            }
        }

        // Recent runs
        Tile(Modifier.width(320.dp).fillMaxHeight()) {
            Column(Modifier.fillMaxSize().padding(14.dp)) {
                Label("RECENT RUNS")
                Spacer(Modifier.height(10.dp))
                if (runs.isEmpty()) {
                    Body("No runs yet.", p.muted)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(runs, key = { it.at }) { r -> RunRow(r, bests[r.test] == r, onDelete) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RunRow(r: PerfRun, best: Boolean, onDelete: (PerfRun) -> Unit) {
    val p = LocalPalette.current
    Tile(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Body(r.test.label + if (best) "  ★" else "", if (best) p.accent else null)
                Label(SimpleDateFormat("d MMM HH:mm", Locale.US).format(Date(r.at)), size = 10.sp)
            }
            Cell(secs(r.timeMs), "SEC")
            Cell(fmt0(r.distanceM), "M")
            Spacer(Modifier.width(6.dp))
            Pill("✕") { onDelete(r) }
        }
    }
}

@Composable
private fun RowScope.Cell(value: String, label: String) {
    Column(Modifier.weight(0.8f)) {
        Big(value, size = 18.sp)
        Label(label, size = 10.sp)
    }
}

/**
 * The running clock, updated every frame. Kept in its own small piece so only this text
 * is rebuilt each frame, not the whole screen.
 */
@Composable
private fun RunningClock(start: Long, color: androidx.compose.ui.graphics.Color?) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(start) {
        while (true) withFrameMillis { now = SystemClock.elapsedRealtime() }
    }
    Big(secs((now - start).coerceAtLeast(0)), color, 110.sp)
}

private fun progress(s: PerfState): Float {
    val t = s.test
    if (s.phase == PerfPhase.DONE) return 1f
    if (s.phase != PerfPhase.RUNNING) return 0f
    return when {
        t.distanceM != null -> (s.distanceM / t.distanceM).toFloat()
        t.braking -> ((t.fromKmh - s.speedKmh) / t.fromKmh).toFloat()
        else -> ((s.speedKmh - t.fromKmh) / (t.toKmh - t.fromKmh)).toFloat()
    }.coerceIn(0f, 1f)
}

private fun doneText(r: PerfRun, best: Boolean): String {
    val extra = when {
        r.test.distanceM != null -> "${fmt0(r.endKmh)} KM/H AT THE LINE"
        r.test.braking -> "STOPPED IN ${fmt0(r.distanceM)} M"
        else -> "${fmt0(r.distanceM)} M COVERED"
    }
    return (if (best) "NEW PERSONAL BEST · " else "") + extra
}

/** "12.34" without String.format, which is slow and makes garbage when run every frame. */
private fun secs(ms: Long): String {
    val cs = (ms + 5) / 10
    val frac = cs % 100
    return "${cs / 100}." + (if (frac < 10) "0" else "") + frac
}
