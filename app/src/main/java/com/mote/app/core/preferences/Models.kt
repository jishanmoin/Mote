package com.mote.app.core.preferences

import org.json.JSONArray
import org.json.JSONObject

inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: default

private fun parseObject(s: String?): JSONObject? {
    if (s.isNullOrBlank()) return null
    return try {
        JSONObject(s)
    } catch (e: Exception) {
        null
    }
}

// ------------------------------------------------------------------------------------------
// Theme
// ------------------------------------------------------------------------------------------

enum class ThemeStyle(val label: String, val blurb: String) {
    NOTHING("Nothing", "Monochrome, dot-matrix type, stark black and white."),
    GLASS("Liquid Glass", "Translucent cards, soft gradients and glassy depth."),
    MATERIAL_YOU("Material You", "Dynamic Android colors with rounded Material cards.")
}

enum class AppearanceMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class UiSettings(
    val style: ThemeStyle = ThemeStyle.NOTHING,
    val appearance: AppearanceMode = AppearanceMode.SYSTEM,
    val reduceMotion: Boolean = false
)

// ------------------------------------------------------------------------------------------
// Wallpaper
// ------------------------------------------------------------------------------------------

enum class WallpaperKind(val label: String) {
    IMAGE("Image"),
    GIF("Animated GIF"),
    VIDEO("Video"),
    EXPERIMENT("Experiment")
}

enum class ApplyTarget(val label: String) {
    HOME("Home"),
    LOCK("Lock"),
    BOTH("Both")
}

data class WallpaperItem(val uri: String, val kind: WallpaperKind, val name: String) {
    fun toJson(): JSONObject =
        JSONObject().put("uri", uri).put("kind", kind.name).put("name", name)

    companion object {
        fun fromJson(o: JSONObject): WallpaperItem = WallpaperItem(
            uri = o.optString("uri"),
            kind = enumOrDefault(o.optString("kind"), WallpaperKind.IMAGE),
            name = o.optString("name")
        )

        fun decode(s: String?): WallpaperItem? {
            val o = parseObject(s) ?: return null
            val item = fromJson(o)
            return if (item.uri.isBlank()) null else item
        }

        fun encode(item: WallpaperItem): String = item.toJson().toString()

        fun decodeList(s: String?): List<WallpaperItem> {
            if (s.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(s)
                val out = ArrayList<WallpaperItem>()
                for (i in 0 until arr.length()) {
                    val item = fromJson(arr.getJSONObject(i))
                    if (item.uri.isNotBlank()) out.add(item)
                }
                out
            } catch (e: Exception) {
                emptyList()
            }
        }

        fun encodeList(list: List<WallpaperItem>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }
    }
}

/** What the Mote live wallpaper engine renders. For [WallpaperKind.EXPERIMENT], [uri] holds the mode key. */
data class LiveSource(
    val kind: WallpaperKind = WallpaperKind.EXPERIMENT,
    val uri: String = "dust"
) {
    fun encode(): String = JSONObject().put("kind", kind.name).put("uri", uri).toString()

    companion object {
        fun decode(s: String?): LiveSource {
            val o = parseObject(s) ?: return LiveSource()
            return LiveSource(
                kind = enumOrDefault(o.optString("kind"), WallpaperKind.EXPERIMENT),
                uri = o.optString("uri", "dust")
            )
        }
    }
}

data class RotationConfig(
    val enabled: Boolean = false,
    val intervalMinutes: Long = 60L,
    val nextIndex: Int = 0,
    val target: ApplyTarget = ApplyTarget.BOTH
) {
    fun encode(): String = JSONObject()
        .put("enabled", enabled)
        .put("interval", intervalMinutes)
        .put("next", nextIndex)
        .put("target", target.name)
        .toString()

    companion object {
        fun decode(s: String?): RotationConfig {
            val o = parseObject(s) ?: return RotationConfig()
            return RotationConfig(
                enabled = o.optBoolean("enabled", false),
                intervalMinutes = o.optLong("interval", 60L).coerceAtLeast(15L),
                nextIndex = o.optInt("next", 0),
                target = enumOrDefault(o.optString("target"), ApplyTarget.BOTH)
            )
        }
    }
}

// ------------------------------------------------------------------------------------------
// Lock screen studio (preview configuration; only the wallpaper is applied to the system)
// ------------------------------------------------------------------------------------------

enum class ClockStyle(val label: String) {
    BOLD("Bold"),
    STACKED("Stacked"),
    DOT_MATRIX("Dot matrix"),
    THIN("Thin"),
    MONO("Mono")
}

data class LockStudioConfig(
    val clockStyle: ClockStyle = ClockStyle.BOLD,
    val posX: Float = 0.5f,
    val posY: Float = 0.27f,
    val sizeSp: Float = 84f,
    val fontKey: String = "default",
    val showDate: Boolean = true,
    val showWeather: Boolean = true,
    val showBattery: Boolean = true,
    /** 0 means "automatic" (derived from the light/dark layout). */
    val colorArgb: Int = 0,
    val darkLayout: Boolean = true,
    val wallpaperUri: String = ""
) {
    fun encode(): String = JSONObject()
        .put("style", clockStyle.name)
        .put("x", posX.toDouble())
        .put("y", posY.toDouble())
        .put("size", sizeSp.toDouble())
        .put("font", fontKey)
        .put("date", showDate)
        .put("weather", showWeather)
        .put("battery", showBattery)
        .put("color", colorArgb)
        .put("dark", darkLayout)
        .put("wallpaper", wallpaperUri)
        .toString()

    companion object {
        fun decode(s: String?): LockStudioConfig {
            val o = parseObject(s) ?: return LockStudioConfig()
            val d = LockStudioConfig()
            return LockStudioConfig(
                clockStyle = enumOrDefault(o.optString("style"), d.clockStyle),
                posX = o.optDouble("x", d.posX.toDouble()).toFloat().coerceIn(0f, 1f),
                posY = o.optDouble("y", d.posY.toDouble()).toFloat().coerceIn(0f, 1f),
                sizeSp = o.optDouble("size", d.sizeSp.toDouble()).toFloat().coerceIn(30f, 200f),
                fontKey = o.optString("font", d.fontKey),
                showDate = o.optBoolean("date", d.showDate),
                showWeather = o.optBoolean("weather", d.showWeather),
                showBattery = o.optBoolean("battery", d.showBattery),
                colorArgb = o.optInt("color", 0),
                darkLayout = o.optBoolean("dark", d.darkLayout),
                wallpaperUri = o.optString("wallpaper", "")
            )
        }
    }
}

// ------------------------------------------------------------------------------------------
// Floating widgets
// ------------------------------------------------------------------------------------------

enum class FloatingType(val label: String, val description: String) {
    CLOCK("Floating clock", "Digital clock that updates once a minute."),
    CPU("Floating CPU", "CPU model, cores and frequency. Usage only when Android allows reading it."),
    RAM("Floating RAM", "Used and total memory, refreshed every few seconds while the screen is on."),
    BATTERY("Floating battery", "Battery percentage and charging state, updated by system broadcasts."),
    MUSIC("Floating music controls", "Now playing with previous, play/pause and next. Needs notification access.")
}

data class FloatingConfig(
    val enabled: Boolean = false,
    val x: Int = 40,
    val y: Int = 240,
    val alphaPct: Int = 85,
    /** ARGB; default is opaque white. */
    val colorArgb: Int = -1,
    val textSizeSp: Float = 18f
) {
    fun encode(): String = JSONObject()
        .put("enabled", enabled)
        .put("x", x)
        .put("y", y)
        .put("alpha", alphaPct)
        .put("color", colorArgb)
        .put("size", textSizeSp.toDouble())
        .toString()

    companion object {
        fun defaultFor(type: FloatingType): FloatingConfig =
            FloatingConfig(y = 240 + type.ordinal * 220)

        fun decode(s: String?, type: FloatingType): FloatingConfig {
            val d = defaultFor(type)
            val o = parseObject(s) ?: return d
            return FloatingConfig(
                enabled = o.optBoolean("enabled", false),
                x = o.optInt("x", d.x),
                y = o.optInt("y", d.y),
                alphaPct = o.optInt("alpha", d.alphaPct).coerceIn(10, 100),
                colorArgb = o.optInt("color", d.colorArgb),
                textSizeSp = o.optDouble("size", d.textSizeSp.toDouble()).toFloat().coerceIn(10f, 48f)
            )
        }
    }
}

// ------------------------------------------------------------------------------------------
// Weather
// ------------------------------------------------------------------------------------------

data class WeatherConfig(
    val enabled: Boolean = false,
    val place: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val fahrenheit: Boolean = false
) {
    val hasLocation: Boolean get() = place.isNotBlank()

    fun encode(): String = JSONObject()
        .put("enabled", enabled)
        .put("place", place)
        .put("lat", lat)
        .put("lon", lon)
        .put("f", fahrenheit)
        .toString()

    companion object {
        fun decode(s: String?): WeatherConfig {
            val o = parseObject(s) ?: return WeatherConfig()
            return WeatherConfig(
                enabled = o.optBoolean("enabled", false),
                place = o.optString("place", ""),
                lat = o.optDouble("lat", 0.0),
                lon = o.optDouble("lon", 0.0),
                fahrenheit = o.optBoolean("f", false)
            )
        }
    }
}

data class WeatherData(
    val tempC: Double,
    val feelsC: Double,
    val humidity: Int,
    val code: Int,
    val isDay: Boolean,
    val updatedAt: Long
) {
    fun encode(): String = JSONObject()
        .put("t", tempC)
        .put("feels", feelsC)
        .put("h", humidity)
        .put("code", code)
        .put("day", isDay)
        .put("at", updatedAt)
        .toString()

    companion object {
        fun decode(s: String?): WeatherData? {
            val o = parseObject(s) ?: return null
            if (!o.has("t")) return null
            return WeatherData(
                tempC = o.optDouble("t"),
                feelsC = o.optDouble("feels", o.optDouble("t")),
                humidity = o.optInt("h", 0),
                code = o.optInt("code", 0),
                isDay = o.optBoolean("day", true),
                updatedAt = o.optLong("at", 0L)
            )
        }
    }
}

// ------------------------------------------------------------------------------------------
// Home-screen widgets
// ------------------------------------------------------------------------------------------

enum class WidgetPreset(val label: String) {
    COMPACT("Compact"),
    STANDARD("Standard"),
    DETAILED("Detailed")
}

enum class WidgetAppearance(val label: String) {
    AUTO("Auto"),
    LIGHT("Light"),
    DARK("Dark")
}

data class WidgetConfig(
    val bgAlphaPct: Int = 80,
    /** 0 means automatic text color based on the appearance. */
    val textColor: Int = 0,
    val fontSizeSp: Float = 14f,
    val cornerDp: Int = 22,
    val appearance: WidgetAppearance = WidgetAppearance.AUTO,
    val preset: WidgetPreset = WidgetPreset.STANDARD
) {
    fun encode(): String = JSONObject()
        .put("alpha", bgAlphaPct)
        .put("color", textColor)
        .put("font", fontSizeSp.toDouble())
        .put("corner", cornerDp)
        .put("appearance", appearance.name)
        .put("preset", preset.name)
        .toString()

    companion object {
        fun decode(s: String?): WidgetConfig {
            val o = parseObject(s) ?: return WidgetConfig()
            val d = WidgetConfig()
            return WidgetConfig(
                bgAlphaPct = o.optInt("alpha", d.bgAlphaPct).coerceIn(0, 100),
                textColor = o.optInt("color", 0),
                fontSizeSp = o.optDouble("font", d.fontSizeSp.toDouble()).toFloat().coerceIn(10f, 24f),
                cornerDp = o.optInt("corner", d.cornerDp).coerceIn(0, 40),
                appearance = enumOrDefault(o.optString("appearance"), d.appearance),
                preset = enumOrDefault(o.optString("preset"), d.preset)
            )
        }
    }
}
