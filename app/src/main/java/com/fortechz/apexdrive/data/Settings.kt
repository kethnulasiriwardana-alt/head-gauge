package com.fortechz.apexdrive.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { AUTO, DAY, NIGHT }

data class AppSettings(
    val tankCapacityL: Double = 60.0,
    val fuelPricePerL: Double = 299.0,
    /** For the range readout until two full-tank fill-ups give a real figure (Lancer 1.6, mixed driving). */
    val defaultKmPerL: Double = 12.5,
    /** Fuel burned while idling, litres per hour. */
    val idleLitresPerHour: Double = 0.8,
    val odometerKm: Double = 0.0,
    val speedLimitKmh: Int = 80,
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val businessByDefault: Boolean = false,
    val lastLat: Double = 6.9271,   // Colombo until the first GPS fix
    val lastLon: Double = 79.8612,
)

/** Small key-value settings store backed by SharedPreferences, exposed as a StateFlow. */
class Settings(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("apexdrive_settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    val current: AppSettings get() = _state.value

    @Synchronized
    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_state.value)
        save(next)
        _state.value = next
    }

    fun addOdometer(km: Double) = update { it.copy(odometerKm = it.odometerKm + km) }

    // Raw access for the in-progress trip checkpoint.
    fun putString(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }

    fun getString(key: String): String? = prefs.getString(key, null)

    private fun SharedPreferences.getDouble(key: String, def: Double): Double =
        if (contains(key)) java.lang.Double.longBitsToDouble(getLong(key, 0L)) else def

    private fun SharedPreferences.Editor.putDouble(key: String, v: Double) =
        putLong(key, java.lang.Double.doubleToRawLongBits(v))

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            tankCapacityL = prefs.getDouble("tank", d.tankCapacityL),
            fuelPricePerL = prefs.getDouble("price", d.fuelPricePerL),
            defaultKmPerL = prefs.getDouble("defKmL", d.defaultKmPerL),
            idleLitresPerHour = prefs.getDouble("idleLph", d.idleLitresPerHour),
            odometerKm = prefs.getDouble("odo", d.odometerKm),
            speedLimitKmh = prefs.getInt("limit", d.speedLimitKmh),
            themeMode = runCatching { ThemeMode.valueOf(prefs.getString("theme", d.themeMode.name)!!) }
                .getOrDefault(ThemeMode.AUTO),
            businessByDefault = prefs.getBoolean("bizDefault", d.businessByDefault),
            lastLat = prefs.getDouble("lat", d.lastLat),
            lastLon = prefs.getDouble("lon", d.lastLon),
        )
    }

    private fun save(s: AppSettings) {
        prefs.edit()
            .putDouble("tank", s.tankCapacityL)
            .putDouble("price", s.fuelPricePerL)
            .putDouble("defKmL", s.defaultKmPerL)
            .putDouble("idleLph", s.idleLitresPerHour)
            .putDouble("odo", s.odometerKm)
            .putInt("limit", s.speedLimitKmh)
            .putString("theme", s.themeMode.name)
            .putBoolean("bizDefault", s.businessByDefault)
            .putDouble("lat", s.lastLat)
            .putDouble("lon", s.lastLon)
            .apply()
    }
}
