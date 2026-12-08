package com.fortechz.apexdrive.logic

import com.fortechz.apexdrive.data.AppSettings
import com.fortechz.apexdrive.data.FillUpEntity
import com.fortechz.apexdrive.data.ReminderEntity
import com.fortechz.apexdrive.data.TripEntity
import com.fortechz.apexdrive.tracking.LiveState
import java.util.Locale
import kotlin.math.ceil

data class ReminderStatus(
    val reminder: ReminderEntity,
    val kmLeft: Double?,
    val daysLeft: Long?,
) {
    /** 0 = fine, 1 = due soon (≤500 km or ≤14 days), 2 = due now / overdue. */
    val urgency: Int
        get() = when {
            (kmLeft != null && kmLeft <= 0) || (daysLeft != null && daysLeft <= 0) -> 2
            (kmLeft != null && kmLeft <= 500) || (daysLeft != null && daysLeft <= 14) -> 1
            else -> 0
        }

    /** Rough "days until due", assuming ~40 km a day, used for sorting. */
    val sortKey: Double
        get() = minOf(kmLeft?.div(40.0) ?: Double.MAX_VALUE, daysLeft?.toDouble() ?: Double.MAX_VALUE)

    val shortText: String
        get() {
            if (urgency == 2) return "OVERDUE"
            val km = kmLeft
            val days = daysLeft
            // Show whichever limit comes first.
            return when {
                km != null && (days == null || km / 40.0 < days) -> "${fmtKm(km)} KM"
                days != null -> if (days == 1L) "1 DAY" else "$days DAYS"
                else -> ""
            }
        }
}

fun reminderStatus(r: ReminderEntity, odometerKm: Double, now: Long) = ReminderStatus(
    reminder = r,
    kmLeft = r.dueKm?.let { it - odometerKm },
    daysLeft = r.dueDate?.let { ceil((it - now) / 86_400_000.0).toLong() },
)

data class DashData(
    val speedKmh: Double,
    val speedLimit: Int,
    val kmPerL: Double,
    val baseKmPerL: Double,
    val hasRealEconomy: Boolean,
    val economyDeltaPct: Double?,
    val economyAlert: Boolean,
    /** Cost of the fuel used since the last fill-up (or this drive, before any fill-up is logged). */
    val tripCost: Double,
    val tripFuelL: Double,
    /** True once a fill-up is logged: the trip figures then run from that fill-up. */
    val sinceFill: Boolean,
    val lastFillTime: Long?,
    val fuelPct: Double?,
    val rangeKm: Double?,
    val accelG: Double,
    val accelHistory: List<Double>,
    val score: Int,
    val tempC: Double?,
    val gpsFix: Boolean,
    val tripActive: Boolean,
    val tripStart: Long,
    val tripKm: Double,
    val odometerKm: Double,
    val nextReminder: ReminderStatus?,
)

/**
 * Everything that depends only on the fill-up and trip logs. Worked out once when those
 * change, not on every GPS fix, so the screen does as little as possible each second.
 */
class FuelHistory(
    val realKmPerL: Double?,
    val economyAlert: Boolean,
    /** Litres in the tank before subtracting the current trip; null until a full fill-up. */
    val litresBeforeTrip: Double?,
    /** Scales the Lancer model's litres to this car; 1.0 until full-tank fill-ups say otherwise. */
    val calibration: Double,
    /** The latest fill-up of any kind (full or partial); the "trip" runs from here. */
    val lastFillTime: Long?,
    /** Km and estimated litres of the saved drives since that fill-up. */
    val kmSinceFill: Double,
    val fuelSinceFill: Double,
)

fun fuelHistory(fills: List<FillUpEntity>, trips: List<TripEntity>, s: AppSettings): FuelHistory {
    val segs = FuelCalculator.segments(fills)
    val cal = FuelCalculator.calibration(segs, trips)
    val lastFill = fills.maxOfOrNull { it.time }
    val since = if (lastFill != null) trips.filter { it.startTime >= lastFill } else emptyList()
    return FuelHistory(
        realKmPerL = FuelCalculator.averageKmPerL(segs),
        economyAlert = FuelCalculator.economyDropped(segs),
        litresBeforeTrip = FuelCalculator.litresInTank(fills, trips, 0.0, s.tankCapacityL, cal),
        calibration = cal,
        lastFillTime = lastFill,
        kmSinceFill = since.sumOf { it.distanceKm },
        fuelSinceFill = since.sumOf { it.fuelUsedL } * cal,
    )
}

fun buildDash(
    live: LiveState,
    s: AppSettings,
    h: FuelHistory,
    reminders: List<ReminderEntity>,
    tempC: Double?,
    now: Long,
): DashData {
    val real = h.realKmPerL
    val base = real ?: s.defaultKmPerL

    // Litres this drive: the Lancer model's running total, tuned to this car.
    val tripFuel = if (live.tripActive) live.fuelL * h.calibration else 0.0

    // The "trip" is everything since the last fill-up: saved drives plus the one in progress.
    // Before any fill-up is logged it's just the drive in progress.
    val liveKm = if (live.tripActive) live.distanceKm else 0.0
    val sinceFill = h.lastFillTime != null
    val km = if (sinceFill) h.kmSinceFill + liveKm else liveKm
    val fuel = if (sinceFill) h.fuelSinceFill + tripFuel else tripFuel

    val kmPerL = if (fuel > 0.05) km / fuel else base
    val delta = if (fuel > 0.05) (kmPerL / base - 1) * 100 else null

    val litres = h.litresBeforeTrip?.let { (it - tripFuel).coerceIn(0.0, s.tankCapacityL) }
    val odo = s.odometerKm + if (live.tripActive) live.distanceKm else 0.0

    val next = reminders.map { reminderStatus(it, odo, now) }.minByOrNull { it.sortKey }

    return DashData(
        speedKmh = live.speedKmh,
        speedLimit = s.speedLimitKmh,
        kmPerL = kmPerL,
        baseKmPerL = base,
        hasRealEconomy = real != null,
        economyDeltaPct = delta,
        economyAlert = h.economyAlert,
        tripCost = fuel * s.fuelPricePerL,
        tripFuelL = fuel,
        sinceFill = sinceFill,
        lastFillTime = h.lastFillTime,
        fuelPct = litres?.let { it / s.tankCapacityL * 100 },
        rangeKm = litres?.let { it * base },
        accelG = live.accelG,
        accelHistory = live.accelHistory,
        score = live.score,
        tempC = tempC,
        gpsFix = live.gpsFix,
        tripActive = live.tripActive,
        tripStart = live.tripStart,
        tripKm = km,
        odometerKm = odo,
        nextReminder = next,
    )
}

// ---- formatting helpers ----

fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
fun fmt0(v: Double): String = String.format(Locale.US, "%.0f", v)
fun fmtKm(v: Double): String = if (v >= 1000) String.format(Locale.US, "%,.0f", v) else fmt0(v)
fun fmtShort(v: Double): String = when {
    v >= 1000 && v % 1000 == 0.0 -> "${(v / 1000).toInt()}K"
    v >= 1000 -> String.format(Locale.US, "%.1fK", v / 1000)
    else -> fmt0(v)
}
fun fmtDuration(sec: Long): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}
