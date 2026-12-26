package com.mote.app.features.glass

// =================================================================================================
// Phase 2E-2: Quick Settings. Pure logic (no Android classes) so it can be tested on a JVM:
// what a widget shows for each state, and what a tap does given the permissions held and the
// Android version. The Android side (QsData.kt) reads the real states and carries out the plan.
//
// Rule: a tile never shows a state it did not read. Where Android does not let an app read a
// state (hotspot, mobile-data switch) the tile says "settings" instead of on/off.
// =================================================================================================

/** The controls represented in the reference screenshots. */
enum class QsFn(val key: String, val label: String, val shortLabel: String) {
    WIFI("wifi", "Wi-Fi", "Wi-Fi"),
    AIRPLANE("airplane", "Airplane mode", "Airplane"),
    ALARM("alarm", "Alarm", "Alarm"),
    BLUETOOTH("bluetooth", "Bluetooth", "Bluetooth"),
    DARK("dark", "Dark theme", "Dark"),
    DATA("data", "Mobile data", "Data"),
    DND("dnd", "Do Not Disturb", "DND"),
    HOTSPOT("hotspot", "Hotspot", "Hotspot"),
    LOCATION("location", "Location", "Location"),
    ROTATE("rotate", "Auto-rotate", "Rotate"),
    SOUND("sound", "Sound", "Sound"),
    TORCH("torch", "Torch", "Torch"),
    VIBRATE("vibrate", "Vibrate", "Vibrate");

    companion object {
        fun fromKey(k: String): QsFn? = values().firstOrNull { it.key == k }
    }
}

enum class QsState {
    ON, OFF,
    /** Android does not let an app read this switch. The tile opens the settings screen instead. */
    UNKNOWN,
    /** This phone has no such hardware or feature. */
    UNAVAILABLE
}

enum class Ringer { SILENT, VIBRATE, NORMAL }

/** System screens a tile can open. Mapped to real Settings actions in QsData.kt. */
enum class QsPanel {
    /** Settings.Panel.ACTION_INTERNET_CONNECTIVITY (Android 10+): Wi-Fi and mobile data. */
    INTERNET,
    WIFI, BLUETOOTH, AIRPLANE, LOCATION, DISPLAY, ALARMS,
    /** Network settings, where the hotspot lives. */
    WIRELESS,
    /** "Modify system settings" page for this app. */
    WRITE_SETTINGS,
    /** "Do Not Disturb access" page. */
    POLICY_ACCESS
}

/** Things the widget can do itself, with public APIs. */
enum class QsOp { TORCH, ROTATE, DND, RINGER, VOLUME, BRIGHTNESS }

/** Result of planning a tap: do something, open a screen, or nothing. */
class QsTap private constructor(val op: QsOp?, val arg: String, val panel: QsPanel?) {
    val isNone: Boolean get() = op == null && panel == null
    override fun toString() = if (op != null) "Run($op,$arg)" else if (panel != null) "Open($panel)" else "None"
    override fun equals(other: Any?) = other is QsTap && other.op == op && other.arg == arg && other.panel == panel
    override fun hashCode() = (op?.hashCode() ?: 0) * 31 + arg.hashCode() * 7 + (panel?.hashCode() ?: 0)

    companion object {
        val None = QsTap(null, "", null)
        fun run(op: QsOp, arg: String = "") = QsTap(op, arg, null)
        fun open(panel: QsPanel) = QsTap(null, "", panel)
    }
}

/** Everything a Quick Settings design needs, as read from the phone by QsReader. */
data class QsView(
    val states: Map<QsFn, QsState> = emptyMap(),
    val ringer: Ringer? = null,
    /** Media volume 0..100, null when unreadable. */
    val volume: Int? = null,
    /** Screen brightness 0..100, null when unreadable. */
    val brightness: Int? = null,
    /** Adaptive (automatic) brightness is on: Android may override a manual change. */
    val brightnessAuto: Boolean = false,
    /** Mote holds "Modify system settings" (needed to change brightness and auto-rotate). */
    val canWriteSettings: Boolean = false,
    /** Mote holds Do Not Disturb access (needed to switch DND and to silence the ringer). */
    val policyAccess: Boolean = false
) {
    fun state(fn: QsFn): QsState = states[fn] ?: QsState.UNKNOWN
}

object QsMath {
    const val MIN_BRIGHTNESS_RAW = 5      // never let a tap black out the screen
    const val MAX_BRIGHTNESS_RAW = 255
    const val BRIGHTNESS_STEP_PCT = 10

    fun volumePercent(index: Int, max: Int): Int? =
        if (max <= 0) null else Math.round(index.coerceIn(0, max) * 100f / max).coerceIn(0, 100)

    /** New volume index after one step, kept inside 0..max. */
    fun volumeIndex(index: Int, max: Int, delta: Int): Int = (index + delta).coerceIn(0, maxOf(0, max))

    fun brightnessPercent(raw: Int): Int =
        Math.round(raw.coerceIn(0, MAX_BRIGHTNESS_RAW) * 100f / MAX_BRIGHTNESS_RAW).coerceIn(0, 100)

    /** New raw brightness (0..255) after moving [deltaPct] percentage points; never below [MIN_BRIGHTNESS_RAW]. */
    fun brightnessRaw(raw: Int, deltaPct: Int): Int {
        val pct = (brightnessPercent(raw) + deltaPct).coerceIn(0, 100)
        return Math.round(pct * MAX_BRIGHTNESS_RAW / 100f).coerceIn(MIN_BRIGHTNESS_RAW, MAX_BRIGHTNESS_RAW)
    }

    fun fraction(percent: Int?): Float = if (percent == null) 0f else (percent / 100f).coerceIn(0f, 1f)

    fun ringerPosition(r: Ringer?): Int = when (r) {
        Ringer.SILENT -> 0
        Ringer.VIBRATE -> 1
        Ringer.NORMAL -> 2
        null -> -1
    }

    fun ringerAt(position: Int): Ringer? = when (position) {
        0 -> Ringer.SILENT; 1 -> Ringer.VIBRATE; 2 -> Ringer.NORMAL; else -> null
    }

    fun ringerLabel(r: Ringer?): String = when (r) {
        Ringer.SILENT -> "Silent"; Ringer.VIBRATE -> "Vibrate"; Ringer.NORMAL -> "Sound"; null -> "N/A"
    }

    /** Next ringer mode when a single round button is tapped (Alert Slider 3): silent, vibrate, sound, silent... */
    fun nextRinger(r: Ringer?): Ringer? = when (r) {
        Ringer.SILENT -> Ringer.VIBRATE
        Ringer.VIBRATE -> Ringer.NORMAL
        Ringer.NORMAL -> Ringer.SILENT
        null -> null
    }

    /** The small line under a tile's name. */
    fun sub(state: QsState): String = when (state) {
        QsState.ON -> "on"
        QsState.OFF -> "off"
        QsState.UNKNOWN -> "settings"
        QsState.UNAVAILABLE -> "N/A"
    }

    fun percentText(p: Int?): String = if (p == null) "N/A" else "$p%"
}

/** Design ids look like `qs1_wifi`: layout number, then the control's key. */
object QsCatalog {
    const val TYPE_WIDE = 1      // icon left, name and state
    const val TYPE_SQUARE = 2    // centred icon, name under it
    const val TYPE_PILL = 4      // icon only

    fun id(type: Int, fn: QsFn) = "qs${type}_${fn.key}"

    fun parse(id: String): Pair<Int, QsFn>? {
        if (!id.startsWith("qs")) return null
        val us = id.indexOf('_')
        if (us < 3) return null
        val type = id.substring(2, us).toIntOrNull() ?: return null
        if (type != TYPE_WIDE && type != TYPE_SQUARE && type != TYPE_PILL) return null
        val fn = QsFn.fromKey(id.substring(us + 1)) ?: return null
        return type to fn
    }
}

/** What a tap does. Pure function of the state, the permissions and the Android version. */
object QsPlanner {
    private const val Q = 29   // Settings.Panel exists from Android 10
    private const val N = 24   // Do Not Disturb rules for ringer changes start with Android 7

    fun tile(fn: QsFn, v: QsView, sdk: Int): QsTap {
        if (v.state(fn) == QsState.UNAVAILABLE) return QsTap.None
        return when (fn) {
            QsFn.TORCH -> QsTap.run(QsOp.TORCH, "toggle")
            QsFn.ROTATE -> if (v.canWriteSettings) QsTap.run(QsOp.ROTATE, "toggle") else QsTap.open(QsPanel.WRITE_SETTINGS)
            QsFn.DND -> if (v.policyAccess) QsTap.run(QsOp.DND, "toggle") else QsTap.open(QsPanel.POLICY_ACCESS)
            QsFn.SOUND -> if (v.ringer == null) QsTap.None
                else if (v.ringer == Ringer.NORMAL) ringer(Ringer.SILENT, v, sdk) else ringer(Ringer.NORMAL, v, sdk)
            QsFn.VIBRATE -> if (v.ringer == null) QsTap.None
                else if (v.ringer == Ringer.VIBRATE) ringer(Ringer.NORMAL, v, sdk) else ringer(Ringer.VIBRATE, v, sdk)
            QsFn.WIFI -> QsTap.open(if (sdk >= Q) QsPanel.INTERNET else QsPanel.WIFI)
            QsFn.DATA -> QsTap.open(if (sdk >= Q) QsPanel.INTERNET else QsPanel.WIRELESS)
            QsFn.BLUETOOTH -> QsTap.open(QsPanel.BLUETOOTH)
            QsFn.AIRPLANE -> QsTap.open(QsPanel.AIRPLANE)
            QsFn.LOCATION -> QsTap.open(QsPanel.LOCATION)
            QsFn.DARK -> QsTap.open(QsPanel.DISPLAY)
            QsFn.ALARM -> QsTap.open(QsPanel.ALARMS)
            QsFn.HOTSPOT -> QsTap.open(QsPanel.WIRELESS)
        }
    }

    /**
     * Setting the ringer to silent switches Do Not Disturb on from Android 7, which an app may only
     * do with Do Not Disturb access. Without it the tap opens that page instead of pretending.
     */
    fun ringer(target: Ringer, v: QsView, sdk: Int): QsTap {
        if (v.ringer == null) return QsTap.None
        if (target == Ringer.SILENT && sdk >= N && !v.policyAccess) return QsTap.open(QsPanel.POLICY_ACCESS)
        return QsTap.run(QsOp.RINGER, target.name)
    }

    fun volumeStep(up: Boolean, v: QsView): QsTap =
        if (v.volume == null) QsTap.None else QsTap.run(QsOp.VOLUME, if (up) "+1" else "-1")

    fun brightnessStep(up: Boolean, v: QsView): QsTap = when {
        v.brightness == null -> QsTap.None
        !v.canWriteSettings -> QsTap.open(QsPanel.WRITE_SETTINGS)
        else -> QsTap.run(QsOp.BRIGHTNESS, (if (up) "+" else "-") + QsMath.BRIGHTNESS_STEP_PCT)
    }
}

/** What to tell the person when an operation did not take effect (Android refused or the permission is gone). */
object QsFailure {
    fun message(op: QsOp): String = when (op) {
        QsOp.TORCH -> "Couldn't switch the torch. Another app may be using the camera."
        QsOp.ROTATE -> "Couldn't change auto-rotate. Allow \"Modify system settings\" for Mote."
        QsOp.DND -> "Couldn't change Do Not Disturb. Give Mote Do Not Disturb access."
        QsOp.RINGER -> "Android didn't change the ringer. Silent mode needs Do Not Disturb access."
        QsOp.VOLUME -> "Couldn't change the volume."
        QsOp.BRIGHTNESS -> "Couldn't change brightness. Allow \"Modify system settings\" for Mote."
    }
}
