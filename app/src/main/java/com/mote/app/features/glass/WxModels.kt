package com.mote.app.features.glass

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

// =================================================================================================
// Weather data for the glass weather widgets.
//
// Pure Kotlin (only org.json and java.time), so the whole file can be run on a plain JVM in tests.
// Every measurement that Open-Meteo does not supply, or supplies outside a physically sensible
// range, is kept as null and shown as "N/A" or "-". Nothing is ever estimated or invented.
// =================================================================================================

/** Where a weather widget gets its weather: the phone's location, or a place the user searched for. */
data class WxLocation(val auto: Boolean, val name: String, val lat: Double, val lon: Double) {
    val key: String get() = WxKeys.locationKey(lat, lon)
    val isValid: Boolean get() = lat in -90.0..90.0 && lon in -180.0..180.0 && !(lat == 0.0 && lon == 0.0 && name.isBlank())

    fun toJson(): JSONObject = JSONObject().put("auto", auto).put("name", name).put("lat", lat).put("lon", lon)

    companion object {
        fun fromJson(o: JSONObject?): WxLocation? {
            if (o == null || o.isNull("lat") || o.isNull("lon")) return null
            val lat = o.optDouble("lat", Double.NaN)
            val lon = o.optDouble("lon", Double.NaN)
            if (lat.isNaN() || lon.isNaN()) return null
            val loc = WxLocation(o.optBoolean("auto", false), o.optString("name", ""), lat, lon)
            return if (loc.isValid) loc else null
        }
    }
}

object WxKeys {
    /** Cache key: coordinates rounded to about one kilometre, so nearby fixes share one cache entry. */
    fun locationKey(lat: Double, lon: Double): String = String.format(Locale.ROOT, "%.2f,%.2f", lat, lon)
}

data class WxCurrent(
    val obsAt: Long?,            // seconds since epoch (when the model says the values are valid)
    val tempC: Double,
    val feelsC: Double?,
    val humidity: Int?,
    val code: Int?,
    val isDay: Boolean?,
    val windKmh: Double?,
    val windDir: Int?,
    val precipMm: Double?
)

data class WxHour(
    val t: Long,                 // seconds since epoch, start of the hour
    val tempC: Double?,
    val code: Int?,
    val precipProb: Int?,
    val isDay: Boolean?,
    val uv: Double?
)

data class WxDay(
    val epochDay: Long,          // local calendar date of the place (LocalDate.toEpochDay)
    val code: Int?,
    val hiC: Double?,
    val loC: Double?,
    val precipProb: Int?,
    val precipMm: Double?,
    val sunrise: Long?,          // seconds since epoch; null in polar day / night
    val sunset: Long?,
    val uvMax: Double?
)

data class WxSnapshot(
    val key: String,
    val place: String,
    val lat: Double,
    val lon: Double,
    val utcOffset: Int,          // seconds, the place's offset when the data was fetched
    val fetchedAt: Long,         // millis since epoch: when Mote downloaded it
    val current: WxCurrent,
    val hourly: List<WxHour>,
    val daily: List<WxDay>,
    val aqi: Int?,               // US AQI from the air-quality API, if that call succeeded
    val aqiAt: Long,             // millis since epoch when the AQI was downloaded (0 if none)
    val airUv: Double?           // UV index from the air-quality API, used only if the forecast has none
) {
    fun toJson(): String {
        val o = JSONObject()
        o.put("key", key).put("place", place).put("lat", lat).put("lon", lon)
        o.put("off", utcOffset).put("at", fetchedAt)
        val c = JSONObject()
        c.put("tempC", current.tempC)
        current.obsAt?.let { c.put("obs", it) }
        current.feelsC?.let { c.put("feels", it) }
        current.humidity?.let { c.put("hum", it) }
        current.code?.let { c.put("code", it) }
        current.isDay?.let { c.put("day", it) }
        current.windKmh?.let { c.put("wind", it) }
        current.windDir?.let { c.put("dir", it) }
        current.precipMm?.let { c.put("pr", it) }
        o.put("cur", c)
        val h = JSONArray()
        for (x in hourly) {
            val j = JSONObject().put("t", x.t)
            x.tempC?.let { j.put("c", it) }
            x.code?.let { j.put("w", it) }
            x.precipProb?.let { j.put("p", it) }
            x.isDay?.let { j.put("d", it) }
            x.uv?.let { j.put("u", it) }
            h.put(j)
        }
        o.put("h", h)
        val d = JSONArray()
        for (x in daily) {
            val j = JSONObject().put("e", x.epochDay)
            x.code?.let { j.put("w", it) }
            x.hiC?.let { j.put("hi", it) }
            x.loC?.let { j.put("lo", it) }
            x.precipProb?.let { j.put("p", it) }
            x.precipMm?.let { j.put("mm", it) }
            x.sunrise?.let { j.put("sr", it) }
            x.sunset?.let { j.put("ss", it) }
            x.uvMax?.let { j.put("u", it) }
            d.put(j)
        }
        o.put("d", d)
        aqi?.let { o.put("aqi", it) }
        o.put("aqiAt", aqiAt)
        airUv?.let { o.put("auv", it) }
        return o.toString()
    }

    companion object {
        /** Reads a cached snapshot. Returns null (and the caller treats it as "no data") if it is damaged. */
        fun fromJson(s: String?): WxSnapshot? {
            if (s.isNullOrBlank()) return null
            return try {
                val o = JSONObject(s)
                val c = o.getJSONObject("cur")
                val cur = WxCurrent(
                    obsAt = WxParser.long(c, "obs"),
                    tempC = c.getDouble("tempC"),
                    feelsC = WxParser.num(c, "feels"),
                    humidity = WxParser.num(c, "hum")?.roundToInt(),
                    code = WxParser.num(c, "code")?.roundToInt(),
                    isDay = if (c.isNull("day")) null else c.optBoolean("day"),
                    windKmh = WxParser.num(c, "wind"),
                    windDir = WxParser.num(c, "dir")?.roundToInt(),
                    precipMm = WxParser.num(c, "pr")
                )
                val hours = ArrayList<WxHour>()
                val ha = o.optJSONArray("h")
                if (ha != null) for (i in 0 until ha.length()) {
                    val j = ha.optJSONObject(i) ?: continue
                    hours.add(
                        WxHour(
                            t = j.getLong("t"),
                            tempC = WxParser.num(j, "c"),
                            code = WxParser.num(j, "w")?.roundToInt(),
                            precipProb = WxParser.num(j, "p")?.roundToInt(),
                            isDay = if (j.isNull("d")) null else j.optBoolean("d"),
                            uv = WxParser.num(j, "u")
                        )
                    )
                }
                val days = ArrayList<WxDay>()
                val da = o.optJSONArray("d")
                if (da != null) for (i in 0 until da.length()) {
                    val j = da.optJSONObject(i) ?: continue
                    days.add(
                        WxDay(
                            epochDay = j.getLong("e"),
                            code = WxParser.num(j, "w")?.roundToInt(),
                            hiC = WxParser.num(j, "hi"),
                            loC = WxParser.num(j, "lo"),
                            precipProb = WxParser.num(j, "p")?.roundToInt(),
                            precipMm = WxParser.num(j, "mm"),
                            sunrise = WxParser.long(j, "sr"),
                            sunset = WxParser.long(j, "ss"),
                            uvMax = WxParser.num(j, "u")
                        )
                    )
                }
                WxSnapshot(
                    key = o.getString("key"), place = o.optString("place", ""),
                    lat = o.getDouble("lat"), lon = o.getDouble("lon"),
                    utcOffset = o.optInt("off", 0), fetchedAt = o.getLong("at"),
                    current = cur, hourly = hours, daily = days,
                    aqi = WxParser.num(o, "aqi")?.roundToInt(),
                    aqiAt = o.optLong("aqiAt", 0L),
                    airUv = WxParser.num(o, "auv")
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Parsing the Open-Meteo responses
// -------------------------------------------------------------------------------------------------

class WxParseException(message: String) : Exception(message)

object WxParser {
    const val FORECAST_DAYS = 7
    private const val KEEP_HOURS = 72

    /** A JSON number, or null when it is missing, JSON null or not a number. */
    fun num(o: JSONObject, name: String): Double? {
        if (!o.has(name) || o.isNull(name)) return null
        val v = o.optDouble(name, Double.NaN)
        return if (v.isNaN() || v.isInfinite()) null else v
    }

    fun long(o: JSONObject, name: String): Long? {
        if (!o.has(name) || o.isNull(name)) return null
        return try { o.getLong(name) } catch (e: Exception) { null }
    }

    private fun numAt(a: JSONArray?, i: Int): Double? {
        if (a == null || i >= a.length() || a.isNull(i)) return null
        val v = a.optDouble(i, Double.NaN)
        return if (v.isNaN() || v.isInfinite()) null else v
    }

    private fun longAt(a: JSONArray?, i: Int): Long? {
        if (a == null || i >= a.length() || a.isNull(i)) return null
        return try { a.getLong(i) } catch (e: Exception) { null }
    }

    private fun range(v: Double?, lo: Double, hi: Double): Double? = v?.takeIf { it in lo..hi }
    private fun temp(v: Double?) = range(v, -90.0, 60.0)
    private fun pct(v: Double?) = range(v, 0.0, 100.0)?.roundToInt()
    private fun uvOk(v: Double?) = range(v, 0.0, 20.0)
    private fun code(v: Double?): Int? = v?.roundToInt()?.takeIf { it in 0..99 }

    /**
     * Parses the forecast response. Only a missing or implausible current temperature is fatal
     * (then there is nothing worth showing); every other missing value just becomes null.
     */
    fun parseForecast(body: String, key: String, place: String, lat: Double, lon: Double, nowMillis: Long): WxSnapshot {
        val root = try { JSONObject(body) } catch (e: Exception) { throw WxParseException("Not JSON") }
        if (root.optBoolean("error", false)) throw WxParseException("API error: " + root.optString("reason", "unknown"))
        val offset = root.optInt("utc_offset_seconds", 0).let { if (it in -18 * 3600..18 * 3600) it else 0 }
        val cur = root.optJSONObject("current") ?: throw WxParseException("No current block")
        val t = temp(num(cur, "temperature_2m")) ?: throw WxParseException("No usable current temperature")
        val current = WxCurrent(
            obsAt = long(cur, "time"),
            tempC = t,
            feelsC = temp(num(cur, "apparent_temperature")),
            humidity = pct(num(cur, "relative_humidity_2m")),
            code = code(num(cur, "weather_code")),
            isDay = num(cur, "is_day")?.let { it.roundToInt() == 1 },
            windKmh = range(num(cur, "wind_speed_10m"), 0.0, 400.0),
            windDir = range(num(cur, "wind_direction_10m"), 0.0, 360.0)?.roundToInt()?.let { it % 360 },
            precipMm = range(num(cur, "precipitation"), 0.0, 1000.0)
        )

        val nowSec = nowMillis / 1000
        val hours = ArrayList<WxHour>()
        root.optJSONObject("hourly")?.let { h ->
            val times = h.optJSONArray("time")
            val temps = h.optJSONArray("temperature_2m")
            val codes = h.optJSONArray("weather_code")
            val probs = h.optJSONArray("precipitation_probability")
            val days = h.optJSONArray("is_day")
            val uvs = h.optJSONArray("uv_index")
            if (times != null) for (i in 0 until times.length()) {
                val ts = longAt(times, i) ?: continue
                if (ts < nowSec - 3600L * 2) continue          // keep a little history only
                if (hours.size >= KEEP_HOURS) break
                hours.add(
                    WxHour(
                        t = ts,
                        tempC = temp(numAt(temps, i)),
                        code = code(numAt(codes, i)),
                        precipProb = pct(numAt(probs, i)),
                        isDay = numAt(days, i)?.let { it.roundToInt() == 1 },
                        uv = uvOk(numAt(uvs, i))
                    )
                )
            }
        }

        val daysOut = ArrayList<WxDay>()
        root.optJSONObject("daily")?.let { d ->
            val times = d.optJSONArray("time")
            val codes = d.optJSONArray("weather_code")
            val his = d.optJSONArray("temperature_2m_max")
            val los = d.optJSONArray("temperature_2m_min")
            val rises = d.optJSONArray("sunrise")
            val sets = d.optJSONArray("sunset")
            val uvm = d.optJSONArray("uv_index_max")
            val pp = d.optJSONArray("precipitation_probability_max")
            val ps = d.optJSONArray("precipitation_sum")
            if (times != null) for (i in 0 until times.length()) {
                val ts = longAt(times, i) ?: continue
                daysOut.add(
                    WxDay(
                        epochDay = Math.floorDiv(ts + offset, 86400L),
                        code = code(numAt(codes, i)),
                        hiC = temp(numAt(his, i)),
                        loC = temp(numAt(los, i)),
                        precipProb = pct(numAt(pp, i)),
                        precipMm = range(numAt(ps, i), 0.0, 2000.0),
                        sunrise = longAt(rises, i),
                        sunset = longAt(sets, i),
                        uvMax = uvOk(numAt(uvm, i))
                    )
                )
            }
        }
        return WxSnapshot(
            key = key, place = place, lat = lat, lon = lon, utcOffset = offset, fetchedAt = nowMillis,
            current = current, hourly = hours, daily = daysOut,
            aqi = null, aqiAt = 0L, airUv = null
        )
    }

    /** Adds the air-quality response (US AQI, UV). Throws if the response is unusable; the snapshot is then kept as is. */
    fun mergeAir(snap: WxSnapshot, body: String, nowMillis: Long): WxSnapshot {
        val root = try { JSONObject(body) } catch (e: Exception) { throw WxParseException("Not JSON") }
        if (root.optBoolean("error", false)) throw WxParseException("API error: " + root.optString("reason", "unknown"))
        val cur = root.optJSONObject("current") ?: throw WxParseException("No current block")
        val aqi = range(num(cur, "us_aqi"), 0.0, 500.0)?.roundToInt()
        val uv = uvOk(num(cur, "uv_index"))
        return snap.copy(aqi = aqi, aqiAt = if (aqi != null) nowMillis else 0L, airUv = uv)
    }

    /**
     * If this fetch got no AQI (not covered, or the call failed) but the previous cache had one that is
     * still recent, keep the old value together with its own timestamp, never with the new one.
     */
    fun carryAir(fresh: WxSnapshot, old: WxSnapshot?): WxSnapshot {
        if (fresh.aqi != null || old?.aqi == null) return fresh
        if (fresh.fetchedAt - old.aqiAt > WxView.AQI_MAX_AGE_MS) return fresh
        return fresh.copy(aqi = old.aqi, aqiAt = old.aqiAt)
    }
}

// -------------------------------------------------------------------------------------------------
// Text, units, scales
// -------------------------------------------------------------------------------------------------

enum class WxIcon { CLEAR_DAY, CLEAR_NIGHT, PARTLY_DAY, PARTLY_NIGHT, CLOUD, FOG, RAIN, SNOW, STORM, UNKNOWN }

class WxLevel(val name: String, val short: String, val advice: String, val index: Int)

object WxMath {

    fun cToF(c: Double): Double = c * 9.0 / 5.0 + 32.0

    /** "35°" (no unit letter) or "-" when the value is unavailable. */
    fun tempText(c: Double?, fahrenheit: Boolean): String {
        if (c == null) return "-"
        val v = if (fahrenheit) cToF(c) else c
        val r = Math.round(v)
        return (if (r == 0L) 0L else r).toString() + "\u00B0"      // never "-0°"
    }

    /** "35°C" / "95°F" or "N/A". */
    fun tempUnitText(c: Double?, fahrenheit: Boolean): String =
        if (c == null) "N/A" else tempText(c, fahrenheit) + (if (fahrenheit) "F" else "C")

    fun kmhToMph(kmh: Double) = kmh * 0.621371

    fun windText(kmh: Double?, imperial: Boolean): String {
        if (kmh == null) return "N/A"
        return if (imperial) "${Math.round(kmhToMph(kmh))} mph" else "${Math.round(kmh)} km/h"
    }

    fun precipText(mm: Double?, imperial: Boolean): String {
        if (mm == null) return "N/A"
        return if (imperial) String.format(Locale.ROOT, "%.2fin", mm * 0.0393701) else String.format(Locale.ROOT, "%.1fmm", mm)
    }

    private val POINTS = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

    /** Direction the wind blows FROM (meteorological), as an 8-point compass. */
    fun compass(deg: Int?): String? {
        if (deg == null) return null
        val d = ((deg % 360) + 360) % 360
        return POINTS[((d + 22.5) / 45.0).toInt() % 8]
    }

    fun describe(code: Int?): String? = when (code) {
        null -> null
        0 -> "Clear sky"
        1 -> "Mainly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45 -> "Fog"
        48 -> "Rime fog"
        51 -> "Light drizzle"
        53 -> "Drizzle"
        55 -> "Dense drizzle"
        56, 57 -> "Freezing drizzle"
        61 -> "Light rain"
        63 -> "Rain"
        65 -> "Heavy rain"
        66, 67 -> "Freezing rain"
        71 -> "Light snow"
        73 -> "Snow"
        75 -> "Heavy snow"
        77 -> "Snow grains"
        80 -> "Light showers"
        81 -> "Showers"
        82 -> "Heavy showers"
        85 -> "Snow showers"
        86 -> "Heavy snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Thunderstorm, hail"
        else -> null
    }

    fun icon(code: Int?, isDay: Boolean?): WxIcon {
        val day = isDay != false
        return when (code) {
            null -> WxIcon.UNKNOWN
            0, 1 -> if (day) WxIcon.CLEAR_DAY else WxIcon.CLEAR_NIGHT
            2 -> if (day) WxIcon.PARTLY_DAY else WxIcon.PARTLY_NIGHT
            3 -> WxIcon.CLOUD
            45, 48 -> WxIcon.FOG
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> WxIcon.RAIN
            71, 73, 75, 77, 85, 86 -> WxIcon.SNOW
            95, 96, 99 -> WxIcon.STORM
            else -> WxIcon.UNKNOWN
        }
    }

    // ---- UV index (WHO / WMO exposure categories, applied to the index rounded to a whole number) ----

    fun uvRounded(uv: Double): Int = Math.round(uv).toInt().coerceAtLeast(0)

    fun uvLevel(uv: Double): WxLevel {
        val i = uvRounded(uv)
        return when {
            i <= 2 -> WxLevel("Low", "Low", "No protection needed", 0)
            i <= 5 -> WxLevel("Moderate", "Moderate", "Seek shade at midday", 1)
            i <= 7 -> WxLevel("High", "High", "Protection needed", 2)
            i <= 10 -> WxLevel("Very high", "Very high", "Extra protection", 3)
            else -> WxLevel("Extreme", "Extreme", "Avoid the sun", 4)
        }
    }

    /** Where the marker sits on the colour bar: 0 (index 0) to 1 (index 12 and above). */
    fun uvFraction(uv: Double): Float = (uv / 12.0).coerceIn(0.0, 1.0).toFloat()

    // ---- US AQI (EPA categories) ----

    fun aqiLevel(aqi: Int): WxLevel = when {
        aqi <= 50 -> WxLevel("Good", "Good", "Clean air", 0)
        aqi <= 100 -> WxLevel("Moderate", "Moderate", "Acceptable air", 1)
        aqi <= 150 -> WxLevel("Unhealthy for sensitive groups", "Sensitive", "Sensitive people: take care", 2)
        aqi <= 200 -> WxLevel("Unhealthy", "Unhealthy", "Limit time outdoors", 3)
        aqi <= 300 -> WxLevel("Very unhealthy", "V. unhealthy", "Avoid outdoor activity", 4)
        else -> WxLevel("Hazardous", "Hazardous", "Stay indoors", 5)
    }

    /** Colour-bar position of an AQI value: 0 to 1 across 0..300 (anything higher sits at the end). */
    fun aqiFraction(aqi: Int): Float = (aqi / 300.0).coerceIn(0.0, 1.0).toFloat()

    // ---- Time ----

    fun clock(epochSec: Long, offsetSec: Int, use24h: Boolean): String {
        val t = Instant.ofEpochSecond(epochSec).atOffset(ZoneOffset.ofTotalSeconds(offsetSec))
        return if (use24h) t.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
        else t.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)).replace("AM", "am").replace("PM", "pm")
    }

    /** "2pm" in 12-hour mode, "14:00" in 24-hour mode. */
    fun hourLabel(epochSec: Long, offsetSec: Int, use24h: Boolean): String {
        val t = Instant.ofEpochSecond(epochSec).atOffset(ZoneOffset.ofTotalSeconds(offsetSec))
        return if (use24h) t.format(DateTimeFormatter.ofPattern("HH:00", Locale.ROOT))
        else {
            val h = t.hour
            val h12 = if (h % 12 == 0) 12 else h % 12
            "$h12${if (h < 12) "am" else "pm"}"
        }
    }
}

// -------------------------------------------------------------------------------------------------
// What a design reads: the cached snapshot, interpreted at "now"
// -------------------------------------------------------------------------------------------------

enum class WxState {
    /** Nothing cached yet. */
    NONE,
    /** Fetched recently. */
    OK,
    /** Older than [WxView.STALE_AFTER_MS]: still shown, but marked with its update time. */
    STALE,
    /** Older than [WxView.EXPIRED_AFTER_MS]: not shown at all, a current value would be misleading. */
    EXPIRED
}

class WxView(
    val snap: WxSnapshot?,
    val nowMillis: Long,
    val fahrenheit: Boolean,
    val use24h: Boolean,
    val locale: Locale,
    val zone: ZoneId,
    /** True when the last refresh attempt failed (offline, API down, bad response). */
    val lastAttemptFailed: Boolean,
    /** What the widget was configured with, shown when it differs from the snapshot (never invented). */
    val placeName: String
) {
    companion object {
        const val STALE_AFTER_MS = 6L * 3600 * 1000
        const val EXPIRED_AFTER_MS = 24L * 3600 * 1000
        const val AQI_MAX_AGE_MS = 6L * 3600 * 1000
        const val HOUR_STEP = 3
    }

    private val nowSec: Long get() = nowMillis / 1000
    private val offset: Int get() = snap?.utcOffset ?: 0

    val state: WxState
        get() {
            val s = snap ?: return WxState.NONE
            val age = nowMillis - s.fetchedAt
            return when {
                age > EXPIRED_AFTER_MS -> WxState.EXPIRED
                age > STALE_AFTER_MS -> WxState.STALE
                else -> WxState.OK
            }
        }

    /** True when values may be shown. */
    val usable: Boolean get() = state == WxState.OK || state == WxState.STALE
    val place: String get() = placeName.ifBlank { snap?.place ?: "" }
    val imperial: Boolean get() = fahrenheit

    // ---- current ----
    val tempC: Double? get() = if (usable) snap?.current?.tempC else null
    val feelsC: Double? get() = if (usable) snap?.current?.feelsC else null
    val humidity: Int? get() = if (usable) snap?.current?.humidity else null
    val code: Int? get() = if (usable) snap?.current?.code else null
    val windKmh: Double? get() = if (usable) snap?.current?.windKmh else null
    val windDir: Int? get() = if (usable) snap?.current?.windDir else null
    val precipMm: Double? get() = if (usable) snap?.current?.precipMm else null
    val condition: String? get() = WxMath.describe(code)

    /**
     * Day or night right now, from the place's own sun times when the data is recent. Once the data is
     * stale the picture must match the old condition it belongs to, so the API's own flag is used.
     */
    val isDay: Boolean?
        get() {
            if (state != WxState.OK) return snap?.current?.isDay
            val today = today()
            val rise = today?.sunrise
            val set = today?.sunset
            if (rise != null && set != null) return nowSec in rise until set
            return snap?.current?.isDay
        }

    val icon: WxIcon get() = WxMath.icon(code, isDay)

    fun temp(c: Double?) = WxMath.tempText(c, fahrenheit)
    val tempText: String get() = temp(tempC)
    val feelsText: String get() = temp(feelsC)
    val windText: String get() = WxMath.windText(windKmh, imperial)
    val windCompass: String? get() = WxMath.compass(windDir)
    val precipText: String get() = WxMath.precipText(precipMm, imperial)
    val humidityText: String get() = humidity?.let { "$it%" } ?: "N/A"

    // ---- today / forecast ----

    private fun localDate(): Long = Math.floorDiv(nowSec + offset, 86400L)

    fun today(): WxDay? = snap?.daily?.firstOrNull { it.epochDay == localDate() }
    val hiC: Double? get() = if (usable) today()?.hiC else null
    val loC: Double? get() = if (usable) today()?.loC else null

    /** The next [count] forecast slots, [HOUR_STEP] hours apart, starting with the hour we are in. */
    fun hourSlots(count: Int): List<WxHour> {
        if (!usable) return emptyList()
        val all = snap?.hourly ?: return emptyList()
        val start = all.indexOfFirst { it.t + 3600 > nowSec }
        if (start < 0) return emptyList()
        val out = ArrayList<WxHour>()
        var i = start
        while (i < all.size && out.size < count) {
            out.add(all[i]); i += HOUR_STEP
        }
        return out
    }

    /** [count] days from today + [skip] days on. Days missing from the forecast are simply not returned. */
    fun daySlots(count: Int, skip: Int): List<WxDay> {
        if (!usable) return emptyList()
        val all = snap?.daily ?: return emptyList()
        val first = localDate() + skip
        return all.filter { it.epochDay >= first }.sortedBy { it.epochDay }.take(count)
    }

    fun dayName(d: WxDay): String = LocalDate.ofEpochDay(d.epochDay).dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
    fun hourLabel(h: WxHour): String = WxMath.hourLabel(h.t, offset, use24h)
    fun clockAt(epochSec: Long): String = WxMath.clock(epochSec, offset, use24h)

    // ---- UV ----

    /** UV index of the hour we are in, else the air-quality API's current value if it is fresh; otherwise null. */
    val uv: Double?
        get() {
            if (!usable) return null
            val s = snap ?: return null
            s.hourly.firstOrNull { it.t <= nowSec && nowSec < it.t + 3600 }?.uv?.let { return it }
            if (s.airUv != null && s.aqiAt > 0 && nowMillis - s.aqiAt <= AQI_MAX_AGE_MS) return s.airUv
            return null
        }
    val uvText: String get() = uv?.let { WxMath.uvRounded(it).toString() } ?: "N/A"
    val uvLevel: WxLevel? get() = uv?.let { WxMath.uvLevel(it) }

    // ---- air quality ----

    val aqi: Int?
        get() {
            if (!usable) return null
            val s = snap ?: return null
            if (s.aqi == null || s.aqiAt <= 0 || nowMillis - s.aqiAt > AQI_MAX_AGE_MS) return null
            return s.aqi
        }
    val aqiText: String get() = aqi?.toString() ?: "N/A"
    val aqiLevel: WxLevel? get() = aqi?.let { WxMath.aqiLevel(it) }

    // ---- sun ----

    class SunEvent(val epochSec: Long, val tomorrow: Boolean)

    /** The next sunrise (today's if still ahead, otherwise tomorrow's). Null if the forecast does not have one. */
    fun nextSunrise(): SunEvent? = nextSun { it.sunrise }

    fun nextSunset(): SunEvent? = nextSun { it.sunset }

    private fun nextSun(pick: (WxDay) -> Long?): SunEvent? {
        if (!usable) return null
        val days = daySlots(2, 0)
        for ((i, d) in days.withIndex()) {
            val t = pick(d) ?: continue
            if (t > nowSec) return SunEvent(t, i > 0)
        }
        return null
    }

    // ---- freshness ----

    /** "Updated 14:05", with a weekday if it was not today. Always the time the data was downloaded, in the phone's zone. */
    val updatedText: String?
        get() {
            val s = snap ?: return null
            val t = Instant.ofEpochMilli(s.fetchedAt).atZone(zone)
            val sameDay = t.toLocalDate() == Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
            val time = WxMath.clock(s.fetchedAt / 1000, t.offset.totalSeconds, use24h)
            return if (sameDay) "Updated $time"
            else "Updated " + t.dayOfWeek.getDisplayName(TextStyle.SHORT, locale) + " " + time
        }

    /** Stamp shown on the widget: always when there is data, so the person can judge how current it is. */
    val stampText: String?
        get() {
            val u = updatedText ?: return null
            return if (lastAttemptFailed) "$u (offline?)" else u
        }

    /** Short message when the widget has no usable values, else null. */
    val emptyMessage: Pair<String, String>?
        get() = when (state) {
            WxState.NONE -> if (lastAttemptFailed) "Weather unavailable" to "Check your connection, then tap" else "No weather yet" to "Tap to load"
            WxState.EXPIRED -> "Weather out of date" to (updatedText ?: "Tap to refresh")
            else -> null
        }

    /** Local date line like "THU, MAR 17". */
    fun dateLine(): String {
        val d = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return DateTimeFormatter.ofPattern("EEE, MMM d", locale).format(d).uppercase(locale)
    }

    /** Local time at the place of the widget; the clock of the phone, not the place. */
    fun phoneClock(): String {
        val t = Instant.ofEpochMilli(nowMillis).atZone(zone)
        return WxMath.clock(nowMillis / 1000, t.offset.totalSeconds, use24h)
    }
}

/** Needed only so tests can build "floor to the hour" values without java.time noise. */
internal fun floorToHour(epochSec: Long): Long = floor(epochSec / 3600.0).toLong() * 3600
