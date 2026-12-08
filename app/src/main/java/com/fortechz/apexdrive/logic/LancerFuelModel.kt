package com.fortechz.apexdrive.logic

/**
 * Fuel burn of a Mitsubishi Lancer 1.6 petrol, worked out from physics each GPS fix.
 *
 * The power needed at the wheels is rolling resistance + air drag + the power to speed up.
 * The engine turns fuel into that power less efficiently at light load (town crawling)
 * than at moderate load (open road), which is why a 1.6 is thirstiest in traffic. Coasting
 * with your foot off cuts fuel completely; stopped, it burns idle fuel.
 *
 * Tuned so it reads like the real car: about 16–17 km/L cruising at 60–90 km/h, 13 km/L at
 * 120, 10–11 km/L in stop-go town traffic, ~0.8 L/h idling. Full-tank fill-ups then fine-tune
 * it to your own car (see [FuelCalculator.calibration]).
 */
object LancerFuelModel {
    private const val MASS_KG = 1340.0          // ~1250 kg kerb + driver + part tank
    private const val G = 9.81
    private const val ROLLING = 0.012           // tyre rolling-resistance coefficient
    private const val AIR = 0.5 * 1.2 * 0.31 * 2.10  // ½ · air density · Cd 0.31 · frontal area 2.1 m²
    private const val ROTATING = 1.05           // wheels, gears etc. add ~5% to the mass to speed up
    private const val MAX_POWER_W = 86_000.0    // 1.6 MIVEC, ~117 PS
    private const val PEAK_EFFICIENCY = 0.31    // fuel → wheels, at a good load
    private const val HALF_LOAD_W = 3_500.0     // efficiency is half the peak at this wheel power
    private const val PETROL_J_PER_L = 32.0e6
    private const val FUEL_CUT_MS = 4.2         // ~15 km/h: below this, coasting goes back to idle fuel

    /** Litres per hour at [speedMs] (m/s) while accelerating at [accelMs2] (m/s², negative = slowing). */
    fun litresPerHour(speedMs: Double, accelMs2: Double, idleLph: Double): Double {
        if (speedMs <= 0.5) return idleLph
        val power = MASS_KG * G * ROLLING * speedMs +
            AIR * speedMs * speedMs * speedMs +
            MASS_KG * ROTATING * accelMs2 * speedMs
        if (power <= 0) return if (speedMs > FUEL_CUT_MS) 0.0 else idleLph
        val p = power.coerceAtMost(MAX_POWER_W)
        val efficiency = PEAK_EFFICIENCY * p / (p + HALF_LOAD_W)
        return idleLph + p / efficiency / PETROL_J_PER_L * 3600.0
    }
}
