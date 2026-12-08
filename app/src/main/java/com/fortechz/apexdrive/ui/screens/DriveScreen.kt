package com.fortechz.apexdrive.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fortechz.apexdrive.logic.DashData
import com.fortechz.apexdrive.logic.fmt0
import com.fortechz.apexdrive.logic.fmt1
import com.fortechz.apexdrive.logic.fmtShort
import com.fortechz.apexdrive.ui.components.AccelBars
import com.fortechz.apexdrive.ui.components.Gauge
import com.fortechz.apexdrive.ui.components.Zone
import com.fortechz.apexdrive.ui.components.ZoneKind
import com.fortechz.apexdrive.ui.theme.LocalPalette
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The speedo. Reads [flow] here rather than taking a number from [DriveScreen], so a 5–10 Hz GPS
 * only redraws this one gauge, not the whole grid.
 */
@Composable
private fun SpeedGauge(flow: StateFlow<Double>, gpsFix: Boolean, limit: Int, modifier: Modifier) {
    val p = LocalPalette.current
    val kmh by flow.collectAsStateWithLifecycle()
    val over = kmh > limit + 2
    Gauge(
        title = "SPEED", min = 0.0, max = 220.0, value = kmh, divisions = 11,
        labels = listOf("0", "", "40", "", "80", "", "120", "", "160", "", "200", ""),
        valueText = fmt0(kmh), unit = "km/h", bigSize = 62f,
        animate = true,
        zones = listOf(Zone(180.0, 220.0, ZoneKind.RED)),
        sub = if (!gpsFix) "NO GPS" else if (over) "OVER LIMIT $limit" else "LIMIT $limit",
        subColor = if (!gpsFix) p.yellow else if (over) p.red else p.muted,
        modifier = modifier,
    )
}

/** The main 3×2 gauge grid. */
@Composable
fun DriveScreen(d: DashData, speed: StateFlow<Double>) {
    val p = LocalPalette.current
    val gap = 12.dp
    val cell = Modifier.fillMaxHeight()

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
            // SPEED: watches the live speed itself, so only this gauge redraws on every fix
            SpeedGauge(speed, d.gpsFix, d.speedLimit, cell.weight(1f))

            // FUEL ECONOMY
            val delta = d.economyDeltaPct
            val (ecoSub, ecoColor) = when {
                d.economyAlert -> "▼ ECONOMY DROP · CHECK CAR" to p.yellow
                delta != null && delta >= 0 -> "▲ ${fmt0(delta)}% VS AVG" to p.muted
                delta != null -> "▼ ${fmt0(abs(delta))}% VS AVG" to p.yellow
                d.hasRealEconomy -> "YOUR AVERAGE" to p.muted
                else -> "ESTIMATE · ADD FILL-UPS" to p.muted
            }
            Gauge(
                title = "FUEL ECONOMY", min = 0.0, max = 25.0, value = d.kmPerL, divisions = 5,
                labels = listOf("0", "5", "10", "15", "20", "25"),
                valueText = fmt1(d.kmPerL), unit = "km/L",
                zones = listOf(Zone(0.0, 7.0, ZoneKind.YELLOW), Zone(13.0, 25.0, ZoneKind.GREEN)),
                sub = ecoSub, subColor = ecoColor,
                modifier = cell.weight(1f),
            )

            // TRIP COST — the scale grows for long trips
            val costMax = if (d.tripCost <= 2000) 2000.0 else ceil(d.tripCost / 1000.0) * 1000.0 + 1000.0
            Gauge(
                title = "TRIP COST", min = 0.0, max = costMax, value = d.tripCost, divisions = 4,
                labels = (0..4).map { fmtShort(costMax * it / 4) },
                valueText = fmt0(d.tripCost), unit = "LKR",
                zones = listOf(Zone(0.0, costMax * 0.25, ZoneKind.GREEN), Zone(costMax * 0.75, costMax, ZoneKind.RED)),
                sub = when {
                    d.sinceFill -> "SINCE FILL-UP · ${fmt0(d.tripKm)} KM"
                    d.tripActive -> "THIS DRIVE · LOG A FILL-UP"
                    else -> "LOG A FILL-UP"
                },
                modifier = cell.weight(1f),
            )
        }

        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
            // FUEL LEVEL
            val pct = d.fuelPct
            Gauge(
                title = "FUEL LEVEL", min = 0.0, max = 100.0, value = pct ?: 0.0, divisions = 4,
                labels = listOf("", "", "", "", ""),
                valueText = pct?.let { "${fmt0(it)}%" } ?: "--", bigSize = 48f,
                zones = listOf(Zone(0.0, 15.0, ZoneKind.RED), Zone(15.0, 30.0, ZoneKind.YELLOW)),
                sub = d.rangeKm?.let { "≈ ${fmt0(it)} KM RANGE" } ?: "LOG A FULL-TANK FILL-UP",
                subColor = when {
                    pct == null -> p.muted
                    pct < 15 -> p.red
                    pct < 30 -> p.yellow
                    else -> p.muted
                },
                ends = "E" to "F", leftEndColor = p.red,
                modifier = cell.weight(1f),
            )

            // ACCEL / BRAKE
            val scoreColor = when {
                d.score >= 80 -> p.muted
                d.score >= 60 -> p.yellow
                else -> p.red
            }
            AccelBars(d.accelHistory, d.accelG, d.score, scoreColor, cell.weight(1f))

            // OUTSIDE TEMP
            Gauge(
                title = "OUTSIDE TEMP", min = 0.0, max = 50.0, value = d.tempC ?: 0.0, divisions = 5,
                labels = listOf("0", "10", "20", "30", "40", "50"),
                valueText = d.tempC?.let { fmt0(it) } ?: "--", unit = "°C",
                zones = listOf(
                    Zone(0.0, 10.0, ZoneKind.YELLOW), Zone(20.0, 32.0, ZoneKind.GREEN), Zone(40.0, 50.0, ZoneKind.RED)
                ),
                sub = if (d.tempC == null) "OFFLINE" else "OUTSIDE",
                modifier = cell.weight(1f),
            )
        }
    }
}
