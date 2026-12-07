package com.fortechz.apexdrive

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.fortechz.apexdrive.data.AppDatabase
import com.fortechz.apexdrive.data.Settings
import com.fortechz.apexdrive.logic.WeatherRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class ApexApp : Application() {
    lateinit var db: AppDatabase
        private set
    lateinit var settings: Settings
        private set
    val weather = WeatherRepo()

    /** Lives as long as the process; used for saving trips from the service. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        db = AppDatabase.build(this)
        settings = Settings(this)
        val channel = NotificationChannel(
            CHANNEL_ID, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "trip_logging"
    }
}
