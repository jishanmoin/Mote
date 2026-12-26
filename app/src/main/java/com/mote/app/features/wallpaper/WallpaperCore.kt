package com.mote.app.features.wallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.mote.app.core.common.MoteLog
import com.mote.app.core.common.safely
import com.mote.app.core.preferences.ApplyTarget
import com.mote.app.core.preferences.LiveSource
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.core.preferences.WallpaperItem
import com.mote.app.core.preferences.WallpaperKind
import com.mote.app.services.wallpaper.MoteWallpaperService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Locale

object MediaKinds {
    /** MIME types offered in the system file picker: JPG, JPEG, PNG, WebP, GIF, MP4, WebM. */
    val PICKER_MIME = arrayOf(
        "image/jpeg", "image/png", "image/webp", "image/gif", "video/mp4", "video/webm"
    )

    private val extensionKinds = mapOf(
        "jpg" to WallpaperKind.IMAGE,
        "jpeg" to WallpaperKind.IMAGE,
        "png" to WallpaperKind.IMAGE,
        "webp" to WallpaperKind.IMAGE,
        "gif" to WallpaperKind.GIF,
        "mp4" to WallpaperKind.VIDEO,
        "webm" to WallpaperKind.VIDEO
    )

    fun displayName(context: Context, uri: Uri): String {
        val fromProvider = safely<String?>(null) {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }
        return fromProvider ?: (uri.lastPathSegment ?: "wallpaper")
    }

    /** Returns the supported kind of [uri] or null if the file type is not supported. */
    fun kindOf(context: Context, uri: Uri): WallpaperKind? {
        val mime = context.contentResolver.getType(uri)?.lowercase(Locale.ROOT)
        when (mime) {
            "image/gif" -> return WallpaperKind.GIF
            "image/jpeg", "image/jpg", "image/png", "image/webp" -> return WallpaperKind.IMAGE
            "video/mp4", "video/webm" -> return WallpaperKind.VIDEO
        }
        val ext = displayName(context, uri).substringAfterLast('.', "").lowercase(Locale.ROOT)
        return extensionKinds[ext]
    }

    fun toItem(context: Context, uri: Uri): WallpaperItem? {
        val kind = kindOf(context, uri) ?: return null
        safely(Unit) {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return WallpaperItem(uri.toString(), kind, displayName(context, uri))
    }
}

object BitmapLoader {
    /** Decodes [uri] at a size no smaller than [maxW] x [maxH] where possible, using power-of-two sampling. */
    fun decode(context: Context, uri: Uri, maxW: Int, maxH: Int): Bitmap? {
        return safely<Bitmap?>(null) {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@safely null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxW && bounds.outHeight / (sample * 2) >= maxH) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return@safely null
            val rotation = exifRotation(resolver, uri)
            if (rotation == 0) {
                bmp
            } else {
                val m = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
        }
    }

    private fun exifRotation(resolver: ContentResolver, uri: Uri): Int = safely(0) {
        val stream = resolver.openInputStream(uri) ?: return@safely 0
        stream.use { s ->
            when (ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }
    }

    /** A small preview bitmap for any wallpaper kind (first frame for GIF/video). */
    fun thumbnail(context: Context, item: WallpaperItem, maxPx: Int): Bitmap? {
        val uri = Uri.parse(item.uri)
        return when (item.kind) {
            WallpaperKind.IMAGE, WallpaperKind.GIF -> decode(context, uri, maxPx, maxPx)
            WallpaperKind.VIDEO -> safely<Bitmap?>(null) {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(context, uri)
                    val frame = r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (frame == null) {
                        null
                    } else {
                        val scale = maxPx.toFloat() / maxOf(frame.width, frame.height).coerceAtLeast(1)
                        if (scale >= 1f) frame else Bitmap.createScaledBitmap(
                            frame,
                            (frame.width * scale).toInt().coerceAtLeast(1),
                            (frame.height * scale).toInt().coerceAtLeast(1),
                            true
                        )
                    }
                } finally {
                    r.release()
                }
            }
            WallpaperKind.EXPERIMENT -> null
        }
    }
}

sealed class ApplyResult {
    object Success : ApplyResult()
    data class Failure(val message: String) : ApplyResult()
}

/** Applies wallpapers through the supported WallpaperManager API only. */
object WallpaperApplier {

    private fun flagsFor(target: ApplyTarget): Int = when (target) {
        ApplyTarget.HOME -> WallpaperManager.FLAG_SYSTEM
        ApplyTarget.LOCK -> WallpaperManager.FLAG_LOCK
        ApplyTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
    }

    private fun precheck(wm: WallpaperManager): ApplyResult? {
        if (!wm.isWallpaperSupported) return ApplyResult.Failure("This device does not support changing the wallpaper.")
        if (!wm.isSetWallpaperAllowed) return ApplyResult.Failure("Wallpaper changes are blocked by device policy.")
        return null
    }

    fun applyBitmap(context: Context, bitmap: Bitmap, target: ApplyTarget): ApplyResult {
        val wm = WallpaperManager.getInstance(context)
        precheck(wm)?.let { return it }
        return try {
            wm.setBitmap(bitmap, null, true, flagsFor(target))
            ApplyResult.Success
        } catch (e: Exception) {
            MoteLog.w("setBitmap failed", e)
            ApplyResult.Failure("Android refused the wallpaper change: ${e.message ?: "unknown error"}")
        }
    }

    suspend fun applyStatic(context: Context, uri: Uri, target: ApplyTarget): ApplyResult =
        withContext(Dispatchers.IO) {
            val wm = WallpaperManager.getInstance(context)
            precheck(wm)?.let { return@withContext it }
            val dm = context.resources.displayMetrics
            val w = maxOf(wm.desiredMinimumWidth, dm.widthPixels)
            val h = maxOf(wm.desiredMinimumHeight, dm.heightPixels)
            val bmp = BitmapLoader.decode(context, uri, w, h)
                ?: return@withContext ApplyResult.Failure("Could not read that image.")
            applyBitmap(context, bmp, target)
        }

    fun isMoteLiveActive(context: Context): Boolean = safely(false) {
        WallpaperManager.getInstance(context).wallpaperInfo?.packageName == context.packageName
    }

    fun liveWallpaperIntent(context: Context): Intent =
        Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            ComponentName(context, MoteWallpaperService::class.java)
        )

    fun liveChooserIntent(): Intent = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)

    suspend fun setLiveSource(context: Context, source: LiveSource) {
        MotePrefs.get(context).setLiveSource(source)
    }
}

/** One rotation step: used by the periodic worker and by the "Rotate now" button. */
object WallpaperRotation {
    suspend fun rotateOnce(context: Context): Boolean {
        val prefs = MotePrefs.get(context)
        val list = prefs.playlist.first()
        if (list.isEmpty()) return false
        val cfg = prefs.rotation.first()
        val liveActive = WallpaperApplier.isMoteLiveActive(context)
        val start = cfg.nextIndex.coerceAtLeast(0) % list.size

        for (step in 0 until list.size) {
            val index = (start + step) % list.size
            val item = list[index]
            val ok = when {
                // Mote live wallpaper is running: it can display every kind, so just switch its source.
                liveActive -> {
                    prefs.setLiveSource(LiveSource(item.kind, item.uri))
                    true
                }
                // Otherwise only still images can be applied as a normal wallpaper.
                item.kind == WallpaperKind.IMAGE ->
                    WallpaperApplier.applyStatic(context, Uri.parse(item.uri), cfg.target) is ApplyResult.Success
                else -> false
            }
            if (ok) {
                prefs.setLastWallpaper(item)
                prefs.setRotation(cfg.copy(nextIndex = (index + 1) % list.size))
                return true
            }
        }
        return false
    }
}
