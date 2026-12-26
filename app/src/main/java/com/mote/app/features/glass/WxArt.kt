package com.mote.app.features.glass

import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.sin

/** Colours of the weather artwork: bright lime pieces on olive bodies, as in the reference designs. */
object WxColors {
    const val OLIVE: Int = 0xFF5F7A14.toInt()
    const val OLIVE_DIM: Int = 0xFF3F5210.toInt()
    const val TILE_TEXT: Int = 0xFFFFFFFF.toInt()
    const val TRACK: Int = 0xFF26262A.toInt()
    val SCALE = listOf(
        0.00f to 0xFF3DDC4A.toInt(),
        0.25f to 0xFFE8E01C.toInt(),
        0.50f to 0xFFFF9F0A.toInt(),
        0.75f to 0xFFFF3B30.toInt(),
        1.00f to 0xFFA020C0.toInt()
    )
}

/**
 * The weather pictures. [size] is the width of the picture in design units; every picture is
 * centred on (cx, cy). Day sun = olive scalloped disc with a lime centre.
 */
fun Scene.sunPiece(cx: Float, cy: Float, size: Float, accent: Int) {
    gear(cx, cy, size / 2f, size * 0.4f, 12, WxColors.OLIVE)
    disc(cx, cy, size * 0.3f, accent)
}

fun Scene.weatherIcon(icon: WxIcon, cx: Float, cy: Float, size: Float, accent: Int) {
    when (icon) {
        WxIcon.CLEAR_DAY -> sunPiece(cx, cy, size, accent)
        WxIcon.CLEAR_NIGHT -> {
            moon(cx, cy, size * 0.42f, accent)
        }
        WxIcon.PARTLY_DAY -> {
            sunPiece(cx - size * 0.2f, cy - size * 0.2f, size * 0.42f, accent)
            cloud(cx + size * 0.08f, cy + size * 0.1f, size * 0.82f, WxColors.OLIVE)
        }
        WxIcon.PARTLY_NIGHT -> {
            moon(cx - size * 0.2f, cy - size * 0.2f, size * 0.2f, accent)
            cloud(cx + size * 0.08f, cy + size * 0.1f, size * 0.82f, WxColors.OLIVE)
        }
        WxIcon.CLOUD -> cloud(cx, cy, size * 0.92f, WxColors.OLIVE)
        WxIcon.FOG -> {
            cloud(cx, cy - size * 0.14f, size * 0.8f, WxColors.OLIVE)
            for (i in 0..2) {
                val y = cy + size * 0.24f + i * size * 0.1f
                line(cx - size * 0.32f + i * size * 0.06f, y, cx + size * 0.32f - i * size * 0.06f, y, size * 0.055f, accent)
            }
        }
        WxIcon.RAIN -> {
            cloud(cx, cy - size * 0.12f, size * 0.86f, WxColors.OLIVE)
            for (i in -1..1) drop(cx + i * size * 0.24f, cy + size * 0.34f, size * 0.065f, accent)
        }
        WxIcon.SNOW -> {
            cloud(cx, cy - size * 0.12f, size * 0.86f, WxColors.OLIVE)
            for (i in -1..1) disc(cx + i * size * 0.24f, cy + size * 0.34f + (if (i == 0) size * 0.04f else 0f), size * 0.055f, accent)
        }
        WxIcon.STORM -> {
            cloud(cx, cy - size * 0.12f, size * 0.86f, WxColors.OLIVE)
            fillPoly(
                listOf(
                    cx + size * 0.06f to cy + size * 0.12f,
                    cx - size * 0.11f to cy + size * 0.37f,
                    cx - size * 0.01f to cy + size * 0.37f,
                    cx - size * 0.07f to cy + size * 0.56f,
                    cx + size * 0.13f to cy + size * 0.3f,
                    cx + size * 0.03f to cy + size * 0.3f,
                    cx + size * 0.12f to cy + size * 0.12f
                ),
                accent
            )
        }
        WxIcon.UNKNOWN -> {
            ring(cx, cy, size * 0.3f, size * 0.05f, WxColors.OLIVE)
            line(cx - size * 0.12f, cy, cx + size * 0.12f, cy, size * 0.05f, WxColors.OLIVE)
        }
    }
}

/** Three wind lines with curled ends: the air-quality glyph. */
fun Scene.windGlyph(cx: Float, cy: Float, size: Float, color: Int) {
    val w = size
    val stroke = size * 0.085f
    fun lineWithCurl(y: Float, x0: Float, x1: Float, curlR: Float, up: Boolean) {
        line(x0, y, x1, y, stroke, color)
        val ccx = x1
        val ccy = y + (if (up) -curlR else curlR)
        val pts = ArrayList<Pair<Float, Float>>()
        for (i in 0..14) {
            val a = (if (up) Math.PI / 2 else -Math.PI / 2) + (if (up) -1 else 1) * Math.PI * 1.35 * i / 14
            pts.add((ccx + curlR * cos(a)).toFloat() to (ccy + curlR * sin(a)).toFloat())
        }
        polyline(pts, stroke, color)
    }
    lineWithCurl(cy - w * 0.22f, cx - w * 0.5f, cx + w * 0.12f, w * 0.13f, true)
    line(cx - w * 0.5f, cy + w * 0.02f, cx + w * 0.4f, cy + w * 0.02f, stroke, color)
    lineWithCurl(cy + w * 0.24f, cx - w * 0.28f, cx + w * 0.1f, w * 0.12f, false)
}

/** Round face; mouth follows the level (0-1 smile, 2 flat, 3+ frown). */
fun Scene.faceGlyph(cx: Float, cy: Float, r: Float, level: Int, color: Int) {
    val stroke = r * 0.16f
    ring(cx, cy, r, stroke, color)
    disc(cx - r * 0.36f, cy - r * 0.22f, r * 0.1f, color)
    disc(cx + r * 0.36f, cy - r * 0.22f, r * 0.1f, color)
    val pts = ArrayList<Pair<Float, Float>>()
    for (i in 0..10) {
        val t = i / 10f
        val x = cx - r * 0.45f + r * 0.9f * t
        val bend = (4f * t * (1f - t)) * r * 0.3f
        val y = when {
            level <= 1 -> cy + r * 0.28f + bend
            level == 2 -> cy + r * 0.45f
            else -> cy + r * 0.55f - bend
        }
        pts.add(x to y)
    }
    polyline(pts, stroke, color)
}

/** Half sun on a horizon with an arrow above it: up for sunrise, down for sunset. */
fun Scene.sunEventGlyph(cx: Float, cy: Float, size: Float, rising: Boolean, color: Int) {
    val stroke = size * 0.08f
    val base = cy + size * 0.3f
    line(cx - size * 0.5f, base, cx + size * 0.5f, base, stroke, color)
    val pts = ArrayList<Pair<Float, Float>>()
    for (i in 0..12) {
        val a = Math.PI + Math.PI * i / 12
        pts.add((cx + size * 0.2f * cos(a)).toFloat() to (base + size * 0.2f * sin(a)).toFloat())
    }
    polyline(pts, stroke, color)
    for (i in 1..5) {
        val a = Math.PI + Math.PI * i / 6
        line(
            cx + (size * 0.3f * cos(a)).toFloat(), base + (size * 0.3f * sin(a)).toFloat(),
            cx + (size * 0.4f * cos(a)).toFloat(), base + (size * 0.4f * sin(a)).toFloat(), stroke, color
        )
    }
    val top = cy - size * 0.5f
    val tip = cy - size * 0.06f
    line(cx, top, cx, tip, stroke, color)
    if (rising) {
        polyline(listOf(cx - size * 0.11f to top + size * 0.12f, cx to top, cx + size * 0.11f to top + size * 0.12f), stroke, color)
    } else {
        polyline(listOf(cx - size * 0.11f to tip - size * 0.12f, cx to tip, cx + size * 0.11f to tip - size * 0.12f), stroke, color)
    }
}

/** Small arrow drawn from lines (the bundled fonts have no arrow glyphs). */
fun Scene.arrow(cx: Float, cy: Float, h: Float, up: Boolean, color: Int) {
    val stroke = h * 0.15f
    val top = cy - h / 2f
    val bottom = cy + h / 2f
    val hw = h * 0.3f
    line(cx, top, cx, bottom, stroke, color)
    if (up) polyline(listOf(cx - hw to top + hw, cx to top, cx + hw to top + hw), stroke, color)
    else polyline(listOf(cx - hw to bottom - hw, cx to bottom, cx + hw to bottom - hw), stroke, color)
}

/** Arrow + number pairs such as "up 35, down 21", centred on [cx]. The whole group shrinks to fit [maxWidth]. */
fun Scene.hiLoRow(cx: Float, baseline: Float, size: Float, hi: String, lo: String, color: Int, face: Typeface, maxWidth: Float) {
    val gap = size * 0.12f
    val aw = size * 0.5f
    val slash = "/"
    val total = aw + gap + measure(hi, size, face) + measure(slash, size, face) + size * 0.2f + aw + gap + measure(lo, size, face)
    val k = if (total > maxWidth) maxWidth / total else 1f
    val sz = size * k
    var x = cx - total * k / 2f
    val mid = baseline - sz * 0.35f
    arrow(x + aw * k / 2f, mid, sz * 0.72f, true, color); x += (aw + gap) * k
    text(hi, x, baseline, sz, color, face, Paint.Align.LEFT); x += measure(hi, size, face) * k
    text(slash, x + size * 0.05f * k, baseline, sz, color, face, Paint.Align.LEFT); x += (measure(slash, size, face) + size * 0.2f) * k
    arrow(x + aw * k / 2f, mid, sz * 0.72f, false, color); x += (aw + gap) * k
    text(lo, x, baseline, sz, color, face, Paint.Align.LEFT)
}

/** One arrow followed by [label], centred on [cx] (shrinks to fit [maxWidth]). */
fun Scene.arrowText(cx: Float, baseline: Float, size: Float, up: Boolean, label: String, color: Int, face: Typeface, maxWidth: Float) {
    val gap = size * 0.12f
    val aw = size * 0.5f
    val total = aw + gap + measure(label, size, face)
    val k = if (total > maxWidth) maxWidth / total else 1f
    val sz = size * k
    val x0 = cx - total * k / 2f
    arrow(x0 + aw * k / 2f, baseline - sz * 0.35f, sz * 0.72f, up, color)
    text(label, x0 + (aw + gap) * k, baseline, sz, color, face, Paint.Align.LEFT)
}
