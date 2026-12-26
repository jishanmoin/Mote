import android.content.Context
import com.mote.app.features.glass.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import javax.imageio.ImageIO

// Renders every bitmap design with the REAL design code through a Java2D stand-in for android.graphics.
// Data: a fixture built to the documented Open-Meteo schema (see WxTest.kt). Not a captured API response.
const val OFFSET = 19800
val DAY0 = LocalDate.of(2026, 12, 21).toEpochDay() * 86400 - OFFSET
val NOW_MS = (DAY0 + 14 * 3600 + 21 * 60) * 1000

fun forecast(temp: Double = 34.0, code: Int = 1, uv: Boolean = true, nullAll: Boolean = false): String {
    val root = JSONObject().put("utc_offset_seconds", OFFSET)
    val cur = JSONObject().put("time", DAY0 + 14 * 3600)
    if (!nullAll) {
        cur.put("temperature_2m", temp).put("apparent_temperature", temp + 2).put("relative_humidity_2m", 39)
            .put("weather_code", code).put("is_day", 1).put("wind_speed_10m", 11.3).put("wind_direction_10m", 315).put("precipitation", 0.0)
    } else cur.put("temperature_2m", temp)
    root.put("current", cur)
    val times = JSONArray(); val temps = JSONArray(); val codes = JSONArray(); val days = JSONArray(); val uvs = JSONArray()
    val dayCodes = intArrayOf(2, 0, 95, 2, 63, 61, 1)
    for (i in 0 until 7 * 24) {
        times.put(DAY0 + i * 3600L); val h = i % 24
        temps.put(if (nullAll) JSONObject.NULL else 20.0 + 14 * Math.sin(Math.PI * (h - 6) / 12).coerceAtLeast(0.0) - (if (h < 6) 2 else 0))
        codes.put(if (nullAll) JSONObject.NULL else dayCodes[(i / 24 + h / 8) % 7])
        days.put(if (h in 6..17) 1 else 0)
        uvs.put(if (h in 6..17) 8.0 - Math.abs(h - 12) else 0.0)
    }
    val hourly = JSONObject().put("time", times).put("temperature_2m", temps).put("weather_code", codes).put("is_day", days)
    if (uv && !nullAll) hourly.put("uv_index", uvs)
    root.put("hourly", hourly)
    val dt = JSONArray(); val dc = JSONArray(); val hi = JSONArray(); val lo = JSONArray(); val sr = JSONArray(); val ss = JSONArray()
    val his = doubleArrayOf(35.0, 30.0, 32.0, 34.0, 34.0, 35.0, 33.0)
    val los = doubleArrayOf(21.0, 21.0, 20.0, 19.0, 22.0, 24.0, 22.0)
    for (i in 0 until 7) {
        dt.put(DAY0 + i * 86400L); dc.put(if (nullAll) JSONObject.NULL else dayCodes[i]); hi.put(if (nullAll) JSONObject.NULL else his[i]); lo.put(if (nullAll) JSONObject.NULL else los[i])
        sr.put(DAY0 + i * 86400L + 6 * 3600 + 32 * 60); ss.put(DAY0 + i * 86400L + 17 * 3600 + 29 * 60)
    }
    root.put("daily", JSONObject().put("time", dt).put("weather_code", dc).put("temperature_2m_max", hi).put("temperature_2m_min", lo).put("sunrise", sr).put("sunset", ss))
    return root.toString()
}

fun view(snap: WxSnapshot?, nowMs: Long = NOW_MS, failed: Boolean = false, place: String = "Palanpur") =
    WxView(snap, nowMs, false, true, Locale.ENGLISH, ZoneId.of("Asia/Kolkata"), failed, place)

fun main(args: Array<String>) {
    val out = File(args[0]); out.mkdirs()
    val ctx = Context()
    val base = WxParser.parseForecast(forecast(), "k", "Palanpur", 24.17, 72.43, NOW_MS)
    val withAir = WxParser.mergeAir(base, """{"current":{"us_aqi":54,"uv_index":2.3}}""", NOW_MS)
    val scenarios = linkedMapOf(
        "ok" to view(withAir),
        "ok_noair" to view(base),
        "stale" to view(withAir, NOW_MS + 8 * 3600_000, failed = true),
        "none" to view(null),
        "expired" to view(withAir, NOW_MS + 30 * 3600_000),
        "nulls" to view(WxParser.parseForecast(forecast(nullAll = true), "k", "Palanpur", 24.17, 72.43, NOW_MS)),
        "night_rain" to view(WxParser.mergeAir(WxParser.parseForecast(forecast(temp = 17.2, code = 63), "k", "Palanpur", 24.17, 72.43, NOW_MS + 12 * 3600_000), """{"current":{"us_aqi":163,"uv_index":0}}""", NOW_MS + 12 * 3600_000), NOW_MS + 12 * 3600_000),
        "longname" to view(withAir, place = "Sant Pedro de la Rivera del Norte")
    )
    val dens = 2.75f
    val shapes = mapOf(
        "wide" to (960 to 450), "bar" to (960 to 205), "square" to (440 to 440), "pill" to (440 to 200)
    )
    val groups = mapOf(
        "wide" to WxDesigns.weatherWide, "bar" to WxDesigns.weatherBar, "square" to WxDesigns.weatherSquare, "pill" to WxDesigns.weatherPill
    )
    var count = 0
    for ((sname, v) in scenarios) {
        for ((g, designs) in groups) {
            val (w, h) = shapes[g]!!
            for (d in designs) {
                d as BitmapDesign
                val data = DesignData(LocalDate.of(2026, 12, 21), 0, DayOfWeek.MONDAY, Locale.ENGLISH, d.defaultColor, v)
                val bmp = GlassRender.render(ctx, w, h, dens, d.vw, d.vh) { sc -> d.draw(sc, data) }!!
                ImageIO.write(bmp.img, "png", File(out, "${sname}__${d.id}.png"))
                count++
            }
        }
    }
    // Calendar designs (earlier phase) were never looked at either: render them too.
    val cal = listOf(GlassDesigns.calendarSquare to (440 to 440), GlassDesigns.calendarWide to (960 to 450), GlassDesigns.calendarStrip to (960 to 205))
    for ((list, size) in cal) for (d in list) {
        if (d !is BitmapDesign) continue
        val data = DesignData(LocalDate.of(2026, 12, 21), 0, DayOfWeek.MONDAY, Locale.ENGLISH, d.defaultColor, null)
        val bmp = GlassRender.render(ctx, size.first, size.second, dens, d.vw, d.vh) { sc -> d.draw(sc, data) }!!
        ImageIO.write(bmp.img, "png", File(out, "cal__${d.id}.png")); count++
    }
    println("rendered $count images")
}
