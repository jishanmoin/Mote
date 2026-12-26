package com.mote.app.features.glass

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.mote.app.core.common.MoteLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

private val Context.weatherDataStore: DataStore<Preferences> by preferencesDataStore(name = "mote_glass_weather")

/** Cache of downloaded weather, one entry per place, plus the outcome of the last refresh attempt. */
class WxStore private constructor(private val context: Context) {
    private val store: DataStore<Preferences> get() = context.weatherDataStore

    private suspend fun prefs(): Preferences =
        store.data.catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }.first()

    private fun snapKey(k: String) = stringPreferencesKey("s_$k")
    private fun attemptKey(k: String) = stringPreferencesKey("a_$k")

    suspend fun snapshot(key: String): WxSnapshot? = WxSnapshot.fromJson(prefs()[snapKey(key)])

    /** (time of the last attempt, whether it worked), or null if never tried. */
    suspend fun lastAttempt(key: String): Pair<Long, Boolean>? {
        val s = prefs()[attemptKey(key)] ?: return null
        val parts = s.split("|")
        val t = parts.getOrNull(0)?.toLongOrNull() ?: return null
        return t to (parts.getOrNull(1) == "1")
    }

    suspend fun save(snap: WxSnapshot) {
        store.edit { it[snapKey(snap.key)] = snap.toJson() }
    }

    suspend fun recordAttempt(key: String, atMillis: Long, ok: Boolean) {
        store.edit { it[attemptKey(key)] = "$atMillis|${if (ok) 1 else 0}" }
    }

    /** Drops cache entries of places no widget uses any more. */
    suspend fun retainOnly(keys: Set<String>) {
        store.edit { p ->
            for (k in p.asMap().keys.toList()) {
                val place = k.name.removePrefix("s_").removePrefix("a_")
                if ((k.name.startsWith("s_") || k.name.startsWith("a_")) && place !in keys) p.remove(k)
            }
        }
    }

    companion object {
        @Volatile
        private var instance: WxStore? = null

        fun get(context: Context): WxStore =
            instance ?: synchronized(this) {
                instance ?: WxStore(context.applicationContext).also { instance = it }
            }
    }
}

/**
 * Downloads weather from Open-Meteo (https://open-meteo.com, no account or key) and caches it.
 * Widgets never touch the network themselves: they only read the cache.
 */
object WxRepository {
    private const val FORECAST = "https://api.open-meteo.com/v1/forecast"
    private const val AIR = "https://air-quality-api.open-meteo.com/v1/air-quality"
    private const val PERIODIC = "mote_glass_weather"
    private const val NOW = "mote_glass_weather_now"

    /** Cached data younger than this is not downloaded again unless the person asks. */
    const val FRESH_MS = 30L * 60 * 1000

    /** Even a manual refresh waits this long after the previous attempt, so repeated taps cannot hammer the API. */
    const val MIN_GAP_MS = 2L * 60 * 1000

    fun forecastUrl(lat: Double, lon: Double): String {
        fun f(v: Double) = String.format(Locale.ROOT, "%.4f", v)
        return "$FORECAST?latitude=${f(lat)}&longitude=${f(lon)}" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,wind_speed_10m,wind_direction_10m" +
            "&hourly=temperature_2m,precipitation_probability,weather_code,is_day,uv_index" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max,precipitation_sum" +
            "&wind_speed_unit=kmh&timeformat=unixtime&timezone=auto&forecast_days=${WxParser.FORECAST_DAYS}"
    }

    fun airUrl(lat: Double, lon: Double): String {
        fun f(v: Double) = String.format(Locale.ROOT, "%.4f", v)
        return "$AIR?latitude=${f(lat)}&longitude=${f(lon)}&current=us_aqi,uv_index&timezone=auto"
    }

    private fun httpGet(url: String): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "Mote-Android/1.0")
            if (conn.responseCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() }
            else {
                MoteLog.w("Open-Meteo HTTP ${conn.responseCode}")
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Downloads one place. Returns true if fresh data was stored. Never throws. */
    suspend fun refresh(context: Context, loc: WxLocation, force: Boolean): Boolean = withContext(Dispatchers.IO) {
        val store = WxStore.get(context)
        val now = System.currentTimeMillis()
        val key = loc.key
        val cached = store.snapshot(key)
        val last = store.lastAttempt(key)
        if (last != null && now - last.first < MIN_GAP_MS) return@withContext last.second
        if (!force && cached != null && now - cached.fetchedAt < FRESH_MS) return@withContext true
        try {
            val body = httpGet(forecastUrl(loc.lat, loc.lon))
            if (body == null) {
                store.recordAttempt(key, now, false)
                return@withContext false
            }
            var snap = WxParser.parseForecast(body, key, loc.name, loc.lat, loc.lon, now)
            snap = try {
                val air = httpGet(airUrl(loc.lat, loc.lon))
                if (air != null) WxParser.mergeAir(snap, air, now) else snap
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                MoteLog.w("Air quality unavailable", e)
                snap
            }
            snap = WxParser.carryAir(snap, cached)
            store.save(snap)
            store.recordAttempt(key, now, true)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            MoteLog.w("Weather refresh failed", e)
            store.recordAttempt(key, now, false)
            false
        }
    }

    /** Refreshes every place that a placed weather widget uses, then redraws those widgets. */
    suspend fun refreshAllPlaced(context: Context, force: Boolean): Boolean {
        val configs = GlassStore.get(context).allConfigs()
        val kinds = weatherWidgetIds(context)
        val places = configs.filterKeys { it in kinds }.values.mapNotNull { it.loc }.distinctBy { it.key }
        var allOk = true
        for (p in places) if (!refresh(context, p, force)) allOk = false
        WxStore.get(context).retainOnly(places.map { it.key }.toSet())
        GlassKind.updateWeather(context)
        return allOk
    }

    private fun weatherWidgetIds(context: Context): Set<Int> {
        val mgr = android.appwidget.AppWidgetManager.getInstance(context)
        val out = HashSet<Int>()
        for (k in GlassKind.values().filter { it.isWeather }) {
            mgr.getAppWidgetIds(android.content.ComponentName(context, k.receiver)).forEach { out.add(it) }
        }
        return out
    }

    /** Every 3 hours, only with a network and a not-low battery. */
    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<WxWorker>(3, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancelPeriodic(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
    }

    /** One refresh as soon as there is a network (tap on a widget, or right after configuring). */
    fun enqueueNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<WxWorker>()
            .setInputData(workDataOf(WxWorker.FORCE to true))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, request)
    }
}

class WxWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        try {
            WxRepository.refreshAllPlaced(applicationContext, inputData.getBoolean(FORCE, false))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            MoteLog.w("Weather worker failed", e)
        }
        return Result.success()
    }

    companion object {
        const val FORCE = "force"
    }
}

/**
 * One-off position fix for "My location". Needs only the approximate (coarse) location permission and
 * only runs while Mote is on screen; Mote never asks for background location. Widgets that use
 * "My location" keep the last fix until the person taps the widget or opens its settings again.
 */
object WxLocator {
    private const val FRESH_FIX_MS = 2L * 3600 * 1000
    private const val MAX_FIX_AGE_MS = 7L * 24 * 3600 * 1000

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** The device position as a named place, or null (no permission, location off, no fix, no timeout luck). */
    suspend fun locate(context: Context): WxLocation? {
        if (!hasPermission(context)) return null
        val fix = fix(context) ?: return null
        return WxLocation(true, placeName(context, fix.latitude, fix.longitude), fix.latitude, fix.longitude)
    }

    @SuppressLint("MissingPermission")
    private suspend fun fix(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val now = System.currentTimeMillis()
        var best: Location? = null
        try {
            for (p in lm.getProviders(true)) {
                val l = try { lm.getLastKnownLocation(p) } catch (e: SecurityException) { null } catch (e: IllegalArgumentException) { null }
                if (l != null && (best == null || l.time > best.time)) best = l
            }
        } catch (e: SecurityException) {
            return null
        }
        if (best != null && now - best.time < FRESH_FIX_MS) return best
        val provider = lm.getProviders(true).firstOrNull { it == LocationManager.NETWORK_PROVIDER }
            ?: lm.getProviders(true).firstOrNull { it != LocationManager.PASSIVE_PROVIDER }
        val fresh = if (provider != null) withTimeoutOrNull(10_000) { requestOnce(context, lm, provider) } else null
        return fresh ?: best?.takeIf { now - it.time < MAX_FIX_AGE_MS }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestOnce(context: Context, lm: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { cont ->
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    lm.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { l ->
                        if (cont.isActive) cont.resume(l)
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (cont.isActive) cont.resume(location)
                        }

                        @Deprecated("Required on old API levels")
                        override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
                        override fun onProviderEnabled(provider: String) {}
                        override fun onProviderDisabled(provider: String) {}
                    }
                    cont.invokeOnCancellation { lm.removeUpdates(listener) }
                    @Suppress("DEPRECATION")
                    lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                }
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }

    /** City name from the phone's own geocoder. If it has none, the place stays "Current location": no name is made up. */
    private suspend fun placeName(context: Context, lat: Double, lon: Double): String = withContext(Dispatchers.IO) {
        try {
            if (!Geocoder.isPresent()) return@withContext "Current location"
            @Suppress("DEPRECATION")
            val a = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()
            listOf(a?.locality, a?.subAdminArea, a?.adminArea).firstOrNull { !it.isNullOrBlank() } ?: "Current location"
        } catch (e: Exception) {
            "Current location"
        }
    }
}
