package com.mote.app.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.moteStore: DataStore<Preferences> by preferencesDataStore(name = "mote_settings")

/**
 * Single access point for every locally stored setting. Everything lives in one DataStore file
 * inside the app's private storage; nothing is ever uploaded.
 */
class MotePrefs private constructor(private val context: Context) {

    private val store: DataStore<Preferences> get() = context.moteStore

    private val data: Flow<Preferences>
        get() = store.data.catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }

    private fun <T> read(transform: (Preferences) -> T): Flow<T> =
        data.map(transform).distinctUntilChanged()

    // ---- Theme ------------------------------------------------------------------------------

    val ui: Flow<UiSettings> = read { p ->
        UiSettings(
            style = enumOrDefault(p[K_STYLE], ThemeStyle.NOTHING),
            appearance = enumOrDefault(p[K_APPEARANCE], AppearanceMode.SYSTEM),
            reduceMotion = p[K_REDUCE_MOTION] ?: false
        )
    }

    suspend fun setStyle(style: ThemeStyle) {
        store.edit { it[K_STYLE] = style.name }
    }

    suspend fun setAppearance(mode: AppearanceMode) {
        store.edit { it[K_APPEARANCE] = mode.name }
    }

    suspend fun setReduceMotion(value: Boolean) {
        store.edit { it[K_REDUCE_MOTION] = value }
    }

    // ---- Wallpaper --------------------------------------------------------------------------

    val liveSource: Flow<LiveSource> = read { p -> LiveSource.decode(p[K_LIVE_SOURCE]) }

    suspend fun setLiveSource(source: LiveSource) {
        store.edit { it[K_LIVE_SOURCE] = source.encode() }
    }

    val playlist: Flow<List<WallpaperItem>> = read { p -> WallpaperItem.decodeList(p[K_PLAYLIST]) }

    suspend fun setPlaylist(list: List<WallpaperItem>) {
        store.edit { it[K_PLAYLIST] = WallpaperItem.encodeList(list) }
    }

    val rotation: Flow<RotationConfig> = read { p -> RotationConfig.decode(p[K_ROTATION]) }

    suspend fun setRotation(config: RotationConfig) {
        store.edit { it[K_ROTATION] = config.encode() }
    }

    val lastWallpaper: Flow<WallpaperItem?> = read { p -> WallpaperItem.decode(p[K_LAST_WALLPAPER]) }

    suspend fun setLastWallpaper(item: WallpaperItem) {
        store.edit { it[K_LAST_WALLPAPER] = WallpaperItem.encode(item) }
    }

    // ---- Lock screen studio -----------------------------------------------------------------

    val lockConfig: Flow<LockStudioConfig> = read { p -> LockStudioConfig.decode(p[K_LOCK]) }

    suspend fun setLockConfig(config: LockStudioConfig) {
        store.edit { it[K_LOCK] = config.encode() }
    }

    val customFontPath: Flow<String> = read { p -> p[K_CUSTOM_FONT] ?: "" }

    suspend fun setCustomFontPath(path: String) {
        store.edit { it[K_CUSTOM_FONT] = path }
    }

    // ---- Floating widgets -------------------------------------------------------------------

    val floatingConfigs: Flow<Map<FloatingType, FloatingConfig>> = read { p ->
        FloatingType.values().associateWith { type ->
            FloatingConfig.decode(p[floatingKey(type)], type)
        }
    }

    suspend fun setFloating(type: FloatingType, config: FloatingConfig) {
        store.edit { it[floatingKey(type)] = config.encode() }
    }

    val floatingHidden: Flow<Boolean> = read { p -> p[K_FLOATING_HIDDEN] ?: false }

    suspend fun setFloatingHidden(hidden: Boolean) {
        store.edit { it[K_FLOATING_HIDDEN] = hidden }
    }

    suspend fun disableAllFloating() {
        store.edit { p ->
            FloatingType.values().forEach { type ->
                val current = FloatingConfig.decode(p[floatingKey(type)], type)
                if (current.enabled) p[floatingKey(type)] = current.copy(enabled = false).encode()
            }
        }
    }

    // ---- Weather ----------------------------------------------------------------------------

    val weatherConfig: Flow<WeatherConfig> = read { p -> WeatherConfig.decode(p[K_WEATHER_CONFIG]) }

    suspend fun setWeatherConfig(config: WeatherConfig) {
        store.edit { it[K_WEATHER_CONFIG] = config.encode() }
    }

    val weatherData: Flow<WeatherData?> = read { p -> WeatherData.decode(p[K_WEATHER_DATA]) }

    suspend fun setWeatherData(data: WeatherData?) {
        store.edit { p ->
            if (data == null) {
                p.remove(K_WEATHER_DATA)
            } else {
                p[K_WEATHER_DATA] = data.encode()
            }
        }
    }

    // ---- Music snapshot (written by the notification listener, read by widgets) --------------

    val musicJson: Flow<String?> = read { p -> p[K_MUSIC] }

    suspend fun setMusicJson(json: String) {
        store.edit { it[K_MUSIC] = json }
    }

    // ---- Home-screen widgets ----------------------------------------------------------------

    suspend fun widgetConfig(appWidgetId: Int): WidgetConfig =
        WidgetConfig.decode(data.first()[widgetKey(appWidgetId)])

    suspend fun setWidgetConfig(appWidgetId: Int, config: WidgetConfig) {
        store.edit { it[widgetKey(appWidgetId)] = config.encode() }
    }

    suspend fun hasWidgetConfig(appWidgetId: Int): Boolean =
        data.first()[widgetKey(appWidgetId)] != null

    suspend fun removeWidgetConfigs(ids: IntArray) {
        store.edit { p -> ids.forEach { p.remove(widgetKey(it)) } }
    }

    // ---- Reset ------------------------------------------------------------------------------

    suspend fun clearAll() {
        store.edit { it.clear() }
    }

    companion object {
        private val K_STYLE = stringPreferencesKey("ui_style")
        private val K_APPEARANCE = stringPreferencesKey("ui_appearance")
        private val K_REDUCE_MOTION = booleanPreferencesKey("ui_reduce_motion")
        private val K_LIVE_SOURCE = stringPreferencesKey("wp_live_source")
        private val K_PLAYLIST = stringPreferencesKey("wp_playlist")
        private val K_ROTATION = stringPreferencesKey("wp_rotation")
        private val K_LAST_WALLPAPER = stringPreferencesKey("wp_last")
        private val K_LOCK = stringPreferencesKey("lock_config")
        private val K_CUSTOM_FONT = stringPreferencesKey("lock_custom_font")
        private val K_FLOATING_HIDDEN = booleanPreferencesKey("floating_hidden")
        private val K_WEATHER_CONFIG = stringPreferencesKey("weather_config")
        private val K_WEATHER_DATA = stringPreferencesKey("weather_data")
        private val K_MUSIC = stringPreferencesKey("music_snapshot")

        private fun floatingKey(type: FloatingType) = stringPreferencesKey("floating_${type.name}")
        private fun widgetKey(id: Int) = stringPreferencesKey("widget_cfg_$id")

        @Volatile
        private var instance: MotePrefs? = null

        fun get(context: Context): MotePrefs {
            return instance ?: synchronized(this) {
                instance ?: MotePrefs(context.applicationContext).also { instance = it }
            }
        }
    }
}
