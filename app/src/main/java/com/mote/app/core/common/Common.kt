package com.mote.app.core.common

import android.content.Context
import android.util.Log
import android.widget.Toast
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

object MoteLog {
    private const val TAG = "Mote"
    fun w(message: String, t: Throwable? = null) {
        Log.w(TAG, message, t)
    }
}

/**
 * Runs [block] and returns [default] if it throws. A failure in one feature must never crash
 * the whole app, so every platform call that can fail (OEM quirks, missing services,
 * revoked permissions) goes through here.
 */
inline fun <T> safely(default: T, block: () -> T): T {
    return try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        MoteLog.w("Operation failed", t)
        default
    }
}

/** Null-safe system service lookup; getSystemService(Class) is annotated nullable in the SDK. */
fun <T : Any> Context.requireService(cls: Class<T>): T =
    getSystemService(cls) ?: throw IllegalStateException("System service unavailable: ${cls.simpleName}")

fun Context.toast(message: String) {
    Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
}

fun Context.toastLong(message: String) {
    Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
}

fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "N/A"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.size - 1) {
        value /= 1024.0
        unit++
    }
    return if (unit == 0) "$bytes B" else String.format(Locale.US, "%.1f %s", value, units[unit])
}

fun percentOf(part: Long, total: Long): Int {
    if (total <= 0L) return 0
    return ((part.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
}
