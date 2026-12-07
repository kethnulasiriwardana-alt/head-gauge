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
import android.os.IBinder
import android.os.Looper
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
 * Runs in the background, reads GPS once a second and feeds [TripTracker].
 * Uses the plain Android LocationManager (not Google Play Services), because many
 * head units ship without Play Services.
 */
class TrackingService : Service(), LocationListener {

    private lateinit var app: ApexApp
    private lateinit var lm: LocationManager
    private var checkpointJob: Job? = null
    private var lastPosSave = 0L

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

        restoreCheckpoint()
        startLocationUpdates()

        // Save the in-progress trip every 30 s so a sudden power-off at ACC doesn't lose it.
        checkpointJob = app.appScope.launch {
            while (isActive) {
                delay(30_000)
                app.settings.putString(KEY_CHECKPOINT, TripTracker.checkpointJson())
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
            val provider = when {
                lm.allProviders.contains(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                else -> LocationManager.NETWORK_PROVIDER
            }
            lm.requestLocationUpdates(provider, 1000L, 0f, this, Looper.getMainLooper())
        } catch (e: SecurityException) {
            stopSelf()
        } catch (e: IllegalArgumentException) {
            stopSelf()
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
        TripTracker.onLocation(location, ::saveTrip)
        val now = System.currentTimeMillis()
        if (now - lastPosSave > 5 * 60_000L) {
            lastPosSave = now
            app.settings.update { it.copy(lastLat = location.latitude, lastLon = location.longitude) }
        }
    }

    override fun onProviderDisabled(provider: String) {
        TripTracker.gpsLost()
    }

    override fun onProviderEnabled(provider: String) {}

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    override fun onDestroy() {
        checkpointJob?.cancel()
        app.settings.putString(KEY_CHECKPOINT, TripTracker.checkpointJson())
        try { lm.removeUpdates(this) } catch (_: Exception) {}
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

        fun endTrip(context: Context) {
            val i = Intent(context, TrackingService::class.java).setAction(ACTION_END_TRIP)
            try { ContextCompat.startForegroundService(context, i) } catch (_: Exception) {}
        }
    }
}
