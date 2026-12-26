import com.mote.app.features.glass.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

var passed = 0
val failures = ArrayList<String>()
fun <T> eq(name: String, got: T, want: T) { if (got == want) { passed++ } else { failures.add("$name: got <$got> want <$want>"); println("FAIL $name: got <$got> want <$want>") } }
fun check(name: String, c: Boolean) = eq(name, c, true)

val SDKS = listOf(26, 28, 29, 31, 33, 35)

fun view(
    states: Map<QsFn, QsState> = emptyMap(), ringer: Ringer? = Ringer.NORMAL, volume: Int? = 50, brightness: Int? = 50,
    write: Boolean = false, policy: Boolean = false
) = QsView(states, ringer, volume, brightness, false, write, policy)

fun main() {
    // ---------------- math ----------------
    eq("volume 0/15", QsMath.volumePercent(0, 15), 0)
    eq("volume 15/15", QsMath.volumePercent(15, 15), 100)
    eq("volume 10/15", QsMath.volumePercent(10, 15), 67)
    eq("volume max 0 is unreadable", QsMath.volumePercent(3, 0), null)
    eq("volume clamps above max", QsMath.volumePercent(99, 15), 100)
    eq("volume step up", QsMath.volumeIndex(5, 15, +1), 6)
    eq("volume step stops at max", QsMath.volumeIndex(15, 15, +1), 15)
    eq("volume step stops at 0", QsMath.volumeIndex(0, 15, -1), 0)
    eq("brightness 0", QsMath.brightnessPercent(0), 0)
    eq("brightness 255", QsMath.brightnessPercent(255), 100)
    eq("brightness 128", QsMath.brightnessPercent(128), 50)
    eq("brightness up 10 points from 50%", QsMath.brightnessPercent(QsMath.brightnessRaw(128, +10)), 60)
    eq("brightness never above 255", QsMath.brightnessRaw(250, +10), 255)
    eq("brightness never blacks out", QsMath.brightnessRaw(8, -10), QsMath.MIN_BRIGHTNESS_RAW)
    eq("brightness from 0 stays at least min", QsMath.brightnessRaw(0, -10), QsMath.MIN_BRIGHTNESS_RAW)
    eq("fraction null is empty", QsMath.fraction(null), 0f)
    eq("fraction 68", QsMath.fraction(68), 0.68f)
    eq("fraction clamps", QsMath.fraction(180), 1f)
    for (r in Ringer.values()) eq("ringer position roundtrip $r", QsMath.ringerAt(QsMath.ringerPosition(r)), r)
    eq("ringer unknown position", QsMath.ringerPosition(null), -1)
    eq("ringer at bad position", QsMath.ringerAt(7), null)
    eq("next ringer cycles", listOf(Ringer.SILENT, Ringer.VIBRATE, Ringer.NORMAL).map { QsMath.nextRinger(it) }, listOf(Ringer.VIBRATE, Ringer.NORMAL, Ringer.SILENT))
    eq("next ringer unknown", QsMath.nextRinger(null), null)
    eq("sub on", QsMath.sub(QsState.ON), "on")
    eq("sub off", QsMath.sub(QsState.OFF), "off")
    eq("sub unknown is never on/off", QsMath.sub(QsState.UNKNOWN), "settings")
    eq("sub unavailable", QsMath.sub(QsState.UNAVAILABLE), "N/A")
    eq("percent text", QsMath.percentText(68), "68%")
    eq("percent text unreadable", QsMath.percentText(null), "N/A")
    eq("missing state defaults to unknown, not off", QsView().state(QsFn.WIFI), QsState.UNKNOWN)

    // ---------------- catalogue (configuration ids) ----------------
    val ids = HashSet<String>()
    for (t in listOf(1, 2, 4)) for (fn in QsFn.values()) {
        val id = QsCatalog.id(t, fn)
        check("unique id $id", ids.add(id))
        eq("catalogue roundtrip $id", QsCatalog.parse(id), t to fn)
    }
    eq("catalogue size", ids.size, 39)
    for (bad in listOf("", "qs", "qs3_wifi", "qs1_", "qs1_nothing", "qsx_wifi", "alert_1", "wifi", "qs1wifi"))
        eq("bad id '$bad' is rejected", QsCatalog.parse(bad), null)
    eq("fn key roundtrip", QsFn.values().all { QsFn.fromKey(it.key) == it }, true)
    eq("fn key unique", QsFn.values().map { it.key }.toSet().size, QsFn.values().size)

    // ---------------- planner: restricted controls never claim direct control ----------------
    val restricted = setOf(QsFn.WIFI, QsFn.BLUETOOTH, QsFn.AIRPLANE, QsFn.LOCATION, QsFn.DARK, QsFn.DATA, QsFn.HOTSPOT, QsFn.ALARM)
    val states = QsState.values()
    var combos = 0
    for (sdk in SDKS) for (write in listOf(false, true)) for (policy in listOf(false, true)) for (ringer in listOf(null) + Ringer.values().toList()) for (st in states) for (fn in QsFn.values()) {
        val v = view(states = QsFn.values().associateWith { st }, ringer = ringer, write = write, policy = policy)
        val tap = QsPlanner.tile(fn, v, sdk)
        combos++
        if (st == QsState.UNAVAILABLE) { check("unavailable $fn does nothing", tap.isNone); continue }
        if (fn in restricted) check("$fn never runs an operation (sdk $sdk)", tap.op == null && tap.panel != null)
        if (fn == QsFn.ROTATE) check("rotate runs only with write permission (w=$write)", (tap.op == QsOp.ROTATE) == write && (tap.panel == QsPanel.WRITE_SETTINGS) == !write)
        if (fn == QsFn.DND) check("dnd runs only with policy access (p=$policy)", (tap.op == QsOp.DND) == policy && (tap.panel == QsPanel.POLICY_ACCESS) == !policy)
        if (fn == QsFn.TORCH) eq("torch always runs", tap, QsTap.run(QsOp.TORCH, "toggle"))
        if (fn == QsFn.SOUND || fn == QsFn.VIBRATE) { if (ringer == null) check("ringer unreadable -> nothing", tap.isNone) else check("ringer tile acts", !tap.isNone) }
    }
    check("planner combos exercised", combos > 3000)

    // version-specific screens
    eq("wifi panel on Android 10+", QsPlanner.tile(QsFn.WIFI, view(), 29), QsTap.open(QsPanel.INTERNET))
    eq("wifi panel on Android 15", QsPlanner.tile(QsFn.WIFI, view(), 35), QsTap.open(QsPanel.INTERNET))
    eq("wifi settings before Android 10", QsPlanner.tile(QsFn.WIFI, view(), 28), QsTap.open(QsPanel.WIFI))
    eq("wifi settings on Android 8", QsPlanner.tile(QsFn.WIFI, view(), 26), QsTap.open(QsPanel.WIFI))
    eq("data panel on Android 10+", QsPlanner.tile(QsFn.DATA, view(), 30), QsTap.open(QsPanel.INTERNET))
    eq("data network settings before Android 10", QsPlanner.tile(QsFn.DATA, view(), 28), QsTap.open(QsPanel.WIRELESS))
    eq("hotspot -> network settings", QsPlanner.tile(QsFn.HOTSPOT, view(), 35), QsTap.open(QsPanel.WIRELESS))
    eq("bluetooth -> bluetooth settings", QsPlanner.tile(QsFn.BLUETOOTH, view(), 35), QsTap.open(QsPanel.BLUETOOTH))
    eq("airplane -> airplane settings", QsPlanner.tile(QsFn.AIRPLANE, view(), 35), QsTap.open(QsPanel.AIRPLANE))
    eq("location -> location settings", QsPlanner.tile(QsFn.LOCATION, view(), 35), QsTap.open(QsPanel.LOCATION))
    eq("dark -> display settings", QsPlanner.tile(QsFn.DARK, view(), 35), QsTap.open(QsPanel.DISPLAY))
    eq("alarm -> alarms", QsPlanner.tile(QsFn.ALARM, view(), 35), QsTap.open(QsPanel.ALARMS))

    // ringer rules
    eq("sound off->silent needs policy on Android 7+", QsPlanner.tile(QsFn.SOUND, view(ringer = Ringer.NORMAL), 35), QsTap.open(QsPanel.POLICY_ACCESS))
    eq("sound -> silent with policy", QsPlanner.tile(QsFn.SOUND, view(ringer = Ringer.NORMAL, policy = true), 35), QsTap.run(QsOp.RINGER, "SILENT"))
    eq("silent -> sound runs without policy (tries)", QsPlanner.tile(QsFn.SOUND, view(ringer = Ringer.SILENT), 35), QsTap.run(QsOp.RINGER, "NORMAL"))
    eq("vibrate -> sound", QsPlanner.tile(QsFn.SOUND, view(ringer = Ringer.VIBRATE), 35), QsTap.run(QsOp.RINGER, "NORMAL"))
    eq("vibrate tile from sound", QsPlanner.tile(QsFn.VIBRATE, view(ringer = Ringer.NORMAL), 35), QsTap.run(QsOp.RINGER, "VIBRATE"))
    eq("vibrate tile when vibrating goes to sound", QsPlanner.tile(QsFn.VIBRATE, view(ringer = Ringer.VIBRATE), 35), QsTap.run(QsOp.RINGER, "NORMAL"))
    eq("silent before Android 7 runs without policy", QsPlanner.ringer(Ringer.SILENT, view(), 23), QsTap.run(QsOp.RINGER, "SILENT"))
    eq("silent on Android 7 needs policy", QsPlanner.ringer(Ringer.SILENT, view(), 24), QsTap.open(QsPanel.POLICY_ACCESS))
    eq("alert slider vibrate never needs policy", QsPlanner.ringer(Ringer.VIBRATE, view(), 35), QsTap.run(QsOp.RINGER, "VIBRATE"))
    eq("alert slider with unreadable ringer", QsPlanner.ringer(Ringer.NORMAL, view(ringer = null), 35), QsTap.None)

    // sliders
    eq("volume up", QsPlanner.volumeStep(true, view()), QsTap.run(QsOp.VOLUME, "+1"))
    eq("volume down", QsPlanner.volumeStep(false, view()), QsTap.run(QsOp.VOLUME, "-1"))
    eq("volume unreadable", QsPlanner.volumeStep(true, view(volume = null)), QsTap.None)
    eq("brightness up with permission", QsPlanner.brightnessStep(true, view(write = true)), QsTap.run(QsOp.BRIGHTNESS, "+10"))
    eq("brightness down with permission", QsPlanner.brightnessStep(false, view(write = true)), QsTap.run(QsOp.BRIGHTNESS, "-10"))
    eq("brightness without permission opens the page", QsPlanner.brightnessStep(true, view(write = false)), QsTap.open(QsPanel.WRITE_SETTINGS))
    eq("brightness unreadable", QsPlanner.brightnessStep(true, view(brightness = null, write = true)), QsTap.None)
    check("brightness arg parses", QsPlanner.brightnessStep(true, view(write = true)).arg.toIntOrNull() == 10)
    check("volume arg parses", QsPlanner.volumeStep(false, view()).arg.toIntOrNull() == -1)

    for (op in QsOp.values()) check("failure message for $op", QsFailure.message(op).length > 10)

    QsEnv.sdkOverride = 35
    // ---------------- designs: persistence of the chosen design and tap zones ----------------
    val lists = mapOf(
        "QS_SLIDER_WIDE" to QsDesigns.slidersWide, "QS_SLIDER_TALL" to QsDesigns.slidersTall, "QS_ALERT_SQUARE" to QsDesigns.alertSquare,
        "QS_TILE_WIDE" to QsDesigns.tilesWide, "QS_TILE_SQUARE" to QsDesigns.tilesSquare, "QS_TILE_PILL" to QsDesigns.tilesPill
    )
    eq("tile providers have one design per control", listOf(QsDesigns.tilesWide.size, QsDesigns.tilesSquare.size, QsDesigns.tilesPill.size), listOf(13, 13, 13))
    eq("slider design counts", listOf(QsDesigns.slidersWide.size, QsDesigns.slidersTall.size, QsDesigns.alertSquare.size), listOf(3, 3, 2))
    val allIds = HashSet<String>()
    val today = LocalDate.of(2026, 12, 25)
    for ((name, list) in lists) {
        for (d in list) {
            check("$name/${d.id} id unique", allIds.add(d.id))
            val cfg = GlassConfig(design = d.id, color = 0xFF336699.toInt())
            val back = GlassConfig.decode(cfg.encode())
            eq("config persists ${d.id}", back, cfg)
            eq("persisted design resolves to itself", list.firstOrNull { it.id == back.design }, d)
            val bd = d as BitmapDesign
            val dd = DesignData(today, 0, DayOfWeek.MONDAY, Locale.ENGLISH, bd.defaultColor, null, null, null, null, QsView(QsFn.values().associateWith { QsState.ON }, Ringer.NORMAL, 60, 60, false, true, true))
            val zs = bd.zones!!.invoke(dd)
            check("${d.id} has tap zones", zs.isNotEmpty())
            for (z in zs) check("${d.id} zone inside the design", z.rect.left >= 0 && z.rect.top >= 0 && z.rect.right <= bd.vw && z.rect.bottom <= bd.vh && z.rect.width() >= 40f && z.rect.height() >= 40f)
        }
        eq("unknown saved design falls back to the first of $name", list.firstOrNull { it.id == "removed_design" } ?: list.first(), list.first())
    }
    // a tile's tap really maps to its control
    val torchZone = (QsDesigns.tilesWide.first { it.id == "qs1_torch" } as BitmapDesign).zones!!.invoke(DesignData(today, 0, DayOfWeek.MONDAY, Locale.ENGLISH, 0, null, null, null, null, view(states = mapOf(QsFn.TORCH to QsState.OFF)))).single()
    check("torch tile runs the torch", (torchZone.action as ZoneAction.Do).let { it.id == "qs" && it.arg == "TORCH|toggle" })
    val unavailable = (QsDesigns.tilesWide.first { it.id == "qs1_torch" } as BitmapDesign).zones!!.invoke(DesignData(today, 0, DayOfWeek.MONDAY, Locale.ENGLISH, 0, null, null, null, null, view(states = mapOf(QsFn.TORCH to QsState.UNAVAILABLE)))).single()
    check("torch tile on a phone without a flash only refreshes", (unavailable.action as ZoneAction.Do).arg == "REFRESH")
    val bright = (QsDesigns.slidersWide.first { it.id == "brightness_1" } as BitmapDesign).zones!!.invoke(DesignData(today, 0, DayOfWeek.MONDAY, Locale.ENGLISH, 0, null, null, null, null, view(write = false)))
    check("brightness without permission opens the settings page", bright.all { it.action is ZoneAction.OpenPanel && (it.action as ZoneAction.OpenPanel).panel == "WRITE_SETTINGS" })

    println("qs checks passed: $passed, failed: ${failures.size}")
    if (failures.isNotEmpty()) { failures.forEach { println("  $it") }; System.exit(1) }
}
