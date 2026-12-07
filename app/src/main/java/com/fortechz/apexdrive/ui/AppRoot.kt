package com.fortechz.apexdrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fortechz.apexdrive.MainViewModel
import com.fortechz.apexdrive.data.ReminderCategory
import com.fortechz.apexdrive.data.ThemeMode
import com.fortechz.apexdrive.logic.DashData
import com.fortechz.apexdrive.logic.SunCalc
import com.fortechz.apexdrive.logic.buildDash
import com.fortechz.apexdrive.logic.fuelHistory
import com.fortechz.apexdrive.tracking.SatInfo
import kotlinx.coroutines.flow.StateFlow
import com.fortechz.apexdrive.logic.fmt1
import com.fortechz.apexdrive.ui.components.Dot
import com.fortechz.apexdrive.ui.components.GpsIcon
import com.fortechz.apexdrive.ui.components.Label
import com.fortechz.apexdrive.ui.components.Pill
import com.fortechz.apexdrive.ui.components.SatSignal
import com.fortechz.apexdrive.ui.screens.DriveScreen
import com.fortechz.apexdrive.ui.screens.FuelScreen
import com.fortechz.apexdrive.ui.screens.PerfScreen
import com.fortechz.apexdrive.ui.screens.RemindersScreen
import com.fortechz.apexdrive.ui.screens.SettingsScreen
import com.fortechz.apexdrive.ui.screens.TripsScreen
import com.fortechz.apexdrive.ui.theme.DashFont
import com.fortechz.apexdrive.ui.theme.ApexTheme
import com.fortechz.apexdrive.ui.theme.DayPalette
import com.fortechz.apexdrive.ui.theme.LocalPalette
import com.fortechz.apexdrive.ui.theme.NightPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Tab(val label: String) { DRIVE("DRIVE"), PERF("0–100"), TRIPS("TRIPS"), FUEL("FUEL"), SERVICE("SERVICE"), DOCS("DOCS"), SETTINGS("SETTINGS") }

@Composable
fun AppRoot(vm: MainViewModel, onStartTracking: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val live by vm.live.collectAsStateWithLifecycle()
    val trips by vm.trips.collectAsStateWithLifecycle()
    val fills by vm.fills.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val temp by vm.tempC.collectAsStateWithLifecycle()
    val now by vm.clock.collectAsStateWithLifecycle()

    val night = when (settings.themeMode) {
        ThemeMode.DAY -> false
        ThemeMode.NIGHT -> true
        ThemeMode.AUTO -> SunCalc.isNight(now, live.lat ?: settings.lastLat, live.lon ?: settings.lastLon)
    }
    // The log-based fuel maths only when the logs change; the live part on each GPS fix.
    val history = remember(fills, trips, settings) { fuelHistory(fills, trips, settings) }
    val dash = remember(live, settings, history, reminders, temp, now) {
        buildDash(live, settings, history, reminders, temp, now)
    }
    var tab by rememberSaveable { mutableStateOf(Tab.DRIVE) }

    ApexTheme(if (night) NightPalette else DayPalette) {
        val p = LocalPalette.current
        Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = 20.dp)) {
            TopBar(tab, now) { tab = it }
            HorizontalDivider(color = p.tileBorder, thickness = 1.dp)
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp)) {
                when (tab) {
                    Tab.DRIVE -> DriveScreen(dash, vm.speed)
                    Tab.PERF -> PerfTab(vm, live.gpsFix)
                    Tab.TRIPS -> TripsScreen(dash, trips, vm::toggleBusiness, vm::deleteTrip, vm::endTrip)
                    Tab.FUEL -> FuelScreen(dash, settings, fills, { o, l, pr, f -> vm.addFill(o, l, pr, f) }, vm::deleteFill)
                    Tab.SERVICE, Tab.DOCS -> RemindersScreen(
                        category = if (tab == Tab.SERVICE) ReminderCategory.SERVICE else ReminderCategory.DOCUMENT,
                        reminders = reminders,
                        odometerKm = dash.odometerKm,
                        now = now,
                        onAdd = { vm.addReminder(it) },
                        onDone = { vm.completeReminder(it, dash.odometerKm) },
                        onDelete = { vm.deleteReminder(it) },
                    )
                    Tab.SETTINGS -> SettingsScreen(settings, { vm.updateSettings(it) }, onStartTracking)
                }
            }
            HorizontalDivider(color = p.tileBorder, thickness = 1.dp)
            BottomBar(dash, vm.sats, settings.themeMode, night) { mode -> vm.updateSettings { it.copy(themeMode = mode) } }
        }
    }
}

/** The 0–100 timer's state is only watched while its tab is open. */
@Composable
private fun PerfTab(vm: MainViewModel, gpsFix: Boolean) {
    val perf by vm.perf.collectAsStateWithLifecycle()
    val runs by vm.perfRuns.collectAsStateWithLifecycle()
    val bests by vm.perfBests.collectAsStateWithLifecycle()
    PerfScreen(perf, runs, bests, gpsFix, vm::selectPerf, vm::armPerf, vm::cancelPerf, vm::deletePerfRun)
}

@Composable
private fun TopBar(tab: Tab, now: Long, onTab: (Tab) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "MITSUBISHI",
            color = p.text,
            style = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = 6.sp),
        )
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tab.entries.forEach { t -> Pill(t.label, on = t == tab) { onTab(t) } }
        }
        Spacer(Modifier.weight(1f))
        Text(
            SimpleDateFormat("HH:mm", Locale.US).format(Date(now)),
            color = p.text, style = TextStyle(fontFamily = DashFont, fontWeight = FontWeight.Medium, fontSize = 32.sp),
        )
    }
}

@Composable
private fun BottomBar(d: DashData, satsFlow: StateFlow<SatInfo>, mode: ThemeMode, night: Boolean, onMode: (ThemeMode) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
        // Left: trip status
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            val (color, text) = when {
                !d.gpsFix -> p.yellow to "WAITING FOR GPS"
                d.tripActive -> p.green to "TRIP ${SimpleDateFormat("HH:mm", Locale.US).format(Date(d.tripStart))} · ${fmt1(d.tripKm)} KM"
                else -> p.muted to "READY · TRIP STARTS WHEN YOU DRIVE"
            }
            GpsIcon(color, blink = !d.gpsFix)
            Spacer(Modifier.width(8.dp))
            SatReception(satsFlow)
            Spacer(Modifier.width(14.dp))
            Label(text)
        }

        // Centre: day/night mode switcher
        val modes = ThemeMode.entries
        val idx = modes.indexOf(mode)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundArrow("◀") { onMode(modes[(idx + modes.size - 1) % modes.size]) }
            Spacer(Modifier.width(20.dp))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = p.text)) { append(if (night) "NIGHT" else "DAY") }
                    withStyle(SpanStyle(color = p.muted)) { append("  ${mode.name}") }
                },
                style = TextStyle(fontFamily = DashFont, fontWeight = FontWeight.Medium, fontSize = 22.sp, letterSpacing = 1.sp),
            )
            Spacer(Modifier.width(20.dp))
            RoundArrow("▶") { onMode(modes[(idx + 1) % modes.size]) }
        }

        // Right: most urgent reminder
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            val r = d.nextReminder
            if (r != null) {
                val c = when (r.urgency) { 2 -> p.red; 1 -> p.yellow; else -> p.green }
                Label("${r.reminder.title.uppercase()} · ${r.shortText}", if (r.urgency > 0) c else p.muted)
                Spacer(Modifier.width(10.dp))
                Dot(c)
            } else {
                Label("NO REMINDERS SET")
            }
        }
    }
}

/** Watches satellites here, so a change only redraws the bars, not the whole dashboard. */
@Composable
private fun SatReception(flow: StateFlow<SatInfo>) {
    val sats by flow.collectAsStateWithLifecycle()
    SatSignal(sats)
}

@Composable
private fun RoundArrow(symbol: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.size(38.dp)
            .background(Brush.verticalGradient(listOf(p.tileHighlight, p.tileTop, p.tileBottom)), CircleShape)
            .border(1.dp, p.pillBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = p.text, fontSize = 13.sp)
    }
}
