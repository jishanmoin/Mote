package com.mote.app.features.glass

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.time.LocalDate
import kotlin.coroutines.resume

private val Context.healthDataStore: DataStore<Preferences> by preferencesDataStore(name = "mote_glass_health")

/**
 * Local storage for the health and Bluetooth widgets: step state, water log, goals and the last
 * Bluetooth battery reading. App-private, never uploaded.
 */
class HealthStore private constructor(private val context: Context) {
    private val dataKey = stringPreferencesKey("data")
    private val btKey = stringPreferencesKey("bt_battery")
    private val store: DataStore<Preferences> get() = context.healthDataStore

    private suspend fun prefs(): Preferences =
        store.data.catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }.first()

    suspend fun load(): HealthData = HealthData.decode(prefs()[dataKey])

    /** Read-change-write in one atomic step. */
    suspend fun update(block: (HealthData) -> HealthData): HealthData {
        var result = HealthData()
        store.edit { p ->
            result = block(HealthData.decode(p[dataKey]))
            p[dataKey] = result.encode()
        }
        return result
    }

    suspend fun btCache(): BtBatteryCache? = BtBatteryCache.decode(prefs()[btKey])

    suspend fun saveBtCache(c: BtBatteryCache) {
        store.edit { it[btKey] = c.toJson().toString() }
    }

    suspend fun clearAll() {
        store.edit { it.clear() }
    }

    companion object {
        @Volatile
        private var instance: HealthStore? = null

        fun get(context: Context): HealthStore =
            instance ?: synchronized(this) { instance ?: HealthStore(context.applicationContext).also { instance = it } }
    }
}

/**
 * Reads the phone's own step counter (TYPE_STEP_COUNTER). There is no continuous listener: a reading
 * is taken only when a widget is redrawn (about every 30 minutes, at midnight, or when tapped), then
 * the listener is removed again, so the cost to the battery is a few milliseconds per refresh.
 */
object StepsReader {
    fun sensor(context: Context): Sensor? =
        (context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

    /** Android 10 and newer ask for the "Physical activity" permission; older versions need none. */
    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    /** The counter value (steps since the phone started), or null if it could not be read within 3.5 s. */
    suspend fun readOnce(context: Context): Long? {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return null
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return null
        return withTimeoutOrNull(3500L) {
            suspendCancellableCoroutine<Long?> { cont: CancellableContinuation<Long?> ->
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        sm.unregisterListener(this)
                        if (cont.isActive && event.values.isNotEmpty()) cont.resume(event.values[0].toLong())
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
                }
                val ok = try {
                    sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                } catch (e: SecurityException) {
                    false
                }
                if (!ok) { if (cont.isActive) cont.resume(null) }
                cont.invokeOnCancellation { sm.unregisterListener(listener) }
            }
        }
    }
}

object HealthRepository {
    /** Takes one step reading (when allowed) and returns today's view of all health data. */
    suspend fun view(context: Context, today: LocalDate = LocalDate.now(), readSteps: Boolean = true): HealthView {
        val store = HealthStore.get(context)
        val day = today.toEpochDay()
        var problem: StepsProblem? = null
        when {
            StepsReader.sensor(context) == null -> problem = StepsProblem.NO_SENSOR
            !StepsReader.hasPermission(context) -> problem = StepsProblem.NEEDS_PERMISSION
            readSteps -> {
                val raw = StepsReader.readOnce(context)
                if (raw != null) store.update { d -> d.copy(steps = StepMath.apply(d.steps, raw, day, System.currentTimeMillis())) }
            }
        }
        val data = store.load()
        val steps = if (problem == null) StepMath.steps(data.steps, day) else null
        if (problem == null && steps == null) problem = StepsProblem.NO_READING
        return HealthView(
            steps = steps, stepsProblem = problem, stepGoal = data.stepGoal,
            waterMl = WaterMath.today(data.water, day), waterGoal = data.waterGoal, serving = data.serving
        )
    }

    /** Widget tap: adds one serving (or removes one with a negative [servings]). */
    suspend fun addWater(context: Context, servings: Int = 1, today: LocalDate = LocalDate.now()) {
        HealthStore.get(context).update { d -> d.copy(water = WaterMath.add(d.water, today.toEpochDay(), d.serving * servings)) }
    }
}
