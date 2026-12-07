package com.fortechz.apexdrive.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fortechz.apexdrive.data.TripEntity
import com.fortechz.apexdrive.logic.DashData
import com.fortechz.apexdrive.logic.fmt0
import com.fortechz.apexdrive.logic.fmt1
import com.fortechz.apexdrive.logic.fmtDuration
import com.fortechz.apexdrive.logic.fmtKm
import com.fortechz.apexdrive.ui.components.Big
import com.fortechz.apexdrive.ui.components.Body
import com.fortechz.apexdrive.ui.components.Label
import com.fortechz.apexdrive.ui.components.Pill
import com.fortechz.apexdrive.ui.components.Section
import com.fortechz.apexdrive.ui.components.Tile
import com.fortechz.apexdrive.ui.theme.LocalPalette
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun TripsScreen(
    d: DashData,
    trips: List<TripEntity>,
    onToggleBusiness: (TripEntity) -> Unit,
    onDelete: (TripEntity) -> Unit,
    onEndTrip: () -> Unit,
) {
    val p = LocalPalette.current
    // Only when the trip log changes, not on every GPS fix.
    val month = remember(trips) {
        val monthStart = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        trips.filter { it.startTime >= monthStart }
    }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // Summary column
        Column(Modifier.width(300.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Section("CURRENT TRIP") {
                if (d.tripActive) {
                    Big("${fmt1(d.tripKm)} KM")
                    Body("Started ${time(d.tripStart)} · ${fmt0(d.tripCost)} LKR so far", p.muted)
                    Spacer(Modifier.height(10.dp))
                    Pill("END TRIP NOW", on = true, onClick = onEndTrip)
                } else {
                    Body("Waiting for the car to move. Trips start on their own above 10 km/h.", p.muted)
                }
            }
            Section("THIS MONTH") {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Stat("${month.size}", "TRIPS")
                    Stat(fmtKm(month.sumOf { it.distanceKm }), "KM")
                    Stat(fmtKm(month.sumOf { it.cost }), "LKR")
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Stat(fmtKm(month.filter { it.business }.sumOf { it.distanceKm }), "BUSINESS KM")
                    Stat(fmtKm(month.filter { !it.business }.sumOf { it.distanceKm }), "PERSONAL KM")
                }
            }
        }

        // Trip list
        Tile(Modifier.weight(1f).fillMaxHeight()) {
            if (trips.isEmpty()) {
                Body("No trips yet. Just drive — they're logged automatically.", p.muted, modifier = Modifier.padding(20.dp))
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(trips, key = { it.id }) { t -> TripRow(t, onToggleBusiness, onDelete) }
                }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Big(value, size = 24.sp)
        Label(label, size = 10.sp)
    }
}

@Composable
private fun TripRow(t: TripEntity, onToggleBusiness: (TripEntity) -> Unit, onDelete: (TripEntity) -> Unit) {
    val p = LocalPalette.current
    val scoreColor = when {
        t.score >= 80 -> p.green
        t.score >= 60 -> p.yellow
        else -> p.red
    }
    Tile(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1.3f)) {
                Body(day(t.startTime))
                Label("${time(t.startTime)} – ${time(t.endTime)}", size = 10.sp)
            }
            Cell(fmt1(t.distanceKm), "KM")
            Cell(fmtDuration(t.durationSec), "TIME")
            Cell(fmt0(t.avgSpeedKmh), "AVG KM/H")
            Cell(fmt1(t.fuelUsedL), "LITRES")
            Cell(fmt0(t.cost), "LKR")
            Column(Modifier.weight(0.8f)) {
                Big("${t.score}", scoreColor, 20.sp)
                Label("SCORE", size = 10.sp)
            }
            Pill(if (t.business) "BUSINESS" else "PERSONAL", on = t.business) { onToggleBusiness(t) }
            Spacer(Modifier.width(8.dp))
            Pill("✕") { onDelete(t) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Cell(value: String, label: String) {
    Column(Modifier.weight(1f)) {
        Big(value, size = 20.sp)
        Label(label, size = 10.sp)
    }
}

private fun time(ms: Long) = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))
private fun day(ms: Long) = SimpleDateFormat("EEE d MMM", Locale.US).format(Date(ms))
