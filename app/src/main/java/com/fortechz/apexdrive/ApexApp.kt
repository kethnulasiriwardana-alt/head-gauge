package com.fortechz.apexdrive

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.fortechz.apexdrive.data.AppDatabase
import com.fortechz.apexdrive.data.PerfStore
import com.fortechz.apexdrive.data.Settings
import com.fortechz.apexdrive.logic.WeatherRepo
import com.fortechz.apexdrive.tracking.PerfTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class ApexApp : Application() {
    lateinit var db: AppDatabase
        private set
    lateinit var settings: Settings
        private set
    lateinit var perf: PerfStore
        private set
    val weather = WeatherRepo()

    /** Lives as long as the process; used for saving trips from the service. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        db = AppDatabase.build(this)
        settings = Settings(this)
        perf = PerfStore(settings)
        PerfTimer.onResult = { perf.add(it) }
        // Notification channels only exist on Android 8+.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW
            )
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "trip_logging"
    }
}
