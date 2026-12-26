package com.mote.app.features.glass

import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import android.provider.AlarmClock
import android.provider.Settings
import android.widget.Toast
import com.mote.app.core.common.MoteLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

// =================================================================================================
// Phase 2E-2: Quick Settings, Android side. Reads real states, carries out the operations that
// public APIs allow, and maps every other tile to the system screen that does allow it.
// No hidden API, reflection, root, accessibility automation or service is used anywhere here.
// =================================================================================================

/** Reads the current torch state through the public TorchCallback (called back at once with the current state). */
object QsTorch {
    fun flashCameraId(context: Context): String? {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
            var any: String? = null
            for (id in cm.cameraIdList) {
                val ch = cm.getCameraCharacteristics(id)
                if (ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) != true) continue
                if (ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) return id
                if (any == null) any = id
            }
            any
        } catch (e: CameraAccessException) {
            null
        } catch (e: SecurityException) {
            null
        } catch (e: RuntimeException) {
            null
        }
    }

    /** true / false = torch on / off, null = could not be read in time. */
    suspend fun read(context: Context, id: String): Boolean? {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
        var cb: CameraManager.TorchCallback? = null
        return try {
            withTimeoutOrNull(700) {
                suspendCancellableCoroutine<Boolean?> { cont ->
                    val callback = object : CameraManager.TorchCallback() {
                        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                            if (cameraId == id && cont.isActive) cont.resume(enabled)
                        }
                    }
                    cb = callback
                    try {
                        cm.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
                    } catch (e: RuntimeException) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } finally {
            // always let go of the callback, on success, timeout and cancellation alike
            cb?.let { try { cm.unregisterTorchCallback(it) } catch (_: RuntimeException) {} }
        }
    }
}

object QsReader {

    suspend fun view(context: Context): QsView {
        val app = context.applicationContext
        val states = HashMap<QsFn, QsState>()
        val pm = app.packageManager

        val audio = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val ringer = audio?.let { ringerOf(it.ringerMode) }
        val volume = audio?.let { QsMath.volumePercent(it.getStreamVolume(AudioManager.STREAM_MUSIC), it.getStreamMaxVolume(AudioManager.STREAM_MUSIC)) }

        val cr = app.contentResolver
        val rawBrightness = try { Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS) } catch (e: Settings.SettingNotFoundException) { -1 }
        val brightness = if (rawBrightness < 0) null else QsMath.brightnessPercent(rawBrightness)
        val auto = try { Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC } catch (e: Settings.SettingNotFoundException) { false }

        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val policy = nm?.isNotificationPolicyAccessGranted == true
        val canWrite = Settings.System.canWrite(app)

        // Wi-Fi
        states[QsFn.WIFI] = if (!pm.hasSystemFeature(PackageManager.FEATURE_WIFI)) QsState.UNAVAILABLE else try {
            val wm = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wm == null) QsState.UNKNOWN else if (wm.isWifiEnabled) QsState.ON else QsState.OFF
        } catch (e: SecurityException) { QsState.UNKNOWN }

        // Airplane mode
        states[QsFn.AIRPLANE] = try {
            if (Settings.Global.getInt(cr, Settings.Global.AIRPLANE_MODE_ON, 0) == 1) QsState.ON else QsState.OFF
        } catch (e: Exception) { QsState.UNKNOWN }

        // Alarm: is an alarm set (the next one, as Android reports it)
        states[QsFn.ALARM] = try {
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (am == null) QsState.UNKNOWN else if (am.nextAlarmClock != null) QsState.ON else QsState.OFF
        } catch (e: Exception) { QsState.UNKNOWN }

        // Bluetooth
        states[QsFn.BLUETOOTH] = if (!pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)) QsState.UNAVAILABLE else try {
            val adapter = (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            if (adapter == null) QsState.UNAVAILABLE else if (adapter.isEnabled) QsState.ON else QsState.OFF
        } catch (e: SecurityException) { QsState.UNKNOWN }

        // Dark theme: the system's night flag as seen by the app (Mote does not override it)
        states[QsFn.DARK] = if (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES) QsState.ON else QsState.OFF

        // Mobile data: Android does not let an app read the switch. Only "the phone is using mobile data right now" is known.
        states[QsFn.DATA] = if (!pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) QsState.UNAVAILABLE else try {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) QsState.ON else QsState.UNKNOWN
        } catch (e: SecurityException) { QsState.UNKNOWN }

        // Do Not Disturb: readable without any permission
        states[QsFn.DND] = when (nm?.currentInterruptionFilter) {
            null, NotificationManager.INTERRUPTION_FILTER_UNKNOWN -> QsState.UNKNOWN
            NotificationManager.INTERRUPTION_FILTER_ALL -> QsState.OFF
            else -> QsState.ON
        }

        // Hotspot: no public API reports it
        states[QsFn.HOTSPOT] = if (!pm.hasSystemFeature(PackageManager.FEATURE_WIFI)) QsState.UNAVAILABLE else QsState.UNKNOWN

        // Location
        states[QsFn.LOCATION] = try {
            val lm = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            if (lm == null) QsState.UNKNOWN else if (Build.VERSION.SDK_INT >= 28) { if (lm.isLocationEnabled) QsState.ON else QsState.OFF }
            else { @Suppress("DEPRECATION") if (Settings.Secure.getInt(cr, Settings.Secure.LOCATION_MODE, 0) != Settings.Secure.LOCATION_MODE_OFF) QsState.ON else QsState.OFF }
        } catch (e: Exception) { QsState.UNKNOWN }

        // Auto-rotate
        states[QsFn.ROTATE] = try {
            if (Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0) == 1) QsState.ON else QsState.OFF
        } catch (e: Exception) { QsState.UNKNOWN }

        // Sound / vibrate follow the ringer mode
        states[QsFn.SOUND] = when (ringer) { null -> QsState.UNKNOWN; Ringer.NORMAL -> QsState.ON; else -> QsState.OFF }
        val hasVibrator = try { (app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.hasVibrator() == true } catch (e: Exception) { false }
        states[QsFn.VIBRATE] = when {
            !hasVibrator -> QsState.UNAVAILABLE
            ringer == null -> QsState.UNKNOWN
            ringer == Ringer.VIBRATE -> QsState.ON
            else -> QsState.OFF
        }

        // Torch
        val flashId = QsTorch.flashCameraId(app)
        states[QsFn.TORCH] = if (flashId == null) QsState.UNAVAILABLE else {
            when (QsTorch.read(app, flashId)) { true -> QsState.ON; false -> QsState.OFF; null -> QsState.UNKNOWN }
        }

        return QsView(states, ringer, volume, brightness, auto, canWrite, policy)
    }

    fun ringerOf(mode: Int): Ringer? = when (mode) {
        AudioManager.RINGER_MODE_SILENT -> Ringer.SILENT
        AudioManager.RINGER_MODE_VIBRATE -> Ringer.VIBRATE
        AudioManager.RINGER_MODE_NORMAL -> Ringer.NORMAL
        else -> null
    }
}

/** Operations a widget may do itself. Each returns true when the phone really is in the requested state. */
object QsActions {

    suspend fun run(context: Context, op: QsOp, arg: String): Boolean {
        val app = context.applicationContext
        return try {
            when (op) {
                QsOp.TORCH -> torch(app)
                QsOp.ROTATE -> rotate(app)
                QsOp.DND -> dnd(app)
                QsOp.RINGER -> ringer(app, arg)
                QsOp.VOLUME -> volume(app, arg)
                QsOp.BRIGHTNESS -> brightness(app, arg)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            MoteLog.w("Quick Settings $op refused by Android", e); false
        } catch (e: Exception) {
            MoteLog.w("Quick Settings $op failed", e); false
        }
    }

    private suspend fun torch(app: Context): Boolean {
        val id = QsTorch.flashCameraId(app) ?: return false
        val cm = app.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val now = QsTorch.read(app, id) ?: false
        cm.setTorchMode(id, !now)
        kotlinx.coroutines.delay(250)
        return true
    }

    private fun rotate(app: Context): Boolean {
        if (!Settings.System.canWrite(app)) return false
        val cr = app.contentResolver
        val now = Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0)
        return Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, if (now == 1) 0 else 1)
    }

    private fun dnd(app: Context): Boolean {
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) return false
        val off = nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL
        nm.setInterruptionFilter(if (off) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        return true
    }

    private fun ringer(app: Context, arg: String): Boolean {
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val target = try { Ringer.valueOf(arg) } catch (e: IllegalArgumentException) { return false }
        am.ringerMode = when (target) {
            Ringer.SILENT -> AudioManager.RINGER_MODE_SILENT
            Ringer.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
            Ringer.NORMAL -> AudioManager.RINGER_MODE_NORMAL
        }
        // Android may have refused silently (Do Not Disturb rules): report what the phone is really in
        return QsReader.ringerOf(am.ringerMode) == target
    }

    private fun volume(app: Context, arg: String): Boolean {
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val delta = arg.toIntOrNull() ?: return false
        val want = QsMath.volumeIndex(am.getStreamVolume(AudioManager.STREAM_MUSIC), max, delta)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, want, 0)
        return am.getStreamVolume(AudioManager.STREAM_MUSIC) == want
    }

    private fun brightness(app: Context, arg: String): Boolean {
        if (!Settings.System.canWrite(app)) return false
        val delta = arg.toIntOrNull() ?: return false
        val cr = app.contentResolver
        val raw = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        return Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, QsMath.brightnessRaw(raw, delta))
    }
}

/** The system screens a tile may open (all public constants). */
object QsPanels {
    fun intent(context: Context, panel: QsPanel): Intent {
        val i = when (panel) {
            QsPanel.INTERNET -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) else Intent(Settings.ACTION_WIRELESS_SETTINGS)
            QsPanel.WIFI -> Intent(Settings.ACTION_WIFI_SETTINGS)
            QsPanel.BLUETOOTH -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            QsPanel.AIRPLANE -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            QsPanel.LOCATION -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            QsPanel.DISPLAY -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            QsPanel.ALARMS -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            QsPanel.WIRELESS -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
            QsPanel.WRITE_SETTINGS -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.packageName))
            QsPanel.POLICY_ACCESS -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        }
        return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Opens the panel; some phones lack a particular screen, then the main Settings app opens. Returns false if nothing opened. */
    fun open(context: Context, panel: QsPanel): Boolean {
        try {
            context.startActivity(intent(context, panel)); return true
        } catch (e: ActivityNotFoundException) {
            MoteLog.w("No screen for $panel on this phone; opening Settings", e)
        } catch (e: SecurityException) {
            MoteLog.w("Screen for $panel refused", e)
        }
        return try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        } catch (e: Exception) { false }
    }
}

/**
 * See-through screen a tile opens so that Mote is in the foreground when it starts a system
 * screen (Android restricts starting screens from the background), then schedules two
 * one-shot refreshes so the tile shows the new state after the person comes back.
 */
class QsLaunchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val panel = intent?.getStringExtra(EXTRA_PANEL)?.let { n -> QsPanel.values().firstOrNull { it.name == n } }
            if (panel != null) {
                if (!QsPanels.open(this, panel)) Toast.makeText(this, "This phone has no settings screen for that.", Toast.LENGTH_LONG).show()
                QsRefreshWorker.schedule(applicationContext)
            }
        } catch (e: Exception) {
            MoteLog.w("Quick Settings launch failed", e)
        }
        finish()
    }

    companion object { const val EXTRA_PANEL = "panel" }
}
