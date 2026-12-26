package com.mote.app.features.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.mote.app.core.common.MoteLog
import com.mote.app.core.common.requireService
import com.mote.app.core.common.safely
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.features.widgets.WidgetRefresher
import com.mote.app.features.widgets.WidgetType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class MusicSnapshot(
    val hasAccess: Boolean,
    val title: String,
    val artist: String,
    val playing: Boolean,
    val hasArt: Boolean,
    val sourcePackage: String
) {
    val hasTrack: Boolean get() = title.isNotBlank()

    fun encode(): String = JSONObject()
        .put("access", hasAccess)
        .put("title", title)
        .put("artist", artist)
        .put("playing", playing)
        .put("art", hasArt)
        .put("pkg", sourcePackage)
        .toString()

    companion object {
        val EMPTY = MusicSnapshot(false, "", "", false, false, "")

        fun decode(s: String?): MusicSnapshot {
            if (s.isNullOrBlank()) return EMPTY
            return try {
                val o = JSONObject(s)
                MusicSnapshot(
                    hasAccess = o.optBoolean("access", false),
                    title = o.optString("title"),
                    artist = o.optString("artist"),
                    playing = o.optBoolean("playing", false),
                    hasArt = o.optBoolean("art", false),
                    sourcePackage = o.optString("pkg")
                )
            } catch (e: Exception) {
                EMPTY
            }
        }
    }
}

enum class MusicCommand { PLAY_PAUSE, NEXT, PREVIOUS }

object MusicAccess {
    fun isGranted(context: Context): Boolean = safely(false) {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }

    /** Opens the notification-access screen (the detail page for Mote on Android 11+). */
    fun settingsIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val component = ComponentName(context, MoteNotificationListener::class.java)
            return Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
        }
        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }

    fun fallbackSettingsIntent(): Intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

    fun appInfoIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
}

/**
 * Follows the active media sessions of other apps through MediaSessionManager. This only works
 * while the user has granted notification access, because that is how Android gates session
 * access for third-party apps. Mote never reads notification content and never stores or uploads
 * listening history: only the current track is kept, locally, so widgets can draw it.
 */
object MusicMonitor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutableState = MutableStateFlow(MusicSnapshot.EMPTY)
    val state: StateFlow<MusicSnapshot> = mutableState

    private var appContext: Context? = null
    private var component: ComponentName? = null
    private var manager: MediaSessionManager? = null
    private var controllers: List<MediaController> = emptyList()
    private val callbacks = ArrayList<Pair<MediaController, MediaController.Callback>>()
    private var publishJob: Job? = null

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> onSessions(list ?: emptyList()) }

    fun artFile(context: Context): File = File(context.cacheDir, "music_art.png")

    @Synchronized
    fun attach(context: Context, listener: ComponentName) {
        val ctx = context.applicationContext
        appContext = ctx
        component = listener
        val m = ctx.requireService(MediaSessionManager::class.java)
        manager = m
        try {
            m.addOnActiveSessionsChangedListener(sessionsListener, listener)
            onSessions(m.getActiveSessions(listener))
        } catch (e: SecurityException) {
            MoteLog.w("No media session access", e)
        }
    }

    @Synchronized
    fun detach() {
        safely(Unit) { manager?.removeOnActiveSessionsChangedListener(sessionsListener) }
        clearCallbacks()
        controllers = emptyList()
        manager = null
        mutableState.value = MusicSnapshot.EMPTY
    }

    private fun clearCallbacks() {
        for ((controller, callback) in callbacks) {
            safely(Unit) { controller.unregisterCallback(callback) }
        }
        callbacks.clear()
    }

    @Synchronized
    private fun onSessions(list: List<MediaController>) {
        clearCallbacks()
        controllers = list
        for (controller in list) {
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = schedulePublish()
                override fun onMetadataChanged(metadata: MediaMetadata?) = schedulePublish()
                override fun onSessionDestroyed() = schedulePublish()
            }
            safely(Unit) { controller.registerCallback(cb) }
            callbacks.add(controller to cb)
        }
        schedulePublish()
    }

    private fun schedulePublish() {
        publishJob?.cancel()
        publishJob = scope.launch {
            delay(250)
            publishNow()
        }
    }

    private fun best(list: List<MediaController>): MediaController? =
        list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()

    private suspend fun publishNow() {
        val ctx = appContext ?: return
        val controller = synchronized(this) { best(controllers) }
        val snapshot: MusicSnapshot
        if (controller == null) {
            safely(Unit) { artFile(ctx).delete() }
            snapshot = MusicSnapshot(true, "", "", false, false, "")
        } else {
            val md = controller.metadata
            val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
            val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
            val bitmap: Bitmap? = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            val hasArt = writeArt(ctx, bitmap)
            snapshot = MusicSnapshot(
                hasAccess = true,
                title = title,
                artist = artist,
                playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING,
                hasArt = hasArt,
                sourcePackage = controller.packageName ?: ""
            )
        }
        val changed = snapshot != mutableState.value
        mutableState.value = snapshot
        if (changed) {
            MotePrefs.get(ctx).setMusicJson(snapshot.encode())
            WidgetRefresher.refreshType(ctx, WidgetType.MUSIC)
        }
    }

    private fun writeArt(context: Context, bitmap: Bitmap?): Boolean {
        val file = artFile(context)
        if (bitmap == null) {
            safely(Unit) { file.delete() }
            return false
        }
        return safely(false) {
            val max = 256
            val scale = max.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
            val out = if (scale < 1f) {
                Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
            } else {
                bitmap
            }
            FileOutputStream(file).use { out.compress(Bitmap.CompressFormat.PNG, 90, it) }
            true
        }
    }

    /** Active controller to send commands to, even if the listener has not (re)attached yet. */
    private fun controllerFor(context: Context): MediaController? {
        synchronized(this) {
            best(controllers)?.let { return it }
        }
        return safely<MediaController?>(null) {
            val m = context.requireService(MediaSessionManager::class.java)
            best(m.getActiveSessions(ComponentName(context, MoteNotificationListener::class.java)))
        }
    }

    fun send(context: Context, command: MusicCommand): Boolean {
        val controller = controllerFor(context.applicationContext) ?: return false
        return safely(false) {
            val controls = controller.transportControls
            when (command) {
                MusicCommand.NEXT -> controls.skipToNext()
                MusicCommand.PREVIOUS -> controls.skipToPrevious()
                MusicCommand.PLAY_PAUSE ->
                    if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) controls.pause() else controls.play()
            }
            true
        }
    }

    /** Last stored snapshot, for widgets that render while the listener is not running. */
    suspend fun stored(context: Context): MusicSnapshot {
        val json = MotePrefs.get(context).musicJson.firstOrNull()
        val s = MusicSnapshot.decode(json)
        return s.copy(hasAccess = MusicAccess.isGranted(context))
    }
}
