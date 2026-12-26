package com.mote.app.services.floating

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.mote.app.MainActivity
import com.mote.app.R
import com.mote.app.core.common.formatBytes
import com.mote.app.core.common.requireService
import com.mote.app.core.common.safely
import com.mote.app.core.preferences.FloatingConfig
import com.mote.app.core.preferences.FloatingType
import com.mote.app.core.preferences.MotePrefs
import com.mote.app.features.monitoring.SystemReader
import com.mote.app.features.music.MusicAccess
import com.mote.app.features.music.MusicMonitor
import com.mote.app.features.music.MusicSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Hosts the floating overlay widgets. It is a foreground service because Android would otherwise
 * stop a background service that owns overlay windows. It runs only while at least one floating
 * widget is enabled and the overlay permission is granted, and it stops itself otherwise.
 *
 * Update strategy (no continuous polling):
 *  - clock: system ACTION_TIME_TICK (once a minute);
 *  - battery: ACTION_BATTERY_CHANGED broadcasts;
 *  - music: callbacks from MusicMonitor;
 *  - CPU / RAM: a 3 second timer that exists only while those widgets are visible and the screen is on.
 */
class FloatingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var windowManager: WindowManager
    private val views = HashMap<FloatingType, FloatingView>()
    private var configs: Map<FloatingType, FloatingConfig> = emptyMap()
    private var hidden = false
    private var screenOn = true
    private var music: MusicSnapshot = MusicSnapshot.EMPTY
    private var lastStat: LongArray? = null
    private var receiversRegistered = false

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (!screenOn) return
            refresh(FloatingType.RAM)
            refresh(FloatingType.CPU)
            if (needsPolling()) handler.postDelayed(this, 3000L)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_TIME_TICK, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED ->
                    refresh(FloatingType.CLOCK)
                Intent.ACTION_BATTERY_CHANGED -> refresh(FloatingType.BATTERY)
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    handler.removeCallbacks(pollRunnable)
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    FloatingType.values().forEach { refresh(it) }
                    startPollingIfNeeded()
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        // Must be called promptly after startForegroundService(), even if we stop right after.
        ensureChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
        )
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        registerReceivers()
        val prefs = MotePrefs.get(this)
        scope.launch {
            combine(prefs.floatingConfigs, prefs.floatingHidden) { c, h -> c to h }.collect { (c, h) ->
                configs = c
                hidden = h
                reconcile()
            }
        }
        scope.launch {
            MusicMonitor.state.collect {
                music = it
                refresh(FloatingType.MUSIC)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> scope.launch {
                MotePrefs.get(this@FloatingService).disableAllFloating()
                stopSelf()
            }
            ACTION_TOGGLE_HIDE -> scope.launch {
                val prefs = MotePrefs.get(this@FloatingService)
                prefs.setFloatingHidden(!hidden)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        if (receiversRegistered) safely(Unit) { unregisterReceiver(receiver) }
        views.values.forEach { it.detach() }
        views.clear()
        super.onDestroy()
    }

    // ---- reconcile views with settings -----------------------------------------------------------

    private fun reconcile() {
        if (!Settings.canDrawOverlays(this) || configs.values.none { it.enabled }) {
            stopSelf()
            return
        }
        for (type in FloatingType.values()) {
            val cfg = configs[type] ?: continue
            val existing = views[type]
            if (cfg.enabled && !hidden) {
                val view = existing ?: createView(type).also { views[type] = it }
                view.applyConfig(cfg)
                view.attach()
                refresh(type)
            } else if (existing != null) {
                existing.detach()
                if (!cfg.enabled) views.remove(type)
            }
        }
        updateNotification()
        startPollingIfNeeded()
    }

    private fun createView(type: FloatingType): FloatingView {
        return FloatingView(
            context = this,
            type = type,
            windowManager = windowManager,
            onMoved = { x, y ->
                val current = configs[type] ?: FloatingConfig.defaultFor(type)
                scope.launch { MotePrefs.get(this@FloatingService).setFloating(type, current.copy(x = x, y = y)) }
            },
            onMusic = { command -> MusicMonitor.send(this, command) }
        )
    }

    private fun needsPolling(): Boolean =
        views.any { (type, view) -> (type == FloatingType.RAM || type == FloatingType.CPU) && configs[type]?.enabled == true && !hidden }

    private fun startPollingIfNeeded() {
        handler.removeCallbacks(pollRunnable)
        if (screenOn && needsPolling()) handler.postDelayed(pollRunnable, 3000L)
    }

    // ---- content ----------------------------------------------------------------------------------

    private fun refresh(type: FloatingType) {
        val view = views[type] ?: return
        when (type) {
            FloatingType.CLOCK -> {
                val now = Date()
                val pattern = if (DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm a"
                view.setText(
                    SimpleDateFormat(pattern, Locale.getDefault()).format(now),
                    SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(now)
                )
            }
            FloatingType.BATTERY -> {
                val b = SystemReader.battery(this)
                view.setText("${b.percent}%", if (b.charging) "${b.status} (${b.plugged})" else b.status)
            }
            FloatingType.RAM -> {
                val m = SystemReader.memory(this)
                val pct = (m.usedFraction * 100f).toInt()
                view.setText("RAM $pct%", "${formatBytes(m.usedBytes)} / ${formatBytes(m.totalBytes)}")
            }
            FloatingType.CPU -> {
                val c = SystemReader.cpu()
                val usage = readUsage()
                val first = if (usage != null) "CPU $usage%" else "CPU"
                val freq = c.curFreqMhz?.let { "$it MHz" } ?: "freq N/A"
                view.setText(first, "${c.cores} cores, $freq")
            }
            FloatingType.MUSIC -> {
                if (!MusicAccess.isGranted(this)) {
                    view.setText("Music controls", "Notification access needed")
                    view.setPlaying(false)
                } else if (!music.hasTrack) {
                    view.setText("Nothing playing", null)
                    view.setPlaying(false)
                } else {
                    view.setText(music.title, music.artist.ifBlank { null })
                    view.setPlaying(music.playing)
                }
            }
        }
    }

    private fun readUsage(): Int? {
        val now = SystemReader.readProcStat() ?: return null
        val prev = lastStat
        lastStat = now
        if (prev == null) return null
        val dTotal = now[1] - prev[1]
        val dIdle = now[0] - prev[0]
        if (dTotal <= 0L) return null
        return (((dTotal - dIdle).toDouble() / dTotal.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    }

    // ---- receivers --------------------------------------------------------------------------------

    private fun registerReceivers() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        registerReceiver(receiver, filter)
        receiversRegistered = true
    }

    // ---- notification -----------------------------------------------------------------------------

    private fun ensureChannel() {
        val nm = requireService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.floating_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            channel.setShowBadge(false)
            nm.createNotificationChannel(channel)
        }
    }

    private fun serviceIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, FloatingService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Mote floating widgets")
            .setContentText(if (hidden) "Hidden. Tap Show to bring them back." else "Drag a widget to move it.")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, if (hidden) "Show" else "Hide", serviceIntent(ACTION_TOGGLE_HIDE, 1))
            .addAction(0, "Turn all off", serviceIntent(ACTION_STOP, 2))
            .build()
    }

    private fun updateNotification() {
        safely(Unit) {
            requireService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
        }
    }

    companion object {
        const val ACTION_STOP = "com.mote.app.action.FLOATING_STOP"
        const val ACTION_TOGGLE_HIDE = "com.mote.app.action.FLOATING_TOGGLE_HIDE"
        private const val CHANNEL_ID = "mote_floating"
        private const val NOTIFICATION_ID = 4101

        @Volatile
        var running: Boolean = false
    }
}
