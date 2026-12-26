package com.mote.app.services.floating

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.mote.app.core.common.MoteLog
import com.mote.app.core.common.safely
import com.mote.app.core.preferences.MotePrefs
import kotlinx.coroutines.flow.first

/** Entry points the UI uses to manage the floating widget service. */
object FloatingController {

    fun canDrawOverlays(context: Context): Boolean = safely(false) { Settings.canDrawOverlays(context) }

    /** Opens Android's "Display over other apps" screen for Mote. Only ever called from a button press. */
    fun overlaySettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

    fun start(context: Context) {
        try {
            ContextCompat.startForegroundService(context, Intent(context, FloatingService::class.java))
        } catch (e: Exception) {
            MoteLog.w("Could not start floating service", e)
        }
    }

    fun stop(context: Context) {
        safely(Unit) { context.stopService(Intent(context, FloatingService::class.java)) }
    }

    /**
     * Starts the service if a floating widget is enabled and the overlay permission is granted.
     * Call only while the app is in the foreground (Android restricts starting foreground services).
     */
    suspend fun sync(context: Context) {
        val configs = MotePrefs.get(context).floatingConfigs.first()
        val anyEnabled = configs.values.any { it.enabled }
        if (anyEnabled && canDrawOverlays(context) && !FloatingService.running) {
            start(context)
        }
    }
}
