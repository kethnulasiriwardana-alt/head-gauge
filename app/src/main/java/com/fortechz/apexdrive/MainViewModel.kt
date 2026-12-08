package com.fortechz.apexdrive

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fortechz.apexdrive.data.AppSettings
import com.fortechz.apexdrive.data.FillUpEntity
import com.fortechz.apexdrive.data.ReminderEntity
import com.fortechz.apexdrive.tracking.GnssMonitor
import com.fortechz.apexdrive.tracking.PerfRun
import com.fortechz.apexdrive.tracking.PerfTest
import com.fortechz.apexdrive.tracking.PerfTimer
import com.fortechz.apexdrive.tracking.LiveState
import com.fortechz.apexdrive.tracking.TrackingService
import com.fortechz.apexdrive.tracking.TripSaver
import com.fortechz.apexdrive.tracking.TripTracker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ApexApp
    private val db = app.db

    val settings = app.settings.state
    val live = TripTracker.state
    /** km/h on every GPS fix, for the speedo. */
    val speed = TripTracker.speed
    val sats = GnssMonitor.state
    val tempC = app.weather.tempC
    val perf = PerfTimer.state
    val perfRuns = app.perf.runs
    val perfBests = app.perf.bests

    val trips = db.trips().all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val fills = db.fillUps().all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val reminders = db.reminders().active().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Ticks on each new minute for the clock, reminders and day/night switching. The screen
     * only shows HH:mm, so ticking every second just made the whole screen redraw for nothing.
     */
    val clock = flow {
        while (true) {
            val now = System.currentTimeMillis()
            emit(now)
            delay(60_000 - now % 60_000)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, System.currentTimeMillis())

    init {
        viewModelScope.launch {
            while (true) {
                val s = settings.value
                app.weather.refresh(s.lastLat, s.lastLon)
                delay(60_000)
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) = app.settings.update(transform)

    /**
     * A fill-up closes the current "trip" (everything since the last fill-up) and starts the next.
     * A drive in progress is ended and saved first, so a short stop at the pump doesn't make one
     * drive straddle two tanks: the km before the pump count toward the tank just used.
     */
    fun addFill(odometerKm: Double, litres: Double, price: Double, full: Boolean) = viewModelScope.launch {
        var ended: Pair<LiveState, Long>? = null
        TripTracker.forceEnd { s, end -> ended = s to end }
        ended?.let { (s, end) ->
            TrackingService.clearCheckpoint(app)
            TripSaver.save(app, s, end)
        }
        db.fillUps().insert(FillUpEntity(time = System.currentTimeMillis(), odometerKm = odometerKm,
            litres = litres, pricePerL = price, fullTank = full))
        // The pump receipt is the truth: sync the app odometer and fuel price to it.
        app.settings.update { it.copy(odometerKm = odometerKm, fuelPricePerL = price) }
    }

    fun deleteFill(f: FillUpEntity) = viewModelScope.launch { db.fillUps().delete(f) }

    fun addReminder(r: ReminderEntity) = viewModelScope.launch { db.reminders().insert(r) }

    fun deleteReminder(r: ReminderEntity) = viewModelScope.launch { db.reminders().delete(r) }

    /** Marks it done; if it repeats, the next one is scheduled from today / the current odometer. */
    fun completeReminder(r: ReminderEntity, odometerKm: Double) = viewModelScope.launch {
        if (r.intervalKm == null && r.intervalDays == null) {
            db.reminders().update(r.copy(done = true))
        } else {
            db.reminders().update(
                r.copy(
                    dueKm = r.intervalKm?.let { odometerKm + it } ?: r.dueKm,
                    dueDate = r.intervalDays?.let { System.currentTimeMillis() + it * 86_400_000L } ?: r.dueDate,
                )
            )
        }
    }

    fun selectPerf(t: PerfTest) = PerfTimer.select(t)
    fun armPerf() {
        TrackingService.start(app)   // in case GPS logging isn't running yet
        PerfTimer.arm()
    }
    fun cancelPerf() = PerfTimer.cancel()
    fun deletePerfRun(r: PerfRun) = app.perf.delete(r)
}
