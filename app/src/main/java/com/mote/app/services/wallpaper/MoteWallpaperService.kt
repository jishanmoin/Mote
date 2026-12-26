package com.mote.app.services.wallpaper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.mote.app.core.common.MoteLog
import com.mote.app.core.common.safely
import com.mote.app.core.preferences.LiveSource
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.core.preferences.WallpaperKind
import com.mote.app.features.wallpaper.BitmapLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Live wallpaper engine for Mote. One engine instance exists per surface (home preview, home,
 * sometimes lock). Resource rules:
 *  - nothing is decoded or played while the wallpaper is invisible or the screen is off;
 *  - the video player is paused immediately when hidden and fully released after a short delay;
 *  - GIF animation and the experiment loop are stopped when hidden;
 *  - everything is released in onSurfaceDestroyed / onDestroy.
 */
class MoteWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = MoteEngine()

    private inner class MoteEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val handler = Handler(Looper.getMainLooper())

        private var source = LiveSource()
        private var visible = false
        private var screenOn = true
        private var surfaceW = 0
        private var surfaceH = 0
        private var surfaceReady = false
        private var generation = 0

        private var still: Bitmap? = null
        private var gif: Drawable? = null
        private var player: ExoPlayer? = null
        private var experiment: ExperimentRenderer? = null
        private var lastFrameMs = 0L
        private var sourceJob: Job? = null

        private val active: Boolean get() = visible && screenOn

        private val screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        screenOn = false
                        updatePlayback()
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        screenOn = true
                        updatePlayback()
                    }
                }
            }
        }

        private val releasePlayerRunnable = Runnable {
            if (!active) releasePlayer()
        }

        private val frameRunnable = object : Runnable {
            override fun run() {
                if (!active || experiment == null) return
                val now = SystemClock.uptimeMillis()
                val dt = if (lastFrameMs == 0L) 0.033f else (now - lastFrameMs) / 1000f
                lastFrameMs = now
                experiment?.step(dt, now)
                drawWith { experiment?.draw(it) }
                handler.postDelayed(this, 33L)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            registerReceiver(screenReceiver, filter)
            sourceJob = scope.launch {
                MotePrefs.get(applicationContext).liveSource.collect { next ->
                    source = next
                    reloadSource()
                }
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            val changed = width != surfaceW || height != surfaceH || !surfaceReady
            surfaceW = width
            surfaceH = height
            surfaceReady = true
            if (changed) reloadSource() else redrawStill()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceReady = false
            visible = false
            releaseAll()
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            updatePlayback()
        }

        override fun onTouchEvent(event: MotionEvent) {
            experiment?.onTouch(event)
        }

        override fun onDestroy() {
            sourceJob?.cancel()
            scope.cancel()
            handler.removeCallbacksAndMessages(null)
            safely(Unit) { unregisterReceiver(screenReceiver) }
            releaseAll()
            super.onDestroy()
        }

        // ---- source handling --------------------------------------------------------------

        private fun reloadSource() {
            if (!surfaceReady || surfaceW <= 0 || surfaceH <= 0) return
            releaseAll()
            val myGeneration = ++generation
            when (source.kind) {
                WallpaperKind.IMAGE -> loadStill(Uri.parse(source.uri), myGeneration)
                WallpaperKind.GIF -> loadGif(Uri.parse(source.uri), myGeneration)
                WallpaperKind.VIDEO -> startVideo(Uri.parse(source.uri))
                WallpaperKind.EXPERIMENT -> {
                    experiment = ExperimentRenderer(source.uri).also { it.resize(surfaceW, surfaceH) }
                    updatePlayback()
                }
            }
        }

        private fun loadStill(uri: Uri, gen: Int) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { BitmapLoader.decode(applicationContext, uri, surfaceW, surfaceH) }
                if (gen != generation) return@launch
                still = bmp
                if (bmp == null) MoteLog.w("Live wallpaper: could not decode image")
                redrawStill()
            }
        }

        private fun loadGif(uri: Uri, gen: Int) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                // Animated GIF decoding needs ImageDecoder (Android 9+). Older versions show the first frame.
                loadStill(uri, gen)
                return
            }
            scope.launch {
                val drawable: Drawable? = withContext(Dispatchers.IO) {
                    safely<Drawable?>(null) {
                        val src = ImageDecoder.createSource(applicationContext.contentResolver, uri)
                        ImageDecoder.decodeDrawable(src) { decoder, info, _ ->
                            val sample = max(1, minOf(info.size.width / max(surfaceW, 1), info.size.height / max(surfaceH, 1)))
                            decoder.setTargetSampleSize(sample)
                        }
                    }
                }
                if (gen != generation) return@launch
                if (drawable == null) {
                    MoteLog.w("Live wallpaper: could not decode GIF")
                    return@launch
                }
                gif = drawable
                drawable.callback = object : Drawable.Callback {
                    override fun invalidateDrawable(who: Drawable) {
                        if (active) drawGif()
                    }

                    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
                        handler.postAtTime(what, who, `when`)
                    }

                    override fun unscheduleDrawable(who: Drawable, what: Runnable) {
                        handler.removeCallbacks(what, who)
                    }
                }
                if (drawable is AnimatedImageDrawable) {
                    drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                }
                updatePlayback()
                drawGif()
            }
        }

        private fun startVideo(uri: Uri) {
            val p = ExoPlayer.Builder(applicationContext).build()
            p.volume = 0f
            p.repeatMode = Player.REPEAT_MODE_ONE
            p.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            p.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    MoteLog.w("Live wallpaper video error", error)
                    releasePlayer()
                }
            })
            p.setVideoSurface(surfaceHolder.surface)
            p.setMediaItem(MediaItem.fromUri(uri))
            p.prepare()
            p.playWhenReady = active
            player = p
        }

        // ---- lifecycle / playback ---------------------------------------------------------

        private fun updatePlayback() {
            if (active) {
                handler.removeCallbacks(releasePlayerRunnable)
                when (source.kind) {
                    WallpaperKind.VIDEO -> {
                        val p = player
                        if (p == null) reloadSource() else p.playWhenReady = true
                    }
                    WallpaperKind.GIF -> {
                        (gif as? AnimatedImageDrawable)?.start()
                        drawGif()
                    }
                    WallpaperKind.IMAGE -> redrawStill()
                    WallpaperKind.EXPERIMENT -> {
                        lastFrameMs = 0L
                        handler.removeCallbacks(frameRunnable)
                        if (experiment != null) handler.post(frameRunnable)
                    }
                }
            } else {
                handler.removeCallbacks(frameRunnable)
                (gif as? AnimatedImageDrawable)?.stop()
                player?.playWhenReady = false
                if (player != null) handler.postDelayed(releasePlayerRunnable, 15_000L)
            }
        }

        private fun releasePlayer() {
            handler.removeCallbacks(releasePlayerRunnable)
            val p = player ?: return
            player = null
            safely(Unit) {
                p.clearVideoSurface()
                p.release()
            }
        }

        private fun releaseAll() {
            generation++
            handler.removeCallbacks(frameRunnable)
            releasePlayer()
            (gif as? AnimatedImageDrawable)?.stop()
            gif?.callback = null
            gif = null
            still = null
            experiment = null
        }

        // ---- drawing ----------------------------------------------------------------------

        private fun drawWith(block: (Canvas) -> Unit) {
            if (!surfaceReady) return
            var canvas: Canvas? = null
            try {
                canvas = surfaceHolder.lockCanvas()
                if (canvas != null) block(canvas)
            } catch (e: Exception) {
                MoteLog.w("Live wallpaper draw failed", e)
            } finally {
                if (canvas != null) {
                    safely(Unit) { surfaceHolder.unlockCanvasAndPost(canvas) }
                }
            }
        }

        private fun redrawStill() {
            if (source.kind != WallpaperKind.IMAGE && !(source.kind == WallpaperKind.GIF && gif == null)) return
            val bmp = still
            drawWith { c ->
                c.drawColor(Color.BLACK)
                if (bmp != null) {
                    val scale = max(surfaceW.toFloat() / bmp.width, surfaceH.toFloat() / bmp.height)
                    val dx = (surfaceW - bmp.width * scale) / 2f
                    val dy = (surfaceH - bmp.height * scale) / 2f
                    c.save()
                    c.translate(dx, dy)
                    c.scale(scale, scale)
                    c.drawBitmap(bmp, 0f, 0f, null)
                    c.restore()
                }
            }
        }

        private fun drawGif() {
            val d = gif ?: return
            val w = d.intrinsicWidth
            val h = d.intrinsicHeight
            if (w <= 0 || h <= 0) return
            drawWith { c ->
                c.drawColor(Color.BLACK)
                val scale = max(surfaceW.toFloat() / w, surfaceH.toFloat() / h)
                c.save()
                c.translate((surfaceW - w * scale) / 2f, (surfaceH - h * scale) / 2f)
                c.scale(scale, scale)
                d.setBounds(0, 0, w, h)
                d.draw(c)
                c.restore()
            }
        }
    }
}
