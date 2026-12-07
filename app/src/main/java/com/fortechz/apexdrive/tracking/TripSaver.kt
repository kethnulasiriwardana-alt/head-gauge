package com.fortechz.apexdrive.tracking

import com.fortechz.apexdrive.ApexApp
import com.fortechz.apexdrive.data.TripEntity
import com.fortechz.apexdrive.logic.FuelCalculator

/** Turns a finished live trip into a saved row and moves the odometer on. */
object TripSaver {
    suspend fun save(app: ApexApp, s: LiveState, endTime: Long) {
        val settings = app.settings.current
        val fills = app.db.fillUps().allOnce()
        val base = FuelCalculator.averageKmPerL(FuelCalculator.segments(fills)) ?: settings.defaultKmPerL
        val fuel = FuelCalculator.tripFuel(
            s.distanceKm, s.movingSec, s.idleSec, s.harshEvents, base, settings.idleLitresPerHour
        )
        val durationSec = ((endTime - s.tripStart) / 1000).coerceAtLeast(1)
        val avg = if (s.movingSec > 0) s.distanceKm / (s.movingSec / 3600.0) else 0.0
        app.db.trips().insert(
            TripEntity(
                startTime = s.tripStart,
                endTime = endTime,
                distanceKm = s.distanceKm,
                durationSec = durationSec,
                movingSec = s.movingSec,
                idleSec = s.idleSec,
                maxSpeedKmh = s.maxSpeedKmh,
                avgSpeedKmh = avg,
                harshBrakes = s.harshBrakes,
                harshAccels = s.harshAccels,
                score = s.score,
                fuelUsedL = fuel,
                cost = fuel * settings.fuelPricePerL,
                business = settings.businessByDefault,
            )
        )
        app.settings.addOdometer(s.distanceKm)
    }
}
