package com.mote.app.features.glass

import android.graphics.Paint
import android.graphics.RectF
import android.provider.Settings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// =================================================================================================
// Phase 2E: Bluetooth designs. The connection state and device name come from Android. The battery
// is shown only when the connected device exposes the standard BLE Battery Service; otherwise the
// widget says "N/A". Earbud and charging-case artwork is original, drawn with Scene primitives.
// There is no per-earbud or case battery: Android has no public API for it.
// =================================================================================================

private val B_DIM = 0xFF9A9AA2.toInt()
private val B_BUD = 0xFFF2F2F4.toInt()
private val B_BUD_SHADE = 0xFFB9B9C0.toInt()
private val B_TRACK = 0xFF2C2C30.toInt()
private val B_CASE = 0xFF2A2A30.toInt()
private val B_CASE_EDGE = 0xFF55555C.toInt()

/** One earbud: round body with a stem. [flip] mirrors it for the right-hand bud. */
private fun Scene.bud(cx: Float, cy: Float, s: Float, flip: Boolean = false, tilt: Float = 0f) {
    val k = if (flip) -1f else 1f
    fun px(dx: Float, dy: Float): Float = cx + k * (dx * cos(tilt) - dy * sin(tilt)) * s
    fun py(dx: Float, dy: Float): Float = cy + (dx * sin(tilt) + dy * cos(tilt)) * s
    // stem
    line(px(6f, 6f), py(6f, 6f), px(8f, 27f), py(8f, 27f), 9f * s, B_BUD_SHADE)
    // body
    disc(px(0f, 0f), py(0f, 0f), 16f * s, B_BUD)
    disc(px(-4f, -4f), py(-4f, -4f), 7f * s, 0xFFFFFFFF.toInt())
    ring(px(0f, 0f), py(0f, 0f), 16f * s, 1.5f * s, B_BUD_SHADE)
}

private fun Scene.budPair(cx: Float, cy: Float, s: Float) {
    bud(cx - 22f * s, cy, s, flip = false, tilt = -0.18f)
    bud(cx + 22f * s, cy, s, flip = true, tilt = 0.18f)
}

/** A charging case: rounded body with a lid line and a small status light. */
private fun Scene.chargingCase(cx: Float, cy: Float, w: Float, h: Float, light: Int) {
    roundRect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, h * 0.38f, B_CASE)
    roundRectStroke(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, h * 0.38f, 2f, B_CASE_EDGE)
    line(cx - w / 2 + 6f, cy - h * 0.12f, cx + w / 2 - 6f, cy - h * 0.12f, 1.6f, B_CASE_EDGE)
    disc(cx, cy + h * 0.22f, 3.2f, light)
}

private fun Scene.hint(text: String, x: Float, y: Float, size: Float, color: Int = B_DIM, align: Paint.Align = Paint.Align.CENTER, w: Float = 170f) =
    text(text, x, y, size, color, fonts.regular, align, w)

private fun nameOf(v: BtView, withBattery: Boolean): String {
    val n = v.deviceName ?: "Bluetooth audio"
    return if (withBattery && v.battery != null) "$n · ${v.battery}%" else n
}

private fun stateLine(v: BtView): String = when {
    v.adapterOn == false -> "Bluetooth off"
    v.adapterOn == null -> "No Bluetooth"
    else -> "no buds found"
}

private fun btZones(v: BtView?, vw: Float, vh: Float, extra: List<Zone> = emptyList()): List<Zone> {
    val all = RectF(0f, 0f, vw, vh)
    val base = when {
        v == null -> ZoneAction.Do("bt")
        v.connected -> ZoneAction.Do("bt")
        else -> ZoneAction.Settings(Settings.ACTION_BLUETOOTH_SETTINGS)
    }
    return listOf(Zone(all, base)) + extra
}

private fun Scene.connectHeader(d: DesignData, v: BtView, cx: Float, y: Float, size: Float) {
    text("CONNECT", cx, y, size, d.accent, fonts.bold, Paint.Align.CENTER, 140f)
    hint(stateLine(v), cx, y + size * 0.9f, size * 0.62f, w = 150f)
}

private fun bt(id: String, title: String, note: String, extra: List<Zone> = emptyList(), draw: (Scene, DesignData, BtView) -> Unit): GlassDesign =
    BitmapDesign(id, title, note, GlassColors.LIME, 200f, 200f,
        zones = { d -> btZones(d.b, 200f, 200f, extra) }) { sc, d -> draw(sc, d, d.b ?: BtView()) }

private val VOLUME_ZONES = listOf(
    Zone(RectF(144f, 10f, 196f, 100f), ZoneAction.Do("vol", "up")),
    Zone(RectF(144f, 100f, 196f, 190f), ZoneAction.Do("vol", "down"))
)

object BtDesigns {
    val buds: List<GlassDesign> = listOf(
        bt("buds_2", "Buds 2", "Connected device and its battery when the device reports one. Tap to refresh; when nothing is connected, tap opens Bluetooth settings.") { sc, d, v ->
            if (v.connected) {
                sc.budPair(100f, 62f, 1.5f)
                sc.text("Connected", 100f, 142f, 24f, d.accent, sc.fonts.semibold, Paint.Align.CENTER, 170f)
                sc.text(nameOf(v, true), 100f, 168f, 17f, GlassColors.WHITE, sc.fonts.regular, Paint.Align.CENTER, 176f)
            } else {
                sc.chargingCase(100f, 70f, 90f, 60f, B_DIM)
                sc.connectHeader(d, v, 100f, 142f, 26f)
            }
        },
        bt("buds_volume", "Buds 7 With Volume", "Connection status plus a media-volume bar. Tap the top half for volume up, the bottom half for volume down.", VOLUME_ZONES) { sc, d, v ->
            // volume bar
            val l = 152f; val r = 184f; val t = 22f; val b = 178f
            sc.roundRect(l, t, r, b, 16f, B_TRACK)
            val f = (v.volume ?: 0f).coerceIn(0f, 1f)
            if (f > 0f) sc.roundRect(l, b - maxOf(32f, (b - t) * f), r, b, 16f, d.accent)
            sc.line(168f, 38f, 168f, 54f, 3.2f, if (f > 0.9f) GlassColors.INK else GlassColors.WHITE)
            sc.line(160f, 46f, 176f, 46f, 3.2f, if (f > 0.9f) GlassColors.INK else GlassColors.WHITE)
            sc.line(160f, 154f, 176f, 154f, 3.2f, GlassColors.WHITE)
            if (v.connected) {
                sc.bud(46f, 62f, 1.2f, false, -0.18f); sc.bud(98f, 62f, 1.2f, true, 0.18f)
                sc.text("Connected", 76f, 130f, 19f, d.accent, sc.fonts.semibold, Paint.Align.CENTER, 130f)
                sc.text(nameOf(v, true), 76f, 154f, 14f, GlassColors.WHITE, sc.fonts.regular, Paint.Align.CENTER, 130f)
            } else {
                sc.chargingCase(76f, 66f, 84f, 56f, B_DIM)
                sc.connectHeader(d, v, 76f, 134f, 22f)
            }
        },
        bt("buds_circle", "Buds 5", "A ring with the connected state, three dots for battery level and the percentage or N/A.") { sc, d, v ->
            sc.ring(100f, 100f, 86f, 4f, if (v.connected) d.accent else B_TRACK)
            if (v.connected) {
                sc.budPair(100f, 74f, 1.2f)
                sc.text("CONNECTED", 100f, 134f, 16f, GlassColors.WHITE, sc.fonts.semibold, Paint.Align.CENTER, 130f)
                val lit = BtMath.dots(v.battery)
                for (i in 0 until 3) sc.disc(86f + i * 14f, 146f, 3.6f, if (i < lit) d.accent else B_TRACK)
                sc.text(BtMath.text(v.battery), 100f, 166f, 14f, B_DIM, sc.fonts.regular, Paint.Align.CENTER, 100f)
            } else {
                sc.chargingCase(100f, 84f, 80f, 52f, B_DIM)
                sc.connectHeader(d, v, 100f, 138f, 22f)
            }
        },
        bt("buds_arc", "Buds 4", "A gauge that fills with the device battery (N/A when it is not reported).") { sc, d, v ->
            val cx = 100f; val cy = 104f; val rad = 76f
            fun arc(from: Float, to: Float): List<Pair<Float, Float>> {
                val pts = ArrayList<Pair<Float, Float>>()
                val n = 48
                for (i in 0..n) {
                    val a = (from + (to - from) * i / n) * PI.toFloat() / 180f
                    pts.add((cx + rad * cos(a)) to (cy + rad * sin(a)))
                }
                return pts
            }
            sc.polyline(arc(135f, 405f), 14f, B_TRACK)
            if (v.connected) {
                val f = (v.battery ?: 0) / 100f
                if (f > 0f) sc.polyline(arc(135f, 135f + 270f * f), 14f, d.accent)
                sc.bud(cx - 21f, cy - 26f, 0.95f, false, -0.18f); sc.bud(cx + 21f, cy - 26f, 0.95f, true, 0.18f)
                sc.text(BtMath.text(v.battery), cx, cy + 36f, 28f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.CENTER, 100f)
                sc.text(v.deviceName ?: "Bluetooth audio", cx, 186f, 14f, B_DIM, sc.fonts.regular, Paint.Align.CENTER, 150f)
            } else {
                sc.chargingCase(cx, cy - 30f, 64f, 42f, B_DIM)
                sc.connectHeader(d, v, cx, cy + 16f, 20f)
            }
        },
        bt("buds_bar", "Buds Battery Bar", "Connected device with a battery bar. Shows N/A when the device does not report a battery level.") { sc, d, v ->
            if (v.connected) {
                sc.budPair(100f, 54f, 1.4f)
                sc.text("Connected", 100f, 116f, 22f, d.accent, sc.fonts.semibold, Paint.Align.CENTER, 170f)
                sc.text(v.deviceName ?: "Bluetooth audio", 100f, 138f, 15f, GlassColors.WHITE, sc.fonts.regular, Paint.Align.CENTER, 176f)
                sc.roundRect(26f, 152f, 174f, 166f, 7f, B_TRACK)
                val f = (v.battery ?: 0) / 100f
                if (f > 0f) sc.roundRect(26f, 152f, 26f + maxOf(14f, 148f * f), 166f, 7f, d.accent)
                sc.text("Battery ${BtMath.text(v.battery)}", 100f, 188f, 14f, B_DIM, sc.fonts.regular, Paint.Align.CENTER, 170f)
            } else {
                sc.chargingCase(100f, 68f, 90f, 58f, B_DIM)
                sc.connectHeader(d, v, 100f, 140f, 24f)
            }
        },
        bt("buds_case", "Buds Case", "A charging-case picture. Shows Connect when nothing is connected, and the device name when it is.") { sc, d, v ->
            if (v.connected) {
                sc.text("Connected", 100f, 40f, 24f, d.accent, sc.fonts.semibold, Paint.Align.CENTER, 170f)
                sc.text(nameOf(v, true), 100f, 64f, 16f, GlassColors.WHITE, sc.fonts.regular, Paint.Align.CENTER, 176f)
            } else {
                sc.connectHeader(d, v, 100f, 44f, 26f)
            }
            sc.chargingCase(100f, 130f, 112f, 70f, if (v.connected) d.accent else B_DIM)
        }
    )
}
