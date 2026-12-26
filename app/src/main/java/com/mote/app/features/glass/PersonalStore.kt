package com.mote.app.features.glass

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mote.app.core.common.MoteLog
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.IOException
import java.time.LocalDate

private val Context.personalDataStore: DataStore<Preferences> by preferencesDataStore(name = "mote_glass_personal")

/**
 * Where the personal card, events, habits, bookmarks and QR codes live: one app-private DataStore.
 * Nothing in here is ever sent anywhere. The JSON format is [PersonalData.encode].
 */
class PersonalStore private constructor(private val context: Context) {

    private val key = stringPreferencesKey("data")
    private val store: DataStore<Preferences> get() = context.personalDataStore

    suspend fun load(): PersonalData {
        val p = store.data.catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }.first()
        return PersonalData.decode(p[key])
    }

    /** Reads, changes and writes in one atomic step, so two editors can never overwrite each other. */
    suspend fun update(block: (PersonalData) -> PersonalData): PersonalData {
        var result = PersonalData()
        store.edit { p ->
            result = block(PersonalData.decode(p[key]))
            p[key] = result.encode()
        }
        return result
    }

    /** Widget tap on the habit check button: marks today done, or undoes it. */
    suspend fun toggleToday(habitId: String, today: LocalDate = LocalDate.now()) {
        val day = today.toEpochDay()
        update { d ->
            d.copy(habits = d.habits.map { h -> if (h.id == habitId) h.copy(done = HabitMath.toggle(h.done, day, day)) else h })
        }
    }

    /** "Delete all my data": removes everything stored for these widgets, including the photo. */
    suspend fun clearAll() {
        store.edit { it.remove(key) }
        PersonalPhoto.delete(context)
    }

    companion object {
        @Volatile
        private var instance: PersonalStore? = null

        fun get(context: Context): PersonalStore =
            instance ?: synchronized(this) {
                instance ?: PersonalStore(context.applicationContext).also { instance = it }
            }
    }
}

/**
 * The photo of the personal card. It is picked with the system photo picker (no storage
 * permission), cut to a square, shrunk to 256 px, made round and kept in the app's private folder.
 */
object PersonalPhoto {
    private const val SIZE = 256

    private fun file(context: Context) = File(context.filesDir, "personal_photo.png")

    /** Returns the new photo stamp (for [PersonalCard.photoStamp]) or null when the picture could not be read. */
    fun save(context: Context, uri: Uri): Long? {
        try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= SIZE && bounds.outHeight / (sample * 2) >= SIZE) sample *= 2
            val src = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return null
            val side = minOf(src.width, src.height)
            val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            val scaled = Bitmap.createScaledBitmap(square, SIZE, SIZE, true)
            val round = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            Canvas(round).drawCircle(SIZE / 2f, SIZE / 2f, SIZE / 2f, paint)
            file(context).outputStream().use { round.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return System.currentTimeMillis()
        } catch (e: Exception) {
            MoteLog.w("Could not save the personal photo", e)
            return null
        }
    }

    fun load(context: Context): Bitmap? = try {
        val f = file(context)
        if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    } catch (e: Exception) {
        null
    }

    fun delete(context: Context) {
        try { file(context).delete() } catch (e: Exception) { MoteLog.w("Could not delete the personal photo", e) }
    }
}
