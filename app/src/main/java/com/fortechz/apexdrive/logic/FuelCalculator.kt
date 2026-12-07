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
 * Between fill-ups the app estimates live economy from that real figure, adjusted for how
 * the current trip is being driven (speed band and harsh events), plus idle burn.
 */
object FuelCalculator {

    data class Segment(val endTime: Long, val km: Double, val litres: Double) {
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
                if (km > 0 && litresSince > 0) out += Segment(f.time, km, litresSince)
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
     * Multiplier on the base km/L for the way the car is being driven right now.
     * Steady 40–90 km/h is the most efficient; crawling traffic and very high speed cost fuel,
     * and every harsh brake or launch wastes a little.
     */
    fun drivingFactor(avgMovingSpeedKmh: Double, harshEvents: Int): Double {
        val band = when {
            avgMovingSpeedKmh <= 0.0 -> 1.0
            avgMovingSpeedKmh < 20 -> 0.82
            avgMovingSpeedKmh < 40 -> 0.93
            avgMovingSpeedKmh <= 90 -> 1.05
            avgMovingSpeedKmh <= 110 -> 0.97
            else -> 0.88
        }
        return (band - 0.015 * harshEvents).coerceIn(0.6, 1.1)
    }

    /** Estimated litres used for a trip so far. */
    fun tripFuel(
        distanceKm: Double,
        movingSec: Long,
        idleSec: Long,
        harshEvents: Int,
        baseKmPerL: Double,
        idleLitresPerHour: Double,
    ): Double {
        val avgMoving = if (movingSec > 0) distanceKm / (movingSec / 3600.0) else 0.0
        val kmPerL = baseKmPerL * drivingFactor(avgMoving, harshEvents)
        val driving = if (kmPerL > 0) distanceKm / kmPerL else 0.0
        val idle = idleSec / 3600.0 * idleLitresPerHour
        return driving + idle
    }

    /**
     * Litres left in the tank: start from the last full fill-up, add partial fills after it,
     * subtract fuel estimated for every trip since then. Null until a full fill-up is logged.
     */
    fun litresInTank(
        fills: List<FillUpEntity>,
        trips: List<TripEntity>,
        currentTripFuel: Double,
        tankCapacityL: Double,
    ): Double? {
        val sorted = fills.sortedBy { it.time }
        val lastFull = sorted.lastOrNull { it.fullTank } ?: return null
        var litres = tankCapacityL
        sorted.filter { it.time > lastFull.time }.forEach { litres += it.litres }
        val used = trips.filter { it.startTime >= lastFull.time }.sumOf { it.fuelUsedL } + currentTripFuel
        return (litres - used).coerceIn(0.0, tankCapacityL)
    }
}
