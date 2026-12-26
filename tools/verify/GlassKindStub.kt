package com.mote.app.features.glass
/** Compile-check stand-in for GlassKind (the real one needs Glance). Only what the data layers and designs use. */
enum class GlassKind(val receiver: Class<*>, val isWeather: Boolean) {
    A(Any::class.java, true), PERSONAL_CARD(Any::class.java, false), COUNTDOWN(Any::class.java, false), EVENT_COUNTDOWN(Any::class.java, false),
    TEXT_PLATE_WIDE(Any::class.java, false), TEXT_PLATE_SQUARE(Any::class.java, false), HABIT_STREAK(Any::class.java, false),
    YEAR_PROGRESS(Any::class.java, false), QR_CODE(Any::class.java, false), BOOKMARKS(Any::class.java, false),
    STEPS_PILL(Any::class.java, false), STEPS_SQUARE(Any::class.java, false), WATER_SQUARE(Any::class.java, false), WATER_PILL(Any::class.java, false), BLUETOOTH_BUDS(Any::class.java, false),
    QS_SLIDER_WIDE(Any::class.java, false), QS_SLIDER_TALL(Any::class.java, false), QS_ALERT_SQUARE(Any::class.java, false), QS_TILE_WIDE(Any::class.java, false), QS_TILE_SQUARE(Any::class.java, false), QS_TILE_PILL(Any::class.java, false);
    companion object {
        suspend fun updateWeather(context: android.content.Context) {}
        suspend fun updateBluetooth(context: android.content.Context) {}
        suspend fun updateHealth(context: android.content.Context) {}
        suspend fun updateQuickSettings(context: android.content.Context) {}
        suspend fun updateAllPlaced(context: android.content.Context) {}
    }
}
