package com.mote.app.features.glass

import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

// =================================================================================================
// Phase 2E: Health (steps, water) and Bluetooth models. Pure Kotlin plus org.json, so everything in
// here runs on a plain JVM (tools/verify/HealthTest.kt). Nothing here invents a measurement: when
// a value is not known the functions return null and the designs draw an "unavailable" state.
// =================================================================================================

// ---- steps -------------------------------------------------------------------------------------

/**
 * Android's step counter is a running total since the phone last booted. To get "steps today" Mote
 * keeps one number per day: [base] is the counter value at the first reading of the day, [last] is
 * the newest reading, and [carried] holds the steps counted before the counter was reset by a reboot.
 * Steps taken before the first reading of a day are not known and are not counted (the midnight
 * refresh keeps that gap small).
 */
data class StepState(val day: Long, val base: Long, val last: Long, val carried: Long, val at: Long) {
    fun toJson(): JSONObject = JSONObject().put("day", day).put("base", base).put("last", last).put("carried", carried).put("at", at)

    companion object {
        fun fromJson(o: JSONObject?): StepState? {
            o ?: return null
            if (!o.has("day") || !o.has("base") || !o.has("last")) return null
            val s = StepState(o.optLong("day"), o.optLong("base"), o.optLong("last"), o.optLong("carried"), o.optLong("at"))
            return if (s.base < 0 || s.last < s.base || s.carried < 0) null else s
        }
    }
}

object StepMath {
    const val MIN_GOAL = 1000
    const val MAX_GOAL = 100000
    const val DEFAULT_GOAL = 10000

    /** Folds a new sensor [raw] reading into [state]. [today] is the epoch day of the device date. */
    fun apply(state: StepState?, raw: Long, today: Long, nowMillis: Long): StepState {
        val r = raw.coerceAtLeast(0L)
        if (state == null || state.day != today) return StepState(today, r, r, 0L, nowMillis)
        if (r >= state.last) return state.copy(last = r, at = nowMillis)
        // The counter went backwards: the phone rebooted. Keep what was counted so far today.
        return StepState(today, 0L, r, state.carried + (state.last - state.base), nowMillis)
    }

    /** Steps counted today, or null when there is no reading for [today]. */
    fun steps(state: StepState?, today: Long): Long? =
        if (state == null || state.day != today) null else state.carried + (state.last - state.base)

    fun fraction(steps: Long, goal: Int): Float = (steps.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f)
    fun remaining(steps: Long, goal: Int): Long = (goal - steps).coerceAtLeast(0L)
    fun goalOk(goal: Int) = goal in MIN_GOAL..MAX_GOAL
}

// ---- water -------------------------------------------------------------------------------------

/** Millilitres drunk on [day] (epoch day). A different day counts as zero. */
data class WaterState(val day: Long = 0L, val ml: Int = 0)

object WaterMath {
    const val MIN_GOAL = 500
    const val MAX_GOAL = 10000
    const val DEFAULT_GOAL = 2000
    const val MIN_SERVING = 50
    const val MAX_SERVING = 1000
    const val DEFAULT_SERVING = 250
    const val MAX_DAY = 20000

    fun today(state: WaterState, today: Long): Int = if (state.day == today) state.ml else 0

    /** Adds (or, with a negative [delta], removes) millilitres for [today]; never below 0 or above [MAX_DAY]. */
    fun add(state: WaterState, today: Long, delta: Int): WaterState =
        WaterState(today, (today(state, today).toLong() + delta).coerceIn(0L, MAX_DAY.toLong()).toInt())

    fun set(today: Long, ml: Int) = WaterState(today, ml.coerceIn(0, MAX_DAY))

    fun fraction(ml: Int, goal: Int): Float = (ml.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f)
    fun percent(ml: Int, goal: Int): Int = ((ml.toLong() * 100 + goal / 2) / goal.coerceAtLeast(1)).toInt()
    fun remaining(ml: Int, goal: Int): Int = (goal - ml).coerceAtLeast(0)
}

object HealthFmt {
    /** 1500 -> "1.5L", 1000 -> "1L", 1250 -> "1.25L", 0 -> "0L", 750 -> "0.75L". */
    fun liters(ml: Int): String {
        val whole = ml / 1000
        val frac = (ml % 1000)
        if (frac == 0) return "${whole}L"
        var f = frac.toString().padStart(3, '0').trimEnd('0')
        return "$whole.${f}L"
    }

    fun millilitres(ml: Int): String = "$ml ml"

    /** 10000 -> "10,000" (in the phone's number style). */
    fun grouped(n: Long, locale: Locale = Locale.getDefault()): String = NumberFormat.getIntegerInstance(locale).format(n)

    /** How many of [total] dots are lit for [fraction] (never rounds up to full before the goal is reached). */
    fun dots(fraction: Float, total: Int): Int {
        if (fraction >= 1f) return total
        return (fraction * total).toInt().coerceIn(0, total)
    }
}

/** Everything stored for the health widgets. */
data class HealthData(
    val stepGoal: Int = StepMath.DEFAULT_GOAL,
    val steps: StepState? = null,
    val waterGoal: Int = WaterMath.DEFAULT_GOAL,
    val serving: Int = WaterMath.DEFAULT_SERVING,
    val water: WaterState = WaterState()
) {
    fun encode(): String = JSONObject().put("v", 1).put("stepGoal", stepGoal).put("waterGoal", waterGoal).put("serving", serving)
        .put("water", JSONObject().put("day", water.day).put("ml", water.ml))
        .also { o -> steps?.let { o.put("steps", it.toJson()) } }.toString()

    companion object {
        fun decode(s: String?): HealthData {
            if (s.isNullOrBlank()) return HealthData()
            return try {
                val o = JSONObject(s)
                val goal = o.optInt("stepGoal", StepMath.DEFAULT_GOAL).let { if (StepMath.goalOk(it)) it else StepMath.DEFAULT_GOAL }
                val wg = o.optInt("waterGoal", WaterMath.DEFAULT_GOAL).let { if (it in WaterMath.MIN_GOAL..WaterMath.MAX_GOAL) it else WaterMath.DEFAULT_GOAL }
                val sv = o.optInt("serving", WaterMath.DEFAULT_SERVING).let { if (it in WaterMath.MIN_SERVING..WaterMath.MAX_SERVING) it else WaterMath.DEFAULT_SERVING }
                val w = o.optJSONObject("water")
                HealthData(goal, StepState.fromJson(o.optJSONObject("steps")), wg, sv,
                    WaterState(w?.optLong("day") ?: 0L, (w?.optInt("ml") ?: 0).coerceIn(0, WaterMath.MAX_DAY)))
            } catch (e: Exception) {
                HealthData()
            }
        }
    }
}

/** Why a step count cannot be shown. */
enum class StepsProblem { NO_SENSOR, NEEDS_PERMISSION, NO_READING }

// ---- Bluetooth ---------------------------------------------------------------------------------

/**
 * One battery reading cached for a device. [levels] holds every value the device's Battery Service
 * reported (empty when the device has no readable battery service). [at] is when it was read.
 */
data class BtBatteryCache(val device: String, val levels: List<Int>, val at: Long) {
    fun toJson(): JSONObject = JSONObject().put("device", device).put("at", at).put("levels", JSONArray().also { a -> levels.forEach { a.put(it) } })

    companion object {
        fun fromJson(o: JSONObject?): BtBatteryCache? {
            o ?: return null
            val d = o.optString("device").ifBlank { return null }
            val a = o.optJSONArray("levels")
            val l = ArrayList<Int>()
            if (a != null) for (i in 0 until a.length()) { val lv = BtMath.level(a.optInt(i, -1)); if (lv != null) l.add(lv) }
            return BtBatteryCache(d, l, o.optLong("at"))
        }

        fun decode(s: String?): BtBatteryCache? = try { if (s.isNullOrBlank()) null else fromJson(JSONObject(s)) } catch (e: Exception) { null }
    }
}

object BtMath {
    /** A battery value is a percentage; anything outside 0..100 is not a measurement. */
    fun level(v: Int): Int? = if (v in 0..100) v else null

    /** GATT Battery Level characteristic (0x2A19): one byte, 0..100. */
    fun parseBatteryLevel(bytes: ByteArray?): Int? =
        if (bytes == null || bytes.isEmpty()) null else level(bytes[0].toInt() and 0xFF)

    /** Cache older than this is not shown (the earbuds' charge may have changed a lot). */
    const val MAX_AGE_MS = 3L * 60 * 60 * 1000
    /** Minimum time between two attempts to read a battery over Bluetooth (each attempt connects to the device). */
    const val MIN_RETRY_MS = 15L * 60 * 1000

    /**
     * The percentage to show for [deviceName]: the cached value of the same device, if it is fresh.
     * When the device reported several values (for example one per bud) the lowest is shown.
     */
    fun shown(cache: BtBatteryCache?, deviceName: String?, nowMillis: Long): Int? {
        if (cache == null || deviceName == null || cache.device != deviceName) return null
        if (nowMillis - cache.at !in 0..MAX_AGE_MS) return null
        return cache.levels.minOrNull()
    }

    /** True when a new read should be attempted. */
    fun shouldRead(cache: BtBatteryCache?, deviceName: String?, nowMillis: Long): Boolean {
        if (deviceName == null) return false
        if (cache == null || cache.device != deviceName) return true
        return nowMillis - cache.at !in 0..MIN_RETRY_MS
    }

    /** 0 to 3 lit dots for the three-dot design: >=67 -> 3, >=34 -> 2, >=1 -> 1, 0 or unknown -> 0. */
    fun dots(percent: Int?): Int = when {
        percent == null -> 0
        percent >= 67 -> 3
        percent >= 34 -> 2
        percent >= 1 -> 1
        else -> 0
    }

    fun text(percent: Int?): String = if (percent == null) "N/A" else "$percent%"
}

/** What the Bluetooth designs show. */
data class BtView(
    /** Null when the phone has no Bluetooth or it could not be read. */
    val adapterOn: Boolean? = null,
    /** Name of the connected audio device, or null when none is connected. */
    val deviceName: String? = null,
    val connected: Boolean = false,
    /** Battery percent, or null (shown as N/A). */
    val battery: Int? = null,
    /** Media volume 0..1, or null if unknown. */
    val volume: Float? = null
)
