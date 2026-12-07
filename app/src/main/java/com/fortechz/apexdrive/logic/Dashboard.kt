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
    val tripCost: Double,
    val tripFuelL: Double,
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
)

fun fuelHistory(fills: List<FillUpEntity>, trips: List<TripEntity>, s: AppSettings): FuelHistory {
    val segs = FuelCalculator.segments(fills)
    return FuelHistory(
        realKmPerL = FuelCalculator.averageKmPerL(segs),
        economyAlert = FuelCalculator.economyDropped(segs),
        litresBeforeTrip = FuelCalculator.litresInTank(fills, trips, 0.0, s.tankCapacityL),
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

    val tripFuel = if (live.tripActive) FuelCalculator.tripFuel(
        live.distanceKm, live.movingSec, live.idleSec, live.harshEvents, base, s.idleLitresPerHour
    ) else 0.0

    val kmPerL = if (live.tripActive && tripFuel > 0.05) live.distanceKm / tripFuel else base
    val delta = if (live.tripActive && tripFuel > 0.05) (kmPerL / base - 1) * 100 else null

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
        tripCost = tripFuel * s.fuelPricePerL,
        tripFuelL = tripFuel,
        fuelPct = litres?.let { it / s.tankCapacityL * 100 },
        rangeKm = litres?.let { it * base },
        accelG = live.accelG,
        accelHistory = live.accelHistory,
        score = live.score,
        tempC = tempC,
        gpsFix = live.gpsFix,
        tripActive = live.tripActive,
        tripStart = live.tripStart,
        tripKm = live.distanceKm,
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
