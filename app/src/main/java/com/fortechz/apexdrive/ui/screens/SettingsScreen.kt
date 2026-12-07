package com.fortechz.apexdrive.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fortechz.apexdrive.data.AppSettings
import com.fortechz.apexdrive.data.ThemeMode
import com.fortechz.apexdrive.logic.fmt0
import com.fortechz.apexdrive.logic.fmt1
import com.fortechz.apexdrive.ui.components.Body
import com.fortechz.apexdrive.ui.components.NumberField
import com.fortechz.apexdrive.ui.components.Pill
import com.fortechz.apexdrive.ui.components.Section
import com.fortechz.apexdrive.ui.components.toDoubleOrNullSafe
import com.fortechz.apexdrive.ui.theme.LocalPalette

@Composable
fun SettingsScreen(
    s: AppSettings,
    onSave: ((AppSettings) -> AppSettings) -> Unit,
    onStartTracking: () -> Unit,
) {
    val p = LocalPalette.current
    var tank by remember { mutableStateOf(fmt0(s.tankCapacityL)) }
    var price by remember { mutableStateOf(fmt0(s.fuelPricePerL)) }
    var kmL by remember { mutableStateOf(fmt1(s.defaultKmPerL)) }
    var idle by remember { mutableStateOf(fmt1(s.idleLitresPerHour)) }
    var odo by remember { mutableStateOf(fmt0(s.odometerKm)) }
    var limit by remember { mutableStateOf(s.speedLimitKmh.toString()) }
    var saved by remember { mutableStateOf(false) }

    val bgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStartTracking()
    }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("CAR") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Tank size (L)", tank, { tank = it; saved = false }, Modifier.weight(1f))
                    NumberField("Odometer now (km)", odo, { odo = it; saved = false }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Fuel price (LKR/L)", price, { price = it; saved = false }, Modifier.weight(1f))
                    NumberField("Speed limit alert (km/h)", limit, { limit = it; saved = false }, Modifier.weight(1f), decimal = false)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Starting km/L estimate", kmL, { kmL = it; saved = false }, Modifier.weight(1f))
                    NumberField("Idle burn (L/hour)", idle, { idle = it; saved = false }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                Body("The km/L estimate is only used until two full-tank fill-ups give your real figure.", p.muted, 12.sp)
                Spacer(Modifier.height(10.dp))
                Pill(if (saved) "SAVED ✓" else "SAVE", on = true) {
                    onSave { cur ->
                        cur.copy(
                            tankCapacityL = tank.toDoubleOrNullSafe()?.takeIf { it > 0 } ?: cur.tankCapacityL,
                            fuelPricePerL = price.toDoubleOrNullSafe()?.takeIf { it > 0 } ?: cur.fuelPricePerL,
                            defaultKmPerL = kmL.toDoubleOrNullSafe()?.takeIf { it > 0 } ?: cur.defaultKmPerL,
                            idleLitresPerHour = idle.toDoubleOrNullSafe()?.takeIf { it >= 0 } ?: cur.idleLitresPerHour,
                            odometerKm = odo.toDoubleOrNullSafe()?.takeIf { it >= 0 } ?: cur.odometerKm,
                            speedLimitKmh = limit.toIntOrNull()?.takeIf { it > 0 } ?: cur.speedLimitKmh,
                        )
                    }
                    saved = true
                }
            }
        }

        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("DISPLAY") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { m ->
                        Pill(m.name, on = s.themeMode == m) { onSave { it.copy(themeMode = m) } }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Body("AUTO switches to night mode at sunset, worked out from your GPS position.", p.muted, 12.sp)
            }
            Section("NEW TRIPS ARE") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("PERSONAL", on = !s.businessByDefault) { onSave { it.copy(businessByDefault = false) } }
                    Pill("BUSINESS", on = s.businessByDefault) { onSave { it.copy(businessByDefault = true) } }
                }
                Spacer(Modifier.height(8.dp))
                Body("You can still switch any trip on the Trips page.", p.muted, 12.sp)
            }
            Section("TRIP LOGGING") {
                Body("Logging runs in the background and starts by itself when the car moves.", p.muted, 12.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("RESTART LOGGING", on = true, onClick = onStartTracking)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        Pill("ALLOW AUTO-START AT BOOT") {
                            bgLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Body("For auto-start, choose \"Allow all the time\" for location when asked.", p.muted, 12.sp)
            }
        }
    }
}
