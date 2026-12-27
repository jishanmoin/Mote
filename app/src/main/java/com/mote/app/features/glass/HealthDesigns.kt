package com.mote.app.features.glass

import android.graphics.Paint
import android.graphics.RectF
import java.util.Locale

// =================================================================================================
// Phase 2E: Health designs (steps and water). They read only a HealthView made from the phone's
// own step counter and the person's own water log. Unavailable data is drawn as an explicit
// "unavailable" state, never as a number.
// =================================================================================================

data class HealthView(
    /** Steps counted today, or null when unavailable (see [stepsProblem]). */
    val steps: Long? = null,
    val stepsProblem: StepsProblem? = null,
    val stepGoal: Int = StepMath.DEFAULT_GOAL,
    val waterMl: Int = 0,
    val waterGoal: Int = WaterMath.DEFAULT_GOAL,
    val serving: Int = WaterMath.DEFAULT_SERVING
)

private val HDIM = 0x99FFFFFF.toInt()
private val SOFT = 0xFFA0A0A8.toInt()
private val OLIVE_TRACK = 0xFF5F7A14.toInt()
private val OLIVE_DARK = 0xFF3A4310.toInt()
private val TRACK_DARK = 0xFF2C2C30.toInt()
private val DOT_OFF = 0xFF4A4A4D.toInt()

private fun Scene.hBar(l: Float, t: Float, r: Float, b: Float, f: Float, accent: Int, track: Int, outline: Boolean = false) {
    val rad = (b - t) / 2f
    roundRect(l, t, r, b, rad, track)
    if (f > 0f) roundRect(l, t, l + maxOf(b - t, (r - l) * f.coerceIn(0f, 1f)), b, rad, accent)
    if (outline) roundRectStroke(l, t, r, b, rad, 1.6f, 0x80FFFFFF.toInt())
}

private fun Scene.dotGrid(l: Float, t: Float, pitch: Float, r: Float, lit: Int, litColor: Int) {
    for (i in 0 until 30) {
        val cx = l + (i % 6) * pitch
        val cy = t + (i / 6) * (pitch - 4.5f)
        disc(cx, cy, r, if (i < lit) litColor else DOT_OFF)
    }
}

/** A runner drawn from lines and one disc: original artwork, white like the reference. */
private fun Scene.runner(cx: Float, cy: Float, s: Float, color: Int) {
    disc(cx + 5f * s, cy - 13f * s, 4.2f * s, color)
    polyline(listOf((cx + 3f * s) to (cy - 7f * s), (cx - 1f * s) to (cy + 3f * s), (cx + 6f * s) to (cy + 9f * s), (cx + 3f * s) to (cy + 17f * s)), 3.4f * s, color)
    polyline(listOf((cx - 1f * s) to (cy + 3f * s), (cx - 8f * s) to (cy + 12f * s), (cx - 13f * s) to (cy + 10f * s)), 3.4f * s, color)
    polyline(listOf((cx - 7f * s) to (cy - 5f * s), (cx + 3f * s) to (cy - 7f * s), (cx + 12f * s) to (cy - 3f * s)), 3.2f * s, color)
}

private fun stepsHint(p: StepsProblem?): String = when (p) {
    StepsProblem.NO_SENSOR -> "No step sensor on this phone"
    StepsProblem.NEEDS_PERMISSION -> "Tap to allow step counting"
    StepsProblem.NO_READING -> "Waiting for the first reading"
    null -> ""
}

private fun Scene.unavailable(d: DesignData, vw: Float, vh: Float, title: String, hint: String) {
    text(title, vw / 2f, vh * 0.42f, vh * 0.13f, d.accent, fonts.semibold, Paint.Align.CENTER, vw * 0.8f)
    text("N/A", vw / 2f, vh * 0.62f, vh * 0.17f, GlassColors.WHITE, fonts.bold, Paint.Align.CENTER, vw * 0.8f)
    text(hint, vw / 2f, vh * 0.80f, vh * 0.075f, HDIM, fonts.regular, Paint.Align.CENTER, vw * 0.9f)
}

private fun stepZones(d: DesignData, vw: Float, vh: Float): List<Zone> {
    val v = d.h
    val all = RectF(0f, 0f, vw, vh)
    return if (v?.stepsProblem == StepsProblem.NEEDS_PERMISSION || v?.stepsProblem == StepsProblem.NO_SENSOR) listOf(Zone(all, ZoneAction.Edit))
    else listOf(Zone(all, ZoneAction.Do("steps")))
}

private fun waterZones(vw: Float, vh: Float): List<Zone> = listOf(Zone(RectF(0f, 0f, vw, vh), ZoneAction.Do("water")))

private fun count(v: HealthView) = v.steps ?: 0L

object HealthDesigns {

    // ---- Pedometer 2: pill with runner icon ----
    val stepsPill: List<GlassDesign> = listOf(
        BitmapDesign(
            "steps_pill", "Pedometer 2", "Steps today from the phone's step counter, with a progress bar to your daily goal. Tap to refresh.",
            GlassColors.LIME, 300f, 138f, zones = { d -> stepZones(d, 300f, 138f) }
        ) { sc, d ->
            val v = d.h ?: HealthView(stepsProblem = StepsProblem.NO_READING)
            if (v.steps == null) { sc.unavailable(d, 300f, 138f, "Steps", stepsHint(v.stepsProblem)); return@BitmapDesign }
            // Proportions of the reference pill: modest semibold number, small light label, thin bar.
            sc.text(String.format(java.util.Locale.getDefault(), "%,d", v.steps), 16f, 56f, 30f, GlassColors.WHITE, sc.fonts.semibold, Paint.Align.LEFT, 200f)
            sc.text("steps", 16f, 80f, 21f, GlassColors.DIM_WHITE, sc.fonts.light, Paint.Align.LEFT, 200f)
            sc.runner(274f, 30f, 0.85f, GlassColors.WHITE)
            sc.hBar(16f, 106f, 284f, 111f, StepMath.fraction(v.steps, v.stepGoal), d.accent, OLIVE_TRACK)
        }
    )

    // ---- square pedometers ----
    private fun BitmapDesign4(id: String, title: String, note: String, draw: (Scene, DesignData, HealthView) -> Unit) =
        BitmapDesign(id, title, note, GlassColors.LIME, 200f, 200f, zones = { d -> stepZones(d, 200f, 200f) }) { sc, d ->
            val v = d.h ?: HealthView(stepsProblem = StepsProblem.NO_READING)
            if (v.steps == null) sc.unavailable(d, 200f, 200f, "Steps", stepsHint(v.stepsProblem)) else draw(sc, d, v)
        }

    val stepsSquare: List<GlassDesign> = listOf(
        BitmapDesign4("steps_segments", "Pedometer (segmented)", "Ten segments fill up as you approach your daily step goal.") { sc, d, v ->
            val n = count(v)
            sc.text(n.toString(), 100f, 88f, 52f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.CENTER, 170f)
            sc.text("STEPS", 100f, 118f, 20f, SOFT, sc.fonts.semibold, Paint.Align.CENTER, 170f)
            val lit = HealthFmt.dots(StepMath.fraction(n, v.stepGoal), 10)
            for (i in 0 until 10) {
                val l = 20f + i * 16.6f
                sc.roundRect(l, 138f, l + 11f, 178f, 5.5f, if (i < lit) d.accent else OLIVE_DARK)
            }
        },
        BitmapDesign4("steps_block", "Pedometer (block)", "A block that fills from the left as you approach your daily step goal.") { sc, d, v ->
            val n = count(v)
            sc.text(n.toString(), 100f, 80f, 52f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.CENTER, 170f)
            sc.text("STEPS", 100f, 110f, 20f, SOFT, sc.fonts.semibold, Paint.Align.CENTER, 170f)
            val l = 22f; val r = 178f; val t = 128f; val b = 180f
            sc.roundRect(l, t, r, b, 18f, TRACK_DARK)
            val f = StepMath.fraction(n, v.stepGoal)
            if (f > 0f) {
                val fr = l + (r - l) * maxOf(f, 0.12f)
                sc.roundRect(l, t, fr, b, 18f, d.accent)
                if (f < 1f) sc.roundRect(fr - 20f, t, fr, b, 0f, d.accent) // flat right edge like the reference
            }
            sc.roundRectStroke(l, t, r, b, 18f, 1.4f, 0x66FFFFFF.toInt())
        },
        BitmapDesign4("steps_dots", "Pedometer 5", "Thirty dots light up as you approach your daily step goal.") { sc, d, v ->
            val n = count(v)
            sc.text("Steps", 24f, 42f, 20f, d.accent, sc.fonts.semibold, Paint.Align.LEFT, 62f)
            sc.text(n.toString(), 176f, 44f, 30f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.RIGHT, 84f)
            sc.dotGrid(34f, 76f, 26.5f, 8.5f, HealthFmt.dots(StepMath.fraction(n, v.stepGoal), 30), GlassColors.WHITE)
        },
        BitmapDesign4("steps_goal", "Pedometer 1", "Steps in lime, what is left of your goal, and a progress bar.") { sc, d, v ->
            val n = count(v)
            sc.text("Steps", 100f, 42f, 24f, GlassColors.WHITE, sc.fonts.semibold, Paint.Align.CENTER, 160f)
            sc.text(n.toString(), 100f, 104f, 58f, d.accent, sc.fonts.bold, Paint.Align.CENTER, 170f)
            val rem = StepMath.remaining(n, v.stepGoal)
            sc.text(if (rem == 0L) "Goal reached" else "${HealthFmt.grouped(rem, d.locale)} remains", 100f, 140f, 20f, GlassColors.WHITE, sc.fonts.regular, Paint.Align.CENTER, 170f)
            sc.hBar(30f, 154f, 170f, 178f, StepMath.fraction(n, v.stepGoal), d.accent, TRACK_DARK, outline = true)
        }
    )

    // ---- water ----
    private fun waterDesign(id: String, title: String, note: String, vw: Float, vh: Float, draw: (Scene, DesignData, HealthView) -> Unit) =
        BitmapDesign(id, title, note, GlassColors.LIME, vw, vh, zones = { waterZones(vw, vh) }) { sc, d ->
            draw(sc, d, d.h ?: HealthView())
        }

    val waterSquare: List<GlassDesign> = listOf(
        waterDesign("water_1", "Water 1", "Tap the widget to log one glass (set its size in the editor). Shows today's total and what is left of your goal.", 200f, 200f) { sc, d, v ->
            sc.drop(100f, 44f, 14f, d.accent)
            sc.text("${HealthFmt.liters(v.waterMl)} ${WaterMath.percent(v.waterMl, v.waterGoal)}%", 100f, 100f, 36f, d.accent, sc.fonts.bold, Paint.Align.CENTER, 176f)
            val rem = WaterMath.remaining(v.waterMl, v.waterGoal)
            sc.text(if (rem == 0) "Goal reached" else "Remaining: ${HealthFmt.liters(rem)}", 100f, 130f, 17f, GlassColors.WHITE, sc.fonts.regular, Paint.Align.CENTER, 170f)
            sc.hBar(30f, 146f, 170f, 168f, WaterMath.fraction(v.waterMl, v.waterGoal), d.accent, TRACK_DARK, outline = true)
        },
        waterDesign("water_2", "Water Reminder 2", "A large drop, today's total and what is left, with a slim bar. Tap to log one glass.", 200f, 200f) { sc, d, v ->
            sc.drop(100f, 72f, 26f, d.accent)
            sc.text("${HealthFmt.liters(v.waterMl)} ${WaterMath.percent(v.waterMl, v.waterGoal)}%", 100f, 124f, 32f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.CENTER, 176f)
            val rem = WaterMath.remaining(v.waterMl, v.waterGoal)
            sc.text(if (rem == 0) "Goal reached" else "Remaining: ${HealthFmt.liters(rem)}", 100f, 152f, 20f, 0xCCFFFFFF.toInt(), sc.fonts.regular, Paint.Align.CENTER, 176f)
            sc.hBar(28f, 168f, 172f, 178f, WaterMath.fraction(v.waterMl, v.waterGoal), d.accent, OLIVE_TRACK)
        },
        waterDesign("water_dots", "Water Reminder 4", "Thirty dots light up as you approach your daily goal. Tap to log one glass.", 200f, 200f) { sc, d, v ->
            sc.text("Water", 24f, 42f, 20f, d.accent, sc.fonts.semibold, Paint.Align.LEFT, 62f)
            sc.text(HealthFmt.millilitres(v.waterMl), 176f, 44f, 26f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.RIGHT, 100f)
            sc.dotGrid(34f, 76f, 26.5f, 8.5f, HealthFmt.dots(WaterMath.fraction(v.waterMl, v.waterGoal), 30), GlassColors.WHITE)
        }
    )

    val waterPill: List<GlassDesign> = listOf(
        waterDesign("water_pill", "Water Reminder 3", "Compact: today's total, what is left, a drop and a slim bar. Tap to log one glass.", 300f, 138f) { sc, d, v ->
            sc.text("${HealthFmt.liters(v.waterMl)} ${WaterMath.percent(v.waterMl, v.waterGoal)}%", 26f, 56f, 36f, GlassColors.WHITE, sc.fonts.bold, Paint.Align.LEFT, 200f)
            val rem = WaterMath.remaining(v.waterMl, v.waterGoal)
            sc.text(if (rem == 0) "Goal reached" else "Remaining: ${HealthFmt.liters(rem)}", 26f, 84f, 17f, HDIM, sc.fonts.regular, Paint.Align.LEFT, 200f)
            sc.drop(262f, 56f, 16f, d.accent)
            sc.hBar(26f, 104f, 274f, 114f, WaterMath.fraction(v.waterMl, v.waterGoal), d.accent, OLIVE_TRACK)
        }
    )
}
