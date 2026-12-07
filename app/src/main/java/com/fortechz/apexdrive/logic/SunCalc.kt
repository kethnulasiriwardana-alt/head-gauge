package com.fortechz.apexdrive.logic

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * Sunrise / sunset from the standard sunrise equation, so day/night mode can switch
 * automatically from GPS position alone — no light sensor needed.
 */
object SunCalc {
    private fun rad(d: Double) = d * PI / 180.0
    private fun deg(r: Double) = r * 180.0 / PI

    /** Returns (sunriseMs, sunsetMs) for the day near [nowMs] (offset by [dayOffset]), or null in polar day/night. */
    fun sunriseSunset(nowMs: Long, lat: Double, lon: Double, dayOffset: Int = 0): Pair<Long, Long>? {
        val jDate = nowMs / 86_400_000.0 + 2440587.5
        val n = ceil(jDate - 2451545.0 + 0.0008) + dayOffset
        val jStar = n - lon / 360.0
        val m = (357.5291 + 0.98560028 * jStar).mod(360.0)
        val c = 1.9148 * sin(rad(m)) + 0.02 * sin(rad(2 * m)) + 0.0003 * sin(rad(3 * m))
        val lambda = (m + c + 180.0 + 102.9372).mod(360.0)
        val jTransit = 2451545.0 + jStar + 0.0053 * sin(rad(m)) - 0.0069 * sin(rad(2 * lambda))
        val decl = asin(sin(rad(lambda)) * sin(rad(23.44)))
        val cosW = (sin(rad(-0.833)) - sin(rad(lat)) * sin(decl)) / (cos(rad(lat)) * cos(decl))
        if (cosW < -1.0 || cosW > 1.0) return null
        val w = deg(acos(cosW))
        val rise = jTransit - w / 360.0
        val set = jTransit + w / 360.0
        fun toMs(j: Double) = ((j - 2440587.5) * 86_400_000.0).toLong()
        return toMs(rise) to toMs(set)
    }

    /** Day if [nowMs] falls between sunrise and sunset of yesterday, today or tomorrow (handles time zones). */
    fun isNight(nowMs: Long, lat: Double, lon: Double): Boolean {
        val days = (-1..1).mapNotNull { sunriseSunset(nowMs, lat, lon, it) }
        if (days.isEmpty()) return false
        return days.none { (rise, set) -> nowMs in rise..set }
    }
}
