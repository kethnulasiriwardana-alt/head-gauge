package com.fortechz.apexdrive.tracking

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The timed runs on the 0–100 screen. */
enum class PerfTest(
    val label: String,
    val title: String,
    val fromKmh: Double,
    val toKmh: Double,
    /** Ends at this distance (metres) instead of at [toKmh]. */
    val distanceM: Double? = null,
) {
    ZERO_100("0–100", "0–100 KM/H", 0.0, 100.0),
    ZERO_60("0–60", "0–60 KM/H", 0.0, 60.0),
    MID_80_120("80–120", "80–120 KM/H", 80.0, 120.0),
    BRAKE_100_0("100–0", "100–0 BRAKING", 100.0, 0.0),
    QUARTER("400 M", "400 M SPRINT", 0.0, 0.0, distanceM = 400.0);

    val standingStart: Boolean get() = fromKmh == 0.0
    val braking: Boolean get() = toKmh < fromKmh && distanceM == null
}

enum class PerfPhase { IDLE, PREPARE, READY, RUNNING, DONE, FAILED }

/** One finished run. [timeMs] is the result; [distanceM] and [endKmh] are extra detail. */
data class PerfRun(
    val test: PerfTest,
    val at: Long,
    val timeMs: Long,
    val distanceM: Double,
    val endKmh: Double,
)

data class PerfState(
    val test: PerfTest = PerfTest.ZERO_100,
    val phase: PerfPhase = PerfPhase.IDLE,
    /** What to tell the driver right now. */
    val message: String = "",
    val speedKmh: Double = 0.0,
    /** elapsedRealtime (ms) when the run started; the screen ticks its clock from this. */
    val startElapsed: Long = 0L,
    val distanceM: Double = 0.0,
    val last: PerfRun? = null,
)

/**
 * GPS performance timer, fed with every fix by [TripTracker].
 *
 * Head-unit GPS gives about one fix a second, so reading the speed at each fix would put
 * the result up to a second out. Instead the exact moment the car passed each speed (or
 * distance) is interpolated between the two fixes either side of it, which brings the
 * result to within about a tenth or two of a second.
 */
object PerfTimer {
    private const val TIMEOUT_MS = 60_000L
    private const val MOVE_KMH = 1.0

    private val _state = MutableStateFlow(PerfState())
    val state: StateFlow<PerfState> = _state.asStateFlow()

    /** Called with each finished run, so it can be saved. Set by the app at start-up. */
    @Volatile var onResult: ((PerfRun) -> Unit)? = null

    /** True while a run is set up, so the GPS stays at full rate even when parked. */
    val wantsFastGps: Boolean
        get() = _state.value.phase.let { it == PerfPhase.PREPARE || it == PerfPhase.READY || it == PerfPhase.RUNNING }

    private var prevT = 0L          // elapsedRealtime of the previous fix, ms
    private var prevV = 0.0         // km/h at the previous fix
    private var startT = 0.0        // interpolated start, ms (fractional)
    private var dist = 0.0          // metres since the start
    private var lastRate = 0.0      // braking: km/h lost per ms over the previous stretch
    // Standing starts: the stretch the launch happened in, fixed up once the next fix shows the acceleration.
    private var launchT0 = 0L
    private var launchT1 = 0L
    private var launchV1 = 0.0
    private var refineLaunch = false

    @Synchronized
    fun select(test: PerfTest) {
        if (_state.value.phase == PerfPhase.RUNNING) return
        _state.value = PerfState(test = test, speedKmh = _state.value.speedKmh, last = _state.value.last)
    }

    @Synchronized
    fun arm() {
        val s = _state.value
        _state.value = s.copy(phase = PerfPhase.PREPARE, message = "WAITING FOR GPS", distanceM = 0.0, startElapsed = 0L)
        // Work out READY straight away from the speed we already have.
        if (prevT > 0) step(prevT, prevV, prevT, prevV)
    }

    @Synchronized
    fun cancel() {
        val s = _state.value
        _state.value = s.copy(phase = PerfPhase.IDLE, message = "", startElapsed = 0L, distanceM = 0.0)
    }

    @Synchronized
    fun gpsLost() {
        prevT = 0L
        val s = _state.value
        if (s.phase == PerfPhase.RUNNING) fail("GPS SIGNAL LOST")
        else if (s.phase == PerfPhase.READY) _state.value = s.copy(phase = PerfPhase.PREPARE, message = "WAITING FOR GPS")
    }

    /** One GPS fix: [t] is the fix time on the elapsedRealtime clock, ms. */
    @Synchronized
    fun onFix(t: Long, speedKmh: Double) {
        val gap = t - prevT
        if (prevT > 0 && gap in 1..3_000) {
            step(prevT, prevV, t, speedKmh)
        } else {
            // First fix, or a long gap: nothing to interpolate across.
            if (_state.value.phase == PerfPhase.RUNNING) fail("GPS SIGNAL LOST")
            else step(t, speedKmh, t, speedKmh)
        }
        prevT = t
        prevV = speedKmh
        if (_state.value.speedKmh != speedKmh) _state.value = _state.value.copy(speedKmh = speedKmh)
    }

    /** Moves the run along for the stretch from fix (t0, v0) to fix (t1, v1). */
    private fun step(t0: Long, v0: Double, t1: Long, v1: Double) {
        val s = _state.value
        val test = s.test
        when (s.phase) {
            PerfPhase.PREPARE, PerfPhase.READY -> {
                val (ready, msg) = readiness(test, v1)
                if (s.phase == PerfPhase.READY && crossedStart(test, v0, v1)) {
                    val sv = if (test.standingStart) 0.0 else test.fromKmh
                    val ts = crossTime(t0, v0, t1, v1, sv)
                    startT = ts
                    dist = (sv + v1) / 2 / 3.6 * (t1 - ts) / 1000.0
                    lastRate = 0.0
                    refineLaunch = test.standingStart
                    launchT0 = t0; launchT1 = t1; launchV1 = v1
                    _state.value = s.copy(phase = PerfPhase.RUNNING, message = "GO", startElapsed = ts.toLong(), distanceM = dist)
                } else {
                    _state.value = s.copy(phase = if (ready) PerfPhase.READY else PerfPhase.PREPARE, message = msg)
                }
            }
            PerfPhase.RUNNING -> {
                if (t1 - startT > TIMEOUT_MS) { fail("TOOK OVER 60 SECONDS"); return }
                when {
                    test.standingStart && v1 < MOVE_KMH -> { fail("CAR STOPPED"); return }
                    test == PerfTest.MID_80_120 && v1 < test.fromKmh - 5 -> { fail("DROPPED BELOW 80 KM/H"); return }
                    test.braking && v1 > v0 + 3 -> { fail("SPEED WENT UP · BRAKE ALL THE WAY"); return }
                }
                if (refineLaunch) fixLaunchTime(t0, v0, t1, v1)
                checkFinish(t0, v0, t1, v1)
            }
            else -> {}
        }
    }

    /**
     * The car pulled away somewhere between its last stopped fix and its first moving one.
     * The acceleration over the next second tells us when: run it backwards from the first
     * moving fix to zero speed. Without this the start could be up to a second early.
     */
    private fun fixLaunchTime(t0: Long, v0: Double, t1: Long, v1: Double) {
        refineLaunch = false
        val a = (v1 - v0) / (t1 - t0)                       // km/h per ms
        if (a <= 0) return
        val oldStart = startT
        startT = (launchT1 - launchV1 / a).coerceIn(launchT0.toDouble(), launchT1.toDouble())
        dist += launchV1 / 2 / 3.6 * ((launchT1 - startT) - (launchT1 - oldStart)) / 1000.0
        _state.value = _state.value.copy(startElapsed = startT.toLong(), distanceM = dist)
    }

    private fun checkFinish(t0: Long, v0: Double, t1: Long, v1: Double) {
        val s = _state.value
        val test = s.test
        val segM = (v0 + v1) / 2 / 3.6 * (t1 - t0) / 1000.0
        val target = test.distanceM
        if (target != null) {
            val before = dist
            val after = dist + segM
            if (after >= target) {
                // Where in this stretch the line was crossed, assuming steady acceleration.
                val f = ((target - before) / (after - before)).coerceIn(0.0, 1.0)
                val tEnd = t0 + f * (t1 - t0)
                val vEnd = v0 + f * (v1 - v0)
                finish(tEnd, target, vEnd)
                return
            }
            dist = after
        } else if (test.braking) {
            val rate = (v0 - v1) / (t1 - t0)
            if (v1 < MOVE_KMH) {
                // The car may have stopped before this fix: use the hardest braking seen to say when.
                val r = maxOf(rate, lastRate)
                val tEnd = if (r > 0) (t0 + v0 / r).coerceAtMost(t1.toDouble()) else t1.toDouble()
                finish(tEnd, dist + v0 / 2 / 3.6 * (tEnd - t0) / 1000.0, 0.0)
                return
            }
            lastRate = rate
            dist += segM
        } else {
            if (v1 >= test.toKmh) {
                val tEnd = crossTime(t0, v0, t1, v1, test.toKmh)
                finish(tEnd, dist + (v0 + test.toKmh) / 2 / 3.6 * (tEnd - t0) / 1000.0, test.toKmh)
                return
            }
            dist += segM
        }
        _state.value = s.copy(distanceM = dist)
    }

    private fun finish(tEnd: Double, distanceM: Double, endKmh: Double) {
        val s = _state.value
        val run = PerfRun(
            test = s.test,
            at = System.currentTimeMillis(),
            timeMs = (tEnd - startT).toLong().coerceAtLeast(1),
            distanceM = distanceM,
            endKmh = endKmh,
        )
        _state.value = s.copy(phase = PerfPhase.DONE, message = "", distanceM = distanceM, last = run)
        onResult?.invoke(run)
    }

    private fun fail(why: String) {
        _state.value = _state.value.copy(phase = PerfPhase.FAILED, message = why)
    }

    private fun startSpeed(test: PerfTest) = if (test.standingStart) MOVE_KMH else test.fromKmh

    /** Whether the car is set up for the start, and what to tell the driver. */
    private fun readiness(test: PerfTest, v: Double): Pair<Boolean, String> = when {
        test.standingStart ->
            if (v < MOVE_KMH) true to "READY · LAUNCH WHEN SAFE" else false to "COME TO A FULL STOP"
        test.braking ->
            if (v >= test.fromKmh) true to "READY · BRAKE HARD TO A STOP" else false to "GET ABOVE ${test.fromKmh.toInt()} KM/H"
        else ->
            if (v < test.fromKmh && v >= test.fromKmh - 30) true to "READY · ACCELERATE HARD"
            else if (v >= test.fromKmh) false to "SLOW TO BELOW ${test.fromKmh.toInt()} KM/H"
            else false to "GET TO ${(test.fromKmh - 20).toInt()}–${test.fromKmh.toInt()} KM/H"
    }

    private fun crossedStart(test: PerfTest, v0: Double, v1: Double): Boolean {
        val sv = startSpeed(test)
        return if (test.braking) v0 >= sv && v1 < sv else v0 < sv && v1 >= sv
    }

    /** When, between two fixes, the speed passed [v]; assumes steady acceleration in between. */
    private fun crossTime(t0: Long, v0: Double, t1: Long, v1: Double, v: Double): Double {
        if (v1 == v0) return t1.toDouble()
        val f = ((v - v0) / (v1 - v0)).coerceIn(0.0, 1.0)
        return t0 + f * (t1 - t0)
    }
}
