package com.mote.app.features.glass

import android.graphics.Paint
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

// =================================================================================================
// The eighteen weather designs. Every one reads only a WxView (cached, real Open-Meteo data).
// A value that is not available is drawn as "N/A" or "-"; a design never fills in a stand-in.
// =================================================================================================

private val CHIP = 0xFF141418.toInt()
private val DIM = 0x99FFFFFF.toInt()
private val FAINT = 0x80FFFFFF.toInt()

private fun String.titleCase(): String =
    split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase(Locale.ROOT) } }

private fun String.fitPlace(): String = if (isBlank()) "Unknown place" else this

/** "Updated 14:05" in small dim type; always drawn except where a design says otherwise. */
private fun Scene.stamp(v: WxView, x: Float, y: Float, size: Float, align: Paint.Align, maxWidth: Float) {
    val t = v.stampText ?: return
    text(t, x, y, size, FAINT, fonts.regular, align, maxWidth)
}

/** For the compact pills: only when the data is old or the last refresh failed. */
private fun Scene.stampIfOld(v: WxView, x: Float, y: Float, size: Float, align: Paint.Align, maxWidth: Float) {
    if (v.state == WxState.STALE || v.lastAttemptFailed) stamp(v, x, y, size, align, maxWidth)
}

/** What every design shows when there is nothing trustworthy to show. */
private fun Scene.emptyState(v: WxView?, vw: Float, vh: Float, accent: Int) {
    val msg = v?.emptyMessage ?: ("No weather yet" to "Tap to load")
    val cx = vw / 2f
    val big = vh >= 150f
    weatherIcon(WxIcon.UNKNOWN, cx, vh * (if (big) 0.30f else 0.34f), vh * (if (big) 0.26f else 0.34f), accent)
    text(msg.first, cx, vh * (if (big) 0.62f else 0.66f), vh * (if (big) 0.095f else 0.17f), GlassColors.WHITE, fonts.semibold, Paint.Align.CENTER, vw * 0.9f)
    text(msg.second, cx, vh * (if (big) 0.76f else 0.86f), vh * (if (big) 0.072f else 0.13f), DIM, fonts.regular, Paint.Align.CENTER, vw * 0.9f)
}

private fun wxDesign(
    id: String, title: String, note: String?, vw: Float, vh: Float,
    overlay: TimeOverlay? = null,
    body: Scene.(WxView, DesignData) -> Unit
) = BitmapDesign(id, title, note, GlassColors.LIME, vw, vh, overlay = overlay) { sc, d ->
    val v = d.wx
    if (v == null || !v.usable) sc.emptyState(v, vw, vh, d.accent) else sc.body(v, d)
}

/** Clear-sky symbol used by the bar design: lime disc with eight rays. */
private fun Scene.raySun(cx: Float, cy: Float, size: Float, color: Int) {
    disc(cx, cy, size * 0.26f, color)
    for (i in 0 until 8) {
        val a = Math.PI / 4 * i
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        line(cx + c * size * 0.37f, cy + s * size * 0.37f, cx + c * size * 0.5f, cy + s * size * 0.5f, size * 0.07f, color)
    }
}

private fun Scene.scaleBar(l: Float, t: Float, r: Float, b: Float, fraction: Float?) {
    gradientBar(l, t, r, b, WxColors.SCALE)
    if (fraction != null) {
        val x = l + (r - l) * fraction
        line(x, t - 5f, x, b + 5f, 3.2f, GlassColors.WHITE)
    }
}

private fun Scene.fillBar(l: Float, t: Float, r: Float, b: Float, fraction: Float?, accent: Int) {
    roundRect(l, t, r, b, (b - t) / 2f, WxColors.TRACK)
    if (fraction != null && fraction > 0f) {
        roundRect(l, t, l + maxOf(b - t, (r - l) * fraction), b, (b - t) / 2f, accent)
    }
}

/** Header shared by the three forecast designs: picture and temperature left, place and condition right. */
private fun Scene.forecastHeader(v: WxView, d: DesignData) {
    weatherIcon(v.icon, 62f, 54f, 56f, d.accent)
    text(if (v.tempC == null) "N/A" else WxMath.tempUnitText(v.tempC, v.fahrenheit), 104f, 70f, 46f, GlassColors.WHITE, fonts.semibold, Paint.Align.LEFT, 150f)
    text(v.place.fitPlace().uppercase(v.locale), 426f, 52f, 28f, d.accent, fonts.bold, Paint.Align.RIGHT, 190f)
    text(v.condition?.titleCase() ?: "Conditions N/A", 426f, 78f, 19f, GlassColors.WHITE, fonts.medium, Paint.Align.RIGHT, 190f)
}

object WxDesigns {

    // ---------------------------------------------------------------------------------------
    // Bar (4 x 1)
    // ---------------------------------------------------------------------------------------

    private val bar = wxDesign("wx_bar", "Weather bar", "Temperature, condition, today's low and high.", 420f, 90f) { v, d ->
        disc(52f, 45f, 35f, d.accent)
        text(v.tempText, 52f, 55f, 29f, GlassColors.INK, fonts.bold, Paint.Align.CENTER, 56f)
        // Reference proportions: uppercase regular title, smaller dim low/high line, no "Updated" line.
        text((v.condition ?: "Conditions N/A").uppercase(), 104f, 44f, 18f, GlassColors.WHITE, fonts.system, Paint.Align.LEFT, 210f)
        text("L:${v.temp(v.loC)} H:${v.temp(v.hiC)}", 104f, 65f, 14f, GlassColors.DIM_WHITE, fonts.system, Paint.Align.LEFT, 210f)
        if (v.icon == WxIcon.CLEAR_DAY) raySun(366f, 45f, 50f, d.accent) else weatherIcon(v.icon, 366f, 45f, 50f, d.accent)
    }

    val weatherBar: List<GlassDesign> = listOf(bar)

    // ---------------------------------------------------------------------------------------
    // Wide (4 x 2)
    // ---------------------------------------------------------------------------------------

    private val forecast6 = wxDesign(
        "wx_forecast6", "Forecast 6", "Temperature, humidity, wind, air quality, UV, place, date and time.", 440f, 220f,
        overlay = TimeOverlay(426f, 187f, 15f)
    ) { v, d ->
        glassTile(14f, 14f, 300f, 118f, 20f)
        weatherIcon(v.icon, 70f, 66f, 52f, d.accent)
        text(v.tempText, 104f, 82f, 50f, GlassColors.WHITE, fonts.semibold, Paint.Align.LEFT, 180f)
        roundRect(312f, 14f, 426f, 62f, 14f, CHIP)
        drop(334f, 40f, 6f, d.accent)
        text(v.humidityText, 352f, 46f, 19f, GlassColors.WHITE, fonts.semibold, Paint.Align.LEFT, 68f)
        roundRect(312f, 70f, 426f, 118f, 14f, CHIP)
        disc(334f, 94f, 6.5f, d.accent)
        text(v.windText, 352f, 100f, 17f, GlassColors.WHITE, fonts.semibold, Paint.Align.LEFT, 70f)
        roundRect(14f, 126f, 214f, 172f, 14f, CHIP)
        windGlyph(46f, 149f, 28f, d.accent)
        text("${v.aqiText} AQI", 72f, 148f, 17f, GlassColors.WHITE, fonts.bold, Paint.Align.LEFT, 134f)
        text((v.aqiLevel?.short ?: "Not reported").uppercase(v.locale), 72f, 165f, 11.5f, DIM, fonts.regular, Paint.Align.LEFT, 134f)
        roundRect(226f, 126f, 426f, 172f, 14f, CHIP)
        faceGlyph(258f, 149f, 14f, v.uvLevel?.index ?: 0, d.accent)
        text("${v.uvText} UV", 284f, 148f, 17f, GlassColors.WHITE, fonts.bold, Paint.Align.LEFT, 134f)
        text(v.uvLevel?.name ?: "Not reported", 284f, 165f, 11.5f, DIM, fonts.regular, Paint.Align.LEFT, 134f)
        text(v.place.fitPlace().uppercase(v.locale), 20f, 199f, 15f, d.accent, fonts.bold, Paint.Align.LEFT, 140f)
        text(v.dateLine(), 220f, 199f, 15f, GlassColors.WHITE, fonts.semibold, Paint.Align.CENTER, 130f)
        stamp(v, 20f, 214f, 9f, Paint.Align.LEFT, 200f)
    }

    private val forecast2 = wxDesign("wx_forecast2", "Forecast 2 (4 days)", "Today, then the next four days with high and low.", 440f, 228f) { v, d ->
        forecastHeader(v, d)
        val days = v.daySlots(4, 1)
        for (i in 0 until 4) {
            val l = 14f + i * 108f
            glassTile(l, 104f, l + 100f, 206f, 16f)
            val day = days.getOrNull(i) ?: continue
            val cx = l + 50f
            text(v.dayName(day), cx, 130f, 17f, GlassColors.WHITE, fonts.semibold, Paint.Align.CENTER, 84f)
            weatherIcon(WxMath.icon(day.code, true), cx, 160f, 40f, d.accent)
            hiLoRow(cx, 193f, 13.5f, v.temp(day.hiC), v.temp(day.loC), GlassColors.WHITE, fonts.medium, 88f)
        }
        stamp(v, 220f, 222f, 9f, Paint.Align.CENTER, 300f)
    }

    private val forecast3 = wxDesign("wx_forecast3", "Forecast 3 (hourly)", "Six forecast hours, three hours apart.", 440f, 228f) { v, d ->
        forecastHeader(v, d)
        glassTile(14f, 104f, 426f, 210f, 18f)
        val hours = v.hourSlots(6)
        val pitch = 388f / 6f
        for ((i, h) in hours.withIndex()) {
            val cx = 26f + pitch * (i + 0.5f)
            text(v.hourLabel(h), cx, 130f, 15f, GlassColors.WHITE, fonts.semibold, Paint.Align.CENTER, pitch - 6f)
            weatherIcon(WxMath.icon(h.code, h.isDay), cx, 158f, 36f, d.accent)
            text(v.temp(h.tempC), cx, 197f, 18f, GlassColors.WHITE, fonts.bold, Paint.Align.CENTER, pitch - 6f)
        }
        stamp(v, 220f, 223f, 9f, Paint.Align.CENTER, 300f)
    }

    private val forecast4 = wxDesign("wx_forecast4", "Forecast 4 (6 days)", "Today and the next five days with high and low.", 440f, 228f) { v, d ->
        forecastHeader(v, d)
        glassTile(14f, 100f, 426f, 210f, 18f)
        val days = v.daySlots(6, 0)
        val pitch = 388f / 6f
        for ((i, day) in days.withIndex()) {
            val cx = 26f + pitch * (i + 0.5f)
            text(v.dayName(day), cx, 124f, 15.5f, GlassColors.WHITE, fonts.semibold, Paint.Align.CENTER, pitch - 6f)
            weatherIcon(WxMath.icon(day.code, true), cx, 148f, 32f, d.accent)
            arrowText(cx, 177f, 14.5f, true, v.temp(day.hiC), GlassColors.WHITE, fonts.medium, pitch - 4f)
            arrowText(cx, 197f, 14.5f, false, v.temp(day.loC), GlassColors.WHITE, fonts.medium, pitch - 4f)
        }
        stamp(v, 220f, 223f, 9f, Paint.Align.CENTER, 300f)
    }

    private val weather3 = wxDesign("wx_weather3", "Weather 3", "Big picture with feels-like, humidity, rain and wind.", 440f, 220f) { v, d ->
        glassTile(16f, 16f, 166f, 204f, 22f)
        weatherIcon(v.icon, 91f, 110f, 112f, d.accent)
        text(v.place.fitPlace().uppercase(v.locale), 182f, 62f, 30f, d.accent, fonts.bold, Paint.Align.LEFT, 244f)
        text(v.tempText, 182f, 120f, 64f, GlassColors.WHITE, fonts.regular, Paint.Align.LEFT, 130f)
        val cond = (v.condition ?: "Conditions N/A").uppercase(v.locale)
        val l1 = if (v.feelsC != null) "$cond \u00B7 FEELS ${v.feelsText}" else cond
        text(l1, 182f, 150f, 16f, GlassColors.WHITE, fonts.semibold, Paint.Align.LEFT, 244f)
        val dir = v.windCompass?.let { " $it" } ?: ""
        text("${v.humidityText} HUM \u00B7 ${v.precipText} \u00B7 ${v.windText.uppercase(v.locale)}$dir", 182f, 176f, 15f, GlassColors.WHITE, fonts.medium, Paint.Align.LEFT, 244f)
        stamp(v, 182f, 205f, 9f, Paint.Align.LEFT, 244f)
    }

    val weatherWide: List<GlassDesign> = listOf(forecast6, forecast2, forecast3, forecast4, weather3)

    // ---------------------------------------------------------------------------------------
    // Square (2 x 2)
    // ---------------------------------------------------------------------------------------

    private fun scaleCard(
        id: String, title: String, label: String,
        value: (WxView) -> String, level: (WxView) -> WxLevel?, fraction: (WxView) -> Float?,
        useShortName: Boolean
    ) = wxDesign(id, title, "$label with a colour scale.", 200f, 200f) { v, d ->
        text(label, 20f, 36f, 11.5f, GlassColors.WHITE, fonts.semibold, Paint.Align.LEFT, 80f)
        text(v.place.fitPlace(), 180f, 36f, 13f, GlassColors.WHITE, fonts.semibold, Paint.Align.RIGHT, 90f)
        val lv = level(v)
        text(value(v), 20f, 108f, if (lv == null) 38f else 54f, GlassColors.WHITE, fonts.bold, Paint.Align.LEFT, 160f)
        if (lv != null) {
            text(if (useShortName) lv.short else lv.name, 20f, 134f, 24f, d.accent, fonts.semibold, Paint.Align.LEFT, 160f)
            text(lv.advice, 20f, 155f, 14.5f, DIM, fonts.regular, Paint.Align.LEFT, 160f)
            scaleBar(20f, 168f, 180f, 175f, fraction(v))
        } else {
            text("Not reported here", 20f, 134f, 16f, DIM, fonts.regular, Paint.Align.LEFT, 160f)
        }
        stamp(v, 100f, 193f, 9f, Paint.Align.CENTER, 170f)
    }

    private val uv3 = scaleCard("wx_uv3", "UV index 3", "UV INDEX", { it.uvText }, { it.uvLevel }, { v -> v.uv?.let { WxMath.uvFraction(it) } }, false)
    private val aq3 = scaleCard("wx_aq3", "Air quality 3", "AIR QUALITY", { it.aqiText }, { it.aqiLevel }, { v -> v.aqi?.let { WxMath.aqiFraction(it) } }, true)

    private val weather5 = wxDesign("wx_weather5", "Weather 5", "Picture, big temperature, place and condition.", 200f, 200f) { v, d ->
        weatherIcon(v.icon, 150f, 50f, 58f, d.accent)
        text(v.tempText, 20f, 128f, 62f, d.accent, fonts.bold, Paint.Align.LEFT, 160f)
        text(v.place.fitPlace(), 20f, 156f, 28f, GlassColors.WHITE, fonts.bold, Paint.Align.LEFT, 160f)
        text(v.condition?.titleCase() ?: "Conditions N/A", 20f, 178f, 17f, GlassColors.WHITE, fonts.medium, Paint.Align.LEFT, 160f)
        stamp(v, 20f, 32f, 9f, Paint.Align.LEFT, 110f)
    }

    private val weather1 = wxDesign(
        "wx_weather1", "Weather 1", "Temperature with a bar showing where it sits between today's low and high.", 200f, 200f
    ) { v, d ->
        weatherIcon(v.icon, 100f, 48f, 62f, d.accent)
        text(v.tempText, 100f, 118f, 56f, GlassColors.WHITE, fonts.bold, Paint.Align.CENTER, 150f)
        text("in ${v.place.fitPlace()}", 100f, 146f, 23f, GlassColors.WHITE, fonts.regular, Paint.Align.CENTER, 160f)
        val hi = v.hiC
        val lo = v.loC
        val t = v.tempC
        if (hi != null && lo != null && t != null && hi > lo) {
            fillBar(24f, 158f, 176f, 170f, ((t - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f), d.accent)
            text(v.temp(lo), 24f, 187f, 12f, DIM, fonts.regular, Paint.Align.LEFT, 50f)
            text(v.temp(hi), 176f, 187f, 12f, DIM, fonts.regular, Paint.Align.RIGHT, 50f)
            stamp(v, 100f, 187f, 8.5f, Paint.Align.CENTER, 70f)
        } else {
            stamp(v, 100f, 190f, 9f, Paint.Align.CENTER, 170f)
        }
    }

    private val list = wxDesign("wx_list", "City and 4-day list", "Place, temperature, today's high and low, and the next four days.", 200f, 200f) { v, d ->
        text(v.place.fitPlace(), 20f, 34f, 21f, GlassColors.WHITE, fonts.semibold, Paint.Align.LEFT, 100f)
        text(v.tempText, 20f, 84f, 48f, GlassColors.WHITE, fonts.medium, Paint.Align.LEFT, 100f)
        text("H:${v.temp(v.hiC)}", 182f, 60f, 15f, GlassColors.WHITE, fonts.regular, Paint.Align.RIGHT, 70f)
        text("L:${v.temp(v.loC)}", 182f, 80f, 15f, DIM, fonts.regular, Paint.Align.RIGHT, 70f)
        stamp(v, 182f, 30f, 8f, Paint.Align.RIGHT, 70f)
        val days = v.daySlots(4, 1)
        for ((i, day) in days.withIndex()) {
            val y = 113f + i * 24f
            text(v.dayName(day), 20f, y, 14.5f, GlassColors.WHITE, fonts.regular, Paint.Align.LEFT, 50f)
            weatherIcon(WxMath.icon(day.code, true), 96f, y - 5f, 21f, d.accent)
            text("${v.temp(day.hiC)} ${v.temp(day.loC)}", 182f, y, 14.5f, GlassColors.WHITE, fonts.regular, Paint.Align.RIGHT, 72f)
        }
    }

    private val bigSun = wxDesign("wx_big_icon", "Big picture", "A large picture of the current conditions.", 200f, 200f) { v, d ->
        ring(100f, 100f, 90f, 1.4f, 0x66FFFFFF)
        weatherIcon(v.icon, 100f, 100f, 108f, d.accent)
        stamp(v, 100f, 176f, 9f, Paint.Align.CENTER, 110f)
    }

    private fun glyphCard(
        id: String, title: String, unit: String,
        value: (WxView) -> String, level: (WxView) -> WxLevel?, fillOf: (WxView) -> Float?,
        glyph: Scene.(WxView, Float, Float, Float, Int) -> Unit
    ) = wxDesign(id, title, "$unit with a progress bar.", 200f, 200f) { v, d ->
        glyph(v, 100f, 46f, 50f, d.accent)
        val n = value(v)
        text(if (n == "N/A") "N/A" else "$n $unit", 100f, 106f, 38f, GlassColors.WHITE, fonts.bold, Paint.Align.CENTER, 150f)
        text(level(v)?.short ?: "Not reported", 100f, 130f, 20f, GlassColors.WHITE, fonts.medium, Paint.Align.CENTER, 150f)
        text("in ${v.place.fitPlace()}", 100f, 152f, 19f, GlassColors.WHITE, fonts.regular, Paint.Align.CENTER, 150f)
        fillBar(22f, 161f, 178f, 169f, fillOf(v), d.accent)
        stamp(v, 100f, 189f, 9f, Paint.Align.CENTER, 170f)
    }

    private val aq2 = glyphCard("wx_aq2", "Air quality 2", "AQI", { it.aqiText }, { it.aqiLevel }, { v -> v.aqi?.let { WxMath.aqiFraction(it) } }) { _, cx, cy, size, c -> windGlyph(cx, cy, size, c) }
    private val uv2 = glyphCard("wx_uv2", "UV 2", "UV", { it.uvText }, { it.uvLevel }, { v -> v.uv?.let { WxMath.uvFraction(it) } }) { v, cx, cy, size, c -> faceGlyph(cx, cy, size * 0.5f, v.uvLevel?.index ?: 0, c) }

    val weatherSquare: List<GlassDesign> = listOf(uv3, aq3, weather5, weather1, list, bigSun, aq2, uv2)

    // ---------------------------------------------------------------------------------------
    // Pill (2 x 1)
    // ---------------------------------------------------------------------------------------

    private fun pill(
        id: String, title: String, unit: String,
        value: (WxView) -> String, level: (WxView) -> WxLevel?, fillOf: (WxView) -> Float?,
        glyph: Scene.(WxView, Float, Float, Float, Int) -> Unit
    ) = wxDesign(id, title, "$unit with a progress bar. Shows its update time only once the data is old.", 220f, 100f) { v, d ->
        val n = value(v)
        text(if (n == "N/A") "N/A" else "$n $unit", 18f, 46f, 31f, GlassColors.WHITE, fonts.bold, Paint.Align.LEFT, 130f)
        text(level(v)?.short ?: "Not reported", 18f, 66f, 16f, GlassColors.WHITE, fonts.medium, Paint.Align.LEFT, 130f)
        glyph(v, 184f, 36f, 34f, d.accent)
        fillBar(18f, 76f, 202f, 82f, fillOf(v), d.accent)
        stampIfOld(v, 202f, 96f, 9f, Paint.Align.RIGHT, 184f)
    }

    private val aqPill = pill("wx_aq_pill", "Air quality (compact)", "AQI", { it.aqiText }, { it.aqiLevel }, { v -> v.aqi?.let { WxMath.aqiFraction(it) } }) { _, cx, cy, size, c -> windGlyph(cx, cy, size, c) }
    private val uvPill = pill("wx_uv_pill", "UV index (compact)", "UV", { it.uvText }, { it.uvLevel }, { v -> v.uv?.let { WxMath.uvFraction(it) } }) { v, cx, cy, size, c -> faceGlyph(cx, cy, size * 0.5f, v.uvLevel?.index ?: 0, c) }

    private fun sunPill(id: String, title: String, rising: Boolean) =
        wxDesign(id, title, "Next ${if (rising) "sunrise" else "sunset"} at the place. Shows its update time only once the data is old.", 220f, 100f) { v, d ->
            val ev = if (rising) v.nextSunrise() else v.nextSunset()
            val name = if (rising) "Sunrise" else "Sunset"
            val head = if (ev?.tomorrow == true) "$name tomorrow in ${v.place.fitPlace()}" else "$name in ${v.place.fitPlace()}"
            text(head, 16f, 34f, 17f, GlassColors.WHITE, fonts.medium, Paint.Align.LEFT, 188f)
            text(if (ev == null) "N/A" else v.clockAt(ev.epochSec), 16f, 76f, 40f, GlassColors.WHITE, fonts.bold, Paint.Align.LEFT, 140f)
            sunEventGlyph(184f, 62f, 40f, rising, d.accent)
            line(16f, 90f, 204f, 90f, 3f, d.accent)
            stampIfOld(v, 204f, 99f, 8.5f, Paint.Align.RIGHT, 170f)
        }

    private val sunrise = sunPill("wx_sunrise", "Sunrise", true)
    private val sunset = sunPill("wx_sunset", "Sunset", false)

    val weatherPill: List<GlassDesign> = listOf(aqPill, uvPill, sunrise, sunset)
}
