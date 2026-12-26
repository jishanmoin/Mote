package com.mote.app.features.weather

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mote.app.R
import com.mote.app.core.common.MoteLog
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.core.preferences.WeatherConfig
import com.mote.app.core.preferences.WeatherData
import com.mote.app.features.widgets.WidgetRefresher
import com.mote.app.features.widgets.WidgetType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class GeoResult(val name: String, val region: String, val country: String, val lat: Double, val lon: Double) {
    val label: String
        get() = listOf(name, region, country).filter { it.isNotBlank() }.joinToString(", ")
}

/**
 * Weather comes from Open-Meteo (https://open-meteo.com): no account and no API key. The network
 * is only touched when the user has switched weather on and picked a location.
 */
object WeatherRepository {
    private const val GEOCODE = "https://geocoding-api.open-meteo.com/v1/search"
    private const val FORECAST = "https://api.open-meteo.com/v1/forecast"
    private const val WORK_NAME = "mote_weather_refresh"

    private fun httpGet(url: String): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "Mote-Android/1.0")
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                MoteLog.w("Weather HTTP ${conn.responseCode}")
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun search(query: String): List<GeoResult> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        try {
            val url = "$GEOCODE?name=${URLEncoder.encode(q, "UTF-8")}&count=6&language=en&format=json"
            val body = httpGet(url) ?: return@withContext emptyList()
            val arr = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
            val out = ArrayList<GeoResult>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    GeoResult(
                        name = o.optString("name"),
                        region = o.optString("admin1"),
                        country = o.optString("country"),
                        lat = o.optDouble("latitude"),
                        lon = o.optDouble("longitude")
                    )
                )
            }
            out
        } catch (e: Exception) {
            MoteLog.w("Weather search failed", e)
            emptyList()
        }
    }

    /** Fetches current conditions for the configured location and caches them. Returns true on success. */
    suspend fun refresh(context: Context): Boolean = withContext(Dispatchers.IO) {
        val prefs = MotePrefs.get(context)
        val cfg = prefs.weatherConfig.first()
        if (!cfg.enabled || !cfg.hasLocation) return@withContext false
        try {
            val url = "$FORECAST?latitude=${cfg.lat}&longitude=${cfg.lon}" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,is_day&timezone=auto"
            val body = httpGet(url) ?: return@withContext false
            val cur = JSONObject(body).optJSONObject("current") ?: return@withContext false
            val data = WeatherData(
                tempC = cur.getDouble("temperature_2m"),
                feelsC = cur.optDouble("apparent_temperature", cur.getDouble("temperature_2m")),
                humidity = cur.optInt("relative_humidity_2m", 0),
                code = cur.optInt("weather_code", 0),
                isDay = cur.optInt("is_day", 1) == 1,
                updatedAt = System.currentTimeMillis()
            )
            prefs.setWeatherData(data)
            WidgetRefresher.refreshType(context, WidgetType.WEATHER)
            true
        } catch (e: Exception) {
            MoteLog.w("Weather refresh failed", e)
            false
        }
    }

    /** Schedules a 3-hourly refresh that only runs with a network connection. */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<WeatherWorker>(3, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    suspend fun applyConfig(context: Context, config: WeatherConfig) {
        MotePrefs.get(context).setWeatherConfig(config)
        if (config.enabled && config.hasLocation) {
            schedule(context)
        } else {
            cancel(context)
        }
    }
}

class WeatherWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WeatherRepository.refresh(applicationContext)
        return Result.success()
    }
}

object WeatherText {
    fun describe(code: Int): String = when (code) {
        0 -> "Clear sky"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog"
        51, 53, 55 -> "Drizzle"
        56, 57 -> "Freezing drizzle"
        61 -> "Light rain"
        63 -> "Rain"
        65 -> "Heavy rain"
        66, 67 -> "Freezing rain"
        71 -> "Light snow"
        73 -> "Snow"
        75 -> "Heavy snow"
        77 -> "Snow grains"
        80, 81, 82 -> "Rain showers"
        85, 86 -> "Snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Thunderstorm with hail"
        else -> "Unknown"
    }

    fun icon(code: Int): Int = when (code) {
        0, 1 -> R.drawable.ic_w_clear
        2 -> R.drawable.ic_w_partly
        3 -> R.drawable.ic_w_cloud
        45, 48 -> R.drawable.ic_w_fog
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> R.drawable.ic_w_rain
        71, 73, 75, 77, 85, 86 -> R.drawable.ic_w_snow
        95, 96, 99 -> R.drawable.ic_w_storm
        else -> R.drawable.ic_w_cloud
    }

    fun temperature(tempC: Double, fahrenheit: Boolean): String {
        val v = if (fahrenheit) tempC * 9.0 / 5.0 + 32.0 else tempC
        return "${Math.round(v)}\u00B0${if (fahrenheit) "F" else "C"}"
    }
}
