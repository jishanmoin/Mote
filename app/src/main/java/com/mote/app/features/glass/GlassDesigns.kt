package com.mote.app.features.glass

import android.content.Context
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.widget.RemoteViews
import com.mote.app.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Everything a design needs to draw: the device date, the shown month and the user's colour. */
class DesignData(
    val today: LocalDate,
    val monthOffset: Int,
    val first: DayOfWeek,
    val locale: Locale,
    val accent: Int,
    /** Weather widgets only: the cached weather as seen right now. */
    val wx: WxView? = null,
    /** Personal widgets only: the person's own data as it is right now. */
    val p: PersonalView? = null,
    /** Health widgets: today's steps and water. */
    val h: HealthView? = null,
    /** Bluetooth widgets: connection, name, battery, media volume. */
    val b: BtView? = null,
    /** Quick Settings widgets: the real states read from the phone. */
    val q: QsView? = null
) {
    val viewMonth: YearMonth get() = CalendarMath.viewMonth(today, monthOffset)
    val showingCurrentMonth: Boolean get() = monthOffset == 0
}

/** Tap areas (design units) for month navigation: previous, next, and jump back to this month. */
class NavZones(val prev: RectF, val next: RectF, val title: RectF)

/** A live time text drawn by the system on top of a picture (so the time is never stale). */
class TimeOverlay(val rightX: Float, val topY: Float, val sizeUnits: Float)

/** What tapping a part of a bitmap design does. */
sealed class ZoneAction {
    /** Open a web address, mail composer or dialler. [uri] is already validated (see [CardLink.uri]). */
    class OpenUri(val uri: String) : ZoneAction()
    /** Tick today off (or undo it) for a habit. */
    class CheckIn(val habitId: String) : ZoneAction()
    /** Open the editor of this widget. */
    object Edit : ZoneAction()
    /** Run a named in-widget action (see GlassDoAction): "steps", "water", "bt", "vol". */
    class Do(val id: String, val arg: String = "") : ZoneAction()
    /** Open a system settings screen, e.g. Settings.ACTION_BLUETOOTH_SETTINGS. Used because Android does not let apps flip these switches. */
    class Settings(val action: String) : ZoneAction()
    /** Open a Quick Settings panel (a [QsPanel] name) through the see-through launcher, which also schedules a state refresh. */
    class OpenPanel(val panel: String) : ZoneAction()
}

/** A tappable rectangle in design units. */
class Zone(val rect: RectF, val action: ZoneAction)

sealed class GlassDesign(val id: String, val title: String, val note: String?, val defaultColor: Int)

/** Drawn into a bitmap at the widget's real size. Refreshed at midnight, on tap and by the system. */
class BitmapDesign(
    id: String, title: String, note: String?, defaultColor: Int,
    val vw: Float, val vh: Float,
    val nav: NavZones? = null,
    val overlay: TimeOverlay? = null,
    val zones: ((DesignData) -> List<Zone>)? = null,
    /** False = no glass panel and no border at all: the bitmap is genuinely transparent behind the drawing. */
    val panel: Boolean = true,
    val draw: (Scene, DesignData) -> Unit
) : GlassDesign(id, title, note, defaultColor)

/** Built from real views (TextClock / AnalogClock), which the system keeps ticking by itself. */
class LiveDesign(
    id: String, title: String, note: String?, defaultColor: Int,
    val sampleFont: Int,
    val build: (Context, GlassConfig) -> RemoteViews
) : GlassDesign(id, title, note, defaultColor)

private fun DayOfWeek.short(l: Locale) = getDisplayName(TextStyle.SHORT, l)
private fun DayOfWeek.full(l: Locale) = getDisplayName(TextStyle.FULL, l)
private fun DayOfWeek.narrow(l: Locale) = getDisplayName(TextStyle.NARROW, l)
private fun java.time.Month.short(l: Locale) = getDisplayName(TextStyle.SHORT, l)
private fun java.time.Month.full(l: Locale) = getDisplayName(TextStyle.FULL, l)

private const val FUTURE_RING: Int = 0xFF3A3A3F.toInt()

/** Month grid used by the compact and arrow designs. */
private fun Scene.monthGrid(
    d: DesignData, x0: Float, pitchX: Float, labelY: Float, rowY0: Float, rowPitch: Float,
    labelSize: Float, daySize: Float, dotR: Float, narrow: Boolean
) {
    val g = CalendarMath.MonthGrid(d.viewMonth, d.first)
    for (c in 0 until 7) {
        val dow = d.first.plus(c.toLong())
        val label = if (narrow) dow.narrow(d.locale) else dow.short(d.locale).take(2)
        textMid(label, x0 + c * pitchX, labelY, labelSize, GlassColors.DIM_WHITE, fonts.systemBold)
    }
    for (w in 0 until g.weeks) {
        for (c in 0 until 7) {
            val day = g.dayAt(w, c) ?: continue
            val cx = x0 + c * pitchX
            val cy = rowY0 + w * rowPitch
            if (d.showingCurrentMonth && day == d.today.dayOfMonth) {
                disc(cx, cy, dotR, d.accent)
                textMid(day.toString(), cx, cy, daySize, GlassColors.INK, fonts.systemBold)
            } else {
                textMid(day.toString(), cx, cy, daySize, GlassColors.WHITE, fonts.systemBold)
            }
        }
    }
}

private fun Scene.dotGrid(count: Int, lit: Int, litColor: Int, offColor: Int, cols: Int, x0: Float, pitchX: Float, y0: Float, pitchY: Float, r: Float) {
    for (i in 0 until count) {
        val cx = x0 + (i % cols) * pitchX
        val cy = y0 + (i / cols) * pitchY
        disc(cx, cy, r, if (i < lit) litColor else offColor)
    }
}

object GlassDesigns {

    // ---------------------------------------------------------------------------------------
    // Calendar: square
    // ---------------------------------------------------------------------------------------

    private val calDayBig = BitmapDesign("cal_day_big", "Day and date", null, GlassColors.LIME, 200f, 200f) { sc, d ->
        val t = d.today
        sc.text("${t.dayOfWeek.short(d.locale)} ${t.month.short(d.locale)}", 100f, 60f, 29f, d.accent, sc.fonts.semibold, Paint.Align.CENTER, 170f)
        sc.text(t.dayOfMonth.toString(), 100f, 170f, 100f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.CENTER, 170f)
    }

    private val calMonthCompact = BitmapDesign(
        "cal_month_compact", "Compact month", "Arrows change the month; tap the month name to return.", GlassColors.LIME, 200f, 200f,
        nav = NavZones(RectF(136f, 8f, 162f, 42f), RectF(162f, 8f, 192f, 42f), RectF(8f, 8f, 132f, 42f)),
        panel = false
    ) { sc, d ->
        val ym = d.viewMonth
        val title = ym.month.full(d.locale) + if (d.showingCurrentMonth) "" else " ${ym.year}"
        sc.text(title, 18f, 31f, 16f, d.accent, sc.fonts.semibold, Paint.Align.LEFT, 112f)
        sc.chevron(149f, 25f, 5f, 2f, GlassColors.WHITE, true)
        sc.chevron(173f, 25f, 5f, 2f, GlassColors.WHITE, false)
        sc.monthGrid(d, 26f, 24.7f, 58f, 80f, 19.5f, 9.5f, 12.5f, 10.5f, narrow = false)
    }

    private val calMonthArrows = BitmapDesign(
        "cal_month_arrows", "Month with arrows", "Arrows change the month; tap the title to return.", GlassColors.LIME, 200f, 200f,
        nav = NavZones(RectF(6f, 10f, 50f, 52f), RectF(150f, 10f, 194f, 52f), RectF(52f, 10f, 148f, 52f)),
        panel = false
    ) { sc, d ->
        val ym = d.viewMonth
        sc.textMid("${ym.month.short(d.locale)} ${ym.year}", 100f, 31f, 17f, GlassColors.WHITE, sc.fonts.semibold, Paint.Align.CENTER, 100f)
        sc.chevron(24f, 31f, 7f, 3f, d.accent, true)
        sc.chevron(176f, 31f, 7f, 3f, d.accent, false)
        sc.monthGrid(d, 26f, 24.7f, 58f, 82f, 19.5f, 9f, 12.5f, 10.5f, narrow = true)
    }

    private val calTextArt = BitmapDesign("cal_text_art", "Weekday and sun art", null, GlassColors.LIME, 200f, 200f) { sc, d ->
        val t = d.today
        sc.text(t.dayOfWeek.full(d.locale).uppercase(d.locale), 18f, 60f, 26f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.LEFT, 164f)
        sc.text("${t.month.full(d.locale)} ${t.dayOfMonth}", 18f, 90f, 25f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.LEFT, 164f)
        sc.sunIcon(50f, 132f, 11f, 4f, d.accent)
        sc.polyline(listOf(80f to 172f, 112f to 140f, 130f to 156f, 158f to 126f, 184f to 152f), 5f, d.accent)
        sc.line(20f, 172f, 66f, 172f, 5f, d.accent)
        sc.line(80f, 172f, 184f, 172f, 5f, d.accent)
    }

    private val calHeaderTab = BitmapDesign("cal_header_tab", "Weekday tab", null, GlassColors.LIME, 200f, 200f) { sc, d ->
        val t = d.today
        sc.topBand(52f, d.accent)
        sc.textMid(t.dayOfWeek.full(d.locale).uppercase(d.locale), 100f, 27f, 25f, GlassColors.INK, sc.fonts.bold, Paint.Align.CENTER, 170f)
        sc.text(t.dayOfMonth.toString(), 100f, 152f, 104f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.CENTER, 170f)
        sc.text(t.month.full(d.locale).uppercase(d.locale), 100f, 184f, 22f, GlassColors.WHITE, sc.fonts.regular, Paint.Align.CENTER, 170f)
    }

    private val calMonthRings = BitmapDesign(
        "cal_month_rings", "Month rings", "One ring per finished day, a filled dot for today.", GlassColors.LIME, 200f, 200f
    ) { sc, d ->
        val days = d.today.lengthOfMonth()
        val rows = (days + 6) / 7
        val y0 = 100f - (rows - 1) * 26f / 2f
        for (i in 0 until days) {
            val day = i + 1
            val cx = 28f + (i % 7) * 24f
            val cy = y0 + (i / 7) * 26f
            when {
                day < d.today.dayOfMonth -> sc.ring(cx, cy, 7.6f, 3.2f, d.accent)
                day == d.today.dayOfMonth -> {
                    sc.ring(cx, cy, 12f, 1.6f, (d.accent and 0x00FFFFFF) or 0x66000000)
                    sc.disc(cx, cy, 9f, d.accent)
                }
                else -> sc.disc(cx, cy, 9f, FUTURE_RING)
            }
        }
    }

    private val calMonthPercent = BitmapDesign(
        "cal_month_percent", "Month progress", "One dot per day of the month.", GlassColors.LIME, 200f, 200f
    ) { sc, d ->
        val t = d.today
        val days = t.lengthOfMonth()
        sc.text(t.month.full(d.locale), 22f, 40f, 21f, d.accent, sc.fonts.semibold, Paint.Align.LEFT, 110f)
        sc.text("${CalendarMath.percent(CalendarMath.monthElapsed(t), days)}%", 178f, 40f, 21f, GlassColors.WHITE, sc.fonts.semibold, Paint.Align.RIGHT)
        val rows = (days + 6) / 7
        val y0 = 82f - (if (rows <= 4) -10f else 0f)
        sc.dotGrid(days, CalendarMath.monthElapsed(t), GlassColors.WHITE, GlassColors.DOT_OFF, 7, 28f, 24f, y0, 24f, 9f)
    }

    private val calYearPercent = BitmapDesign(
        "cal_year_percent", "Year progress (square)", "Each dot is about 10 days.", GlassColors.LIME, 200f, 200f
    ) { sc, d ->
        val t = d.today
        val len = CalendarMath.yearLength(t)
        val el = CalendarMath.yearElapsed(t)
        sc.text(t.year.toString(), 22f, 40f, 21f, d.accent, sc.fonts.semibold, Paint.Align.LEFT, 110f)
        sc.text("${CalendarMath.percent(el, len)}%", 178f, 40f, 21f, GlassColors.WHITE, sc.fonts.semibold, Paint.Align.RIGHT)
        sc.dotGrid(35, CalendarMath.filledCells(el, len, 35), GlassColors.WHITE, GlassColors.DOT_OFF, 7, 28f, 24f, 82f, 24f, 9f)
    }

    val calendarSquare: List<GlassDesign> = listOf(
        calDayBig, calMonthCompact, calMonthArrows, calTextArt, calHeaderTab, calMonthRings, calMonthPercent, calYearPercent
    )

    // ---------------------------------------------------------------------------------------
    // Calendar: wide
    // ---------------------------------------------------------------------------------------

    private val calYearDots = BitmapDesign(
        "cal_year_dots", "Year progress dots", "The time on the right is a live clock.", GlassColors.LIME, 400f, 200f,
        overlay = TimeOverlay(366f, 20f, 13f)
    ) { sc, d ->
        val t = d.today
        val len = CalendarMath.yearLength(t)
        val el = CalendarMath.yearElapsed(t)
        val f = sc.fonts
        sc.text("YEAR PROGRESS", 34f, 38f, 12.5f, GlassColors.WHITE, f.medium)
        sc.text("${CalendarMath.daysLeftInYear(t)} days left", 34f, 70f, 29f, d.accent, f.semibold, Paint.Align.LEFT, 210f)
        sc.text("until ${t.year + 1}", 34f, 92f, 13.5f, GlassColors.WHITE, f.regular)
        sc.text(t.dayOfMonth.toString().padStart(2, '0'), 366f, 70f, 29f, GlassColors.WHITE, f.bold, Paint.Align.RIGHT)
        sc.text("${t.dayOfWeek.short(d.locale).uppercase(d.locale)} ${t.month.short(d.locale).uppercase(d.locale)}", 366f, 92f, 13.5f, GlassColors.WHITE, f.regular, Paint.Align.RIGHT)
        val lit = CalendarMath.filledCells(el, len, 112)
        for (i in 0 until 112) {
            val cx = 34f + (i % 16) * 22.13f
            val cy = 118f + (i / 16) * 11.7f
            sc.disc(cx, cy, 4.4f, if (i < lit) d.accent else GlassColors.WHITE)
        }
    }

    private val calBigMonth = BitmapDesign("cal_big_month", "Big date and month", null, GlassColors.LIME, 400f, 200f) { sc, d ->
        val t = d.today
        val f = sc.fonts
        sc.text(t.dayOfMonth.toString(), 92f, 122f, 78f, GlassColors.WHITE, f.bold, Paint.Align.CENTER, 130f)
        sc.text(t.dayOfWeek.full(d.locale).uppercase(d.locale), 92f, 148f, 19f, GlassColors.WHITE, f.semibold, Paint.Align.CENTER, 140f)
        sc.text(t.month.full(d.locale).uppercase(d.locale), 92f, 180f, 30f, d.accent, f.bold, Paint.Align.CENTER, 140f)
        val g = CalendarMath.MonthGrid(YearMonth.from(t), d.first)
        for (c in 0 until 7) {
            sc.textMid(d.first.plus(c.toLong()).narrow(d.locale), 212f + c * 27f, 36f, 14f, GlassColors.WHITE, f.semibold)
        }
        val pitch = if (g.weeks > 1) minOf(30f, (186f - 70f) / (g.weeks - 1)) else 30f
        for (w in 0 until g.weeks) for (c in 0 until 7) {
            val day = g.dayAt(w, c) ?: continue
            val cx = 212f + c * 27f
            val cy = 70f + w * pitch
            if (day == t.dayOfMonth) {
                sc.disc(cx, cy, 12.5f, d.accent)
                sc.textMid(day.toString(), cx, cy, 15f, GlassColors.INK, f.bold)
            } else sc.textMid(day.toString(), cx, cy, 15f, GlassColors.WHITE, f.medium)
        }
    }

    // Live: system-ticking views. Defined below with the clocks.

    // ---------------------------------------------------------------------------------------
    // Calendar: strip
    // ---------------------------------------------------------------------------------------

    private val calWeekStrip = BitmapDesign("cal_week_strip", "Week strip", null, GlassColors.LIME, 400f, 100f) { sc, d ->
        val week = CalendarMath.weekDates(d.today, d.first)
        for ((c, date) in week.withIndex()) {
            val cx = 44f + c * 52f
            sc.textMid(date.dayOfWeek.short(d.locale).take(2).uppercase(d.locale), cx, 30f, 13f, GlassColors.WHITE, sc.fonts.semibold)
            if (date == d.today) {
                sc.disc(cx, 66f, 23f, d.accent)
                sc.textMid(date.dayOfMonth.toString(), cx, 66f, 27f, GlassColors.INK, sc.fonts.bold)
            } else sc.textMid(date.dayOfMonth.toString(), cx, 66f, 27f, GlassColors.WHITE, sc.fonts.semibold)
        }
    }

    private val calWeekDots = BitmapDesign("cal_week_dots", "Weekday and week dots", "Resize down to 2x1 for the compact look.", GlassColors.LIME, 200f, 100f) { sc, d ->
        val t = d.today
        sc.text(t.dayOfWeek.full(d.locale).uppercase(d.locale), 20f, 44f, 17f, d.accent, sc.fonts.semibold, Paint.Align.LEFT, 116f)
        sc.text(t.dayOfMonth.toString(), 180f, 46f, 19f, GlassColors.WHITE, sc.fonts.semibold, Paint.Align.RIGHT)
        val pos = CalendarMath.weekdayPosition(t, d.first)
        for (c in 0 until 7) sc.disc(30f + c * 23.3f, 72f, 7f, if (c < pos) GlassColors.WHITE else GlassColors.DOT_OFF)
    }

    val calendarStrip: List<GlassDesign> = listOf(calWeekStrip, calWeekDots)

    // ---------------------------------------------------------------------------------------
    // Clocks (live): TextClock keeps time with no work from Mote.
    // ---------------------------------------------------------------------------------------

    private fun applyFormat(rv: RemoteViews, viewId: Int, fmt: ClockFormat, p24: String, p12: String) {
        when (fmt) {
            ClockFormat.SYSTEM -> Unit // the layout's own pair of formats follows the system setting
            ClockFormat.H24 -> {
                rv.setCharSequence(viewId, "setFormat24Hour", p24)
                rv.setCharSequence(viewId, "setFormat12Hour", p24)
            }
            ClockFormat.H12 -> {
                rv.setCharSequence(viewId, "setFormat24Hour", p12)
                rv.setCharSequence(viewId, "setFormat12Hour", p12)
            }
        }
    }

    private fun clock(id: String, title: String, note: String?, layout: Int, font: Int) =
        LiveDesign(id, title, note, GlassColors.WHITE, font) { ctx, cfg ->
            val rv = RemoteViews(ctx.packageName, layout)
            rv.setTextColor(R.id.glass_clock_text, if (cfg.color != 0) cfg.color else GlassColors.WHITE)
            applyFormat(rv, R.id.glass_clock_text, cfg.clock, "HHmm", "hhmm")
            rv
        }

    val clockWide: List<GlassDesign> = listOf(
        clock("dc_dot", "Dot matrix", null, R.layout.glass_clock_dot, R.font.dotgothic16),
        clock("dc_block", "Pixel block", null, R.layout.glass_clock_block, R.font.silkscreen_bold),
        clock("dc_bubble", "Bubble", null, R.layout.glass_clock_bubble, R.font.chango),
        clock("dc_geo", "Geometric (approximation)", "Font-based look-alike of the geometric design: no orange dots.", R.layout.glass_clock_geo, R.font.rubik_mono_one),
        clock("dc_thin", "Ultra light", null, R.layout.glass_clock_thin, R.font.poppins_extralight)
    )

    val clockHalf: List<GlassDesign> = listOf(
        clock("dc_tall", "Condensed bold", null, R.layout.glass_clock_tall, R.font.bebas_neue),
        clock("dc_tall2", "Condensed heavy", null, R.layout.glass_clock_tall2, R.font.anton)
    )

    /** Calendar design that is built from live views: digital time, date and an analog clock. */
    private val calClockLive = LiveDesign(
        "cal_clock_live", "Time, date and analog clock", "Everything on this design ticks by itself.",
        GlassColors.LIME, R.font.poppins_semibold
    ) { ctx, cfg ->
        val rv = RemoteViews(ctx.packageName, R.layout.glass_calendar_clock)
        val accent = if (cfg.color != 0) cfg.color else GlassColors.LIME
        rv.setTextColor(R.id.glass_cc_day, accent)
        applyFormat(rv, R.id.glass_cc_time, cfg.clock, "HH:mm", "hh:mm")
        rv
    }

    val calendarWide: List<GlassDesign> = listOf(calYearDots, calBigMonth, calClockLive)

    /** Builds the small live time shown on top of [calYearDots]. */
    fun timeOverlay(context: Context, cfg: GlassConfig, sizeSp: Float): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.glass_overlay_time)
        rv.setTextViewTextSize(R.id.glass_ot_time, TypedValue.COMPLEX_UNIT_SP, sizeSp)
        applyFormat(rv, R.id.glass_ot_time, cfg.clock, "HH:mm", "h:mm a")
        return rv
    }
}
