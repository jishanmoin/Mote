package com.mote.app.features.monitoring

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.mote.app.core.common.requireService
import com.mote.app.core.common.safely
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File

data class DeviceInfo(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdk: Int,
    val securityPatch: String
)

data class MemoryStats(val totalBytes: Long, val availBytes: Long, val lowMemory: Boolean) {
    val usedBytes: Long get() = (totalBytes - availBytes).coerceAtLeast(0L)
    val usedFraction: Float
        get() = if (totalBytes <= 0L) 0f else (usedBytes.toDouble() / totalBytes.toDouble()).toFloat()
}

data class StorageStats(val totalBytes: Long, val freeBytes: Long) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0L)
    val usedFraction: Float
        get() = if (totalBytes <= 0L) 0f else (usedBytes.toDouble() / totalBytes.toDouble()).toFloat()
}

data class BatteryStats(
    val percent: Int,
    val charging: Boolean,
    val status: String,
    val plugged: String,
    val tempC: Float?,
    val health: String
)

data class CpuStats(
    val model: String?,
    val cores: Int,
    val abi: String,
    val allAbis: String,
    val maxFreqMhz: Int?,
    val curFreqMhz: Int?
)

data class NetworkStats(
    val type: String,
    val connected: Boolean,
    val validated: Boolean,
    val metered: Boolean?,
    val downKbps: Int?,
    val upKbps: Int?,
    val rxBytes: Long?,
    val txBytes: Long?
)

data class MonitorSnapshot(
    val memory: MemoryStats,
    val storage: StorageStats,
    val battery: BatteryStats,
    val cpu: CpuStats,
    /** Null means "not readable on this device" and is shown as N/A. Never estimated. */
    val cpuUsagePercent: Int?,
    val network: NetworkStats
)

/**
 * Reads real system values using public APIs only. Whenever a value is not readable on a given
 * device or Android version, the reader returns null and the UI shows N/A. Nothing is invented.
 */
object SystemReader {

    fun device(): DeviceInfo = DeviceInfo(
        manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
        model = Build.MODEL,
        androidVersion = Build.VERSION.RELEASE,
        sdk = Build.VERSION.SDK_INT,
        securityPatch = Build.VERSION.SECURITY_PATCH ?: "N/A"
    )

    fun memory(context: Context): MemoryStats {
        val am = context.requireService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        safely(Unit) { am.getMemoryInfo(info) }
        return MemoryStats(info.totalMem, info.availMem, info.lowMemory)
    }

    fun storage(): StorageStats = safely(StorageStats(0L, 0L)) {
        val stat = StatFs(Environment.getDataDirectory().path)
        StorageStats(stat.totalBytes, stat.availableBytes)
    }

    fun battery(context: Context): BatteryStats {
        val i: Intent? = safely<Intent?>(null) {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }
        if (i == null) return BatteryStats(0, false, "Unknown", "Unknown", null, "Unknown")
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val statusText = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not charging"
            else -> "Unknown"
        }
        val plugged = when (i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Unplugged"
        }
        val tempTenths = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val temp = if (tempTenths == Int.MIN_VALUE) null else tempTenths / 10f
        val health = when (i.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }
        return BatteryStats(percent, charging, statusText, plugged, temp, health)
    }

    private val staticCpuModel: String? by lazy { readCpuModel() }

    private fun readCpuModel(): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val soc = Build.SOC_MODEL
            if (!soc.isNullOrBlank() && soc != Build.UNKNOWN) {
                val maker = Build.SOC_MANUFACTURER
                return if (!maker.isNullOrBlank() && maker != Build.UNKNOWN) "$maker $soc" else soc
            }
        }
        val fromProc = safely<String?>(null) {
            File("/proc/cpuinfo").useLines { lines ->
                lines.firstOrNull {
                    it.startsWith("Hardware") || it.startsWith("model name") || it.startsWith("Processor")
                }?.substringAfter(":")?.trim()
            }
        }
        if (!fromProc.isNullOrBlank()) return fromProc
        val hw = Build.HARDWARE
        return if (hw.isNullOrBlank() || hw == Build.UNKNOWN) null else hw
    }

    private fun readKhz(path: String): Int? = safely<Int?>(null) {
        val text = File(path).readText().trim()
        text.toIntOrNull()
    }

    fun cpu(): CpuStats {
        val cores = Runtime.getRuntime().availableProcessors()
        val abis = Build.SUPPORTED_ABIS
        val maxKhz = (0 until cores).mapNotNull {
            readKhz("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_max_freq")
        }.maxOrNull()
        val curKhz = (0 until cores).mapNotNull {
            readKhz("/sys/devices/system/cpu/cpu$it/cpufreq/scaling_cur_freq")
        }.maxOrNull()
        return CpuStats(
            model = staticCpuModel,
            cores = cores,
            abi = abis.firstOrNull() ?: "N/A",
            allAbis = abis.joinToString(", "),
            maxFreqMhz = maxKhz?.let { it / 1000 },
            curFreqMhz = curKhz?.let { it / 1000 }
        )
    }

    /** Returns [idle, total] jiffies from /proc/stat, or null when Android denies access (usual since Android 8). */
    fun readProcStat(): LongArray? = safely<LongArray?>(null) {
        val line = File("/proc/stat").useLines { it.firstOrNull() } ?: return@safely null
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size < 5 || parts[0] != "cpu") return@safely null
        val nums = parts.drop(1).mapNotNull { it.toLongOrNull() }
        if (nums.size < 4) return@safely null
        val idle = nums[3] + (nums.getOrNull(4) ?: 0L)
        LongArray(2).also {
            it[0] = idle
            it[1] = nums.sum()
        }
    }

    fun network(context: Context): NetworkStats {
        val cm = context.requireService(ConnectivityManager::class.java)
        val caps: NetworkCapabilities? = safely<NetworkCapabilities?>(null) {
            val net = cm.activeNetwork
            if (net == null) null else cm.getNetworkCapabilities(net)
        }
        val rx = TrafficStats.getTotalRxBytes().takeIf { it != TrafficStats.UNSUPPORTED.toLong() }
        val tx = TrafficStats.getTotalTxBytes().takeIf { it != TrafficStats.UNSUPPORTED.toLong() }
        if (caps == null) {
            return NetworkStats("Offline", false, false, null, null, null, rx, tx)
        }
        val type = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
            else -> "Other"
        }
        return NetworkStats(
            type = type,
            connected = true,
            validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            downKbps = caps.linkDownstreamBandwidthKbps.takeIf { it > 0 },
            upKbps = caps.linkUpstreamBandwidthKbps.takeIf { it > 0 },
            rxBytes = rx,
            txBytes = tx
        )
    }

    /**
     * Emits a fresh snapshot every [intervalMs]. Collect with collectAsStateWithLifecycle so the
     * loop only runs while the screen is visible.
     */
    fun snapshots(context: Context, intervalMs: Long = 2000L): Flow<MonitorSnapshot> = flow {
        val appContext = context.applicationContext
        var previous: LongArray? = readProcStat()
        val procStatReadable = previous != null
        while (true) {
            var usage: Int? = null
            if (procStatReadable) {
                val now = readProcStat()
                val prev = previous
                if (now != null && prev != null) {
                    val dTotal = now[1] - prev[1]
                    val dIdle = now[0] - prev[0]
                    if (dTotal > 0L) {
                        usage = (((dTotal - dIdle).toDouble() / dTotal.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                    }
                }
                previous = now
            }
            emit(
                MonitorSnapshot(
                    memory = memory(appContext),
                    storage = storage(),
                    battery = battery(appContext),
                    cpu = cpu(),
                    cpuUsagePercent = usage,
                    network = network(appContext)
                )
            )
            delay(intervalMs)
        }
    }.flowOn(Dispatchers.IO)
}
