package com.mote.app.features.widgets

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.AlarmClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.unit.ColorProvider
import com.mote.app.MainActivity
import com.mote.app.R
import com.mote.app.core.common.formatBytes
import com.mote.app.core.common.percentOf
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.core.preferences.WeatherConfig
import com.mote.app.core.preferences.WeatherData
import com.mote.app.core.preferences.WidgetConfig
import com.mote.app.core.preferences.WidgetPreset
import com.mote.app.features.monitoring.BatteryStats
import com.mote.app.features.monitoring.CpuStats
import com.mote.app.features.monitoring.MemoryStats
import com.mote.app.features.monitoring.NetworkStats
import com.mote.app.features.monitoring.StorageStats
import com.mote.app.features.monitoring.SystemReader
import com.mote.app.features.monitoring.formatKbps
import com.mote.app.features.music.MusicAccess
import com.mote.app.features.music.MusicMonitor
import com.mote.app.features.music.MusicSnapshot
import com.mote.app.features.weather.WeatherText
import kotlinx.coroutines.flow.first
import java.text.DateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as DayTextStyle
import java.time.temporal.WeekFields
import java.util.Date
import java.util.Locale

/** Intent that opens Mote on a specific screen. The unique data URI keeps each widget's PendingIntent distinct. */
private fun openMote(context: Context, screen: String): Action =
    actionStartActivity(
        Intent(context, MainActivity::class.java)
            .setData(Uri.parse("mote://open/$screen"))
            .putExtra(MainActivity.EXTRA_SCREEN, screen)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )

// ------------------------------------------------------------------------------------------
// 1. Digital clock (TextClock inside RemoteViews: the system ticks it, Mote does no work)
// ------------------------------------------------------------------------------------------

class ClockWidget : MoteWidget<Unit>() {
    override suspend fun load(context: Context) = Unit

    override fun tapAction(context: Context): Action =
        actionStartActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    @Composable
    override fun Content(context: Context, cfg: WidgetConfig, look: WidgetLook, data: Unit) {
        val rv = RemoteViews(context.packageName, R.layout.widget_clock)
        val textArgb = look.text.toArgb()
        val subArgb = look.sub.toArgb()
        val timeSp = cfg.fontSizeSp * 3.4f
        rv.setTextColor(R.id.clock_time, textArgb)
        rv.setTextViewTextSize(R.id.clock_time, TypedValue.COMPLEX_UNIT_SP, timeSp)
        rv.setTextColor(R.id.clock_day, subArgb)
        rv.setTextViewTextSize(R.id.clock_day, TypedValue.COMPLEX_UNIT_SP, cfg.fontSizeSp)
        rv.setTextColor(R.id.clock_date, subArgb)
        rv.setTextViewTextSize(R.id.clock_date, TypedValue.COMPLEX_UNIT_SP, cfg.fontSizeSp)
        rv.setViewVisibility(R.id.clock_day, if (cfg.preset == WidgetPreset.DETAILED) View.VISIBLE else View.GONE)
        rv.setViewVisibility(R.id.clock_date, if (cfg.preset == WidgetPreset.COMPACT) View.GONE else View.VISIBLE)
        AndroidRemoteViews(rv, GlanceModifier.fillMaxWidth())
    }
}

// ------------------------------------------------------------------------------------------
// 2. Battery
// ------------------------------------------------------------------------------------------

class BatteryWidget : MoteWidget<BatteryStats>() {
    override suspend fun load(context: Context): BatteryStats = SystemReader.battery(context)

    @Composable
    override fun Content(context: Context, cfg: WidgetConfig, look: WidgetLook, data: BatteryStats) {
        Column(GlanceModifier.fillMaxWidth()) {
            GText("BATTERY", look, look.small, subtle = true)
            GText("${data.percent}%", look, look.big, bold = true)
            if (look.preset != WidgetPreset.COMPACT) {
                GText(if (data.charging) "${data.status} (${data.plugged})" else data.status, look, look.mid)
                Spacer(GlanceModifier.height(6.dp))
                GBar(data.percent / 100f, look)
            }
            if (look.preset == WidgetPreset.DETAILED) {
                Spacer(GlanceModifier.height(6.dp))
                GText("Temp ${data.tempC?.let { String.format(Locale.US, "%.1f\u00B0C", it) } ?: "N/A"}", look, look.small, subtle = true)
                GText("Health ${data.health}", look, look.small, subtle = true)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------
// 3. CPU information (usage is N/A: Android blocks reading it for normal apps)
// ------------------------------------------------------------------------------------------

class CpuWidget : MoteWidget<CpuStats>() {
    override suspend fun load(context: Context): CpuStats = SystemReader.cpu()

    @Composable
    override fun Content(context: Context, cfg: WidgetConfig, look: WidgetLook, data: CpuStats) {
        Column(GlanceModifier.fillMaxWidth()) {
            GText("CPU", look, look.small, subtle = true)
            GText(data.model ?: "Model N/A", look, look.mid, bold = true, maxLines = 2)
            if (look.preset != WidgetPreset.COMPACT) {
                Spacer(GlanceModifier.height(4.dp))
                GText("${data.cores} cores, ${data.abi}", look, look.small)
                GText("Frequency ${data.curFreqMhz?.let { "$it MHz" } ?: "N/A"}", look, look.small)
            }
            if (look.preset == WidgetPreset.DETAILED) {
                GText("Max ${data.maxFreqMhz?.let { "$it MHz" } ?: "N/A"}", look, look.small, subtle = true)
                GText("Usage N/A (blocked by Android)", look, look.small, subtle = true)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------
// 4. RAM
// ------------------------------------------------------------------------------------------

class RamWidget : MoteWidget<MemoryStats>() {
    override suspend fun load(context: Context): MemoryStats = SystemReader.memory(context)

    @Composable
    override fun Content(context: Context, cfg: WidgetConfig, look: WidgetLook, data: MemoryStats) {
        val pct = percentOf(data.usedBytes, data.totalBytes)
        Column(GlanceModifier.fillMaxWidth()) {
            GText("RAM", look, look.small, subtle = true)
            GText("$pct%", look, look.big, bold = true)
            if (look.preset != WidgetPreset.COMPACT) {
                Spacer(GlanceModifier.height(4.dp))
                GBar(data.usedFraction, look)
                Spacer(GlanceModifier.height(4.dp))
                GText("${formatBytes(data.usedBytes)} / ${formatBytes(data.totalBytes)}", look, look.small)
            }
            if (look.preset == WidgetPreset.DETAILED) {
                GText("Available ${formatBytes(data.availBytes)}", look, look.small, subtle = true)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------
// 5. Storage
// ------------------------------------------------------------------------------------------

class StorageWidget : MoteWidget<StorageStats>() {
    override suspend fun load(context: Context): StorageStats = SystemReader.storage()

    @Composable
    override fun Content(context: Context, cfg: WidgetConfig, look: WidgetLook, data: StorageStats) {
        val pct = percentOf(data.usedBytes, data.totalBytes)
        Column(GlanceModifier.fillMaxWidth()) {
            GText("STORAGE", look, look.small, subtle = true)
            GText("$pct%", look, look.big, bold = true)
            if (look.preset != WidgetPreset.COMPACT) {
                Spacer(GlanceModifier.height(4.dp))
                GBar(data.usedFraction, look)
                Spacer(GlanceModifier.height(4.dp))
                GText("${formatBytes(data.usedBytes)} / ${formatBytes(data.totalBytes)}", look, look.small)
            }
            if (look.preset == WidgetPreset.DETAILED) {
                GText("Free ${formatBytes(data.freeBytes)}", look, look.small, subtle = true)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------
// 6. Network
// ------------------------------------------------------------------------------------------

class NetworkWidget : MoteWidget<NetworkStats>() {
    override suspend fun load(context: Context): NetworkStats = SystemReader.network(context)

    @Composable
    override fun Content(context: Context, cfg: WidgetConfig, look: WidgetLook, data: NetworkStats) {
        Column(GlanceModifier.fillMaxWidth()) {
            GText("NETWORK", look, look.small, subtle = true)
            GText(data.type, look, look.big * 0.6f, bold = true)
            if (look.preset != WidgetPreset.COMPACT) {
                Spacer(GlanceModifier.height(4.dp))
                GText(
                    if (!data.connected) "No connection" else if (data.validated) "Internet reachable" else "Connected, not validated",
                    look, look.small
                )
                GText("Down ${data.downKbps?.let { formatKbps(it) } ?: "N/A"} (est.)", look, look.small, subtle = true)
            }
            if (look.preset == WidgetPreset.DETAILED) {
                GText("Up ${data.upKbps?.let { formatKbps(it) } ?: "N/A"} (est.)", look, look.small, subtle = true)
                GText("Rx ${data.rxBytes?.let { formatBytes(it) } ?: "N/A"} since boot", look, look.small, subtle = true)
                GText("Tx ${data.txBytes?.let { formatBytes(it) } ?: "N/A"} since boot", look, look.small, subtle = true)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------
// 7. Music player
// ------------------------------------------------------------------------------------------

class MusicSnap(val snapshot: MusicSnapshot, val art: Bitmap?)

class MusicWidget : MoteWidget<MusicSnap>() {
    override suspend fun load(context: Context): MusicSnap {
        val snap = MusicMonitor.stored(context)
        val art = if (snap.hasAccess && snap.hasArt) {
            BitmapFactory.decodeFile(MusicMonitor.artFile(context).path)
        } else {
            null
        }
        return MusicSnap(snap, art)
    }

    override fun tapAction(context: Context): Action = openMote(context, "MUSIC")

    @Composable
    override fun Content(context: Context, cfg: WidgetConfig, look: WidgetLook, data: MusicSnap) {
        val s = data.snapshot
        if (!s.hasAccess) {
            Column(GlanceModifier.fillMaxWidth()) {
                GText("MUSIC", look, look.small, subtle = true)
                GText("Notification access needed", look, look.mid, bold = true, maxLines = 2)
                GText("Tap to set it up in Mote", look, look.small, subtle = true)
            }
            return
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            val art = data.art
            val artSize = if (look.preset == WidgetPreset.COMPACT) 44.dp else 64.dp
            if (art != null) {
                Image(
                    provider = ImageProvider(art),
                    contentDescription = "Album art",
                    modifier = GlanceModifier.size(artSize).cornerRadius(10.dp)
                )
            } else {
                Box(
                    GlanceModifier.size(artSize).background(ColorProvider(look.track)).cornerRadius(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_music),
                        contentDescription = null,
                        modifier = GlanceModifier.size(artSize / 2),
                        colorFilter = ColorFilter.tint(ColorProvider(look.sub))
                    )
                }
            }
            Spacer(GlanceModifier.width(10.dp))
            Column(GlanceModifier.defaultWeight()) {
                GText(if (s.hasTrack) s.title else "Nothing playing", look, look.mid, bold = true)
                if (look.preset != WidgetPreset.COMPACT) {
                    GText(if (s.hasTrack) s.artist.ifBlank { "Unknown artist" } else "Start music in any player", look, look.small, subtle = true)
                    Spacer(GlanceModifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                        ControlButton(R.drawable.ic_prev, look, actionRunCallback<MusicPreviousAction>())
                        Spacer(GlanceModifier.width(14.dp))
                        ControlButton(if (s.playing) R.drawable.ic_pause else R.drawable.ic_play, look, actionRunCallback<MusicPlayPauseAction>())
                        Spacer(GlanceModifier.width(14.dp))
                        ControlButton(R.drawable.ic_next, look, actionRunCallback<MusicNextAction>())
                    }
                }
            }
            if (look.preset == WidgetPreset.COMPACT) {
                ControlButton(if (s.playing) R.drawable.ic_pause else R.drawable.ic_play, look, actionRunCallback<MusicPlayPauseAction>())
            }
        }
    }

    @Composable
    private fun ControlButton(icon: Int, look: WidgetLook, action: Action) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = null,
            modifier = GlanceModifier.size(28.dp).clickable(action),
            colorFilter = ColorFilter.tint(ColorProvider(look.text))
        )
    }
}

// ------------------------------------------------------------------------------------------
// 8. Weather (cached data written by WeatherRepository; the widget itself never uses the network)
// ------------------------------------------------------------------------------------------

class WeatherSnap(val config: WeatherConfig, val data: WeatherData?)

class WeatherWidget : MoteWidget<WeatherSnap>() {
    override suspend fun load(context: Context): WeatherSnap {
        val prefs = MotePrefs.get(context)
        return WeatherSnap(prefs.weatherConfig.first(), prefs.weatherData.first())
    }

    override fun tapAction(context: Context): Action = openMote(context, "WEATHER")

    @Composable
    override fun Content(context: Context, cfg: WidgetConfig, look: WidgetLook, data: WeatherSnap) {
        val d = data.data
        if (!data.config.enabled || !data.config.hasLocation) {
            Column(GlanceModifier.fillMaxWidth()) {
                GText("WEATHER", look, look.small, subtle = true)
                GText("Not set up", look, look.mid, bold = true)
                GText("Tap to enable weather and choose a location in Mote", look, look.small, subtle = true, maxLines = 3)
            }
            return
        }
        if (d == null) {
            Column(GlanceModifier.fillMaxWidth()) {
                GText(data.config.place, look, look.small, subtle = true)
                GText("No data yet", look, look.mid, bold = true)
                GText("Tap to open Mote and refresh", look, look.small, subtle = true)
            }
            return
        }
        Column(GlanceModifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                Image(
                    provider = ImageProvider(WeatherText.icon(d.code)),
                    contentDescription = WeatherText.describe(d.code),
                    modifier = GlanceModifier.size(if (look.preset == WidgetPreset.COMPACT) 28.dp else 40.dp),
                    colorFilter = ColorFilter.tint(ColorProvider(look.text))
                )
                Spacer(GlanceModifier.width(8.dp))
                GText(WeatherText.temperature(d.tempC, data.config.fahrenheit), look, look.big, bold = true)
            }
            if (look.preset != WidgetPreset.COMPACT) {
                GText(WeatherText.describe(d.code), look, look.mid)
                GText(data.config.place, look, look.small, subtle = true)
            }
            if (look.preset == WidgetPreset.DETAILED) {
                GText("Humidity ${d.humidity}%", look, look.small, subtle = true)
                GText("Feels like ${WeatherText.temperature(d.feelsC, data.config.fahrenheit)}", look, look.small, subtle = true)
                GText("Updated ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(d.updatedAt))}", look, look.small, subtle = true)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------
// 9. Calendar (month grid; no calendar permission needed)
// ------------------------------------------------------------------------------------------

class CalendarWidget : MoteWidget<LocalDate>() {
    override suspend fun load(context: Context): LocalDate = LocalDate.now()

    override fun tapAction(context: Context): Action =
        actionStartActivity(
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )

    @Composable
    override fun Content(context: Context, cfg: WidgetConfig, look: WidgetLook, data: LocalDate) {
        val locale = Locale.getDefault()
        if (look.preset == WidgetPreset.COMPACT) {
            Column(GlanceModifier.fillMaxWidth()) {
                GText(data.dayOfWeek.getDisplayName(DayTextStyle.FULL, locale).uppercase(locale), look, look.small, subtle = true)
                GText(data.dayOfMonth.toString(), look, look.big * 1.4f, bold = true)
                GText(data.month.getDisplayName(DayTextStyle.FULL, locale), look, look.mid)
            }
            return
        }
        val ym = YearMonth.from(data)
        val first: DayOfWeek = WeekFields.of(locale).firstDayOfWeek
        val offset = (ym.atDay(1).dayOfWeek.value - first.value + 7) % 7
        val days = ym.lengthOfMonth()
        val weeks = (offset + days + 6) / 7
        val title = ym.month.getDisplayName(DayTextStyle.FULL, locale) +
            if (look.preset == WidgetPreset.DETAILED) " ${ym.year}" else ""

        Column(GlanceModifier.fillMaxSize()) {
            GText(title, look, look.mid, bold = true)
            Row(GlanceModifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                        GText(first.plus(i.toLong()).getDisplayName(DayTextStyle.NARROW, locale), look, look.small, subtle = true)
                    }
                }
            }
            for (w in 0 until weeks) {
                Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    for (d in 0 until 7) {
                        val day = w * 7 + d - offset + 1
                        Box(GlanceModifier.defaultWeight().fillMaxHeight(), contentAlignment = Alignment.Center) {
                            if (day in 1..days) {
                                if (day == data.dayOfMonth) {
                                    Box(
                                        GlanceModifier.size(look.fontSp.dp * 1.9f).background(ColorProvider(look.accent)).cornerRadius(look.fontSp.dp * 1.0f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        GText(day.toString(), look, look.small, bold = true, color = look.bg.copy(alpha = 1f))
                                    }
                                } else {
                                    GText(day.toString(), look, look.small)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------
// 10. Combined system monitor
// ------------------------------------------------------------------------------------------

class SystemSnap(
    val battery: BatteryStats,
    val memory: MemoryStats,
    val storage: StorageStats,
    val network: NetworkStats
)

class SystemMonitorWidget : MoteWidget<SystemSnap>() {
    override suspend fun load(context: Context): SystemSnap = SystemSnap(
        SystemReader.battery(context),
        SystemReader.memory(context),
        SystemReader.storage(),
        SystemReader.network(context)
    )

    @Composable
    override fun Content(context: Context, cfg: WidgetConfig, look: WidgetLook, data: SystemSnap) {
        Column(GlanceModifier.fillMaxWidth()) {
            Meter("Battery", "${data.battery.percent}%", data.battery.percent / 100f, look)
            Spacer(GlanceModifier.height(6.dp))
            Meter("RAM", "${percentOf(data.memory.usedBytes, data.memory.totalBytes)}%", data.memory.usedFraction, look)
            Spacer(GlanceModifier.height(6.dp))
            Meter("Storage", "${percentOf(data.storage.usedBytes, data.storage.totalBytes)}%", data.storage.usedFraction, look)
            if (look.preset != WidgetPreset.COMPACT) {
                Spacer(GlanceModifier.height(6.dp))
                GText("Network: ${data.network.type}", look, look.small)
            }
            if (look.preset == WidgetPreset.DETAILED) {
                GText(
                    "${if (data.battery.charging) "Charging" else "On battery"}, ${formatBytes(data.memory.availBytes)} RAM free",
                    look, look.small, subtle = true
                )
            }
        }
    }

    @Composable
    private fun Meter(label: String, value: String, fraction: Float, look: WidgetLook) {
        Column(GlanceModifier.fillMaxWidth()) {
            Row(GlanceModifier.fillMaxWidth()) {
                GText(label, look, look.small, subtle = true, modifier = GlanceModifier.defaultWeight())
                GText(value, look, look.small, bold = true)
            }
            GBar(fraction, look)
        }
    }
}
