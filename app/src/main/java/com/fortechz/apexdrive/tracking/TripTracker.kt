package com.fortechz.apexdrive.tracking

import android.location.Location
import android.os.SystemClock
import com.fortechz.apexdrive.logic.LancerFuelModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** Everything the dashboard needs to know about the car right now. */
data class LiveState(
    val gpsFix: Boolean = false,
    val speedKmh: Double = 0.0,
    val accelG: Double = 0.0,
    val accelHistory: List<Double> = emptyList(),
    val tripActive: Boolean = false,
    val tripStart: Long = 0L,
    val distanceKm: Double = 0.0,
    val movingSec: Long = 0L,
    val idleSec: Long = 0L,
    val maxSpeedKmh: Double = 0.0,
    val harshBrakes: Int = 0,
    val harshAccels: Int = 0,
    /** Litres burned this drive, from [LancerFuelModel] (before fill-up calibration). */
    val fuelL: Double = 0.0,
    val lat: Double? = null,
    val lon: Double? = null,
) {
    val harshEvents: Int get() = harshBrakes + harshAccels

    /** 0–100. Harsh braking costs most, then harsh launches, then long idling. */
    val score: Int
        get() {
            val idlePenalty = ((idleSec / 60.0) / 2.0).coerceAtMost(15.0)
            return (100 - 5 * harshBrakes - 3 * harshAccels - idlePenalty).toInt().coerceIn(0, 100)
        }
}

/**
 * Automatic trip detection from GPS only. Works the same whatever rate the GPS chip runs at
 * (1 Hz on most, 5–10 Hz on better ones): everything is timed in milliseconds, not counted in fixes.
 *
 *  • A trip starts once the car has been above [START_SPEED_KMH] for [START_MS].
 *  • It ends after the car has been stopped for [STOP_TIMEOUT_MS] (traffic lights don't end it).
 *  • Acceleration comes from the change in GPS speed; strong values count as harsh events.
 *
 * Speed goes out on [speed] with every single fix, so the speedo is as live as the chip allows.
 * The rest of [state] (trip, distance, g history) goes out at most about once a second, so a
 * 10 Hz chip doesn't make a slow head unit rebuild the whole dashboard ten times a second.
 */
object TripTracker {
    const val START_SPEED_KMH = 10.0
    const val START_MS = 2_000L
    const val STOP_SPEED_KMH = 3.0
    const val STOP_TIMEOUT_MS = 5 * 60_000L
    const val HARSH_BRAKE_G = -0.35
    const val HARSH_ACCEL_G = 0.30
    const val MIN_TRIP_KM = 0.3
    private const val HISTORY = 30
    private const val MAX_ACCURACY_M = 35f
    private const val MAX_ACCEL_MS2 = 12.0   // ~1.2 g: more than any road car can do
    private const val G_SMOOTHING_S = 1.5    // time constant of the g filter
    private const val PUBLISH_MS = 900L      // dashboard update rate (a bit under 1 s, for 1 Hz chips)

    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state.asStateFlow()

    /** Idle burn in L/h, kept in step with the setting by the tracking service. */
    @Volatile var idleLitresPerHour = 0.8

    private val _speed = MutableStateFlow(0.0)
    /** km/h, updated on every GPS fix. */
    val speed: StateFlow<Double> = _speed.asStateFlow()

    /** The working state; [state] is a copy of it published at most every [PUBLISH_MS]. */
    private var cur = LiveState()
    private var lastPublish = 0L
    private var lastHistoryAt = 0L

    private var lastGood: Location? = null
    private var prevTime = 0L
    private var prevSpeedMs = 0.0
    private var smoothG = 0.0
    private var aboveStartSince = 0L
    private var stoppedSince: Long? = null
    private var lastHarshAt = 0L
    private var movingMs = 0L
    private var idleMs = 0L

    /**
     * Feed one GPS fix. [onTripEnd] is called with the finished trip and its end time
     * when the car has been parked long enough.
     */
    @Synchronized
    fun onLocation(loc: Location, onTripEnd: (LiveState, Long) -> Unit) {
        val now = System.currentTimeMillis()
        // Time the fix was taken by the GPS chip, not when it reached us: more accurate speed and g.
        val fixTime = if (loc.elapsedRealtimeNanos > 0) loc.elapsedRealtimeNanos / 1_000_000 else SystemClock.elapsedRealtime()
        if (prevTime > 0 && fixTime <= prevTime) return  // duplicate or out-of-order fix
        var s = cur
        val accurate = !loc.hasAccuracy() || loc.accuracy <= MAX_ACCURACY_M
        val dt = if (prevTime > 0) (fixTime - prevTime) / 1000.0 else 0.0

        var speedMs = when {
            loc.hasSpeed() -> loc.speed.toDouble()   // Doppler speed from the chip: the accurate one
            lastGood != null && dt > 0 -> lastGood!!.distanceTo(loc) / dt
            else -> 0.0
        }
        // A road car can't gain or lose more than about 1.2 g. A bigger jump between two fixes is a
        // GPS glitch (signal bouncing off buildings, a weak satellite), so limit it to what's possible.
        if (prevTime > 0 && dt in 0.02..5.0) {
            val maxChange = MAX_ACCEL_MS2 * dt
            speedMs = speedMs.coerceIn(prevSpeedMs - maxChange, prevSpeedMs + maxChange).coerceAtLeast(0.0)
        }
        if (speedMs * 3.6 < 1.5) speedMs = 0.0 // GPS jitter while parked
        val speedKmh = speedMs * 3.6
        _speed.value = speedKmh
        PerfTimer.onFix(fixTime, speedKmh)

        // Acceleration in g, smoothed over about a second and a half whatever the fix rate.
        smoothG = if (dt in 0.02..5.0) {
            val g = (speedMs - prevSpeedMs) / dt / 9.81
            val a = dt / (G_SMOOTHING_S + dt)
            (1 - a) * smoothG + a * g
        } else 0.0
        // One bar per second on the accel chart, however fast the fixes come.
        var history = s.accelHistory
        if (fixTime - lastHistoryAt >= 950 || lastHistoryAt == 0L) {
            history = (history + smoothG).takeLast(HISTORY)
            lastHistoryAt = fixTime
        }

        s = s.copy(gpsFix = accurate, speedKmh = speedKmh, accelG = smoothG, accelHistory = history,
            lat = loc.latitude, lon = loc.longitude)

        if (!s.tripActive) {
            if (speedKmh >= START_SPEED_KMH) {
                if (aboveStartSince == 0L) aboveStartSince = fixTime
            } else aboveStartSince = 0L
            if (aboveStartSince != 0L && fixTime - aboveStartSince >= START_MS) {
                s = s.copy(tripActive = true, tripStart = now, distanceKm = 0.0, movingSec = 0, idleSec = 0,
                    maxSpeedKmh = speedKmh, harshBrakes = 0, harshAccels = 0, fuelL = 0.0)
                movingMs = 0; idleMs = 0
                stoppedSince = null
            }
        } else {
            // Distance: only from accurate fixes, and reject impossible jumps.
            val last = lastGood
            if (accurate && last != null && speedKmh >= 2.0) {
                val d = last.distanceTo(loc).toDouble()
                if (d < speedMs * dt * 2 + 30) s = s.copy(distanceKm = s.distanceKm + d / 1000.0)
            }
            if (dt in 0.0..10.0) {
                val ms = (dt * 1000).toLong()
                if (speedKmh < STOP_SPEED_KMH) idleMs += ms else movingMs += ms
                // Fuel for this slice of time, from speed and (smoothed) acceleration.
                val lph = LancerFuelModel.litresPerHour(speedMs, smoothG * 9.81, idleLitresPerHour)
                s = s.copy(movingSec = movingMs / 1000, idleSec = idleMs / 1000, fuelL = s.fuelL + lph * dt / 3600.0)
            }
            if (speedKmh > s.maxSpeedKmh) s = s.copy(maxSpeedKmh = speedKmh)

            if (now - lastHarshAt > 3000) {
                if (smoothG <= HARSH_BRAKE_G) { s = s.copy(harshBrakes = s.harshBrakes + 1); lastHarshAt = now }
                else if (smoothG >= HARSH_ACCEL_G) { s = s.copy(harshAccels = s.harshAccels + 1); lastHarshAt = now }
            }

            if (speedKmh < STOP_SPEED_KMH) {
                val since = stoppedSince ?: now.also { stoppedSince = it }
                if (now - since >= STOP_TIMEOUT_MS) {
                    // Parked: the final stop isn't idling in traffic, so take it back off.
                    val parkedSec = (now - since) / 1000
                    val finished = s.copy(
                        idleSec = (s.idleSec - parkedSec).coerceAtLeast(0),
                        fuelL = (s.fuelL - parkedSec / 3600.0 * idleLitresPerHour).coerceAtLeast(0.0),
                    )
                    publish(resetTrip(s))
                    rememberFix(loc, accurate, fixTime, speedMs)
                    if (finished.distanceKm >= MIN_TRIP_KM) onTripEnd(finished, since)
                    return
                }
            } else stoppedSince = null
        }

        rememberFix(loc, accurate, fixTime, speedMs)
        val old = _state.value
        cur = s
        // Publish now if something the driver must see changed, otherwise about once a second.
        if (fixTime - lastPublish >= PUBLISH_MS || s.gpsFix != old.gpsFix || s.tripActive != old.tripActive) {
            lastPublish = fixTime
            _state.value = s
        }
    }

    private fun publish(s: LiveState) {
        cur = s
        _state.value = s
    }

    private fun rememberFix(loc: Location, accurate: Boolean, fixTime: Long, speedMs: Double) {
        if (accurate) lastGood = loc
        prevTime = fixTime
        prevSpeedMs = speedMs
    }

    private fun resetTrip(s: LiveState): LiveState {
        aboveStartSince = 0L
        stoppedSince = null
        movingMs = 0; idleMs = 0
        return s.copy(tripActive = false, tripStart = 0, distanceKm = 0.0, movingSec = 0, idleSec = 0,
            maxSpeedKmh = 0.0, harshBrakes = 0, harshAccels = 0, fuelL = 0.0)
    }

    /** Manually end the current trip (e.g. from the Trips screen). */
    @Synchronized
    fun forceEnd(onTripEnd: (LiveState, Long) -> Unit) {
        val s = cur
        if (!s.tripActive) return
        publish(resetTrip(s))
        if (s.distanceKm >= MIN_TRIP_KM) onTripEnd(s, System.currentTimeMillis())
    }

    @Synchronized
    fun gpsLost() {
        PerfTimer.gpsLost()
        _speed.value = 0.0
        val s = cur
        prevTime = 0L     // next fix starts fresh, so the gap isn't read as a huge braking event
        smoothG = 0.0
        aboveStartSince = 0L
        if (!s.gpsFix && s.speedKmh == 0.0 && _state.value == s) return  // already showing it; don't redraw
        publish(s.copy(gpsFix = false, speedKmh = 0.0, accelG = 0.0))
    }

    // ---- Checkpointing, so a trip survives the head unit losing power at ACC-off ----

    @Synchronized
    fun checkpointJson(): String? {
        val s = cur
        if (!s.tripActive) return null
        return JSONObject()
            .put("savedAt", System.currentTimeMillis())
            .put("start", s.tripStart).put("km", s.distanceKm)
            .put("moving", s.movingSec).put("idle", s.idleSec)
            .put("max", s.maxSpeedKmh).put("hb", s.harshBrakes).put("ha", s.harshAccels).put("fuel", s.fuelL)
            .toString()
    }

    /** Returns (state, savedAt) from a checkpoint string. */
    fun parseCheckpoint(json: String): Pair<LiveState, Long>? = runCatching {
        val o = JSONObject(json)
        LiveState(
            tripActive = true,
            tripStart = o.getLong("start"),
            distanceKm = o.getDouble("km"),
            movingSec = o.getLong("moving"),
            idleSec = o.getLong("idle"),
            maxSpeedKmh = o.getDouble("max"),
            harshBrakes = o.getInt("hb"),
            harshAccels = o.getInt("ha"),
            fuelL = o.optDouble("fuel", 0.0),
        ) to o.getLong("savedAt")
    }.getOrNull()

    /** Continue a trip that was interrupted by a short power cut. */
    @Synchronized
    fun resume(saved: LiveState) {
        if (cur.tripActive) return
        movingMs = saved.movingSec * 1000
        idleMs = saved.idleSec * 1000
        publish(cur.copy(
            tripActive = true, tripStart = saved.tripStart, distanceKm = saved.distanceKm,
            movingSec = saved.movingSec, idleSec = saved.idleSec, maxSpeedKmh = saved.maxSpeedKmh,
            harshBrakes = saved.harshBrakes, harshAccels = saved.harshAccels, fuelL = saved.fuelL,
        ))
        stoppedSince = null
    }
}
