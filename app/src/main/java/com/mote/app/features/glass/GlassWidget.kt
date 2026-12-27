package com.mote.app.features.glass

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import android.provider.AlarmClock
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import com.mote.app.core.common.MoteLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.min
import kotlin.math.sqrt

/** The home-screen shapes of the new widgets. Each one is its own provider in the widget picker. */
enum class GlassKind(
    val title: String,
    val designs: List<GlassDesign>,
    val receiver: Class<out GlanceAppWidgetReceiver>,
    val widget: () -> GlassWidget
) {
    CALENDAR_SQUARE("Calendar (square)", GlassDesigns.calendarSquare, GlassCalendarSquareReceiver::class.java, { GlassCalendarSquareWidget() }),
    CALENDAR_WIDE("Calendar (wide)", GlassDesigns.calendarWide, GlassCalendarWideReceiver::class.java, { GlassCalendarWideWidget() }),
    CALENDAR_STRIP("Calendar (strip)", GlassDesigns.calendarStrip, GlassCalendarStripReceiver::class.java, { GlassCalendarStripWidget() }),
    CLOCK_WIDE("Clock (wide)", GlassDesigns.clockWide, GlassClockWideReceiver::class.java, { GlassClockWideWidget() }),
    CLOCK_HALF("Clock (tall)", GlassDesigns.clockHalf, GlassClockHalfReceiver::class.java, { GlassClockHalfWidget() }),
    WEATHER_WIDE("Weather (wide)", WxDesigns.weatherWide, GlassWeatherWideReceiver::class.java, { GlassWeatherWideWidget() }),
    WEATHER_BAR("Weather (bar)", WxDesigns.weatherBar, GlassWeatherBarReceiver::class.java, { GlassWeatherBarWidget() }),
    WEATHER_SQUARE("Weather (square)", WxDesigns.weatherSquare, GlassWeatherSquareReceiver::class.java, { GlassWeatherSquareWidget() }),
    WEATHER_PILL("Weather (compact)", WxDesigns.weatherPill, GlassWeatherPillReceiver::class.java, { GlassWeatherPillWidget() }),
    PERSONAL_CARD("Personal card", PersonalDesigns.personalCard, GlassPersonalCardReceiver::class.java, { GlassPersonalCardWidget() }),
    COUNTDOWN("Countdown", PersonalDesigns.countdown, GlassCountdownReceiver::class.java, { GlassCountdownWidget() }),
    EVENT_COUNTDOWN("Event countdown", PersonalDesigns.eventCountdown, GlassEventCountdownReceiver::class.java, { GlassEventCountdownWidget() }),
    TEXT_PLATE_WIDE("Text plate (wide)", PersonalDesigns.plateWide, GlassPlateWideReceiver::class.java, { GlassPlateWideWidget() }),
    TEXT_PLATE_SQUARE("Text plate (square)", PersonalDesigns.plateSquare, GlassPlateSquareReceiver::class.java, { GlassPlateSquareWidget() }),
    HABIT_STREAK("Habit streak", PersonalDesigns.habitStreak, GlassHabitReceiver::class.java, { GlassHabitWidget() }),
    YEAR_PROGRESS("Year progress", PersonalDesigns.yearProgress, GlassYearReceiver::class.java, { GlassYearWidget() }),
    QR_CODE("QR code", PersonalDesigns.qrCode, GlassQrReceiver::class.java, { GlassQrWidget() }),
    BOOKMARKS("Bookmarks", PersonalDesigns.bookmarks, GlassBookmarksReceiver::class.java, { GlassBookmarksWidget() }),
    STEPS_PILL("Steps (compact)", HealthDesigns.stepsPill, GlassStepsPillReceiver::class.java, { GlassStepsPillWidget() }),
    STEPS_SQUARE("Steps (square)", HealthDesigns.stepsSquare, GlassStepsSquareReceiver::class.java, { GlassStepsSquareWidget() }),
    WATER_SQUARE("Water (square)", HealthDesigns.waterSquare, GlassWaterSquareReceiver::class.java, { GlassWaterSquareWidget() }),
    WATER_PILL("Water (compact)", HealthDesigns.waterPill, GlassWaterPillReceiver::class.java, { GlassWaterPillWidget() }),
    BLUETOOTH_BUDS("Bluetooth buds", BtDesigns.buds, GlassBluetoothReceiver::class.java, { GlassBluetoothWidget() }),
    QS_SLIDER_WIDE("Quick settings: sliders (wide)", QsDesigns.slidersWide, GlassQsSliderWideReceiver::class.java, { GlassQsSliderWideWidget() }),
    QS_SLIDER_TALL("Quick settings: sliders (tall)", QsDesigns.slidersTall, GlassQsSliderTallReceiver::class.java, { GlassQsSliderTallWidget() }),
    QS_ALERT_SQUARE("Quick settings: ringer (square)", QsDesigns.alertSquare, GlassQsAlertSquareReceiver::class.java, { GlassQsAlertSquareWidget() }),
    QS_TILE_WIDE("Quick settings: tile (wide)", QsDesigns.tilesWide, GlassQsTileWideReceiver::class.java, { GlassQsTileWideWidget() }),
    QS_TILE_SQUARE("Quick settings: tile (square)", QsDesigns.tilesSquare, GlassQsTileSquareReceiver::class.java, { GlassQsTileSquareWidget() }),
    QS_TILE_PILL("Quick settings: tile (icon)", QsDesigns.tilesPill, GlassQsTilePillReceiver::class.java, { GlassQsTilePillWidget() });

    val isClock: Boolean get() = this == CLOCK_WIDE || this == CLOCK_HALF
    val isWeather: Boolean get() = name.startsWith("WEATHER_")

    /** Phase 2E widgets: they read the step counter, the water log or Bluetooth, and use [SensorConfigActivity] as their editor. */
    val isHealth: Boolean get() = name.startsWith("STEPS_") || name.startsWith("WATER_")
    val isBluetooth: Boolean get() = name.startsWith("BLUETOOTH_")

    /** Phase 2E-2 widgets: real phone settings, with [QsConfigActivity] as their editor. */
    val isQuickSettings: Boolean get() = name.startsWith("QS_")

    /** Phase 2D widgets: they show the person's own stored data and use [PersonalConfigActivity] as their editor. */
    val isPersonal: Boolean get() = !isClock && !isWeather && !isHealth && !isBluetooth && !isQuickSettings && !name.startsWith("CALENDAR_")

    companion object {
        fun fromAppWidgetId(context: Context, appWidgetId: Int): GlassKind? {
            val cls = AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId)?.provider?.className
            return values().firstOrNull { it.receiver.name == cls }
        }

        /** Redraws every placed glass widget (used at midnight and after boot). */
        suspend fun updateAllPlaced(context: Context) {
            for (k in values()) {
                try {
                    k.widget().updateAll(context)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    MoteLog.w("Glass widget update failed for ${k.name}", e)
                }
            }
        }

        /** Redraws the weather widgets from the cache (after a download). */
        suspend fun updateWeather(context: Context) {
            for (k in values().filter { it.isWeather }) {
                try {
                    k.widget().updateAll(context)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    MoteLog.w("Weather widget update failed for ${k.name}", e)
                }
            }
        }

        /** Redraws the health widgets (after a tap, or when the editor changed something). */
        suspend fun updateHealth(context: Context) = updateWhere(context, "Health") { it.isHealth }

        /** Redraws the Quick Settings widgets (after a tap, a delayed refresh, or the 30-minute system refresh). */
        suspend fun updateQuickSettings(context: Context) = updateWhere(context, "Quick Settings") { it.isQuickSettings }

        /** Redraws the Bluetooth widgets (connection change, or a finished battery read). */
        suspend fun updateBluetooth(context: Context) = updateWhere(context, "Bluetooth") { it.isBluetooth }

        private suspend fun updateWhere(context: Context, label: String, pick: (GlassKind) -> Boolean) {
            for (k in values().filter(pick)) {
                try {
                    k.widget().updateAll(context)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    MoteLog.w("$label widget update failed for ${k.name}", e)
                }
            }
        }

        fun anyWeatherPlaced(context: Context): Boolean {
            val mgr = AppWidgetManager.getInstance(context)
            return values().filter { it.isWeather }.any { mgr.getAppWidgetIds(ComponentName(context, it.receiver)).isNotEmpty() }
        }

        fun anyPlaced(context: Context): Boolean {
            val mgr = AppWidgetManager.getInstance(context)
            return values().any { mgr.getAppWidgetIds(ComponentName(context, it.receiver)).isNotEmpty() }
        }
    }
}

abstract class GlassWidget(private val kindProvider: () -> GlassKind) : GlanceAppWidget() {

    /** Exact size so bitmap designs are drawn at the real pixel size and every resize re-lays out. */
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val kind = kindProvider()
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val cfg = GlassStore.get(context).config(appWidgetId)
        val design = kind.designs.firstOrNull { it.id == cfg.design } ?: kind.designs.first()
        val first: DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        var wx: WxView? = null
        var pv: PersonalView? = null
        var hv: HealthView? = null
        var bv: BtView? = null
        var qv: QsView? = null
        // Sensor and Bluetooth reads happen here, before provideContent, never inside composition.
        if (kind.isHealth) hv = try { HealthRepository.view(context) } catch (e: CancellationException) { throw e } catch (e: Exception) { MoteLog.w("Health read failed", e); null }
        if (kind.isBluetooth) bv = try { BtRepository.view(context) } catch (e: CancellationException) { throw e } catch (e: Exception) { MoteLog.w("Bluetooth read failed", e); null }
        if (kind.isQuickSettings) qv = try { QsReader.view(context) } catch (e: CancellationException) { throw e } catch (e: Exception) { MoteLog.w("Quick Settings read failed", e); null }
        if (kind.isPersonal) {
            val data = PersonalStore.get(context).load()
            val avatar = if (kind == GlassKind.PERSONAL_CARD && data.card.hasPhoto) PersonalPhoto.load(context) else null
            pv = PersonalView.build(data, cfg, kind, avatar, Locale.getDefault())
        }
        val tap: Action = when {
            kind == GlassKind.YEAR_PROGRESS -> actionStartActivity(
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            kind.isPersonal -> editAction(context, appWidgetId)
            // Health and Bluetooth taps normally come from the design's own zone; this is the fallback.
            // Quick Settings: anything outside a control just refreshes the states
            kind.isQuickSettings -> actionRunCallback<GlassDoAction>(actionParametersOf(GlassDoAction.ID to "qs", GlassDoAction.ARG to "REFRESH"))
            kind.isHealth || kind.isBluetooth -> actionRunCallback<GlassDoAction>(actionParametersOf(GlassDoAction.ID to (if (kind.isBluetooth) "bt" else if (kind == GlassKind.WATER_SQUARE || kind == GlassKind.WATER_PILL) "water" else "steps")))
            kind.isWeather -> {
                val loc = cfg.loc
                val store = WxStore.get(context)
                val snap = loc?.let { store.snapshot(it.key) }
                val failed = loc?.let { store.lastAttempt(it.key)?.second == false } ?: false
                wx = WxView(
                    snap, System.currentTimeMillis(), cfg.fahrenheit, DateFormat.is24HourFormat(context),
                    Locale.getDefault(), ZoneId.systemDefault(), failed, loc?.name ?: ""
                )
                when {
                    loc == null -> actionStartActivity(
                        Intent(context, GlassConfigActivity::class.java)
                            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    // "My location" can only be read while the app is on screen, so the tap opens a see-through screen briefly.
                    loc.auto -> actionStartActivity(Intent(context, WxRefreshActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    else -> actionRunCallback<GlassWeatherRefreshAction>()
                }
            }
            kind.isClock -> actionStartActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            else -> actionStartActivity(
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        val view = wx
        val pview = pv
        val hview = hv
        val bview = bv
        val qview = qv
        provideContent {
            when (design) {
                is LiveDesign -> LiveContent(context, cfg, design, tap)
                is BitmapDesign -> BitmapContent(context, cfg, design, first, tap, view, pview, hview, bview, qview, appWidgetId)
            }
        }
    }
}

/** Opens the editor of one widget (the same screen that opened when it was added). */
internal fun editAction(context: Context, appWidgetId: Int): Action = actionStartActivity(
    Intent(context, PersonalConfigActivity::class.java)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
)

private fun zoneAction(context: Context, a: ZoneAction, appWidgetId: Int): Action = when (a) {
    is ZoneAction.Edit -> editAction(context, appWidgetId)
    is ZoneAction.Do -> actionRunCallback<GlassDoAction>(actionParametersOf(GlassDoAction.ID to a.id, GlassDoAction.ARG to a.arg))
    is ZoneAction.OpenPanel -> actionStartActivity(Intent(context, QsLaunchActivity::class.java).putExtra(QsLaunchActivity.EXTRA_PANEL, a.panel).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    is ZoneAction.Settings -> actionStartActivity(Intent(a.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    is ZoneAction.CheckIn -> actionRunCallback<GlassHabitAction>(actionParametersOf(GlassHabitAction.HABIT_ID to a.habitId))
    is ZoneAction.OpenUri -> {
        val uri = android.net.Uri.parse(a.uri)
        val intent = when (uri.scheme) {
            "mailto" -> Intent(Intent.ACTION_SENDTO, uri)
            "tel" -> Intent(Intent.ACTION_DIAL, uri)
            else -> Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        }
        actionStartActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
private fun LiveContent(context: Context, cfg: GlassConfig, design: LiveDesign, tap: Action) {
    val rv = design.build(context, cfg)
    Box(GlanceModifier.fillMaxSize().clickable(tap)) {
        AndroidRemoteViews(rv, GlanceModifier.fillMaxSize())
    }
}

private const val MAX_BITMAP_PIXELS = 1_300_000

@Composable
private fun BitmapContent(context: Context, cfg: GlassConfig, design: BitmapDesign, first: DayOfWeek, tap: Action, wx: WxView?, pv: PersonalView?, hv: HealthView?, bv: BtView?, qv: QsView?, appWidgetId: Int) {
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    var wPx = (size.width.value * density).toInt().coerceAtLeast(2)
    var hPx = (size.height.value * density).toInt().coerceAtLeast(2)
    if (wPx.toLong() * hPx > MAX_BITMAP_PIXELS) {
        val k = sqrt(MAX_BITMAP_PIXELS.toDouble() / (wPx.toDouble() * hPx)).toFloat()
        wPx = (wPx * k).toInt().coerceAtLeast(2)
        hPx = (hPx * k).toInt().coerceAtLeast(2)
    }
    val today = LocalDate.now()
    val accent = if (cfg.color != 0) cfg.color else design.defaultColor
    val bmp = remember(design.id, wPx, hPx, today, cfg.color, cfg.monthOffset, wx, pv, hv, bv, qv) {
        val data = DesignData(today, cfg.monthOffset, first, Locale.getDefault(), accent, wx, pv, hv, bv, qv)
        GlassRender.render(context, wPx, hPx, density, design.vw, design.vh, drawPanel = design.panel) { sc -> design.draw(sc, data) }
    }
    if (bmp == null) {
        Box(GlanceModifier.fillMaxSize().clickable(tap)) {}
        return
    }
    val scale = min(wPx / design.vw, hPx / design.vh)
    val ox = (wPx - design.vw * scale) / 2f
    val oy = (hPx - design.vh * scale) / 2f
    // Pixels in the bitmap map to dp of the real widget by the ratio of the requested size.
    val pxToDp = size.width.value / wPx

    Box(GlanceModifier.fillMaxSize().clickable(tap)) {
        Image(
            provider = ImageProvider(bmp),
            contentDescription = design.title,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds
        )
        design.nav?.let { nav ->
            fun dx(v: Float) = ((ox + v * scale) * pxToDp)
            fun dy(v: Float) = ((oy + v * scale) * pxToDp)
            val top = dy(nav.prev.top)
            val h = (dy(nav.prev.bottom) - top).coerceAtLeast(1f)
            val titleAction: Action =
                if (cfg.monthOffset != 0) actionRunCallback<GlassMonthAction>(actionParametersOf(GlassMonthAction.DELTA to 0)) else tap
            val zones: List<Pair<android.graphics.RectF, Action>> = listOf(
                nav.prev to actionRunCallback<GlassMonthAction>(actionParametersOf(GlassMonthAction.DELTA to -1)),
                nav.next to actionRunCallback<GlassMonthAction>(actionParametersOf(GlassMonthAction.DELTA to 1)),
                nav.title to titleAction
            ).sortedBy { it.first.left }
            Column(GlanceModifier.fillMaxSize()) {
                Spacer(GlanceModifier.height(top.dp))
                Row(GlanceModifier.height(h.dp)) {
                    var cursor = 0f
                    for ((rect, action) in zones) {
                        val left = dx(rect.left)
                        val width = (dx(rect.right) - left).coerceAtLeast(1f)
                        if (left > cursor) Spacer(GlanceModifier.width((left - cursor).dp))
                        Box(GlanceModifier.width(width.dp).height(h.dp).clickable(action)) {}
                        cursor = left + width
                    }
                }
            }
        }
        design.zones?.let { zf ->
            val zones = zf(DesignData(today, cfg.monthOffset, first, Locale.getDefault(), accent, wx, pv, hv, bv, qv))
            // Later zones sit on top, so put the broad "edit" areas first and the small buttons last.
            for (z in zones.sortedByDescending { (it.rect.right - it.rect.left) * (it.rect.bottom - it.rect.top) }) {
                val l = (ox + z.rect.left * scale) * pxToDp
                val t = (oy + z.rect.top * scale) * pxToDp
                val w = ((z.rect.right - z.rect.left) * scale * pxToDp).coerceAtLeast(1f)
                val h = ((z.rect.bottom - z.rect.top) * scale * pxToDp).coerceAtLeast(1f)
                Column(GlanceModifier.fillMaxSize()) {
                    Spacer(GlanceModifier.height(t.dp))
                    Row(GlanceModifier.height(h.dp)) {
                        Spacer(GlanceModifier.width(l.dp))
                        Box(GlanceModifier.width(w.dp).height(h.dp).clickable(zoneAction(context, z.action, appWidgetId))) {}
                    }
                }
            }
        }
        design.overlay?.let { ov ->
            val sizeSp = (ov.sizeUnits * scale / density)
            val endDp = ((wPx - (ox + ov.rightX * scale)) * pxToDp)
            val topDp = ((oy + ov.topY * scale) * pxToDp)
            Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                AndroidRemoteViews(
                    GlassDesigns.timeOverlay(context, cfg, sizeSp),
                    GlanceModifier.padding(top = topDp.dp, end = endDp.dp)
                )
            }
        }
    }
}

/** Previous/next month (delta -1/+1) or back to this month (delta 0). Never touches other widgets. */
class GlassMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val delta = parameters[DELTA] ?: return
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        GlassStore.get(context).moveMonth(appWidgetId, delta)
        GlassKind.fromAppWidgetId(context, appWidgetId)?.widget()?.update(context, glanceId)
    }

    companion object {
        val DELTA = ActionParameters.Key<Int>("glass_month_delta")
    }
}

/** The round check button of the habit widget: ticks today off or undoes it, then redraws. */
class GlassHabitAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[HABIT_ID] ?: return
        PersonalStore.get(context).toggleToday(id)
        // Every habit widget may show this habit, so redraw them all.
        GlassHabitWidget().updateAll(context)
    }

    companion object {
        val HABIT_ID = ActionParameters.Key<String>("glass_habit_id")
    }
}

/**
 * In-widget actions of the health and Bluetooth widgets. Each one is a short, one-shot job:
 * "steps" re-reads the step counter, "water" logs one serving, "bt" re-reads the connection and
 * queues one battery read, "vol" nudges the media volume (no permission needed).
 */
class GlassDoAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext
        try {
            when (parameters[ID]) {
                "steps" -> GlassKind.updateHealth(app)
                "water" -> { HealthRepository.addWater(app); GlassKind.updateHealth(app) }
                "bt" -> { BtRepository.enqueue(app); GlassKind.updateBluetooth(app) }
                "qs" -> {
                    val spec = parameters[ARG].orEmpty()
                    val bar = spec.indexOf('|')
                    if (bar > 0) {
                        val op = QsOp.values().firstOrNull { it.name == spec.substring(0, bar) }
                        if (op != null && !QsActions.run(app, op, spec.substring(bar + 1))) {
                            Toast.makeText(app, QsFailure.message(op), Toast.LENGTH_LONG).show()
                        }
                    }
                    GlassKind.updateQuickSettings(app)
                }
                "vol" -> { BtReader.adjustVolume(app, up = parameters[ARG] == "up"); GlassKind.updateBluetooth(app) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            MoteLog.w("Widget action ${parameters[ID]} failed", e)
        }
    }

    companion object {
        val ID = ActionParameters.Key<String>("glass_do_id")
        val ARG = ActionParameters.Key<String>("glass_do_arg")
    }
}

// ---- Widgets and their receivers (declared in AndroidManifest.xml) -------------------------------

class GlassCalendarSquareWidget : GlassWidget({ GlassKind.CALENDAR_SQUARE })
class GlassCalendarWideWidget : GlassWidget({ GlassKind.CALENDAR_WIDE })
class GlassCalendarStripWidget : GlassWidget({ GlassKind.CALENDAR_STRIP })
class GlassClockWideWidget : GlassWidget({ GlassKind.CLOCK_WIDE })
class GlassClockHalfWidget : GlassWidget({ GlassKind.CLOCK_HALF })
class GlassWeatherWideWidget : GlassWidget({ GlassKind.WEATHER_WIDE })
class GlassWeatherBarWidget : GlassWidget({ GlassKind.WEATHER_BAR })
class GlassWeatherSquareWidget : GlassWidget({ GlassKind.WEATHER_SQUARE })
class GlassWeatherPillWidget : GlassWidget({ GlassKind.WEATHER_PILL })
class GlassPersonalCardWidget : GlassWidget({ GlassKind.PERSONAL_CARD })
class GlassCountdownWidget : GlassWidget({ GlassKind.COUNTDOWN })
class GlassEventCountdownWidget : GlassWidget({ GlassKind.EVENT_COUNTDOWN })
class GlassPlateWideWidget : GlassWidget({ GlassKind.TEXT_PLATE_WIDE })
class GlassPlateSquareWidget : GlassWidget({ GlassKind.TEXT_PLATE_SQUARE })
class GlassHabitWidget : GlassWidget({ GlassKind.HABIT_STREAK })
class GlassYearWidget : GlassWidget({ GlassKind.YEAR_PROGRESS })
class GlassQrWidget : GlassWidget({ GlassKind.QR_CODE })
class GlassBookmarksWidget : GlassWidget({ GlassKind.BOOKMARKS })
class GlassStepsPillWidget : GlassWidget({ GlassKind.STEPS_PILL })
class GlassStepsSquareWidget : GlassWidget({ GlassKind.STEPS_SQUARE })
class GlassWaterSquareWidget : GlassWidget({ GlassKind.WATER_SQUARE })
class GlassWaterPillWidget : GlassWidget({ GlassKind.WATER_PILL })
class GlassBluetoothWidget : GlassWidget({ GlassKind.BLUETOOTH_BUDS })
class GlassQsSliderWideWidget : GlassWidget({ GlassKind.QS_SLIDER_WIDE })
class GlassQsSliderTallWidget : GlassWidget({ GlassKind.QS_SLIDER_TALL })
class GlassQsAlertSquareWidget : GlassWidget({ GlassKind.QS_ALERT_SQUARE })
class GlassQsTileWideWidget : GlassWidget({ GlassKind.QS_TILE_WIDE })
class GlassQsTileSquareWidget : GlassWidget({ GlassKind.QS_TILE_SQUARE })
class GlassQsTilePillWidget : GlassWidget({ GlassKind.QS_TILE_PILL })

/** Tap on a weather widget with a chosen place: one download as soon as there is a network. */
class GlassWeatherRefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WxRepository.enqueueNow(context)
    }
}

abstract class GlassReceiver : GlanceAppWidgetReceiver() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        GlassMidnight.schedule(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        runBlocking(Dispatchers.IO) { GlassStore.get(context).remove(appWidgetIds) }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        if (!GlassKind.anyPlaced(context)) GlassMidnight.cancel(context)
    }
}

class GlassCalendarSquareReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassCalendarSquareWidget()
}

class GlassCalendarWideReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassCalendarWideWidget()
}

class GlassCalendarStripReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassCalendarStripWidget()
}

class GlassClockWideReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassClockWideWidget()
}

class GlassClockHalfReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassClockHalfWidget()
}

/** Weather widgets additionally keep the 3-hourly download scheduled while at least one is placed. */
abstract class GlassWeatherReceiver : GlassReceiver() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WxRepository.schedulePeriodic(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        if (!GlassKind.anyWeatherPlaced(context)) WxRepository.cancelPeriodic(context)
    }
}

class GlassWeatherWideReceiver : GlassWeatherReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassWeatherWideWidget()
}

class GlassWeatherBarReceiver : GlassWeatherReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassWeatherBarWidget()
}

class GlassWeatherSquareReceiver : GlassWeatherReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassWeatherSquareWidget()
}

class GlassWeatherPillReceiver : GlassWeatherReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassWeatherPillWidget()
}

class GlassPersonalCardReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassPersonalCardWidget()
}

class GlassCountdownReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassCountdownWidget()
}

class GlassEventCountdownReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassEventCountdownWidget()
}

class GlassPlateWideReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassPlateWideWidget()
}

class GlassPlateSquareReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassPlateSquareWidget()
}

class GlassHabitReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassHabitWidget()
}

class GlassYearReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassYearWidget()
}

class GlassQrReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassQrWidget()
}

class GlassBookmarksReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassBookmarksWidget()
}

class GlassStepsPillReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassStepsPillWidget()
}

class GlassStepsSquareReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassStepsSquareWidget()
}

class GlassWaterSquareReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassWaterSquareWidget()
}

class GlassWaterPillReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassWaterPillWidget()
}

/**
 * Bluetooth widget. Besides the usual widget updates it listens to connection changes (all are
 * exempt from the implicit-broadcast restriction) purely as a trigger to redraw: the state is
 * always re-read from Android, never taken from the broadcast extras.
 */
class GlassQsSliderWideReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassQsSliderWideWidget()
}

class GlassQsSliderTallReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassQsSliderTallWidget()
}

class GlassQsAlertSquareReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassQsAlertSquareWidget()
}

class GlassQsTileWideReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassQsTileWideWidget()
}

class GlassQsTileSquareReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassQsTileSquareWidget()
}

class GlassQsTilePillReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassQsTilePillWidget()
}

class GlassBluetoothReceiver : GlassReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlassBluetoothWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in CONNECTION_ACTIONS) {
            val pending = goAsync()
            val app = context.applicationContext
            kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launchAndFinish(pending) {
                BtRepository.enqueue(app)
                GlassKind.updateBluetooth(app)
            }
        }
    }

    companion object {
        val CONNECTION_ACTIONS = setOf(
            android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED,
            android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED,
            android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED,
            "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED",
            "android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED"
        )
    }
}

/**
 * One inexact alarm per day, just after midnight, so "today" moves on promptly. No exact-alarm
 * permission, no service. The same receiver re-arms it after reboot, a clock change or a
 * time-zone change (all three broadcasts are allowed in the manifest).
 */
object GlassMidnight {
    const val ACTION = "com.mote.app.glass.MIDNIGHT"

    private fun pending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 7301,
            Intent(context, GlassMidnightReceiver::class.java).setAction(ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    fun schedule(context: Context) {
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 5_000L
            am.set(AlarmManager.RTC, next, pending(context))
        } catch (e: Exception) {
            MoteLog.w("Could not schedule midnight refresh", e)
        }
    }

    fun cancel(context: Context) {
        try {
            (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.cancel(pending(context))
        } catch (e: Exception) {
            MoteLog.w("Could not cancel midnight refresh", e)
        }
    }
}

class GlassMidnightReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!GlassKind.anyPlaced(context)) return
        val pending = goAsync()
        val app = context.applicationContext
        kotlinx.coroutines.CoroutineScope(Dispatchers.Default).let { scope ->
            scope.launchAndFinish(pending) {
                if (intent.action == GlassMidnight.ACTION) GlassStore.get(app).resetAllMonthOffsets()
                GlassKind.updateAllPlaced(app)
                GlassMidnight.schedule(app)
            }
        }
    }
}

private fun kotlinx.coroutines.CoroutineScope.launchAndFinish(
    pending: BroadcastReceiver.PendingResult,
    block: suspend () -> Unit
) {
    this.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            MoteLog.w("Midnight refresh failed", e)
        } finally {
            pending.finish()
        }
    }
}
