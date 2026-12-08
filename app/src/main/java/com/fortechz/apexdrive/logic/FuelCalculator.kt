package com.fortechz.apexdrive.logic

import com.fortechz.apexdrive.data.FillUpEntity
import com.fortechz.apexdrive.data.TripEntity

/**
 * Fuel maths.
 *
 * Real economy uses the full-tank method: between two full fill-ups, the distance on the
 * odometer divided by all litres added (including any partial fills in between) is the
 * true km/L for that stretch.
 *
 * Between fill-ups, fuel burned is worked out second by second by [LancerFuelModel], then
 * scaled by [calibration] so it matches what your own car really takes at the pump.
 */
object FuelCalculator {

    data class Segment(val startTime: Long, val endTime: Long, val km: Double, val litres: Double) {
        val kmPerL: Double get() = km / litres
    }

    fun segments(fills: List<FillUpEntity>): List<Segment> {
        val out = mutableListOf<Segment>()
        var lastFull: FillUpEntity? = null
        var litresSince = 0.0
        for (f in fills.sortedBy { it.time }) {
            if (lastFull == null) {
                if (f.fullTank) { lastFull = f; litresSince = 0.0 }
                continue
            }
            litresSince += f.litres
            if (f.fullTank) {
                val km = f.odometerKm - lastFull.odometerKm
                if (km > 0 && litresSince > 0) out += Segment(lastFull.time, f.time, km, litresSince)
                lastFull = f
                litresSince = 0.0
            }
        }
        return out
    }

    /** Distance-weighted average of the last [n] full-to-full segments. */
    fun averageKmPerL(segments: List<Segment>, n: Int = 5): Double? {
        val last = segments.takeLast(n)
        if (last.isEmpty()) return null
        return last.sumOf { it.km } / last.sumOf { it.litres }
    }

    /** True when the latest real economy is noticeably below the usual average. */
    fun economyDropped(segments: List<Segment>): Boolean {
        if (segments.size < 3) return false
        val latest = segments.last().kmPerL
        val usual = averageKmPerL(segments.dropLast(1)) ?: return false
        return latest < usual * 0.85
    }

    /**
     * How far your car differs from the stock Lancer 1.6 model: real litres pumped divided by
     * what the model said was burned, over the last few full-to-full tanks. 1.0 = exactly as
     * modelled; 1.1 = your car uses 10% more (AC always on, tyres, traffic, an older engine…).
     * Kept within ±35% so one badly logged fill-up can't wreck it.
     */
    fun calibration(segments: List<Segment>, trips: List<TripEntity>, n: Int = 5): Double {
        var real = 0.0
        var model = 0.0
        for (seg in segments.takeLast(n)) {
            val m = trips.filter { it.startTime >= seg.startTime && it.startTime < seg.endTime }.sumOf { it.fuelUsedL }
            if (m < 1.0) continue   // drives not logged for most of that tank
            real += seg.litres
            model += m
        }
        return if (model > 0) (real / model).coerceIn(0.65, 1.35) else 1.0
    }

    /**
     * Litres left in the tank: start from the last full fill-up, add partial fills after it,
     * subtract fuel estimated for every trip since then. Null until a full fill-up is logged.
     * [calibration] scales the model's trip litres to your car.
     */
    fun litresInTank(
        fills: List<FillUpEntity>,
        trips: List<TripEntity>,
        currentTripFuel: Double,
        tankCapacityL: Double,
        calibration: Double = 1.0,
    ): Double? {
        val sorted = fills.sortedBy { it.time }
        val lastFull = sorted.lastOrNull { it.fullTank } ?: return null
        var litres = tankCapacityL
        sorted.filter { it.time > lastFull.time }.forEach { litres += it.litres }
        val used = trips.filter { it.startTime >= lastFull.time }.sumOf { it.fuelUsedL } * calibration + currentTripFuel
        return (litres - used).coerceIn(0.0, tankCapacityL)
    }
}
