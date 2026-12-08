package com.fortechz.apexdrive.tracking

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.fortechz.apexdrive.ApexApp
import com.fortechz.apexdrive.MainActivity
import com.fortechz.apexdrive.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs in the background, reads GPS and feeds [TripTracker].
 * Uses the plain Android LocationManager (not Google Play Services), because many
 * head units ship without Play Services.
 *
 * Kept light for low-end head units:
 *  • GPS is handled on its own background thread, so the screen never waits for it.
 *  • Asks for fixes as fast as the GPS chip can give them (1 Hz on most chips, 5–10 Hz on
 *    better ones), always, so speed shows the moment the car moves off.
 *  • On start it asks the GPS chip to refresh its clock and satellite orbit data (A-GPS),
 *    which can cut the first fix from minutes to seconds when there's internet.
 *  • A watchdog notices when fixes stop arriving (tunnels, car parks) and shows "no GPS"
 *    instead of a frozen speed.
 */
class TrackingService : Service(), LocationListener {

    private lateinit var app: ApexApp
    private lateinit var lm: LocationManager
    private var checkpointJob: Job? = null
    private var watchdogJob: Job? = null
    private var lastPosSave = 0L
    private var lastCheckpoint: String? = null
    private var speedAlert: SpeedAlert? = null
    private val gpsThread = HandlerThread("gps").apply { start() }
    private val gpsHandler = Handler(gpsThread.looper)
    private var provider: String? = null
    @Volatile private var lastFixAt = 0L      // SystemClock.elapsedRealtime of the last fix

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        app = application as ApexApp
        lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(), type)
        } catch (e: Exception) {
            stopSelf()
            return
        }

        speedAlert = SpeedAlert(this)
        restoreCheckpoint()
        startLocationUpdates()

        // Save the in-progress trip every 30 s so a sudden power-off at ACC doesn't lose it.
        // Only writes to storage when there's a trip (or one just ended), not every 30 s forever.
        checkpointJob = app.appScope.launch {
            while (isActive) {
                delay(30_000)
                val cp = TripTracker.checkpointJson()
                if (cp != null || lastCheckpoint != null) {
                    app.settings.putString(KEY_CHECKPOINT, cp)
                    lastCheckpoint = cp
                }
            }
        }

        // No fix for a few seconds = signal lost. Show it rather than a frozen reading.
        watchdogJob = app.appScope.launch {
            while (isActive) {
                delay(1_000)
                val age = SystemClock.elapsedRealtime() - lastFixAt
                if (lastFixAt != 0L && age > LOST_AFTER_MS) TripTracker.gpsLost()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_END_TRIP) {
            TripTracker.forceEnd(::saveTrip)
        }
        return START_STICKY
    }

    private fun startLocationUpdates() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            stopSelf(); return
        }
        try {
            val p = when {
                lm.allProviders.contains(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                else -> LocationManager.NETWORK_PROVIDER
            }
            provider = p
            if (p == LocationManager.GPS_PROVIDER) refreshAssistData()
            // Last known position straight away, so sunset and weather are right before the first fix.
            lm.getLastKnownLocation(p)?.let { saveLastPosition(it, force = true) }
            requestUpdates(MIN_INTERVAL_MS)
            // Satellite count and signal strength for the reception bars.
            if (p == LocationManager.GPS_PROVIDER) GnssMonitor.start(lm, gpsHandler)
        } catch (e: SecurityException) {
            stopSelf()
        } catch (e: IllegalArgumentException) {
            stopSelf()
        }
    }

    /** (Re)subscribes to GPS at [ms] between fixes, delivered on the GPS thread. */
    private fun requestUpdates(ms: Long) {
        val p = provider ?: return
        try {
            lm.removeUpdates(this)
            lm.requestLocationUpdates(p, ms, 0f, this, gpsThread.looper)
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        }
    }

    /**
     * Asks the GPS chip to download fresh time and satellite orbit data (A-GPS / XTRA).
     * With it the chip knows where to look for satellites, so it locks on much sooner.
     * Chips that don't support a command just ignore it.
     */
    private fun refreshAssistData() {
        for (cmd in listOf("force_time_injection", "force_xtra_injection")) {
            try { lm.sendExtraCommand(LocationManager.GPS_PROVIDER, cmd, null) } catch (_: Exception) {}
        }
    }

    private fun saveLastPosition(location: Location, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (force || now - lastPosSave > 5 * 60_000L) {
            lastPosSave = now
            app.settings.update { it.copy(lastLat = location.latitude, lastLon = location.longitude) }
        }
    }

    private fun restoreCheckpoint() {
        val json = app.settings.getString(KEY_CHECKPOINT) ?: return
        val (saved, savedAt) = TripTracker.parseCheckpoint(json) ?: return
        app.settings.putString(KEY_CHECKPOINT, null)
        if (System.currentTimeMillis() - savedAt > TripTracker.STOP_TIMEOUT_MS) {
            // The car was off for a while: that trip is finished.
            if (saved.distanceKm >= TripTracker.MIN_TRIP_KM) saveTrip(saved, savedAt)
        } else {
            TripTracker.resume(saved)
        }
    }

    private fun saveTrip(s: LiveState, endTime: Long) {
        app.settings.putString(KEY_CHECKPOINT, null)
        app.appScope.launch { TripSaver.save(app, s, endTime) }
    }

    override fun onLocationChanged(location: Location) {
        lastFixAt = SystemClock.elapsedRealtime()
        GnssMonitor.onFix(lastFixAt)
        TripTracker.idleLitresPerHour = app.settings.current.idleLitresPerHour
        TripTracker.onLocation(location, ::saveTrip)
        speedAlert?.onSpeed(TripTracker.speed.value, app.settings.current.speedLimitKmh)
        saveLastPosition(location)
    }

    override fun onProviderDisabled(provider: String) {
        TripTracker.gpsLost()
    }

    override fun onProviderEnabled(provider: String) {}

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    override fun onDestroy() {
        checkpointJob?.cancel()
        watchdogJob?.cancel()
        speedAlert?.release()
        speedAlert = null
        app.settings.putString(KEY_CHECKPOINT, TripTracker.checkpointJson())
        try { lm.removeUpdates(this) } catch (_: Exception) {}
        GnssMonitor.stop(lm)
        gpsThread.quitSafely()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, ApexApp.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_drive)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val NOTIF_ID = 42
        /** 0 = every fix the chip produces, at its own top rate. */
        private const val MIN_INTERVAL_MS = 0L
        /** No fix for this long = signal lost (three missed fixes on a 1 Hz chip). */
        private const val LOST_AFTER_MS = 3_000L
        private const val KEY_CHECKPOINT = "trip_checkpoint"
        const val ACTION_END_TRIP = "com.fortechz.apexdrive.END_TRIP"

        fun start(context: Context) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED
            ) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, TrackingService::class.java))
            } catch (_: Exception) {
                // Some systems block starting from the background; the app will start it when opened.
            }
        }

        /** Forgets the saved in-progress drive, once it has been ended and saved elsewhere. */
        fun clearCheckpoint(app: ApexApp) = app.settings.putString(KEY_CHECKPOINT, null)

        fun endTrip(context: Context) {
            val i = Intent(context, TrackingService::class.java).setAction(ACTION_END_TRIP)
            try { ContextCompat.startForegroundService(context, i) } catch (_: Exception) {}
        }
    }
}
