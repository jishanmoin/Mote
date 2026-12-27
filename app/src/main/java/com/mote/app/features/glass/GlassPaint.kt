package com.mote.app.features.glass

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.mote.app.R
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Colours shared by every glass widget. */
object GlassColors {
    const val LIME: Int = 0xFFC5FF00.toInt()
    const val WHITE: Int = 0xFFFFFFFF.toInt()
    const val DIM_WHITE: Int = 0xB3FFFFFF.toInt()
    const val DOT_OFF: Int = 0xFF4C4C4C.toInt()
    const val INK: Int = 0xFF0A0A0C.toInt()
    const val PANEL_TOP: Int = 0x1FFFFFFF
    const val PANEL_BOTTOM: Int = 0x0DFFFFFF
    const val BORDER: Int = 0x38FFFFFF
    val SWATCHES: List<Int> = listOf(
        LIME,
        0xFF00E5FF.toInt(),
        0xFFFF9F0A.toInt(),
        0xFFFF5C8A.toInt(),
        0xFFB388FF.toInt(),
        0xFFFFFFFF.toInt()
    )
}

/** Bundled fonts (SIL Open Font License, see assets/licenses). Falls back to the system font. */
class GlassFonts private constructor(private val context: Context) {
    private fun load(id: Int, fallback: Typeface): Typeface =
        try {
            ResourcesCompat.getFont(context, id) ?: fallback
        } catch (e: Exception) {
            fallback
        }

    val light: Typeface = load(R.font.poppins_extralight, Typeface.DEFAULT)
    val regular: Typeface = load(R.font.poppins_regular, Typeface.DEFAULT)
    val medium: Typeface = load(R.font.poppins_medium, Typeface.DEFAULT)
    val semibold: Typeface = load(R.font.poppins_semibold, Typeface.DEFAULT_BOLD)
    val bold: Typeface = load(R.font.poppins_bold, Typeface.DEFAULT_BOLD)

    /** The phone's own system font (a slab serif on some OnePlus/Oppo phones), as the reference app uses for labels. */
    val system: Typeface = Typeface.DEFAULT
    val systemBold: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

    companion object {
        @Volatile
        private var instance: GlassFonts? = null

        fun get(context: Context): GlassFonts =
            instance ?: synchronized(this) {
                instance ?: GlassFonts(context.applicationContext).also { instance = it }
            }
    }
}

/**
 * Drawing surface in "design units". A design draws as if the widget were [vw] x [vh] units;
 * the scene scales that uniformly to the real bitmap and centres it, so one design stays
 * correct at any widget size.
 */
class Scene(
    val canvas: Canvas,
    val fonts: GlassFonts,
    private val scale: Float,
    private val ox: Float,
    private val oy: Float,
    private val widthPx: Int,
    private val heightPx: Int,
    private val panel: Path,
    /** Pixels per design unit for text. Capped by [GlassRender] so text keeps a fixed dp size when a widget grows. */
    private val textScale: Float = scale
) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun x(v: Float) = ox + v * scale
    fun y(v: Float) = oy + v * scale
    fun s(v: Float) = v * scale

    /** Draws [text] with its baseline at [y]. */
    fun text(
        text: String, x: Float, y: Float, size: Float, color: Int, face: Typeface,
        align: Paint.Align = Paint.Align.LEFT, maxWidth: Float? = null
    ) {
        paint.reset()
        paint.isAntiAlias = true
        paint.typeface = face
        paint.color = color
        paint.textAlign = align
        var px = size * textScale
        paint.textSize = px
        if (maxWidth != null) {
            val w = paint.measureText(text)
            val limit = maxWidth * scale
            if (w > limit && w > 0f) {
                px *= limit / w
                paint.textSize = px
            }
        }
        canvas.drawText(text, x(x), y(y), paint)
    }

    /** Text whose digits/capitals are vertically centred on [yCenter] (cap height about 0.7 em). */
    fun textMid(
        text: String, x: Float, yCenter: Float, size: Float, color: Int, face: Typeface,
        align: Paint.Align = Paint.Align.CENTER, maxWidth: Float? = null
    ) = text(text, x, yCenter + size * 0.35f, size, color, face, align, maxWidth)

    fun measure(text: String, size: Float, face: Typeface): Float {
        paint.reset()
        paint.typeface = face
        paint.textSize = size * textScale
        return paint.measureText(text) / scale
    }

    fun disc(cx: Float, cy: Float, r: Float, color: Int) {
        paint.reset(); paint.isAntiAlias = true
        paint.color = color; paint.style = Paint.Style.FILL
        canvas.drawCircle(x(cx), y(cy), s(r), paint)
    }

    fun ring(cx: Float, cy: Float, r: Float, stroke: Float, color: Int) {
        paint.reset(); paint.isAntiAlias = true
        paint.color = color; paint.style = Paint.Style.STROKE; paint.strokeWidth = s(stroke)
        canvas.drawCircle(x(cx), y(cy), s(r), paint)
    }

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, stroke: Float, color: Int) {
        paint.reset(); paint.isAntiAlias = true
        paint.color = color; paint.style = Paint.Style.STROKE
        paint.strokeWidth = s(stroke); paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(x(x1), y(y1), x(x2), y(y2), paint)
    }

    fun polyline(points: List<Pair<Float, Float>>, stroke: Float, color: Int) {
        if (points.size < 2) return
        val p = Path()
        p.moveTo(x(points[0].first), y(points[0].second))
        for (i in 1 until points.size) p.lineTo(x(points[i].first), y(points[i].second))
        paint.reset(); paint.isAntiAlias = true
        paint.color = color; paint.style = Paint.Style.STROKE
        paint.strokeWidth = s(stroke); paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
        canvas.drawPath(p, paint)
    }

    /** "<" or ">" chevron centred on (cx, cy), [half] units tall on each side. */
    fun chevron(cx: Float, cy: Float, half: Float, stroke: Float, color: Int, left: Boolean) {
        val d = half * 0.6f
        val tipX = if (left) cx - d / 2 else cx + d / 2
        val backX = if (left) cx + d / 2 else cx - d / 2
        polyline(listOf(backX to cy - half, tipX to cy, backX to cy + half), stroke, color)
    }

    /** Sun with eight rays, drawn as line art. */
    fun sunIcon(cx: Float, cy: Float, r: Float, stroke: Float, color: Int) {
        ring(cx, cy, r, stroke, color)
        for (i in 0 until 8) {
            val a = Math.PI / 4 * i
            val c = cos(a).toFloat()
            val sn = sin(a).toFloat()
            line(cx + c * (r + stroke * 1.6f), cy + sn * (r + stroke * 1.6f),
                cx + c * (r + stroke * 1.6f + r * 0.55f), cy + sn * (r + stroke * 1.6f + r * 0.55f), stroke, color)
        }
    }

    // ---- shapes used by the weather designs ----

    /** Draws [bmp] scaled into the circle of radius [r]. The bitmap is already circular (see PersonalPhoto). */
    fun image(bmp: android.graphics.Bitmap, cx: Float, cy: Float, r: Float) {
        paint.reset(); paint.isAntiAlias = true; paint.isFilterBitmap = true
        canvas.drawBitmap(bmp, null, RectF(x(cx - r), y(cy - r), x(cx + r), y(cy + r)), paint)
    }

    /** Many axis-aligned rectangles as ONE path, so neighbouring ones leave no hairline seam (QR modules). Each is (l, t, r, b). */
    fun fillRects(rects: List<FloatArray>, color: Int) {
        paint.reset(); paint.isAntiAlias = true; paint.color = color; paint.style = Paint.Style.FILL
        val path = Path()
        for (r in rects) {
            path.moveTo(x(r[0]), y(r[1])); path.lineTo(x(r[2]), y(r[1]))
            path.lineTo(x(r[2]), y(r[3])); path.lineTo(x(r[0]), y(r[3])); path.close()
        }
        canvas.drawPath(path, paint)
    }

    fun roundRect(l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
        paint.reset(); paint.isAntiAlias = true; paint.color = color; paint.style = Paint.Style.FILL
        canvas.drawRoundRect(RectF(x(l), y(t), x(r), y(b)), s(radius), s(radius), paint)
    }

    fun roundRectStroke(l: Float, t: Float, r: Float, b: Float, radius: Float, stroke: Float, color: Int) {
        paint.reset(); paint.isAntiAlias = true; paint.color = color
        paint.style = Paint.Style.STROKE; paint.strokeWidth = s(stroke)
        canvas.drawRoundRect(RectF(x(l), y(t), x(r), y(b)), s(radius), s(radius), paint)
    }

    /** The raised grey "glass" tile of the forecast designs: vertical grey gradient with a light border. */
    fun glassTile(l: Float, t: Float, r: Float, b: Float, radius: Float, stroke: Float = 1.6f) {
        paint.reset(); paint.isAntiAlias = true; paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(0f, y(t), 0f, y(b), 0xFF48484B.toInt(), 0xFF1D1D20.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(RectF(x(l), y(t), x(r), y(b)), s(radius), s(radius), paint)
        roundRectStroke(l, t, r, b, radius, stroke, 0xB3FFFFFF.toInt())
    }

    /** Horizontal colour bar with fully rounded ends. [stops] are (position 0..1, colour). */
    fun gradientBar(l: Float, t: Float, r: Float, b: Float, stops: List<Pair<Float, Int>>) {
        paint.reset(); paint.isAntiAlias = true; paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            x(l), 0f, x(r), 0f, stops.map { it.second }.toIntArray(), stops.map { it.first }.toFloatArray(), Shader.TileMode.CLAMP
        )
        val rad = (b - t) / 2f
        canvas.drawRoundRect(RectF(x(l), y(t), x(r), y(b)), s(rad), s(rad), paint)
    }

    fun fillPoly(points: List<Pair<Float, Float>>, color: Int) {
        if (points.size < 3) return
        val p = Path()
        p.moveTo(x(points[0].first), y(points[0].second))
        for (i in 1 until points.size) p.lineTo(x(points[i].first), y(points[i].second))
        p.close()
        paint.reset(); paint.isAntiAlias = true; paint.color = color; paint.style = Paint.Style.FILL
        canvas.drawPath(p, paint)
    }

    /** Scalloped "gear" disc of the weather sun: radius swings between [rIn] and [rOut] [teeth] times. */
    fun gear(cx: Float, cy: Float, rOut: Float, rIn: Float, teeth: Int, color: Int) {
        val n = teeth * 14
        val pts = ArrayList<Pair<Float, Float>>(n)
        for (i in 0 until n) {
            val a = 2.0 * Math.PI * i / n
            val r = rIn + (rOut - rIn) * (0.5 + 0.5 * cos(teeth * a)).toFloat()
            pts.add((cx + r * cos(a)).toFloat() to (cy + r * sin(a)).toFloat())
        }
        fillPoly(pts, color)
    }

    /** Cloud of width [w] centred on [cx]; its box is about 0.64 w tall and centred on [cy]. */
    fun cloud(cx: Float, cy: Float, w: Float, color: Int) {
        val h = w * 0.64f
        val base = cy + h / 2f
        val barH = h * 0.5f
        roundRect(cx - w / 2f, base - barH, cx + w / 2f, base, barH / 2f, color)
        disc(cx - w * 0.17f, base - barH * 0.95f, w * 0.2f, color)
        disc(cx + w * 0.1f, base - barH * 1.05f, w * 0.27f, color)
    }

    /** Teardrop with its tip up, centred on [cx], bottom of the round part at about cy + r. */
    fun drop(cx: Float, cy: Float, r: Float, color: Int) {
        disc(cx, cy, r, color)
        fillPoly(listOf(cx to cy - r * 2.0f, cx - r * 0.93f to cy - r * 0.35f, cx + r * 0.93f to cy - r * 0.35f), color)
    }

    /** Crescent moon in a circle of radius [r]. */
    fun moon(cx: Float, cy: Float, r: Float, color: Int) {
        val outer = Path().apply { addCircle(x(cx), y(cy), s(r), Path.Direction.CW) }
        val cut = Path().apply { addCircle(x(cx + r * 0.55f), y(cy - r * 0.35f), s(r * 0.85f), Path.Direction.CW) }
        outer.op(cut, Path.Op.DIFFERENCE)
        paint.reset(); paint.isAntiAlias = true; paint.color = color; paint.style = Paint.Style.FILL
        canvas.drawPath(outer, paint)
    }

    /** Fills the whole widget panel (clipped to its rounded outline), e.g. the solid lime "on" tile. */
    fun fillPanel(color: Int) {
        canvas.save()
        canvas.clipPath(panel)
        paint.reset(); paint.isAntiAlias = true; paint.color = color
        canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
        canvas.restore()
    }

    /** Fills the top of the whole widget (full width, clipped to the rounded panel). */
    fun topBand(heightUnits: Float, color: Int) {
        canvas.save()
        canvas.clipPath(panel)
        paint.reset(); paint.isAntiAlias = true; paint.color = color
        canvas.drawRect(0f, 0f, widthPx.toFloat(), y(heightUnits), paint)
        canvas.restore()
    }
}

object GlassRender {
    /** Panel corner radius in dp (pills get a smaller one automatically). */
    const val CORNER_DP = 26f

    /** Maximum text size in dp per design unit (fixed typography). */
    const val TEXT_DP_PER_UNIT = 0.87f

    /**
     * Draws the glass panel (clear, see-through glass with a thin light border, as on a real home screen) and then the design on top.
     * Returns null if the bitmap cannot be allocated (very low memory), so the caller can fall back.
     */
    fun render(
        context: Context, wPx: Int, hPx: Int, density: Float, vw: Float, vh: Float,
        drawPanel: Boolean = true,
        draw: (Scene) -> Unit
    ): Bitmap? {
        if (wPx < 2 || hPx < 2) return null
        val bmp = try {
            Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
        } catch (e: OutOfMemoryError) {
            return null
        }
        val canvas = Canvas(bmp)
        val stroke = 1.2f * density
        val radius = min(CORNER_DP * density, min(wPx, hPx) / 2f)
        val inset = stroke / 2f
        val rect = RectF(inset, inset, wPx - inset, hPx - inset)
        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, hPx.toFloat(), GlassColors.PANEL_TOP, GlassColors.PANEL_BOTTOM, Shader.TileMode.CLAMP)
        }
        if (drawPanel) canvas.drawPath(path, fill)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            shader = LinearGradient(0f, 0f, wPx.toFloat(), hPx.toFloat(), GlassColors.BORDER, 0x14FFFFFF, Shader.TileMode.CLAMP)
        }
        if (drawPanel) canvas.drawPath(path, border)

        val scale = min(wPx / vw, hPx / vh)
        // Fixed typography: text stops growing once the widget is larger than the default launcher size
        // (about 0.87 dp per design unit); geometry still scales. Text shrinks only when space is short.
        val textScale = min(scale, density * TEXT_DP_PER_UNIT)
        val ox = (wPx - vw * scale) / 2f
        val oy = (hPx - vh * scale) / 2f
        try {
            draw(Scene(canvas, GlassFonts.get(context), scale, ox, oy, wPx, hPx, path, textScale))
        } catch (e: Exception) {
            com.mote.app.core.common.MoteLog.w("Glass design failed to draw", e)
        }
        return bmp
    }
}
