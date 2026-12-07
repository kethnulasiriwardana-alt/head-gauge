package com.fortechz.apexdrive.logic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Outside temperature from Open-Meteo (free, no API key). Refreshes at most every 15 minutes.
 * If there's no internet the gauge simply shows "--".
 */
class WeatherRepo {
    private val _tempC = MutableStateFlow<Double?>(null)
    val tempC: StateFlow<Double?> = _tempC.asStateFlow()
    private var lastFetch = 0L

    suspend fun refresh(lat: Double, lon: Double) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (now - lastFetch < 15 * 60_000L && _tempC.value != null) return@withContext
        try {
            val url = URL(
                String.format(
                    Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=temperature_2m",
                    lat, lon
                )
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
            }
            try {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                _tempC.value = JSONObject(body).getJSONObject("current").getDouble("temperature_2m")
                lastFetch = now
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            // Offline or blocked — keep the last value.
        }
    }
}
