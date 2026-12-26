package com.mote.app.features.music

import android.content.ComponentName
import android.service.notification.NotificationListenerService

/**
 * Exists only so Android grants Mote access to other apps' media sessions (the standard way
 * for third-party apps to build music widgets). It does not override any notification callback:
 * notification titles and text are never read, stored or sent anywhere.
 */
class MoteNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        MusicMonitor.attach(applicationContext, ComponentName(this, MoteNotificationListener::class.java))
    }

    override fun onListenerDisconnected() {
        MusicMonitor.detach()
        super.onListenerDisconnected()
    }
}
