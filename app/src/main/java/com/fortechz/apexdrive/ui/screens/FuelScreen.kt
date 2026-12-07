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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fortechz.apexdrive.data.AppSettings
import com.fortechz.apexdrive.data.FillUpEntity
import com.fortechz.apexdrive.logic.DashData
import com.fortechz.apexdrive.logic.FuelCalculator
import com.fortechz.apexdrive.logic.fmt0
import com.fortechz.apexdrive.logic.fmt1
import com.fortechz.apexdrive.logic.fmtKm
import com.fortechz.apexdrive.ui.components.Big
import com.fortechz.apexdrive.ui.components.Body
import com.fortechz.apexdrive.ui.components.Label
import com.fortechz.apexdrive.ui.components.NumberField
import com.fortechz.apexdrive.ui.components.Pill
import com.fortechz.apexdrive.ui.components.Section
import com.fortechz.apexdrive.ui.components.Tile
import com.fortechz.apexdrive.ui.components.toDoubleOrNullSafe
import com.fortechz.apexdrive.ui.theme.LocalPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FuelScreen(
    d: DashData,
    settings: AppSettings,
    fills: List<FillUpEntity>,
    onAdd: (odo: Double, litres: Double, price: Double, full: Boolean) -> Unit,
    onDelete: (FillUpEntity) -> Unit,
) {
    val p = LocalPalette.current
    // Only when the log changes, not on every GPS fix.
    val segments = remember(fills) { FuelCalculator.segments(fills) }
    // km/L per fill-up, keyed by the fill that closed the segment.
    val perFill = remember(segments) { segments.associateBy { it.endTime } }
    val newestFirst = remember(fills) { fills.reversed() }

    var odo by remember { mutableStateOf(fmt0(d.odometerKm)) }
    var litres by remember { mutableStateOf("") }
    var price by remember { mutableStateOf(fmt0(settings.fuelPricePerL)) }
    var full by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("ADD FILL-UP") {
                NumberField("Odometer (km)", odo, { odo = it }, Modifier.fillMaxWidth())
                NumberField("Litres", litres, { litres = it }, Modifier.fillMaxWidth())
                NumberField("Price per litre (LKR)", price, { price = it }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("FULL TANK", on = full) { full = true }
                    Pill("PARTIAL", on = !full) { full = false }
                }
                Spacer(Modifier.height(10.dp))
                error?.let { Body(it, p.red, 12.sp) }
                Pill("SAVE FILL-UP", on = true) {
                    val o = odo.toDoubleOrNullSafe()
                    val l = litres.toDoubleOrNullSafe()
                    val pr = price.toDoubleOrNullSafe()
                    error = when {
                        o == null || o <= 0 -> "Enter the odometer reading."
                        l == null || l <= 0 -> "Enter the litres added."
                        pr == null || pr <= 0 -> "Enter the price per litre."
                        else -> null
                    }
                    if (error == null) {
                        onAdd(o!!, l!!, pr!!, full)
                        litres = ""
                    }
                }
            }
            Section("ECONOMY") {
                val avg = FuelCalculator.averageKmPerL(segments)
                Big(avg?.let { "${fmt1(it)} km/L" } ?: "--")
                Body(
                    if (avg == null) "Fill the tank to full twice to get your real km/L."
                    else "Average of your last ${minOf(5, segments.size)} full-to-full fills.",
                    p.muted, 12.sp,
                )
                if (d.economyAlert) {
                    Spacer(Modifier.height(8.dp))
                    Body("Latest economy is more than 15% below usual. Worth checking tyres, filters or a service.",
                        p.yellow, 12.sp)
                }
            }
        }

        Tile(Modifier.weight(1f).fillMaxHeight()) {
            if (fills.isEmpty()) {
                Body("No fill-ups yet. Log one each time you visit the pump.", p.muted, modifier = Modifier.padding(20.dp))
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(newestFirst, key = { it.id }) { f ->
                        val seg = perFill[f.time]
                        Tile(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1.2f)) {
                                    Body(SimpleDateFormat("EEE d MMM", Locale.US).format(Date(f.time)))
                                    Label(if (f.fullTank) "FULL TANK" else "PARTIAL", size = 10.sp)
                                }
                                Column(Modifier.weight(1f)) { Big(fmtKm(f.odometerKm), size = 20.sp); Label("ODO KM", size = 10.sp) }
                                Column(Modifier.weight(1f)) { Big(fmt1(f.litres), size = 20.sp); Label("LITRES", size = 10.sp) }
                                Column(Modifier.weight(1f)) { Big(fmtKm(f.litres * f.pricePerL), size = 20.sp); Label("LKR", size = 10.sp) }
                                Column(Modifier.weight(1f)) {
                                    Big(seg?.let { fmt1(it.kmPerL) } ?: "--", if (seg != null) p.green else p.muted, 20.sp)
                                    Label("KM/L", size = 10.sp)
                                }
                                Pill("✕") { onDelete(f) }
                            }
                        }
                    }
                }
            }
        }
    }
}
