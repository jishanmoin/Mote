package com.mote.app.services.floating

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.mote.app.R
import com.mote.app.core.common.safely
import com.mote.app.core.preferences.FloatingConfig
import com.mote.app.core.preferences.FloatingType
import com.mote.app.features.music.MusicCommand

/**
 * One draggable overlay window. Built from plain Views on purpose: no Compose runtime or
 * lifecycle owners are needed inside a Service, which keeps the overlay light and robust.
 */
class FloatingView(
    private val context: Context,
    val type: FloatingType,
    private val windowManager: WindowManager,
    private val onMoved: (Int, Int) -> Unit,
    private val onMusic: (MusicCommand) -> Unit
) {
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()

    private val root = LinearLayout(context)
    private val primary = TextView(context)
    private val secondary = TextView(context)
    private val background = GradientDrawable()
    private var prev: ImageView? = null
    private var play: ImageView? = null
    private var next: ImageView? = null
    private var attached = false

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    init {
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(14), dp(10), dp(14), dp(10))
        background.cornerRadius = dp(18).toFloat()
        root.background = background

        primary.maxLines = 1
        primary.ellipsize = TextUtils.TruncateAt.END
        secondary.maxLines = 1
        secondary.ellipsize = TextUtils.TruncateAt.END
        root.addView(primary)
        root.addView(secondary)

        if (type == FloatingType.MUSIC) {
            primary.maxWidth = dp(220)
            secondary.maxWidth = dp(220)
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_HORIZONTAL
            row.setPadding(0, dp(6), 0, 0)
            prev = controlButton(R.drawable.ic_prev) { onMusic(MusicCommand.PREVIOUS) }
            play = controlButton(R.drawable.ic_play) { onMusic(MusicCommand.PLAY_PAUSE) }
            next = controlButton(R.drawable.ic_next) { onMusic(MusicCommand.NEXT) }
            row.addView(prev)
            row.addView(play)
            row.addView(next)
            root.addView(row)
        }

        installDrag()
    }

    private fun controlButton(icon: Int, onClick: () -> Unit): ImageView {
        val v = ImageView(context)
        v.setImageResource(icon)
        v.setPadding(dp(8), dp(8), dp(8), dp(8))
        v.layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        v.setOnClickListener { onClick() }
        return v
    }

    private fun installDrag() {
        var startX = 0
        var startY = 0
        var downX = 0f
        var downY = 0f
        root.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    downX = e.rawX
                    downY = e.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dm = context.resources.displayMetrics
                    params.x = (startX + (e.rawX - downX)).toInt().coerceIn(0, (dm.widthPixels - root.width).coerceAtLeast(0))
                    params.y = (startY + (e.rawY - downY)).toInt().coerceIn(0, (dm.heightPixels - root.height).coerceAtLeast(0))
                    if (attached) safely(Unit) { windowManager.updateViewLayout(root, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    onMoved(params.x, params.y)
                    true
                }
                else -> false
            }
        }
    }

    fun applyConfig(cfg: FloatingConfig) {
        val text = cfg.colorArgb
        primary.setTextColor(text)
        secondary.setTextColor(ColorUtils.setAlphaComponent(text, 190))
        primary.setTextSize(TypedValue.COMPLEX_UNIT_SP, cfg.textSizeSp)
        secondary.setTextSize(TypedValue.COMPLEX_UNIT_SP, (cfg.textSizeSp * 0.58f).coerceAtLeast(10f))
        // Pick a backdrop that contrasts with the chosen text colour.
        val light = ColorUtils.calculateLuminance(text) > 0.5
        val base = if (light) Color.BLACK else Color.WHITE
        background.setColor(ColorUtils.setAlphaComponent(base, (cfg.alphaPct * 255) / 100))
        listOf(prev, play, next).forEach { it?.setColorFilter(text) }
        params.x = cfg.x
        params.y = cfg.y
        if (attached) safely(Unit) { windowManager.updateViewLayout(root, params) }
    }

    fun setText(first: String, second: String?) {
        primary.text = first
        if (second.isNullOrBlank()) {
            secondary.visibility = View.GONE
        } else {
            secondary.visibility = View.VISIBLE
            secondary.text = second
        }
    }

    fun setPlaying(playing: Boolean) {
        play?.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
    }

    fun attach() {
        if (attached) return
        try {
            windowManager.addView(root, params)
            attached = true
        } catch (e: Exception) {
            // Permission revoked or the window could not be added: stay hidden rather than crash.
            attached = false
        }
    }

    fun detach() {
        if (!attached) return
        safely(Unit) { windowManager.removeView(root) }
        attached = false
    }
}
