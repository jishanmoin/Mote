package com.mote.app.features.glass

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import com.mote.app.core.common.MoteLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * See-through screen opened by tapping a weather widget that is set to "My location".
 * Android only lets an app read the device position while it is on screen, so this is the
 * supported way to refresh it on demand: find the position, download the weather, close.
 * No background location access is requested anywhere in Mote.
 */
class WxRefreshActivity : Activity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = applicationContext
        scope.launch {
            try {
                var note: String? = null
                if (WxLocator.hasPermission(app)) {
                    val loc = WxLocator.locate(app)
                    if (loc != null) GlassStore.get(app).updateAutoLocation(loc)
                    else note = "Couldn't find your position. Using the last one."
                } else {
                    note = "Location permission is off. Open the widget settings to allow it."
                }
                val ok = WxRepository.refreshAllPlaced(app, force = true)
                if (!ok) note = "Couldn't refresh the weather. Check your connection."
                if (note != null) Toast.makeText(app, note, Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                MoteLog.w("Weather tap refresh failed", e)
            } finally {
                finish()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
