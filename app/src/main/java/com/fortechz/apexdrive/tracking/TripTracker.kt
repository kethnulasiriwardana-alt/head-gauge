package com.fortechz.apexdrive.tracking

import android.location.Location
import android.os.SystemClock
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
 * Automatic trip detection from GPS only.
 *
 *  • A trip starts once the car is above [START_SPEED_KMH] for [START_FIXES] fixes in a row.
 *  • It ends after the car has been stopped for [STOP_TIMEOUT_MS] (traffic lights don't end it).
 *  • Acceleration comes from the change in GPS speed; strong values count as harsh events.
 */
object TripTracker {
    const val START_SPEED_KMH = 10.0
    const val START_FIXES = 3
    const val STOP_SPEED_KMH = 3.0
    const val STOP_TIMEOUT_MS = 5 * 60_000L
    const val HARSH_BRAKE_G = -0.35
    const val HARSH_ACCEL_G = 0.30
    const val MIN_TRIP_KM = 0.3
    private const val HISTORY = 30
    private const val MAX_ACCURACY_M = 35f

    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state.asStateFlow()

    private var lastGood: Location? = null
    private var prevTime = 0L
    private var prevSpeedMs = 0.0
    private var smoothG = 0.0
    private var movingFixes = 0
    private var stoppedSince: Long? = null
    private var lastHarshAt = 0L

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
        var s = _state.value
        val accurate = !loc.hasAccuracy() || loc.accuracy <= MAX_ACCURACY_M
        val dt = if (prevTime > 0) (fixTime - prevTime) / 1000.0 else 0.0

        var speedMs = when {
            loc.hasSpeed() -> loc.speed.toDouble()
            lastGood != null && dt > 0 -> lastGood!!.distanceTo(loc) / dt
            else -> 0.0
        }
        if (speedMs * 3.6 < 1.5) speedMs = 0.0 // GPS jitter while parked
        val speedKmh = speedMs * 3.6
        PerfTimer.onFix(fixTime, speedKmh)

        // Acceleration in g, lightly smoothed.
        smoothG = if (dt in 0.2..5.0) {
            val g = (speedMs - prevSpeedMs) / dt / 9.81
            0.6 * smoothG + 0.4 * g
        } else 0.0
        val history = (s.accelHistory + smoothG).takeLast(HISTORY)

        s = s.copy(gpsFix = accurate, speedKmh = speedKmh, accelG = smoothG, accelHistory = history,
            lat = loc.latitude, lon = loc.longitude)

        if (!s.tripActive) {
            movingFixes = if (speedKmh >= START_SPEED_KMH) movingFixes + 1 else 0
            if (movingFixes >= START_FIXES) {
                s = s.copy(tripActive = true, tripStart = now, distanceKm = 0.0, movingSec = 0, idleSec = 0,
                    maxSpeedKmh = speedKmh, harshBrakes = 0, harshAccels = 0)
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
                val secs = dt.toLong().coerceAtLeast(if (dt > 0) 1 else 0)
                s = if (speedKmh < STOP_SPEED_KMH) s.copy(idleSec = s.idleSec + secs)
                else s.copy(movingSec = s.movingSec + secs)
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
                    val finished = s.copy(idleSec = (s.idleSec - parkedSec).coerceAtLeast(0))
                    _state.value = resetTrip(s)
                    rememberFix(loc, accurate, fixTime, speedMs)
                    if (finished.distanceKm >= MIN_TRIP_KM) onTripEnd(finished, since)
                    return
                }
            } else stoppedSince = null
        }

        rememberFix(loc, accurate, fixTime, speedMs)
        _state.value = s
    }

    private fun rememberFix(loc: Location, accurate: Boolean, fixTime: Long, speedMs: Double) {
        if (accurate) lastGood = loc
        prevTime = fixTime
        prevSpeedMs = speedMs
    }

    private fun resetTrip(s: LiveState): LiveState {
        movingFixes = 0
        stoppedSince = null
        return s.copy(tripActive = false, tripStart = 0, distanceKm = 0.0, movingSec = 0, idleSec = 0,
            maxSpeedKmh = 0.0, harshBrakes = 0, harshAccels = 0)
    }

    /** Manually end the current trip (e.g. from the Trips screen). */
    @Synchronized
    fun forceEnd(onTripEnd: (LiveState, Long) -> Unit) {
        val s = _state.value
        if (!s.tripActive) return
        _state.value = resetTrip(s)
        if (s.distanceKm >= MIN_TRIP_KM) onTripEnd(s, System.currentTimeMillis())
    }

    @Synchronized
    fun gpsLost() {
        PerfTimer.gpsLost()
        val s = _state.value
        if (!s.gpsFix && s.speedKmh == 0.0) return  // already showing it; don't redraw
        _state.value = s.copy(gpsFix = false, speedKmh = 0.0, accelG = 0.0)
        prevTime = 0L     // next fix starts fresh, so the gap isn't read as a huge braking event
        smoothG = 0.0
    }

    // ---- Checkpointing, so a trip survives the head unit losing power at ACC-off ----

    fun checkpointJson(): String? {
        val s = _state.value
        if (!s.tripActive) return null
        return JSONObject()
            .put("savedAt", System.currentTimeMillis())
            .put("start", s.tripStart).put("km", s.distanceKm)
            .put("moving", s.movingSec).put("idle", s.idleSec)
            .put("max", s.maxSpeedKmh).put("hb", s.harshBrakes).put("ha", s.harshAccels)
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
        ) to o.getLong("savedAt")
    }.getOrNull()

    /** Continue a trip that was interrupted by a short power cut. */
    @Synchronized
    fun resume(saved: LiveState) {
        if (_state.value.tripActive) return
        _state.value = _state.value.copy(
            tripActive = true, tripStart = saved.tripStart, distanceKm = saved.distanceKm,
            movingSec = saved.movingSec, idleSec = saved.idleSec, maxSpeedKmh = saved.maxSpeedKmh,
            harshBrakes = saved.harshBrakes, harshAccels = saved.harshAccels,
        )
        stoppedSince = null
    }
}
