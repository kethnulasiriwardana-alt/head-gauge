package com.fortechz.apexdrive.tracking

import android.annotation.SuppressLint
import android.location.GnssStatus
import android.location.GpsStatus
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * GPS reception: satellites used for the position, satellites seen, 0–4 signal bars, and how
 * many fixes a second the chip is actually delivering (0 until known).
 */
data class SatInfo(val used: Int = 0, val visible: Int = 0, val bars: Int = 0, val hz: Int = 0)

/**
 * Watches the satellites the GPS chip reports, so the dashboard can show reception.
 * Android 7+ uses GnssStatus (GPS, GLONASS, Galileo, BeiDou…); Android 5–6 the older GpsStatus.
 *
 * The chip reports about once a second; [state] only changes when the shown numbers change,
 * so the screen isn't redrawn for nothing.
 */
object GnssMonitor {
    private val _state = MutableStateFlow(SatInfo())
    val state: StateFlow<SatInfo> = _state.asStateFlow()

    private var callback: Any? = null   // GnssStatus.Callback or GpsStatus.Listener
    private var lastFix = 0L
    private var avgGapMs = 0.0

    /** Called with the elapsedRealtime of each fix, to measure the chip's real update rate. */
    @Synchronized
    fun onFix(t: Long) {
        val gap = t - lastFix
        lastFix = t
        if (gap !in 20..2_500) return    // first fix, or a dropout: not the normal rate
        avgGapMs = if (avgGapMs == 0.0) gap.toDouble() else 0.8 * avgGapMs + 0.2 * gap
        val hz = (1000.0 / avgGapMs).roundToInt().coerceAtLeast(1)
        if (hz != _state.value.hz) _state.value = _state.value.copy(hz = hz)
    }

    /** Starts listening; callbacks arrive on [handler]'s thread. Needs location permission. */
    @SuppressLint("MissingPermission")
    fun start(lm: LocationManager, handler: Handler) {
        if (callback != null) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val cb = newCallback()
                @Suppress("DEPRECATION")  // the Executor version needs Android 11
                lm.registerGnssStatusCallback(cb, handler)
                callback = cb
            } else {
                // The old listener reports on the thread that registers it.
                handler.post {
                    @Suppress("DEPRECATION")
                    val l = GpsStatus.Listener { event ->
                        if (event == GpsStatus.GPS_EVENT_SATELLITE_STATUS) readLegacy(lm)
                        else if (event == GpsStatus.GPS_EVENT_STOPPED) publish(0, 0, emptyList())
                    }
                    @Suppress("DEPRECATION")
                    lm.addGpsStatusListener(l)
                    callback = l
                }
            }
        } catch (_: SecurityException) {
        } catch (_: RuntimeException) {
        }
    }

    fun stop(lm: LocationManager) {
        val cb = callback ?: return
        callback = null
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && cb is GnssStatus.Callback) {
                lm.unregisterGnssStatusCallback(cb)
            } else {
                @Suppress("DEPRECATION")
                if (cb is GpsStatus.Listener) lm.removeGpsStatusListener(cb)
            }
        } catch (_: RuntimeException) {
        }
        _state.value = SatInfo()
        lastFix = 0L
        avgGapMs = 0.0
    }

    @RequiresApi(Build.VERSION_CODES.N)
    private fun newCallback() = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            var used = 0
            val strengths = ArrayList<Float>(status.satelliteCount)
            for (i in 0 until status.satelliteCount) {
                if (status.usedInFix(i)) {
                    used++
                    strengths += status.getCn0DbHz(i)
                }
            }
            publish(used, status.satelliteCount, strengths)
        }

        override fun onStopped() = publish(0, 0, emptyList())
    }

    @Suppress("DEPRECATION")
    private var legacyStatus: GpsStatus? = null

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun readLegacy(lm: LocationManager) {
        val st = try { lm.getGpsStatus(legacyStatus) } catch (_: RuntimeException) { null } ?: return
        legacyStatus = st
        var used = 0
        var visible = 0
        val strengths = ArrayList<Float>()
        for (sat in st.satellites) {
            visible++
            if (sat.usedInFix()) {
                used++
                strengths += sat.snr
            }
        }
        publish(used, visible, strengths)
    }

    @Synchronized
    private fun publish(used: Int, visible: Int, strengths: List<Float>) {
        val next = SatInfo(used, visible, bars(used, strengths), _state.value.hz)
        if (next != _state.value) _state.value = next
    }

    /**
     * Signal bars from the four strongest satellites in use (in dB-Hz): about 40+ is excellent
     * open sky, under 25 is weak. Fewer than 4 satellites can't give a proper position: 1 bar at most.
     */
    private fun bars(used: Int, strengths: List<Float>): Int {
        if (used == 0) return 0
        val top = strengths.sortedDescending().take(4)
        val avg = if (top.isEmpty()) 0f else top.average().toFloat()
        val b = when {
            avg >= 38f -> 4
            avg >= 32f -> 3
            avg >= 25f -> 2
            else -> 1
        }
        return if (used < 4) minOf(b, 1) else b
    }
}
