package com.mote.app.features.glass

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mote.app.core.common.MoteLog
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Bluetooth state for the "Buds" widgets, using public Android APIs only.
 *
 * - Connected state and device name: from the audio system (AudioManager output devices), which
 *   lists connected Bluetooth audio devices without any Bluetooth permission.
 * - Battery: ONLY if the device publishes the standard Bluetooth LE Battery Service (0x180F) and
 *   the person allowed "Nearby devices". Many earbuds do not, and then the widget shows N/A. Mote
 *   never reads hidden fields, never uses reflection, and never guesses a value.
 * - Individual earbud and charging-case levels have no public API; vendors use private protocols
 *   that are not supported. See KNOWN_LIMITATIONS.md.
 */
object BtReader {
    val BATTERY_SERVICE: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    val BATTERY_LEVEL: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

    /** BLUETOOTH_CONNECT is a runtime permission from Android 12; before that the normal BLUETOOTH permission is enough. */
    fun hasConnectPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun adapter(context: Context): BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private fun isBluetoothAudio(d: AudioDeviceInfo): Boolean {
        val t = d.type
        if (t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) return true
        if (Build.VERSION.SDK_INT >= 28 && t == AudioDeviceInfo.TYPE_HEARING_AID) return true
        if (Build.VERSION.SDK_INT >= 31 && (t == AudioDeviceInfo.TYPE_BLE_HEADSET || t == AudioDeviceInfo.TYPE_BLE_SPEAKER)) return true
        return false
    }

    /** Name of the first connected Bluetooth audio device, "" if connected but unnamed, null if none. */
    fun connectedAudioName(context: Context): String? {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        val dev = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter(::isBluetoothAudio)
            .sortedBy { if (it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) 0 else 1 }.firstOrNull() ?: return null
        return dev.productName?.toString()?.trim().orEmpty()
    }

    fun volumeFraction(context: Context): Float? {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return if (max <= 0) null else am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    /** Raises or lowers the media volume by one step. Works without any permission; no system UI is shown. */
    fun adjustVolume(context: Context, up: Boolean) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
        } catch (e: SecurityException) {
            MoteLog.w("Volume change refused", e)
        }
    }

    /** Current state for the widgets. [cache] is the last stored battery reading. */
    fun view(context: Context, cache: BtBatteryCache?, now: Long = System.currentTimeMillis()): BtView {
        val on = try { adapter(context)?.isEnabled } catch (e: SecurityException) { null }
        val raw = if (on == false) null else try { connectedAudioName(context) } catch (e: Exception) { null }
        val name = raw?.ifBlank { "Bluetooth audio" }
        return BtView(
            adapterOn = on, deviceName = name, connected = raw != null,
            battery = if (raw == null) null else BtMath.shown(cache, name, now),
            volume = volumeFraction(context)
        )
    }

    /** The bonded device whose name equals [name] (needs the Nearby devices permission), or null. */
    @SuppressLint("MissingPermission")
    fun bondedDevice(context: Context, name: String): BluetoothDevice? {
        if (!hasConnectPermission(context)) return null
        return try {
            adapter(context)?.bondedDevices?.firstOrNull { it.name == name }
        } catch (e: SecurityException) {
            null
        }
    }

    /**
     * Connects to [device] over BLE, reads every Battery Level (0x2A19) of every Battery Service
     * (0x180F) it offers, and disconnects. Returns the percentages, an empty list when the device
     * has no readable battery service, or null on a failure / timeout (8 s).
     */
    @SuppressLint("MissingPermission")
    suspend fun readBatteryLevels(context: Context, device: BluetoothDevice): List<Int>? {
        if (!hasConnectPermission(context)) return null
        return withTimeoutOrNull(8000L) {
            suspendCancellableCoroutine<List<Int>?> { cont ->
                val done = AtomicBoolean(false)
                var gattRef: BluetoothGatt? = null
                val levels = ArrayList<Int>()
                var queue: ArrayDeque<BluetoothGattCharacteristic> = ArrayDeque()

                fun finish(result: List<Int>?) {
                    if (!done.compareAndSet(false, true)) return
                    try { gattRef?.disconnect(); gattRef?.close() } catch (e: Exception) { /* already closed */ }
                    if (cont.isActive) cont.resume(result)
                }

                fun readNext(g: BluetoothGatt) {
                    val c = queue.removeFirstOrNull()
                    if (c == null) finish(levels.toList()) else if (!g.readCharacteristic(c)) finish(levels.toList().ifEmpty { null })
                }

                fun got(g: BluetoothGatt, value: ByteArray?, status: Int) {
                    if (status == BluetoothGatt.GATT_SUCCESS) BtMath.parseBatteryLevel(value)?.let(levels::add)
                    readNext(g)
                }

                val cb = object : BluetoothGattCallback() {
                    override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                        if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                            if (!g.discoverServices()) finish(null)
                        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) finish(if (levels.isNotEmpty()) levels.toList() else null)
                    }

                    override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                        if (status != BluetoothGatt.GATT_SUCCESS) { finish(null); return }
                        queue = ArrayDeque(g.services.filter { it.uuid == BATTERY_SERVICE }.mapNotNull { it.getCharacteristic(BATTERY_LEVEL) })
                        if (queue.isEmpty()) finish(emptyList()) else readNext(g)
                    }

                    // Android 13 and newer call this one ...
                    override fun onCharacteristicRead(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
                        got(g, value, status)
                    }

                    // ... older versions call this one.
                    @Deprecated("Used on Android 12 and older")
                    override fun onCharacteristicRead(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
                        if (Build.VERSION.SDK_INT < 33) got(g, characteristic.value, status)
                    }
                }
                try {
                    gattRef = device.connectGatt(context.applicationContext, false, cb, BluetoothDevice.TRANSPORT_LE)
                    if (gattRef == null) finish(null)
                } catch (e: SecurityException) {
                    finish(null)
                }
                cont.invokeOnCancellation { done.set(true); try { gattRef?.disconnect(); gattRef?.close() } catch (e: Exception) { /* ignore */ } }
            }
        }
    }
}

object BtRepository {
    private const val WORK = "mote_bt_battery"

    /** Queues one battery read (never more than one at a time). The worker itself applies the 15-minute throttle. */
    fun enqueue(context: Context) {
        try {
            WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<BtBatteryWorker>().build())
        } catch (e: Exception) {
            MoteLog.w("Could not queue the Bluetooth battery read", e)
        }
    }

    /** What the widgets show now, and queues a battery read when one is due. */
    suspend fun view(context: Context, allowBatteryRead: Boolean = true): BtView {
        val cache = HealthStore.get(context).btCache()
        val v = BtReader.view(context, cache)
        if (allowBatteryRead && v.connected && BtReader.hasConnectPermission(context) && BtMath.shouldRead(cache, v.deviceName, System.currentTimeMillis())) enqueue(context)
        return v
    }
}

class BtBatteryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        try {
            if (!BtReader.hasConnectPermission(ctx)) return Result.success()
            val store = HealthStore.get(ctx)
            val name = BtReader.view(ctx, null).deviceName ?: return Result.success()
            val now = System.currentTimeMillis()
            if (!BtMath.shouldRead(store.btCache(), name, now)) return Result.success()
            val device = BtReader.bondedDevice(ctx, name)
            val levels = if (device == null) null else BtReader.readBatteryLevels(ctx, device)
            // A failed read is stored as "no values" so the next attempt waits 15 minutes.
            store.saveBtCache(BtBatteryCache(name, levels.orEmpty(), now))
            GlassKind.updateBluetooth(ctx)
        } catch (e: Exception) {
            MoteLog.w("Bluetooth battery read failed", e)
        }
        return Result.success()
    }
}
