package com.mote.app.services.wallpaper

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Experimental, touch-reactive wallpapers drawn with plain Canvas calls. The engine only calls
 * [step] and [draw] while the wallpaper is visible, at roughly 30 frames per second.
 *
 * Modes: "dust" (drifting particles that flee from touch) and "grid" (a dot grid with ripples).
 */
class ExperimentRenderer(private val mode: String) {

    private class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, val r: Float)
    private class Ripple(val x: Float, val y: Float, val startMs: Long)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val particles = ArrayList<Particle>()
    private val ripples = ArrayList<Ripple>()
    private var width = 0
    private var height = 0
    private var touchX = -1f
    private var touchY = -1f
    private var touching = false
    private var clockMs = 0L

    fun resize(w: Int, h: Int) {
        width = w
        height = h
        particles.clear()
        if (mode == "dust" && w > 0 && h > 0) {
            val count = 90
            val rnd = Random(7)
            repeat(count) {
                particles.add(
                    Particle(
                        rnd.nextFloat() * w, rnd.nextFloat() * h,
                        (rnd.nextFloat() - 0.5f) * 14f, (rnd.nextFloat() - 0.5f) * 14f,
                        1.5f + rnd.nextFloat() * 3.5f
                    )
                )
            }
        }
    }

    fun onTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touching = true
                touchX = e.x
                touchY = e.y
                if (mode == "grid") ripples.add(Ripple(e.x, e.y, clockMs))
            }
            MotionEvent.ACTION_MOVE -> {
                touchX = e.x
                touchY = e.y
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> touching = false
        }
    }

    fun step(dtSec: Float, nowMs: Long) {
        clockMs = nowMs
        if (mode == "dust") {
            val dt = min(dtSec, 0.08f)
            for (p in particles) {
                if (touching) {
                    val dx = p.x - touchX
                    val dy = p.y - touchY
                    val d = max(hypot(dx, dy), 1f)
                    if (d < 280f) {
                        val force = (280f - d) / 280f * 900f
                        p.vx += dx / d * force * dt
                        p.vy += dy / d * force * dt
                    }
                }
                p.vx *= 0.985f
                p.vy *= 0.985f
                p.x += p.vx * dt
                p.y += p.vy * dt
                if (p.x < -10f) p.x = width + 10f
                if (p.x > width + 10f) p.x = -10f
                if (p.y < -10f) p.y = height + 10f
                if (p.y > height + 10f) p.y = -10f
            }
        } else {
            ripples.removeAll { nowMs - it.startMs > 1800L }
        }
    }

    fun draw(c: Canvas) {
        c.drawColor(Color.BLACK)
        if (width <= 0 || height <= 0) return
        if (mode == "dust") drawDust(c) else drawGrid(c)
    }

    private fun drawDust(c: Canvas) {
        for (p in particles) {
            val speed = hypot(p.vx, p.vy)
            val alpha = (90 + min(speed * 2f, 150f)).toInt().coerceIn(60, 240)
            paint.color = Color.argb(alpha, 255, 255, 255)
            c.drawCircle(p.x, p.y, p.r, paint)
        }
        // One accent mote, like the Mote logo.
        paint.color = Color.argb(230, 255, 59, 48)
        val t = clockMs / 1000f
        c.drawCircle(width * 0.5f + sin(t * 0.6f) * width * 0.3f, height * 0.5f + sin(t * 0.37f) * height * 0.25f, 6f, paint)
    }

    private fun drawGrid(c: Canvas) {
        val cell = width / 16f
        val cols = 16
        val rows = (height / cell).toInt() + 1
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                val cx = (col + 0.5f) * cell
                val cy = (row + 0.5f) * cell
                var boost = 0f
                for (r in ripples) {
                    val age = (clockMs - r.startMs) / 1000f
                    val radius = age * 700f
                    val d = hypot(cx - r.x, cy - r.y)
                    val diff = kotlin.math.abs(d - radius)
                    if (diff < 90f) boost = max(boost, (1f - diff / 90f) * (1f - age / 1.8f).coerceIn(0f, 1f))
                }
                if (touching) {
                    val d = hypot(cx - touchX, cy - touchY)
                    if (d < 160f) boost = max(boost, 1f - d / 160f)
                }
                val radius = cell * (0.10f + 0.30f * boost)
                val alpha = (60 + 195 * boost).toInt().coerceIn(0, 255)
                paint.color = Color.argb(alpha, 255, 255, 255)
                c.drawCircle(cx, cy, radius, paint)
            }
        }
    }
}
