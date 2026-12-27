package com.mote.app.features.glass

import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// =================================================================================================
// Phase 2E-2: Quick Settings designs. Layouts from the reference screenshots:
//   tile "type 1" (icon left, name, state), "type 2" (centred icon, name), "type 4" (icon only),
//   alert sliders 1-4 (ringer mode), volume 1/2, brightness 1/2.
// Everything drawn comes from a QsView read from the phone. Icons are original, drawn with Scene
// primitives. Tiles whose state Android hides say "settings" instead of on/off.
// =================================================================================================

private val Q_DIM = 0x99FFFFFF.toInt()
private val Q_OFF_ICON = 0x55FFFFFF.toInt()
private val Q_TRACK = 0xFF1C1C20.toInt()
private val Q_TRACK_EDGE = 0x88FFFFFF.toInt()
private val Q_DARK_BTN = 0xFF26262B.toInt()
private val Q_DOT = 0xFF4C4C4F.toInt()

private fun arc(cx: Float, cy: Float, rad: Float, fromDeg: Float, toDeg: Float, n: Int = 28): List<Pair<Float, Float>> {
    val pts = ArrayList<Pair<Float, Float>>(n + 1)
    for (i in 0..n) {
        val a = (fromDeg + (toDeg - fromDeg) * i / n) * PI.toFloat() / 180f
        pts.add((cx + rad * cos(a)) to (cy + rad * sin(a)))
    }
    return pts
}

private fun rot(pts: List<Pair<Float, Float>>, deg: Float): List<Pair<Float, Float>> {
    val a = deg * PI.toFloat() / 180f
    val c = cos(a); val s = sin(a)
    return pts.map { (x, y) -> (x * c - y * s) to (x * s + y * c) }
}

/** Draws the control's icon inside a box of half-size [r] around (cx, cy). [mute] adds the slash to the speaker. */
fun Scene.qsIcon(fn: QsFn, cx: Float, cy: Float, r: Float, color: Int, mute: Boolean = false, cut: Int = GlassColors.LIME) {
    val inner = if (color == GlassColors.INK) cut else GlassColors.INK
    val st = r * 0.17f
    fun P(x: Float, y: Float) = (cx + x * r) to (cy + y * r)
    fun pts(list: List<Pair<Float, Float>>) = list.map { P(it.first, it.second) }
    fun ptsRot(list: List<Pair<Float, Float>>, deg: Float) = pts(rot(list, deg))
    when (fn) {
        QsFn.WIFI -> {
            for (k in 1..3) polyline(arc(cx, cy + 0.7f * r, 0.45f * r * k, -135f, -45f), st, color)
            disc(cx, cy + 0.7f * r, 0.15f * r, color)
        }
        QsFn.AIRPLANE -> fillPoly(ptsRot(listOf(
            0f to -1f, 0.13f to -0.55f, 0.13f to -0.2f, 1f to 0.3f, 1f to 0.55f, 0.13f to 0.27f, 0.13f to 0.65f,
            0.4f to 0.85f, 0.4f to 1f, 0f to 0.9f, -0.4f to 1f, -0.4f to 0.85f, -0.13f to 0.65f, -0.13f to 0.27f,
            -1f to 0.55f, -1f to 0.3f, -0.13f to -0.2f, -0.13f to -0.55f), 45f), color)
        QsFn.ALARM -> {
            ring(cx, cy + 0.12f * r, 0.72f * r, st, color)
            polyline(pts(listOf(0f to -0.35f, 0f to 0.12f, 0.32f to 0.32f)), st, color)
            line(cx - 0.85f * r, cy - 0.55f * r, cx - 0.55f * r, cy - 0.85f * r, st, color)
            line(cx + 0.85f * r, cy - 0.55f * r, cx + 0.55f * r, cy - 0.85f * r, st, color)
        }
        QsFn.BLUETOOTH -> polyline(pts(listOf(-0.5f to -0.45f, 0.5f to 0.45f, 0f to 0.95f, 0f to -0.95f, 0.5f to -0.45f, -0.5f to 0.45f)), st, color)
        QsFn.DARK -> sunIcon(cx, cy, 0.42f * r, st * 0.9f, color)
        QsFn.DATA -> {
            val gx = cx - 0.22f * r; val gy = cy - 0.2f * r; val gr = 0.66f * r
            ring(gx, gy, gr, st * 0.85f, color)
            line(gx - gr, gy, gx + gr, gy, st * 0.7f, color)
            val mer = ArrayList<Pair<Float, Float>>()
            for (i in 0..20) { val t = (-PI / 2 + PI * i / 20).toFloat(); mer.add((gx + 0.3f * r * cos(t)) to (gy + gr * sin(t))) }
            polyline(mer, st * 0.7f, color)
            line(cx + 0.72f * r, cy + 0.98f * r, cx + 0.72f * r, cy + 0.3f * r, st, color)
            polyline(pts(listOf(0.46f to 0.56f, 0.72f to 0.28f, 0.98f to 0.56f)), st, color)
        }
        QsFn.DND -> {
            disc(cx, cy, 0.9f * r, color)
            line(cx - 0.45f * r, cy, cx + 0.45f * r, cy, st * 1.1f, inner)
        }
        QsFn.HOTSPOT -> {
            polyline(arc(cx, cy, 0.92f * r, 130f, 410f, 40), st, color)
            polyline(arc(cx, cy, 0.58f * r, 130f, 410f, 40), st, color)
            disc(cx, cy, 0.26f * r, color)
        }
        QsFn.LOCATION -> {
            disc(cx, cy - 0.3f * r, 0.58f * r, color)
            fillPoly(pts(listOf(-0.5f to 0f, 0f to 1f, 0.5f to 0f)), color)
            disc(cx, cy - 0.3f * r, 0.22f * r, inner)
        }
        QsFn.ROTATE -> {
            val sq = rot(listOf(-0.5f to -0.5f, 0.5f to -0.5f, 0.5f to 0.5f, -0.5f to 0.5f, -0.5f to -0.5f), 20f)
            polyline(pts(sq), st, color)
            polyline(arc(cx, cy, 0.98f * r, 150f, 290f), st * 0.8f, color)
            polyline(pts(listOf(-1.0f to -0.1f, -0.88f to -0.45f, -0.55f to -0.35f)), st * 0.8f, color)
        }
        QsFn.SOUND -> speaker(cx, cy, r, color, mute)
        QsFn.TORCH -> {
            val head = listOf(-0.5f to -0.95f, 0.5f to -0.95f, 0.32f to -0.5f, -0.32f to -0.5f)
            val body = listOf(-0.32f to -0.42f, 0.32f to -0.42f, 0.32f to 0.95f, -0.32f to 0.95f)
            fillPoly(ptsRot(head, 40f), color); fillPoly(ptsRot(body, 40f), color)
            val b = pts(rot(listOf(0f to 0.05f), 40f))[0]
            disc(b.first, b.second, 0.14f * r, inner)
        }
        QsFn.VIBRATE -> {
            fillPoly(pts(listOf(-0.3f to -0.75f, 0.3f to -0.75f, 0.3f to 0.75f, -0.3f to 0.75f)), color)
            polyline(pts(listOf(-0.62f to -0.35f, -0.82f to -0.12f, -0.62f to 0.12f, -0.82f to 0.35f)), st * 0.8f, color)
            polyline(pts(listOf(0.62f to -0.35f, 0.82f to -0.12f, 0.62f to 0.12f, 0.82f to 0.35f)), st * 0.8f, color)
        }
    }
}

private fun Scene.speaker(cx: Float, cy: Float, r: Float, color: Int, mute: Boolean) {
    fun P(x: Float, y: Float) = (cx + x * r) to (cy + y * r)
    fillPoly(listOf(P(-0.95f, -0.3f), P(-0.5f, -0.3f), P(-0.02f, -0.78f), P(-0.02f, 0.78f), P(-0.5f, 0.3f), P(-0.95f, 0.3f)), color)
    if (!mute) {
        polyline(arc(cx + 0.02f * r, cy, 0.45f * r, -50f, 50f, 12), r * 0.15f, color)
        polyline(arc(cx + 0.02f * r, cy, 0.85f * r, -50f, 50f, 12), r * 0.15f, color)
    } else {
        line(cx - 0.9f * r, cy - 0.9f * r, cx + 0.9f * r, cy + 0.9f * r, r * 0.16f, color)
    }
}

private fun QsTap.action(): ZoneAction = when {
    op != null -> ZoneAction.Do("qs", "${op.name}|$arg")
    panel != null -> ZoneAction.OpenPanel(panel.name)
    else -> ZoneAction.Do("qs", "REFRESH")
}

private fun zone(l: Float, t: Float, r: Float, b: Float, tap: QsTap) = Zone(RectF(l, t, r, b), tap.action())

private fun view(d: DesignData) = d.q ?: QsView()
/** Android version used when planning taps. Tests can set [sdkOverride]; on a phone it is the real one. */
object QsEnv {
    @Volatile var sdkOverride: Int? = null
    val sdk: Int get() = sdkOverride ?: Build.VERSION.SDK_INT
}

private val SDK get() = QsEnv.sdk

private fun iconColor(state: QsState, accent: Int) = when (state) {
    QsState.ON -> GlassColors.INK
    QsState.UNAVAILABLE -> Q_OFF_ICON
    else -> GlassColors.WHITE
}

// ---------------------------------------------------------------- tiles

private fun tileDesigns(type: Int, vw: Float, vh: Float, draw: (Scene, DesignData, QsFn, QsView) -> Unit): List<GlassDesign> =
    QsFn.values().map { fn ->
        BitmapDesign(
            QsCatalog.id(type, fn), fn.label, tileNote(fn), GlassColors.LIME, vw, vh,
            zones = { d -> listOf(zone(0f, 0f, vw, vh, QsPlanner.tile(fn, view(d), SDK))) }
        ) { sc, d -> draw(sc, d, fn, view(d)) }
    }

fun tileNote(fn: QsFn): String = when (fn) {
    QsFn.TORCH -> "Real torch state. Tap switches the torch on or off."
    QsFn.ROTATE -> "Real auto-rotate state. Tap switches it after you allow \"Modify system settings\" once; before that it opens that page."
    QsFn.DND -> "Real Do Not Disturb state. Tap switches it after you give Do Not Disturb access once; before that it opens that page."
    QsFn.SOUND -> "Real ringer state. Tap switches between sound and silent (silent needs Do Not Disturb access)."
    QsFn.VIBRATE -> "Real ringer state. Tap switches between vibrate and sound."
    QsFn.WIFI -> "Real Wi-Fi state. Android does not let apps switch Wi-Fi, so a tap opens the internet panel."
    QsFn.DATA -> "Android hides the mobile-data switch: this shows \"on\" only while the phone is using mobile data, otherwise \"settings\". A tap opens the internet panel."
    QsFn.BLUETOOTH -> "Real Bluetooth state. Android does not let apps switch Bluetooth, so a tap opens Bluetooth settings."
    QsFn.AIRPLANE -> "Real airplane-mode state. Android does not let apps change it, so a tap opens its settings."
    QsFn.LOCATION -> "Real location state. A tap opens location settings; apps cannot switch it."
    QsFn.DARK -> "Real dark-theme state. Apps cannot change it, so a tap opens display settings."
    QsFn.ALARM -> "On when an alarm is set. A tap opens your alarms."
    QsFn.HOTSPOT -> "Android does not let apps see or change the hotspot, so this always says \"settings\" and a tap opens network settings."
}

private fun Scene.subColor(s: QsState, accent: Int) = if (s == QsState.ON) 0xB30A0A0C.toInt() else Q_DIM

object QsDesigns {
    // Type 1: icon at the left, name, state below
    val tilesWide: List<GlassDesign> = tileDesigns(QsCatalog.TYPE_WIDE, 300f, 136f) { sc, d, fn, v ->
        val s = v.state(fn)
        val on = s == QsState.ON
        if (on) sc.fillPanel(d.accent)
        sc.qsIcon(fn, 62f, 68f, 25f, iconColor(s, d.accent), cut = d.accent)
        sc.text(fn.shortLabel, 188f, 66f, 30f, if (on) GlassColors.INK else GlassColors.WHITE, sc.fonts.systemBold, Paint.Align.CENTER, 172f)
        sc.text(QsMath.sub(s), 188f, 96f, 20f, sc.subColor(s, d.accent), sc.fonts.system, Paint.Align.CENTER, 172f)
    }

    // Type 2: centred icon, name under it
    val tilesSquare: List<GlassDesign> = tileDesigns(QsCatalog.TYPE_SQUARE, 200f, 200f) { sc, d, fn, v ->
        val s = v.state(fn)
        val on = s == QsState.ON
        if (on) sc.fillPanel(d.accent)
        sc.qsIcon(fn, 100f, 76f, 32f, iconColor(s, d.accent), cut = d.accent)
        sc.text(fn.label, 100f, 142f, 23f, if (on) GlassColors.INK else GlassColors.WHITE, sc.fonts.systemBold, Paint.Align.CENTER, 176f)
        sc.text(QsMath.sub(s), 100f, 168f, 16f, sc.subColor(s, d.accent), sc.fonts.system, Paint.Align.CENTER, 176f)
    }

    // Type 4: icon only
    val tilesPill: List<GlassDesign> = tileDesigns(QsCatalog.TYPE_PILL, 300f, 136f) { sc, d, fn, v ->
        val s = v.state(fn)
        val hint = s == QsState.UNKNOWN || s == QsState.UNAVAILABLE
        if (s == QsState.ON) sc.fillPanel(d.accent)
        sc.qsIcon(fn, 150f, if (hint) 58f else 68f, 28f, iconColor(s, d.accent), cut = d.accent)
        if (hint) sc.text(QsMath.sub(s), 150f, 112f, 15f, Q_DIM, sc.fonts.regular, Paint.Align.CENTER, 200f)
    }

    // ---------------------------------------------------------------- shared slider bits

    private fun Scene.modeIcon(r: Ringer?, cx: Float, cy: Float, size: Float, color: Int) = when (r) {
        Ringer.SILENT -> qsIcon(QsFn.SOUND, cx, cy, size, color, mute = true)
        Ringer.VIBRATE -> qsIcon(QsFn.VIBRATE, cx, cy, size, color)
        else -> qsIcon(QsFn.SOUND, cx, cy, size, color)
    }

    // Alert slider 1 (wide, silent | vibrate | sound left to right) and 2 (tall, top to bottom)
    private fun alertSlider(id: String, title: String, note: String, vw: Float, vh: Float, horizontal: Boolean): GlassDesign =
        BitmapDesign(id, title, note, GlassColors.LIME, vw, vh, zones = { d ->
            val v = view(d)
            (0..2).map { i ->
                val tap = QsPlanner.ringer(QsMath.ringerAt(i)!!, v, SDK)
                if (horizontal) zone(34f + i * 77.3f, 20f, 34f + (i + 1) * 77.3f, vh - 20f, tap)
                else zone(14f, 14f + i * 70.7f, 96f, 14f + (i + 1) * 70.7f, tap)
            }
        }) { sc, d ->
            val v = view(d)
            val pos = QsMath.ringerPosition(v.ringer)
            if (horizontal) {
                sc.roundRect(34f, 26f, 266f, 110f, 42f, Q_TRACK); sc.roundRectStroke(34f, 26f, 266f, 110f, 42f, 1.6f, Q_TRACK_EDGE)
            } else {
                sc.roundRect(22f, 14f, 88f, 226f, 33f, Q_TRACK); sc.roundRectStroke(22f, 14f, 88f, 226f, 33f, 1.6f, Q_TRACK_EDGE)
            }
            for (i in 0..2) {
                val x = if (horizontal) 77f + i * 73f else 55f
                val y = if (horizontal) vh / 2f else 49f + i * 71f
                if (i == pos) {
                    sc.disc(x, y, if (horizontal) 33f else 27f, d.accent)
                    sc.modeIcon(v.ringer, x, y, if (horizontal) 17f else 14f, GlassColors.INK)
                } else if (pos >= 0) sc.disc(x, y, 5.5f, Q_DOT)
            }
            if (pos < 0) sc.text("N/A", vw / 2f, vh / 2f + 8f, 24f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.CENTER, vw - 20f)
        }

    // Alert slider 3 (round button + label + three position marks) and 4 (three buttons)
    private val alert3 = BitmapDesign(
        "alert_3", "Alert Slider 3", "Shows the real ringer mode. Tap to move to the next mode: silent, vibrate, sound.", GlassColors.LIME, 200f, 200f,
        zones = { d -> val v = view(d); listOf(zone(0f, 0f, 200f, 200f, QsPlanner.ringer(QsMath.nextRinger(v.ringer) ?: Ringer.NORMAL, v, SDK).let { if (v.ringer == null) QsTap.None else it })) }
    ) { sc, d ->
        val v = view(d)
        sc.disc(100f, 72f, 46f, if (v.ringer == null) Q_DARK_BTN else d.accent)
        if (v.ringer != null) sc.modeIcon(v.ringer, 100f, 72f, 23f, GlassColors.INK)
        sc.text(QsMath.ringerLabel(v.ringer), 100f, 150f, 24f, GlassColors.WHITE, sc.fonts.semibold, Paint.Align.CENTER, 176f)
        // marks in the order of the reference: sound, vibrate, silent
        val active = 2 - QsMath.ringerPosition(v.ringer)
        for (i in 0..2) {
            val x = 80f + i * 20f
            if (v.ringer != null && i == active) sc.roundRect(x - 12f, 168f, x + 12f, 177f, 4.5f, d.accent) else sc.disc(x, 172.5f, 4.5f, GlassColors.WHITE)
        }
    }

    private val alert4 = BitmapDesign(
        "alert_4", "Alert Slider 4", "Three buttons for the real ringer mode; the current one is lit. Silent needs Do Not Disturb access.", GlassColors.LIME, 200f, 200f,
        zones = { d ->
            val v = view(d)
            listOf(
                zone(30f, 28f, 100f, 172f, QsPlanner.ringer(Ringer.NORMAL, v, SDK)),
                zone(106f, 28f, 172f, 98f, QsPlanner.ringer(Ringer.VIBRATE, v, SDK)),
                zone(106f, 102f, 172f, 172f, QsPlanner.ringer(Ringer.SILENT, v, SDK))
            )
        }
    ) { sc, d ->
        val v = view(d)
        fun on(r: Ringer) = v.ringer == r
        sc.roundRect(34f, 30f, 98f, 170f, 32f, if (on(Ringer.NORMAL)) d.accent else Q_DARK_BTN)
        sc.qsIcon(QsFn.SOUND, 66f, 100f, 22f, if (on(Ringer.NORMAL)) GlassColors.INK else GlassColors.WHITE)
        sc.disc(140f, 66f, 32f, if (on(Ringer.VIBRATE)) d.accent else Q_DARK_BTN)
        sc.qsIcon(QsFn.VIBRATE, 140f, 66f, 16f, if (on(Ringer.VIBRATE)) GlassColors.INK else GlassColors.WHITE)
        sc.disc(140f, 134f, 32f, if (on(Ringer.SILENT)) d.accent else Q_DARK_BTN)
        sc.qsIcon(QsFn.SOUND, 140f, 134f, 16f, if (on(Ringer.SILENT)) GlassColors.INK else GlassColors.WHITE, mute = true)
        if (v.ringer == null) sc.text("N/A", 100f, 192f, 14f, Q_DIM, sc.fonts.regular, Paint.Align.CENTER, 120f)
    }

    // ---------------------------------------------------------------- volume and brightness bars

    private fun Scene.barH(d: DesignData, l: Float, t: Float, r: Float, b: Float, frac: Float, name: String, pct: Int?, minus: Boolean, hint: String?) {
        val h = b - t; val rad = h / 2f
        roundRect(l, t, r, b, rad, Q_TRACK); roundRectStroke(l, t, r, b, rad, 1.6f, Q_TRACK_EDGE)
        val lit = pct != null && pct > 0
        val fr = if (!lit) l else l + maxOf(h, (r - l) * frac)
        if (lit) {
            roundRect(l, t, fr, b, rad, d.accent)
            if (frac < 1f) fillPoly(listOf((fr - rad) to t, fr to t, fr to b, (fr - rad) to b), d.accent)
        }
        val wide = lit && (fr - l) >= 120f
        val ty = (t + b) / 2f
        if (pct == null) {
            text("$name N/A", (l + r) / 2f, ty + 6f, 18f, GlassColors.WHITE, fonts.bold, Paint.Align.CENTER, r - l - 100f)
        } else if (wide) {
            val rx = minOf(fr - 12f, r - 52f)   // keep clear of the "+"
            text(name, rx, ty - 6f, 15f, GlassColors.INK, fonts.medium, Paint.Align.RIGHT, 100f)
            text("$pct%", rx, ty + 24f, 32f, GlassColors.INK, fonts.bold, Paint.Align.RIGHT, 100f)
        } else {
            val lx = maxOf(fr + 12f, l + 54f)   // keep clear of the "-"
            text(name, lx, ty - 6f, 15f, GlassColors.WHITE, fonts.medium, Paint.Align.LEFT, 100f)
            text("$pct%", lx, ty + 24f, 32f, GlassColors.WHITE, fonts.bold, Paint.Align.LEFT, 100f)
        }
        val minusOnLime = lit && (fr - l) >= 60f
        if (minus) line(l + 20f, ty, l + 36f, ty, 3.4f, if (minusOnLime) GlassColors.INK else GlassColors.WHITE)
        line(r - 36f, ty, r - 20f, ty, 3.4f, GlassColors.WHITE)
        line(r - 28f, ty - 8f, r - 28f, ty + 8f, 3.4f, GlassColors.WHITE)
        if (hint != null) text(hint, (l + r) / 2f, b + 17f, 12f, Q_DIM, fonts.regular, Paint.Align.CENTER, r - l)
    }

    private fun Scene.barV(d: DesignData, l: Float, t: Float, r: Float, b: Float, frac: Float, name: String, pct: Int?, hint: String?) {
        val w = r - l; val rad = w / 2f
        roundRect(l, t, r, b, rad, Q_TRACK); roundRectStroke(l, t, r, b, rad, 1.6f, Q_TRACK_EDGE)
        val lit = pct != null && pct > 0
        val ft = if (!lit) b else b - maxOf(w, (b - t) * frac)
        if (lit) {
            roundRect(l, ft, r, b, rad, d.accent)
            if (frac < 1f) fillPoly(listOf(l to ft, r to ft, r to ft + rad, l to ft + rad), d.accent)
        }
        val cx = (l + r) / 2f
        if (pct == null) {
            text("N/A", cx, (t + b) / 2f + 8f, 22f, GlassColors.WHITE, fonts.bold, Paint.Align.CENTER, w - 8f)
        } else {
            val inFill = lit && (b - ft) >= 110f
            val col = if (inFill) GlassColors.INK else GlassColors.WHITE
            val cy = if (inFill) ft + (b - 40f - ft) / 2f + 6f else (t + ft) / 2f + 6f
            text(name, cx, cy - 8f, 13f, col, fonts.medium, Paint.Align.CENTER, w - 8f)
            text("$pct%", cx, cy + 22f, 26f, col, fonts.bold, Paint.Align.CENTER, w - 8f)
        }
        line(cx - 8f, t + 28f, cx + 8f, t + 28f, 3.4f, GlassColors.WHITE)
        line(cx, t + 20f, cx, t + 36f, 3.4f, GlassColors.WHITE)
        line(cx - 8f, b - 28f, cx + 8f, b - 28f, 3.4f, if (lit && (b - ft) > 60f) GlassColors.INK else GlassColors.WHITE)
        if (hint != null) text(hint, cx, b + 10f, 10f, Q_DIM, fonts.regular, Paint.Align.CENTER, 100f)
    }

    private fun volumeWide() = BitmapDesign(
        "volume_1", "Volume Control 1", "Media volume. Tap the right half for up, the left half for down.", GlassColors.LIME, 300f, 137f,
        zones = { d -> val v = view(d); listOf(zone(24f, 22f, 150f, 108f, QsPlanner.volumeStep(false, v)), zone(150f, 22f, 276f, 108f, QsPlanner.volumeStep(true, v))) }
    ) { sc, d -> val v = view(d); sc.barH(d, 26f, 28f, 274f, 104f, QsMath.fraction(v.volume), "Volume", v.volume, true, null) }

    private fun volumeTall() = BitmapDesign(
        "volume_2", "Volume Control 2", "Media volume. Tap the top half for up, the bottom half for down.", GlassColors.LIME, 110f, 240f,
        zones = { d -> val v = view(d); listOf(zone(10f, 10f, 100f, 120f, QsPlanner.volumeStep(true, v)), zone(10f, 120f, 100f, 230f, QsPlanner.volumeStep(false, v))) }
    ) { sc, d -> val v = view(d); sc.barV(d, 24f, 14f, 86f, 226f, QsMath.fraction(v.volume), "Volume", v.volume, null) }

    private fun brightHint(v: QsView) = if (v.brightness != null && !v.canWriteSettings) "Tap to allow changes" else null

    private fun brightnessWide() = BitmapDesign(
        "brightness_1", "Brightness Control 1", "Screen brightness. Needs \"Modify system settings\" once; until then a tap opens that page. Right half brighter, left half dimmer.", GlassColors.LIME, 300f, 137f,
        zones = { d -> val v = view(d); listOf(zone(24f, 22f, 150f, 108f, QsPlanner.brightnessStep(false, v)), zone(150f, 22f, 276f, 108f, QsPlanner.brightnessStep(true, v))) }
    ) { sc, d -> val v = view(d); sc.barH(d, 26f, 24f, 274f, 98f, QsMath.fraction(v.brightness), "Brightness", v.brightness, true, brightHint(v)) }

    private fun brightnessTall() = BitmapDesign(
        "brightness_2", "Brightness Control 2", "Screen brightness. Needs \"Modify system settings\" once; until then a tap opens that page. Top half brighter, bottom half dimmer.", GlassColors.LIME, 110f, 240f,
        zones = { d -> val v = view(d); listOf(zone(10f, 10f, 100f, 120f, QsPlanner.brightnessStep(true, v)), zone(10f, 120f, 100f, 230f, QsPlanner.brightnessStep(false, v))) }
    ) { sc, d -> val v = view(d); sc.barV(d, 24f, 14f, 86f, 220f, QsMath.fraction(v.brightness), "Brightness", v.brightness, brightHint(v)?.let { "tap to allow" }) }

    val slidersWide: List<GlassDesign> = listOf(
        alertSlider("alert_1", "Alert Slider 1", "Shows the real ringer mode. Tap silent, vibrate or sound. Silent needs Do Not Disturb access.", 300f, 137f, true),
        volumeWide(), brightnessWide()
    )
    val slidersTall: List<GlassDesign> = listOf(
        alertSlider("alert_2", "Alert Slider 2", "Shows the real ringer mode. Tap silent, vibrate or sound. Silent needs Do Not Disturb access.", 110f, 240f, false),
        volumeTall(), brightnessTall()
    )
    val alertSquare: List<GlassDesign> = listOf(alert3, alert4)
}
