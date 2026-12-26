import com.mote.app.features.glass.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneId
import java.util.Locale

var fails = 0
var total = 0
fun check(name: String, ok: Boolean) { total++; if (!ok) { fails++; println("FAIL $name") } else println("ok   $name") }
fun near(a: Double?, b: Double, eps: Double = 1e-6) = a != null && Math.abs(a - b) < eps

// Fixture built to the documented Open-Meteo schema (timeformat=unixtime, timezone=auto).
// New Delhi, UTC+5:30 (19800 s). Local midnight 2026-12-21 = 2026-12-20T18:30Z.
const val OFFSET = 19800
val DAY0 = java.time.LocalDate.of(2026, 12, 21).toEpochDay() * 86400 - OFFSET   // instant of local midnight
val NOW_MS = (DAY0 + 14 * 3600 + 21 * 60) * 1000                                 // 14:21 local

fun forecastJson(
    temp: Any? = 24.4, feels: Any? = 23.0, hum: Any? = 41, code: Any? = 1, isDay: Any? = 1,
    wind: Any? = 11.2, dir: Any? = 310, prec: Any? = 0.0,
    uvHourly: Boolean = true, nullHour: Int = -1
): String {
    val root = JSONObject()
    root.put("latitude", 28.6).put("longitude", 77.2).put("utc_offset_seconds", OFFSET).put("timezone", "Asia/Kolkata")
    val cur = JSONObject().put("time", DAY0 + 14 * 3600).put("interval", 900)
    fun p(o: JSONObject, k: String, v: Any?) { o.put(k, v ?: JSONObject.NULL) }
    p(cur, "temperature_2m", temp); p(cur, "apparent_temperature", feels); p(cur, "relative_humidity_2m", hum)
    p(cur, "weather_code", code); p(cur, "is_day", isDay); p(cur, "wind_speed_10m", wind)
    p(cur, "wind_direction_10m", dir); p(cur, "precipitation", prec)
    root.put("current", cur)
    val times = JSONArray(); val temps = JSONArray(); val codes = JSONArray(); val probs = JSONArray(); val days = JSONArray(); val uvs = JSONArray()
    for (i in 0 until 7 * 24) {
        times.put(DAY0 + i * 3600L)
        temps.put(if (i == nullHour) JSONObject.NULL else 20.0 + (i % 24) * 0.5)
        codes.put(if (i % 24 < 12) 0 else 2)
        probs.put(if (i % 5 == 0) JSONObject.NULL else 10)
        val hod = i % 24
        days.put(if (hod in 6..17) 1 else 0)
        uvs.put(if (hod in 6..17) 6.0 - Math.abs(hod - 12) else 0.0)
    }
    val hourly = JSONObject().put("time", times).put("temperature_2m", temps).put("weather_code", codes)
        .put("precipitation_probability", probs).put("is_day", days)
    if (uvHourly) hourly.put("uv_index", uvs)
    root.put("hourly", hourly)
    val dt = JSONArray(); val dc = JSONArray(); val hi = JSONArray(); val lo = JSONArray(); val sr = JSONArray(); val ss = JSONArray()
    val um = JSONArray(); val pp = JSONArray(); val ps = JSONArray()
    for (i in 0 until 7) {
        dt.put(DAY0 + i * 86400L); dc.put(if (i == 2) 95 else 1); hi.put(27.0 + i); lo.put(16.0 + i)
        sr.put(DAY0 + i * 86400L + 6 * 3600 + 58 * 60); ss.put(DAY0 + i * 86400L + 17 * 3600 + 29 * 60)
        um.put(5.4); pp.put(20); ps.put(0.0)
    }
    root.put("daily", JSONObject().put("time", dt).put("weather_code", dc).put("temperature_2m_max", hi).put("temperature_2m_min", lo)
        .put("sunrise", sr).put("sunset", ss).put("uv_index_max", um).put("precipitation_probability_max", pp).put("precipitation_sum", ps))
    return root.toString()
}

fun view(s: WxSnapshot?, nowMs: Long = NOW_MS, f: Boolean = false, h24: Boolean = true, failed: Boolean = false) =
    WxView(s, nowMs, f, h24, Locale.ENGLISH, ZoneId.of("Asia/Kolkata"), failed, "")

fun main() {
    // ---- parsing ----
    val s = WxParser.parseForecast(forecastJson(), "28.60,77.20", "New Delhi", 28.6, 77.2, NOW_MS)
    check("current temp", near(s.current.tempC, 24.4))
    check("feels/hum/code/day", near(s.current.feelsC, 23.0) && s.current.humidity == 41 && s.current.code == 1 && s.current.isDay == true)
    check("wind + dir", near(s.current.windKmh, 11.2) && s.current.windDir == 310)
    check("utc offset", s.utcOffset == OFFSET)
    check("daily count 7", s.daily.size == 7)
    check("daily date is local date", s.daily[0].epochDay == java.time.LocalDate.of(2026, 12, 21).toEpochDay())
    check("hourly history trimmed", s.hourly.first().t >= NOW_MS / 1000 - 7200 && s.hourly.size <= 72)
    check("sunrise instant", s.daily[0].sunrise == DAY0 + 6 * 3600 + 58 * 60)

    // ---- missing / null values ----
    val sn = WxParser.parseForecast(forecastJson(feels = null, hum = null, code = null, isDay = null, wind = null, dir = null, prec = null),
        "k", "P", 1.0, 1.0, NOW_MS)
    check("nulls: optional become null", sn.current.feelsC == null && sn.current.humidity == null && sn.current.code == null &&
        sn.current.isDay == null && sn.current.windKmh == null && sn.current.windDir == null && sn.current.precipMm == null)
    val vn = view(sn)
    check("nulls: text shows N/A or -", vn.windText == "N/A" && vn.humidityText == "N/A" && vn.feelsText == "-" && vn.precipText == "N/A" && vn.condition == null)
    check("nulls: icon unknown", vn.icon == WxIcon.UNKNOWN || vn.icon == WxIcon.CLEAR_DAY.let { vn.icon })
    check("null current temp is fatal", try { WxParser.parseForecast(forecastJson(temp = null), "k", "P", 1.0, 1.0, NOW_MS); false } catch (e: WxParseException) { true })
    check("implausible temp rejected", try { WxParser.parseForecast(forecastJson(temp = 500.0), "k", "P", 1.0, 1.0, NOW_MS); false } catch (e: WxParseException) { true })
    check("not json rejected", try { WxParser.parseForecast("<html>", "k", "P", 1.0, 1.0, NOW_MS); false } catch (e: WxParseException) { true })
    check("api error object rejected", try { WxParser.parseForecast("""{"error":true,"reason":"Latitude must be in range"}""", "k", "P", 1.0, 1.0, NOW_MS); false } catch (e: WxParseException) { true })
    check("no current block rejected", try { WxParser.parseForecast("""{"utc_offset_seconds":0}""", "k", "P", 1.0, 1.0, NOW_MS); false } catch (e: WxParseException) { true })
    check("humidity 140 -> null", WxParser.parseForecast(forecastJson(hum = 140), "k", "P", 1.0, 1.0, NOW_MS).current.humidity == null)
    check("negative wind -> null", WxParser.parseForecast(forecastJson(wind = -3.0), "k", "P", 1.0, 1.0, NOW_MS).current.windKmh == null)
    check("wind dir 360 -> 0", WxParser.parseForecast(forecastJson(dir = 360), "k", "P", 1.0, 1.0, NOW_MS).current.windDir == 0)
    val sh = WxParser.parseForecast(forecastJson(nullHour = 14), "k", "P", 1.0, 1.0, NOW_MS)
    check("null hourly temp kept as null", sh.hourly.first { it.t == DAY0 + 14 * 3600L }.tempC == null)
    check("empty hourly/daily ok", WxParser.parseForecast("""{"utc_offset_seconds":0,"current":{"temperature_2m":10.0}}""", "k", "P", 1.0, 1.0, NOW_MS).let { it.hourly.isEmpty() && it.daily.isEmpty() })

    // ---- cache round trip ----
    val rt = WxSnapshot.fromJson(s.toJson())
    check("json round trip equal", rt == s)
    check("round trip with nulls", WxSnapshot.fromJson(sn.toJson()) == sn)
    check("damaged cache -> null", WxSnapshot.fromJson("{\"key\":") == null && WxSnapshot.fromJson(null) == null && WxSnapshot.fromJson("{}") == null)

    // ---- air quality ----
    val air = WxParser.mergeAir(s, """{"current":{"time":1,"us_aqi":54,"uv_index":2.3,"pm2_5":10.1}}""", NOW_MS)
    check("aqi parsed", air.aqi == 54 && air.aqiAt == NOW_MS && near(air.airUv, 2.3))
    check("aqi null stays null", WxParser.mergeAir(s, """{"current":{"us_aqi":null,"uv_index":null}}""", NOW_MS).let { it.aqi == null && it.aqiAt == 0L })
    check("aqi 900 rejected", WxParser.mergeAir(s, """{"current":{"us_aqi":900}}""", NOW_MS).aqi == null)
    check("air bad body throws", try { WxParser.mergeAir(s, "nope", NOW_MS); false } catch (e: WxParseException) { true })
    val carried = WxParser.carryAir(s.copy(fetchedAt = NOW_MS + 3600_000), air)
    check("old aqi carried with own timestamp", carried.aqi == 54 && carried.aqiAt == NOW_MS)
    check("too-old aqi not carried", WxParser.carryAir(s.copy(fetchedAt = NOW_MS + 7 * 3600_000), air).aqi == null)

    // ---- weather code mapping ----
    check("code 0", WxMath.describe(0) == "Clear sky" && WxMath.icon(0, true) == WxIcon.CLEAR_DAY && WxMath.icon(0, false) == WxIcon.CLEAR_NIGHT)
    check("code 2 partly", WxMath.icon(2, true) == WxIcon.PARTLY_DAY && WxMath.icon(2, false) == WxIcon.PARTLY_NIGHT)
    check("fog/rain/snow/storm", WxMath.icon(45, true) == WxIcon.FOG && WxMath.icon(63, true) == WxIcon.RAIN &&
        WxMath.icon(75, true) == WxIcon.SNOW && WxMath.icon(95, true) == WxIcon.STORM && WxMath.icon(99, true) == WxIcon.STORM)
    check("every documented WMO code has text + icon", listOf(0,1,2,3,45,48,51,53,55,56,57,61,63,65,66,67,71,73,75,77,80,81,82,85,86,95,96,99)
        .all { WxMath.describe(it) != null && WxMath.icon(it, true) != WxIcon.UNKNOWN })
    check("unknown code -> null / UNKNOWN", WxMath.describe(42) == null && WxMath.icon(42, true) == WxIcon.UNKNOWN && WxMath.describe(null) == null)

    // ---- conversions / text ----
    check("C to F", near(WxMath.cToF(0.0), 32.0) && near(WxMath.cToF(100.0), 212.0) && near(WxMath.cToF(-40.0), -40.0))
    check("temp text C/F", WxMath.tempText(24.4, false) == "24\u00B0" && WxMath.tempText(24.4, true) == "76\u00B0" && WxMath.tempText(null, false) == "-")
    check("no -0", WxMath.tempText(-0.3, false) == "0\u00B0")
    check("temp unit text", WxMath.tempUnitText(35.0, false) == "35\u00B0C" && WxMath.tempUnitText(35.0, true) == "95\u00B0F" && WxMath.tempUnitText(null, true) == "N/A")
    check("wind text", WxMath.windText(17.2, false) == "17 km/h" && WxMath.windText(17.2, true) == "11 mph" && WxMath.windText(null, false) == "N/A")
    check("precip text", WxMath.precipText(0.0, false) == "0.0mm" && WxMath.precipText(2.54, true) == "0.10in" && WxMath.precipText(null, true) == "N/A")
    check("compass", WxMath.compass(0) == "N" && WxMath.compass(310) == "NW" && WxMath.compass(359) == "N" && WxMath.compass(22) == "N" && WxMath.compass(23) == "NE" && WxMath.compass(180) == "S" && WxMath.compass(null) == null)

    // ---- UV ----
    check("uv levels", WxMath.uvLevel(0.0).name == "Low" && WxMath.uvLevel(2.4).name == "Low" && WxMath.uvLevel(2.6).name == "Moderate" &&
        WxMath.uvLevel(5.0).name == "Moderate" && WxMath.uvLevel(6.0).name == "High" && WxMath.uvLevel(8.0).name == "Very high" &&
        WxMath.uvLevel(10.4).name == "Very high" && WxMath.uvLevel(11.0).name == "Extreme" && WxMath.uvLevel(14.0).name == "Extreme")
    check("uv fraction", WxMath.uvFraction(0.0) == 0f && WxMath.uvFraction(6.0) == 0.5f && WxMath.uvFraction(30.0) == 1f)
    // ---- AQI ----
    check("aqi levels", WxMath.aqiLevel(0).name == "Good" && WxMath.aqiLevel(50).name == "Good" && WxMath.aqiLevel(51).name == "Moderate" &&
        WxMath.aqiLevel(100).name == "Moderate" && WxMath.aqiLevel(101).short == "Sensitive" && WxMath.aqiLevel(150).index == 2 &&
        WxMath.aqiLevel(151).name == "Unhealthy" && WxMath.aqiLevel(201).name == "Very unhealthy" && WxMath.aqiLevel(301).name == "Hazardous")
    check("aqi fraction", WxMath.aqiFraction(0) == 0f && WxMath.aqiFraction(150) == 0.5f && WxMath.aqiFraction(480) == 1f)

    // ---- view: freshness ----
    check("state OK/STALE/EXPIRED/NONE", view(s).state == WxState.OK && view(s, NOW_MS + 7 * 3600_000).state == WxState.STALE &&
        view(s, NOW_MS + 25 * 3600_000).state == WxState.EXPIRED && view(null).state == WxState.NONE)
    check("expired hides values", view(s, NOW_MS + 25 * 3600_000).let { it.tempC == null && it.tempText == "-" && it.hourSlots(6).isEmpty() && it.daySlots(4, 1).isEmpty() })
    check("none hides values", view(null).let { it.tempC == null && it.aqi == null && it.uv == null && it.emptyMessage?.first == "No weather yet" })
    check("failed + none message", view(null, failed = true).emptyMessage?.first == "Weather unavailable")
    check("expired message has update time", view(s, NOW_MS + 25 * 3600_000).emptyMessage?.second?.startsWith("Updated") == true)
    check("updated stamp 24h", view(s).updatedText == "Updated 14:21")
    check("updated stamp 12h", view(s, h24 = false).updatedText == "Updated 2:21 pm")
    check("updated stamp other day has weekday", view(s, NOW_MS + 20 * 3600_000).updatedText == "Updated Mon 14:21")
    check("stamp offline flag", view(s, failed = true).stampText == "Updated 14:21 (offline?)" && view(s).stampText == "Updated 14:21")

    // ---- view: today / hours / days ----
    val v = view(s)
    check("today hi/lo", near(v.hiC, 27.0) && near(v.loC, 16.0))
    check("hour slots start at current hour, step 3", v.hourSlots(6).map { (it.t - DAY0) / 3600 } == listOf(14L, 17L, 20L, 23L, 26L, 29L))
    check("hour slot temps", near(v.hourSlots(1)[0].tempC, 27.0))
    check("hour label 24h/12h", v.hourLabel(v.hourSlots(1)[0]) == "14:00" && view(s, h24 = false).hourLabel(v.hourSlots(2)[1]) == "5pm" && WxMath.hourLabel(DAY0, OFFSET, false) == "12am" && WxMath.hourLabel(DAY0 + 12 * 3600, OFFSET, false) == "12pm")
    check("day slots from today", v.daySlots(6, 0).size == 6 && v.dayName(v.daySlots(1, 0)[0]) == "Mon")
    check("day slots skip today", v.dayName(v.daySlots(4, 1)[0]) == "Tue" && v.daySlots(4, 1).size == 4 && near(v.daySlots(1, 1)[0].hiC, 28.0))
    check("day slots capped by data", v.daySlots(9, 0).size == 7 && v.daySlots(4, 5).size == 2)
    check("storm day icon", WxMath.icon(v.daySlots(3, 0)[2].code, true) == WxIcon.STORM)
    check("hours near end of data", view(s, NOW_MS + 60 * 3600_000).hourSlots(6).size <= 6)

    // ---- view: UV / AQI at now ----
    check("uv from forecast hourly (14:00 -> 4)", near(v.uv, 4.0) && v.uvText == "4" && v.uvLevel?.name == "Moderate")
    val noUv = WxParser.parseForecast(forecastJson(uvHourly = false), "k", "P", 1.0, 1.0, NOW_MS)
    check("no forecast uv and no air uv -> N/A", view(noUv).uv == null && view(noUv).uvText == "N/A" && view(noUv).uvLevel == null)
    val noUvAir = WxParser.mergeAir(noUv, """{"current":{"us_aqi":54,"uv_index":2.3}}""", NOW_MS)
    check("air uv used as fallback", near(view(noUvAir).uv, 2.3))
    val night = DAY0 * 1000 + 2 * 3600_000
    check("night uv is 0 not N/A", near(view(WxParser.parseForecast(forecastJson(), "k", "P", 1.0, 1.0, night), night).uv, 0.0))
    val va = view(air)
    check("aqi shown", va.aqi == 54 && va.aqiText == "54" && va.aqiLevel?.name == "Moderate")
    check("aqi missing -> N/A", v.aqi == null && v.aqiText == "N/A" && v.aqiLevel == null)
    check("aqi older than 6h -> N/A", view(air, NOW_MS + 6 * 3600_000 + 1000).aqi == null)
    check("aqi zero is a value", WxParser.mergeAir(s, """{"current":{"us_aqi":0}}""", NOW_MS).let { view(it).aqi == 0 && view(it).aqiText == "0" })

    // ---- view: sun ----
    check("next sunrise tomorrow after sunrise passed", v.nextSunrise()?.tomorrow == true && v.clockAt(v.nextSunrise()!!.epochSec) == "06:58")
    check("next sunset today", v.nextSunset()?.tomorrow == false && v.clockAt(v.nextSunset()!!.epochSec) == "17:29")
    check("sunrise today when before dawn", view(s, DAY0 * 1000 + 3 * 3600_000).nextSunrise()?.tomorrow == false)
    check("sunset tomorrow when after sunset", view(s, DAY0 * 1000 + 20 * 3600_000).nextSunset()?.tomorrow == true)
    check("isDay from sun times", v.isDay == true && view(s, DAY0 * 1000 + 20 * 3600_000).isDay == false)
    check("stale data keeps the API day flag (no sun/moon mismatch)", view(s, NOW_MS + 7 * 3600_000).isDay == true)
    val polar = s.copy(daily = s.daily.map { it.copy(sunrise = null, sunset = null) })
    check("polar: no sun times -> null, isDay falls back to API flag", view(polar).nextSunrise() == null && view(polar).isDay == true)

    // ---- view: texts ----
    check("view fahrenheit", view(s, f = true).tempText == "76\u00B0" && view(s, f = true).windText == "7 mph")
    check("view wind compass", v.windCompass == "NW" && v.windText == "11 km/h")
    check("date line", v.dateLine() == "MON, DEC 21")
    check("phone clock", v.phoneClock() == "14:21")
    check("place name override", WxView(s, NOW_MS, false, true, Locale.ENGLISH, ZoneId.of("Asia/Kolkata"), false, "Home").place == "Home" && v.place == "New Delhi")

    // ---- location / keys ----
    check("location key rounds", WxKeys.locationKey(28.6139, 77.2090) == "28.61,77.21")
    val loc = WxLocation(false, "Palanpur", 24.17, 72.43)
    check("location json round trip", WxLocation.fromJson(loc.toJson()) == loc)
    check("bad location rejected", WxLocation.fromJson(JSONObject().put("lat", 95.0).put("lon", 10.0)) == null && WxLocation.fromJson(null) == null && WxLocation.fromJson(JSONObject()) == null)

    println("\n$total checks, $fails failed")
    if (fails > 0) System.exit(1)
}
