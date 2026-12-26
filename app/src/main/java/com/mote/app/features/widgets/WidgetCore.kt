package com.mote.app.features.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.mote.app.core.common.MoteLog
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.core.preferences.WidgetAppearance
import com.mote.app.core.preferences.WidgetConfig
import com.mote.app.core.preferences.WidgetPreset
import com.mote.app.features.music.MusicCommand
import com.mote.app.features.music.MusicMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

enum class WidgetType(
    val title: String,
    val description: String,
    val receiverClass: Class<out GlanceAppWidgetReceiver>
) {
    CLOCK("Digital Clock", "Large clock with day and date. Ticks by itself with no background work.", ClockWidgetReceiver::class.java),
    BATTERY("Battery", "Level, charging state and temperature.", BatteryWidgetReceiver::class.java),
    CPU("CPU Information", "Model, cores, architecture and frequency when readable. Usage shows N/A where Android blocks it.", CpuWidgetReceiver::class.java),
    RAM("RAM Monitor", "Used and total memory.", RamWidgetReceiver::class.java),
    STORAGE("Storage", "Internal storage usage.", StorageWidgetReceiver::class.java),
    NETWORK("Network", "Connection type, link estimate and traffic since boot.", NetworkWidgetReceiver::class.java),
    MUSIC("Music Player", "Now playing with previous, play/pause and next. Needs notification access.", MusicWidgetReceiver::class.java),
    WEATHER("Weather", "Temperature, conditions and humidity. Needs weather enabled in Mote.", WeatherWidgetReceiver::class.java),
    CALENDAR("Calendar", "Month view with today highlighted. Tap to open your calendar app.", CalendarWidgetReceiver::class.java),
    SYSTEM("System Monitor", "Battery, RAM, storage and network together.", SystemMonitorWidgetReceiver::class.java);

    fun widget(): GlanceAppWidget = when (this) {
        CLOCK -> ClockWidget()
        BATTERY -> BatteryWidget()
        CPU -> CpuWidget()
        RAM -> RamWidget()
        STORAGE -> StorageWidget()
        NETWORK -> NetworkWidget()
        MUSIC -> MusicWidget()
        WEATHER -> WeatherWidget()
        CALENDAR -> CalendarWidget()
        SYSTEM -> SystemMonitorWidget()
    }

    companion object {
        fun fromProvider(className: String?): WidgetType? =
            values().firstOrNull { it.receiverClass.name == className }

        fun fromAppWidgetId(context: Context, appWidgetId: Int): WidgetType? =
            fromProvider(AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId)?.provider?.className)
    }
}

/** Triggers widget redraws. Widgets only update on demand, never on a timer of Mote's own. */
object WidgetRefresher {
    @Volatile
    private var lastAll = 0L

    suspend fun refreshType(context: Context, type: WidgetType) {
        try {
            type.widget().updateAll(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            MoteLog.w("Widget refresh failed for ${type.name}", e)
        }
    }

    /** Refreshes every widget type; skipped if done less than a minute ago unless [force]. */
    suspend fun refreshAll(context: Context, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastAll < 60_000L) return
        lastAll = now
        for (type in WidgetType.values()) refreshType(context, type)
    }
}

/** Resolved colours and sizes for one widget, derived from its [WidgetConfig]. */
class WidgetLook(
    val bg: Color,
    val text: Color,
    val sub: Color,
    val accent: Color,
    val track: Color,
    val cornerDp: Int,
    val fontSp: Float,
    val preset: WidgetPreset,
    val dark: Boolean
) {
    val big: TextUnit get() = (fontSp * 2.4f).sp
    val mid: TextUnit get() = (fontSp * 1.15f).sp
    val small: TextUnit get() = (fontSp * 0.85f).sp

    companion object {
        fun from(context: Context, cfg: WidgetConfig): WidgetLook {
            val systemDark =
                (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val dark = when (cfg.appearance) {
                WidgetAppearance.AUTO -> systemDark
                WidgetAppearance.LIGHT -> false
                WidgetAppearance.DARK -> true
            }
            val base = if (dark) Color(0xFF101010) else Color(0xFFFFFFFF)
            val text = if (cfg.textColor != 0) Color(cfg.textColor) else if (dark) Color(0xFFFFFFFF) else Color(0xFF111111)
            return WidgetLook(
                bg = base.copy(alpha = cfg.bgAlphaPct / 100f),
                text = text,
                sub = text.copy(alpha = 0.68f),
                accent = if (cfg.textColor != 0) Color(cfg.textColor) else if (dark) Color(0xFFFFFFFF) else Color(0xFF111111),
                track = text.copy(alpha = 0.22f),
                cornerDp = cfg.cornerDp,
                fontSp = cfg.fontSizeSp,
                preset = cfg.preset,
                dark = dark
            )
        }
    }
}

fun WidgetLook.style(size: TextUnit, bold: Boolean = false, subtle: Boolean = false, color: Color? = null): TextStyle =
    TextStyle(
        color = ColorProvider(color ?: if (subtle) sub else text),
        fontSize = size,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
    )

@Composable
fun GText(
    text: String,
    look: WidgetLook,
    size: TextUnit,
    bold: Boolean = false,
    subtle: Boolean = false,
    maxLines: Int = 1,
    modifier: GlanceModifier = GlanceModifier,
    color: Color? = null
) {
    Text(text = text, modifier = modifier, style = look.style(size, bold, subtle, color), maxLines = maxLines)
}

@Composable
fun GBar(fraction: Float, look: WidgetLook, modifier: GlanceModifier = GlanceModifier.fillMaxWidth()) {
    LinearProgressIndicator(
        progress = fraction.coerceIn(0f, 1f),
        modifier = modifier,
        color = ColorProvider(look.accent),
        backgroundColor = ColorProvider(look.track)
    )
}

/** Base class for all Mote widgets: loads real data off the main thread, then draws the frame. */
abstract class MoteWidget<T : Any> : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Single

    protected abstract suspend fun load(context: Context): T

    @Composable
    protected abstract fun Content(context: Context, cfg: WidgetConfig, look: WidgetLook, data: T)

    /** What happens when the widget background is tapped. Default: refresh this widget. */
    protected open fun tapAction(context: Context): Action = actionRunCallback<RefreshAction>()

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val cfg = MotePrefs.get(context).widgetConfig(appWidgetId)
        val data = withContext(Dispatchers.IO) { load(context) }
        val tap = tapAction(context)
        provideContent {
            val look = WidgetLook.from(context, cfg)
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ColorProvider(look.bg))
                    .cornerRadius(look.cornerDp.dp)
                    .padding(12.dp)
                    .clickable(tap),
                contentAlignment = Alignment.CenterStart
            ) {
                Content(context, cfg, look, data)
            }
        }
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        WidgetType.fromAppWidgetId(context, appWidgetId)?.widget()?.update(context, glanceId)
    }
}

class MusicPlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MusicMonitor.send(context, MusicCommand.PLAY_PAUSE)
    }
}

class MusicNextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MusicMonitor.send(context, MusicCommand.NEXT)
    }
}

class MusicPreviousAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MusicMonitor.send(context, MusicCommand.PREVIOUS)
    }
}

// ---- Receivers (declared in AndroidManifest.xml) ------------------------------------------------

abstract class MoteWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        // Tiny DataStore edit; blocking briefly here is fine and survives process death after onReceive.
        runBlocking(Dispatchers.IO) { MotePrefs.get(context).removeWidgetConfigs(appWidgetIds) }
    }
}

class ClockWidgetReceiver : MoteWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ClockWidget()
}

class BatteryWidgetReceiver : MoteWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BatteryWidget()
}

class CpuWidgetReceiver : MoteWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CpuWidget()
}

class RamWidgetReceiver : MoteWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RamWidget()
}

class StorageWidgetReceiver : MoteWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StorageWidget()
}

class NetworkWidgetReceiver : MoteWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NetworkWidget()
}

class MusicWidgetReceiver : MoteWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicWidget()
}

class WeatherWidgetReceiver : MoteWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}

class CalendarWidgetReceiver : MoteWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CalendarWidget()
}

class SystemMonitorWidgetReceiver : MoteWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SystemMonitorWidget()
}
