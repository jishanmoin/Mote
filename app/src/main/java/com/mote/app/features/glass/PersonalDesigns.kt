package com.mote.app.features.glass

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import java.time.format.DateTimeFormatter
import java.util.Locale

// =================================================================================================
// Phase 2D designs: personal card, countdowns, text plates, habit streak, year progress, event
// countdown, QR code, bookmarks. Every design reads only a PersonalView (the person's own stored
// data and the device date). Anything missing is drawn as an honest empty state, never a stand-in.
// =================================================================================================

/** The person's data as one design needs it, resolved for one widget. */
class PersonalView(
    val card: PersonalCard = PersonalCard(),
    val avatar: Bitmap? = null,
    val event: EventItem? = null,
    val habit: Habit? = null,
    val plate: List<String> = emptyList(),
    val qr: QrCode? = null,
    val qrTitle: String = "",
    /** Why there is no QR code, when the person's content is invalid (shown instead of a picture). */
    val qrProblem: String? = null,
    val bookmarks: List<Bookmark> = emptyList()
) {
    companion object {
        fun build(data: PersonalData, cfg: GlassConfig, kind: GlassKind, avatar: Bitmap?, locale: Locale): PersonalView = when (kind) {
            GlassKind.PERSONAL_CARD -> PersonalView(card = data.card, avatar = if (data.card.hasPhoto) avatar else null)
            GlassKind.COUNTDOWN, GlassKind.EVENT_COUNTDOWN -> PersonalView(event = data.event(cfg.ref))
            GlassKind.HABIT_STREAK -> PersonalView(habit = data.habit(cfg.ref))
            GlassKind.TEXT_PLATE_WIDE, GlassKind.TEXT_PLATE_SQUARE -> PersonalView(plate = PlateText.lines(cfg.text, locale))
            GlassKind.QR_CODE -> {
                val item = data.qr(cfg.ref)
                PersonalView(
                    qr = item?.code(), qrTitle = item?.title.orEmpty(),
                    qrProblem = item?.let { if (it.payload().ok) null else it.payload().error }
                )
            }
            GlassKind.BOOKMARKS -> PersonalView(bookmarks = data.bookmarks)
            else -> PersonalView()
        }
    }
}

private val DIM = 0x99FFFFFF.toInt()
private val FAINT = 0x66FFFFFF.toInt()
private val DISC = 0xFF2A2A2E.toInt()
private val OLIVE = 0xFF5F7A14.toInt()
private val TRACK = 0xFF26262A.toInt()
private val CHIP = 0xFF141418.toInt()

private fun Scene.emptyNote(vw: Float, vh: Float, title: String, hint: String) {
    text(title, vw / 2f, vh * 0.48f, vh * 0.12f, GlassColors.WHITE, fonts.semibold, Paint.Align.CENTER, vw * 0.85f)
    text(hint, vw / 2f, vh * 0.48f + vh * 0.12f, vh * 0.085f, DIM, fonts.regular, Paint.Align.CENTER, vw * 0.85f)
}

private fun Scene.fillBar(l: Float, t: Float, r: Float, b: Float, fraction: Float, accent: Int, track: Int = TRACK) {
    val rad = (b - t) / 2f
    roundRect(l, t, r, b, rad, track)
    if (fraction > 0f) roundRect(l, t, l + maxOf(b - t, (r - l) * fraction.coerceIn(0f, 1f)), b, rad, accent)
}

private fun Scene.check(cx: Float, cy: Float, size: Float, stroke: Float, color: Int) {
    polyline(listOf((cx - size * 0.5f) to (cy + size * 0.02f), (cx - size * 0.12f) to (cy + size * 0.4f), (cx + size * 0.52f) to (cy - size * 0.38f)), stroke, color)
}

// ---- glyphs for the three card buttons (original drawings, not brand logos) ----

private fun Scene.glyph(kind: CardLinkKind, cx: Float, cy: Float, color: Int) {
    when (kind) {
        CardLinkKind.WEB -> {
            ring(cx, cy, 10f, 2.2f, color)
            line(cx - 10f, cy, cx + 10f, cy, 2f, color)
            line(cx, cy - 10f, cx, cy + 10f, 2f, color)
            val left = ArrayList<Pair<Float, Float>>()
            val right = ArrayList<Pair<Float, Float>>()
            for (i in 0..16) {
                val a = Math.PI * (i / 16.0 - 0.5)
                left.add((cx - 5.5 * Math.cos(a)).toFloat() to (cy + 10.0 * Math.sin(a)).toFloat())
                right.add((cx + 5.5 * Math.cos(a)).toFloat() to (cy + 10.0 * Math.sin(a)).toFloat())
            }
            polyline(left, 2f, color); polyline(right, 2f, color)
        }
        CardLinkKind.EMAIL -> {
            roundRectStroke(cx - 11f, cy - 8f, cx + 11f, cy + 8f, 3f, 2.2f, color)
            polyline(listOf((cx - 10f) to (cy - 6f), cx to (cy + 2f), (cx + 10f) to (cy - 6f)), 2.2f, color)
        }
        CardLinkKind.PHONE -> {
            roundRectStroke(cx - 7f, cy - 11f, cx + 7f, cy + 11f, 3.5f, 2.2f, color)
            disc(cx, cy + 7f, 1.8f, color)
        }
    }
}

private val DATE_FMT = "MMM d, yyyy"

object PersonalDesigns {

    // -------------------------------------------------------------------------------------
    // Personal card (wide)
    // -------------------------------------------------------------------------------------
    val personalCard: List<GlassDesign> = listOf(
        BitmapDesign(
            "card_1", "Personal card", "Edit the name, description, photo and up to three buttons in the editor. Everything stays on this phone.",
            GlassColors.LIME, 420f, 110f,
            zones = { d ->
                val links = d.p?.card?.links.orEmpty()
                val z = ArrayList<Zone>()
                links.forEachIndexed { i, l ->
                    val cx = 388f - 56f * (links.size - 1 - i)
                    l.uri()?.let { z.add(Zone(RectF(cx - 24f, 55f - 24f, cx + 24f, 55f + 24f), ZoneAction.OpenUri(it))) }
                }
                z
            }
        ) { sc, d ->
            val card = d.p?.card ?: PersonalCard()
            val empty = card.name.isBlank()
            val av = d.p?.avatar
            if (av != null) sc.image(av, 58f, 55f, 34f) else {
                sc.disc(58f, 55f, 34f, 0xFF2C2C31.toInt())
                sc.ring(58f, 55f, 34f, 2f, d.accent)
                val initial = card.name.trim().take(1).uppercase(d.locale).ifEmpty { "?" }
                sc.textMid(initial, 58f, 55f, 30f, d.accent, sc.fonts.semibold)
            }
            val links = card.links
            val left = if (links.isEmpty()) 408f else 388f - 56f * (links.size - 1) - 30f
            val maxW = left - 108f
            sc.text(if (empty) "Your Name" else card.name, 108f, if (card.bio.isBlank() && !empty) 63f else 54f, 25f,
                if (empty) DIM else GlassColors.WHITE, sc.fonts.bold, Paint.Align.LEFT, maxW)
            val sub = if (empty) "Tap to set up your card" else card.bio
            if (sub.isNotBlank()) sc.text(sub, 108f, 78f, 15f, DIM, sc.fonts.regular, Paint.Align.LEFT, maxW)
            links.forEachIndexed { i, l ->
                val cx = 388f - 56f * (links.size - 1 - i)
                sc.disc(cx, 55f, 24f, d.accent)
                sc.glyph(l.kind, cx, 55f, GlassColors.INK)
            }
        }
    )

    // -------------------------------------------------------------------------------------
    // Countdown (square): birthday style and anniversary style (with progress bar)
    // -------------------------------------------------------------------------------------
    private fun Scene.countdownText(d: DesignData, vw: Float, numY: Float, numSize: Float, labelY: Float) {
        val e = d.p?.event
        if (e == null) {
            emptyNote(vw, 200f, "No event", "Tap to choose one")
            return
        }
        val r = CountdownMath.remaining(d.today, e)
        text(e.name.ifBlank { "Event" }, vw / 2f, 46f, 26f, GlassColors.WHITE, fonts.regular, Paint.Align.CENTER, 160f)
        val abs = Math.abs(r.days)
        text(abs.toString(), vw / 2f, numY, numSize, d.accent, fonts.bold, Paint.Align.CENTER, 160f)
        val label = when {
            r.isToday -> "It's today"
            r.isPast -> if (abs == 1L) "Day Ago" else "Days Ago"
            else -> if (abs == 1L) "Day Remains" else "Days Remains"
        }
        text(label, vw / 2f, labelY, 22f, GlassColors.WHITE, fonts.regular, Paint.Align.CENTER, 160f)
    }

    val countdown: List<GlassDesign> = listOf(
        BitmapDesign(
            "cd_birthday", "Birthday", "Days remaining to the date you choose. Yearly events (birthdays) repeat every year.",
            GlassColors.LIME, 200f, 200f, zones = { listOf(Zone(RectF(0f, 0f, 200f, 200f), ZoneAction.Edit)) }
        ) { sc, d -> sc.countdownText(d, 200f, 134f, 84f, 176f) },
        BitmapDesign(
            "cd_anniversary", "Anniversary (with bar)", "The bar shows how far you are from the start date to the event. For yearly events it is the time since the last one.",
            GlassColors.LIME, 200f, 200f, zones = { listOf(Zone(RectF(0f, 0f, 200f, 200f), ZoneAction.Edit)) }
        ) { sc, d ->
            sc.countdownText(d, 200f, 116f, 70f, 178f)
            val e = d.p?.event
            if (e != null) {
                val r = CountdownMath.remaining(d.today, e)
                sc.fillBar(28f, 132f, 172f, 150f, r.progress, d.accent, CHIP)
                sc.roundRectStroke(28f, 132f, 172f, 150f, 9f, 1.6f, 0x80FFFFFF.toInt())
            }
        }
    )

    // -------------------------------------------------------------------------------------
    // Event countdown (square, vertical bar)
    // -------------------------------------------------------------------------------------
    val eventCountdown: List<GlassDesign> = listOf(
        BitmapDesign(
            "event_bar", "Event countdown", "The bar fills as the event comes closer. One-off events fill from the day you created them; yearly events from the last one.",
            GlassColors.LIME, 200f, 200f, zones = { listOf(Zone(RectF(0f, 0f, 200f, 200f), ZoneAction.Edit)) }
        ) { sc, d ->
            val e = d.p?.event
            if (e == null) { sc.emptyNote(200f, 200f, "No event", "Tap to choose one"); return@BitmapDesign }
            val r = CountdownMath.remaining(d.today, e)
            val top = 26f; val bottom = 174f
            sc.roundRect(30f, top, 58f, bottom, 14f, OLIVE)
            val h = (bottom - top) * r.progress
            if (h > 0f) sc.roundRect(30f, bottom - maxOf(h, 28f), 58f, bottom, 14f, d.accent)
            sc.text(e.name.ifBlank { "EVENT" }.uppercase(d.locale), 76f, 56f, 22f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.LEFT, 112f)
            sc.text(r.target.format(DateTimeFormatter.ofPattern(DATE_FMT, d.locale)).uppercase(d.locale), 76f, 76f, 12f, DIM, sc.fonts.regular, Paint.Align.LEFT, 112f)
            val abs = Math.abs(r.days)
            sc.text(abs.toString(), 76f, 142f, 62f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.LEFT, 112f)
            val label = when {
                r.isToday -> "TODAY"
                r.isPast -> if (abs == 1L) "DAY AGO" else "DAYS AGO"
                else -> if (abs == 1L) "DAY LEFT" else "DAYS LEFT"
            }
            sc.text(label, 76f, 170f, 17f, d.accent, sc.fonts.bold, Paint.Align.LEFT, 112f)
        }
    )

    // -------------------------------------------------------------------------------------
    // Text plates
    // -------------------------------------------------------------------------------------
    private fun Scene.plate(d: DesignData, vw: Float, vh: Float, sizes: FloatArray, maxW: Float) {
        val lines = d.p?.plate.orEmpty().ifEmpty { listOf("YOUR TEXT") }
        val size = sizes[lines.size - 1]
        val pitch = size * 1.25f
        val first = vh / 2f - pitch * (lines.size - 1) / 2f
        lines.forEachIndexed { i, t -> textMid(t, vw / 2f, first + i * pitch, size, GlassColors.WHITE, fonts.bold, Paint.Align.CENTER, maxW) }
    }

    val plateWide: List<GlassDesign> = listOf(
        BitmapDesign(
            "plate_wide", "Text plate (wide)", "Your own text, up to three lines. Resize the widget and the text scales with it.",
            GlassColors.WHITE, 300f, 140f, zones = { listOf(Zone(RectF(0f, 0f, 300f, 140f), ZoneAction.Edit)) }
        ) { sc, d -> sc.plate(d, 300f, 140f, floatArrayOf(46f, 38f, 30f), 260f) }
    )

    val plateSquare: List<GlassDesign> = listOf(
        BitmapDesign(
            "plate_square", "Text plate (square)", "Your own text, up to three lines. Resize the widget and the text scales with it.",
            GlassColors.WHITE, 200f, 200f, zones = { listOf(Zone(RectF(0f, 0f, 200f, 200f), ZoneAction.Edit)) }
        ) { sc, d -> sc.plate(d, 200f, 200f, floatArrayOf(38f, 32f, 26f), 168f) }
    )

    // -------------------------------------------------------------------------------------
    // Habit streak (wide)
    // -------------------------------------------------------------------------------------
    val habitStreak: List<GlassDesign> = listOf(
        BitmapDesign(
            "habit_week", "Habit streak", "Tap the round button to tick off today (tap again to undo). The streak counts consecutive days ending today.",
            GlassColors.LIME, 400f, 140f,
            zones = { d ->
                val h = d.p?.habit
                if (h == null) listOf(Zone(RectF(0f, 0f, 400f, 140f), ZoneAction.Edit))
                else listOf(Zone(RectF(310f, 34f, 394f, 106f), ZoneAction.CheckIn(h.id)), Zone(RectF(0f, 0f, 300f, 140f), ZoneAction.Edit))
            }
        ) { sc, d ->
            val h = d.p?.habit
            val todayEpoch = d.today.toEpochDay()
            val done = h?.done.orEmpty()
            val title = (h?.name?.ifBlank { "HABIT" } ?: "NO HABIT YET").uppercase(d.locale)
            val streakText = if (h == null) "" else HabitMath.streakText(HabitMath.currentStreak(done, todayEpoch))
            val titleW = minOf(sc.measure(title, 20f, sc.fonts.bold), if (streakText.isEmpty()) 280f else 170f)
            sc.text(title, 28f, 46f, 20f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.LEFT, if (streakText.isEmpty()) 280f else 170f)
            if (streakText.isNotEmpty()) sc.text(streakText, 28f + titleW + 10f, 46f, 20f, d.accent, sc.fonts.bold, Paint.Align.LEFT, 290f - titleW - 38f)
            val row = HabitMath.weekRow(done, d.today, d.first)
            row.forEachIndexed { i, c ->
                val cx = 42f + i * 41f
                val letter = c.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, d.locale).uppercase(d.locale)
                when {
                    h == null -> { sc.disc(cx, 94f, 16f, DISC); sc.textMid(letter, cx, 94f, 15f, FAINT, sc.fonts.medium) }
                    c.done -> { sc.disc(cx, 94f, 16f, d.accent); sc.textMid(letter, cx, 94f, 15f, GlassColors.INK, sc.fonts.bold) }
                    c.isToday -> { sc.disc(cx, 94f, 16f, DISC); sc.ring(cx, 94f, 15f, 2f, d.accent); sc.textMid(letter, cx, 94f, 15f, GlassColors.WHITE, sc.fonts.bold) }
                    c.isFuture -> { sc.disc(cx, 94f, 16f, DISC); sc.textMid(letter, cx, 94f, 15f, FAINT, sc.fonts.medium) }
                    else -> { sc.disc(cx, 94f, 16f, DISC); sc.textMid(letter, cx, 94f, 15f, DIM, sc.fonts.medium) }
                }
            }
            val doneToday = todayEpoch in done
            if (doneToday) sc.disc(352f, 70f, 36f, d.accent) else {
                sc.glassTile(316f, 34f, 388f, 106f, 36f, 1.6f)
            }
            sc.check(352f, 70f, 34f, 5f, if (doneToday) GlassColors.INK else d.accent)
            if (h == null) sc.text("Tap to choose a habit", 28f, 124f, 13f, DIM, sc.fonts.regular, Paint.Align.LEFT, 260f)
        }
    )

    // -------------------------------------------------------------------------------------
    // Year progress (wide)
    // -------------------------------------------------------------------------------------
    val yearProgress: List<GlassDesign> = listOf(
        BitmapDesign(
            "year_bar", "Year progress", "Real progress through the current year (leap years included). Updates every midnight.",
            GlassColors.LIME, 420f, 130f
        ) { sc, d ->
            val t = d.today
            // hourglass icon
            val ix = 40f; val iy = 40f
            sc.line(ix - 11f, iy - 15f, ix + 11f, iy - 15f, 2.6f, d.accent)
            sc.line(ix - 11f, iy + 15f, ix + 11f, iy + 15f, 2.6f, d.accent)
            sc.polyline(listOf((ix - 8f) to (iy - 15f), ix to iy, (ix - 8f) to (iy + 15f)), 2.4f, d.accent)
            sc.polyline(listOf((ix + 8f) to (iy - 15f), ix to iy, (ix + 8f) to (iy + 15f)), 2.4f, d.accent)
            sc.fillPoly(listOf((ix - 6f) to (iy + 14f), (ix + 6f) to (iy + 14f), ix to (iy + 5f)), d.accent)
            sc.text("${t.year} PROGRESS", 68f, 48f, 21f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.LEFT, 190f)
            sc.text(YearMath.percentText(t), 396f, 48f, 34f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.RIGHT, 130f)
            sc.text(YearMath.dayText(t), 396f, 72f, 14f, DIM, sc.fonts.regular, Paint.Align.RIGHT, 130f)
            sc.fillBar(26f, 92f, 394f, 108f, YearMath.fraction(t), d.accent)
        }
    )

    // -------------------------------------------------------------------------------------
    // QR code (square): the reference look (light modules on a dark panel) and a standard one
    // -------------------------------------------------------------------------------------
    private fun Scene.qrBody(d: DesignData, lightOnDark: Boolean) {
        val v = d.p
        val title = v?.qrTitle.orEmpty()
        text(title.ifBlank { "QR code" }, 100f, 34f, 18f, GlassColors.WHITE, fonts.semibold, Paint.Align.CENTER, 160f)
        val panelFill = if (lightOnDark) CHIP else GlassColors.WHITE
        roundRect(28f, 48f, 172f, 188f, 16f, panelFill)
        val q = v?.qr
        if (q == null) {
            val msg = if (v?.qrProblem != null) "Invalid content" else "No QR code"
            val hint = if (v?.qrProblem != null) "Tap to fix it" else "Tap to create one"
            text(msg, 100f, 112f, 16f, if (lightOnDark) GlassColors.WHITE else GlassColors.INK, fonts.semibold, Paint.Align.CENTER, 130f)
            text(hint, 100f, 134f, 12f, if (lightOnDark) DIM else 0x99000000.toInt(), fonts.regular, Paint.Align.CENTER, 130f)
            return
        }
        val quiet = if (lightOnDark) 2 else 3
        val cells = q.size + 2 * quiet
        val side = 128f
        val cell = side / cells
        val x0 = 100f - side / 2f
        val y0 = 118f - side / 2f
        val color = if (lightOnDark) GlassColors.WHITE else GlassColors.INK
        val rects = ArrayList<FloatArray>()
        for (y in 0 until q.size) {
            var x = 0
            while (x < q.size) {
                if (!q.get(x, y)) { x++; continue }
                var run = 1
                while (x + run < q.size && q.get(x + run, y)) run++
                val l = x0 + (x + quiet) * cell
                val t = y0 + (y + quiet) * cell
                rects.add(floatArrayOf(l, t, l + run * cell, t + cell))
                x += run
            }
        }
        fillRects(rects, color)
    }

    val qrCode: List<GlassDesign> = listOf(
        BitmapDesign(
            "qr_dark", "QR code (dark, as in the reference)", "Light modules on a dark panel. Most phone cameras read this, but a few older scanners need the standard look below.",
            GlassColors.LIME, 200f, 200f, zones = { listOf(Zone(RectF(0f, 0f, 200f, 200f), ZoneAction.Edit)) }
        ) { sc, d -> sc.qrBody(d, true) },
        BitmapDesign(
            "qr_light", "QR code (standard)", "Dark modules on a white panel: the most widely readable form.",
            GlassColors.LIME, 200f, 200f, zones = { listOf(Zone(RectF(0f, 0f, 200f, 200f), ZoneAction.Edit)) }
        ) { sc, d -> sc.qrBody(d, false) }
    )

    // -------------------------------------------------------------------------------------
    // Bookmarks (square). The reference shows only part of this card, so the rows are laid out
    // from what is visible (lime title at the top, list below); see KNOWN_LIMITATIONS.md.
    // -------------------------------------------------------------------------------------
    private const val ROWS = 4
    private fun rowY(i: Int) = 76f + 32f * i

    val bookmarks: List<GlassDesign> = listOf(
        BitmapDesign(
            "bookmarks_list", "Bookmarks", "Shows your first four bookmarks. Tap one to open it; tap the title to edit the list.",
            GlassColors.LIME, 200f, 200f,
            zones = { d ->
                val z = ArrayList<Zone>()
                d.p?.bookmarks.orEmpty().take(ROWS).forEachIndexed { i, b ->
                    z.add(Zone(RectF(12f, rowY(i) - 15f, 188f, rowY(i) + 15f), ZoneAction.OpenUri(b.url)))
                }
                z.add(Zone(RectF(0f, 0f, 200f, 54f), ZoneAction.Edit))
                if (d.p?.bookmarks.isNullOrEmpty()) z.add(Zone(RectF(0f, 54f, 200f, 200f), ZoneAction.Edit))
                z
            }
        ) { sc, d ->
            val list = d.p?.bookmarks.orEmpty()
            sc.text("Bookmarks", 22f, 40f, 20f, d.accent, sc.fonts.semibold, Paint.Align.LEFT, 112f)
            if (list.size > ROWS) sc.text("+${list.size - ROWS} more", 184f, 38f, 11f, DIM, sc.fonts.regular, Paint.Align.RIGHT, 46f)
            if (list.isEmpty()) {
                sc.text("No bookmarks yet", 100f, 112f, 16f, GlassColors.WHITE, sc.fonts.semibold, Paint.Align.CENTER, 170f)
                sc.text("Tap to add one", 100f, 134f, 13f, DIM, sc.fonts.regular, Paint.Align.CENTER, 170f)
                return@BitmapDesign
            }
            list.take(ROWS).forEachIndexed { i, b ->
                val y = rowY(i)
                sc.disc(32f, y, 12f, DISC)
                sc.textMid(b.title.trim().take(1).uppercase(d.locale).ifEmpty { "?" }, 32f, y, 13f, d.accent, sc.fonts.bold)
                sc.text(b.title.ifBlank { UrlRules.displayHost(b.url) }, 52f, y - 1f, 14f, GlassColors.WHITE, sc.fonts.medium, Paint.Align.LEFT, 128f)
                sc.text(UrlRules.displayHost(b.url), 52f, y + 12f, 10f, DIM, sc.fonts.regular, Paint.Align.LEFT, 128f)
            }
        }
    )
}
