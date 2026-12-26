package com.mote.app.features.glass

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.IOException

private val Context.glassDataStore: DataStore<Preferences> by preferencesDataStore(name = "mote_glass_widgets")

/** 12/24 hour choice for the clock designs. */
enum class ClockFormat(val label: String) {
    SYSTEM("System setting"),
    H12("12-hour"),
    H24("24-hour");

    companion object {
        fun parse(s: String?): ClockFormat = values().firstOrNull { it.name == s } ?: SYSTEM
    }
}

/**
 * Settings of one "glass" widget instance.
 * [color] of 0 means "use the design's own colour".
 * [monthOffset] is only used by month grids (user pressed the arrows); it is reset every midnight.
 */
data class GlassConfig(
    val design: String = "",
    val color: Int = 0,
    val clock: ClockFormat = ClockFormat.SYSTEM,
    val monthOffset: Int = 0,
    /** Weather widgets only: where the weather is for (null until the person picks a place). */
    val loc: WxLocation? = null,
    /** Weather widgets only: Fahrenheit and mph instead of Celsius and km/h. */
    val fahrenheit: Boolean = false,
    /** Personal widgets: id of the event, habit or QR code this widget shows. */
    val ref: String = "",
    /** Text plates: the text on the plate. */
    val text: String = ""
) {
    fun encode(): String = JSONObject()
        .put("design", design)
        .put("color", color)
        .put("clock", clock.name)
        .put("offset", monthOffset)
        .put("f", fahrenheit)
        .put("ref", ref)
        .put("text", text)
        .also { o -> loc?.let { o.put("loc", it.toJson()) } }
        .toString()

    companion object {
        fun decode(s: String?): GlassConfig {
            if (s.isNullOrBlank()) return GlassConfig()
            return try {
                val o = JSONObject(s)
                GlassConfig(
                    design = o.optString("design"),
                    color = o.optInt("color", 0),
                    clock = ClockFormat.parse(o.optString("clock")),
                    monthOffset = o.optInt("offset", 0),
                    loc = WxLocation.fromJson(o.optJSONObject("loc")),
                    fahrenheit = o.optBoolean("f", false),
                    ref = o.optString("ref"),
                    text = o.optString("text")
                )
            } catch (e: Exception) {
                GlassConfig()
            }
        }
    }
}

/**
 * Separate DataStore for the new widgets, so the original ten widgets and their settings are not
 * touched in any way.
 */
class GlassStore private constructor(private val context: Context) {

    private fun key(id: Int) = stringPreferencesKey("w$id")

    private val store: DataStore<Preferences> get() = context.glassDataStore

    private suspend fun snapshot(): Preferences =
        store.data.catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }.first()

    suspend fun config(appWidgetId: Int): GlassConfig = GlassConfig.decode(snapshot()[key(appWidgetId)])

    suspend fun save(appWidgetId: Int, config: GlassConfig) {
        store.edit { it[key(appWidgetId)] = config.encode() }
    }

    /** Moves the shown month by [delta]; 0 jumps back to the current month. */
    suspend fun moveMonth(appWidgetId: Int, delta: Int) {
        store.edit { p ->
            val cfg = GlassConfig.decode(p[key(appWidgetId)])
            val next = if (delta == 0) 0 else (cfg.monthOffset + delta).coerceIn(-1200, 1200)
            p[key(appWidgetId)] = cfg.copy(monthOffset = next).encode()
        }
    }

    /** Called at midnight: every month grid goes back to the current month. */
    suspend fun resetAllMonthOffsets() {
        store.edit { p ->
            for (k in p.asMap().keys.filter { it.name.startsWith("w") }) {
                val cfg = GlassConfig.decode(p[stringPreferencesKey(k.name)])
                if (cfg.monthOffset != 0) p[stringPreferencesKey(k.name)] = cfg.copy(monthOffset = 0).encode()
            }
        }
    }

    /** Every widget configuration, keyed by appWidgetId. Used to find which places the weather widgets need. */
    suspend fun allConfigs(): Map<Int, GlassConfig> {
        val out = HashMap<Int, GlassConfig>()
        val p = snapshot()
        for (k in p.asMap().keys) {
            val id = k.name.removePrefix("w").toIntOrNull() ?: continue
            if (!k.name.startsWith("w")) continue
            out[id] = GlassConfig.decode(p[stringPreferencesKey(k.name)])
        }
        return out
    }

    /** New position for every widget set to "My location". */
    suspend fun updateAutoLocation(loc: WxLocation) {
        store.edit { p ->
            for (k in p.asMap().keys.filter { it.name.startsWith("w") }) {
                val cfg = GlassConfig.decode(p[stringPreferencesKey(k.name)])
                if (cfg.loc?.auto == true) p[stringPreferencesKey(k.name)] = cfg.copy(loc = loc).encode()
            }
        }
    }

    suspend fun remove(ids: IntArray) {
        store.edit { p -> ids.forEach { p.remove(key(it)) } }
    }

    companion object {
        @Volatile
        private var instance: GlassStore? = null

        fun get(context: Context): GlassStore =
            instance ?: synchronized(this) {
                instance ?: GlassStore(context.applicationContext).also { instance = it }
            }
    }
}
