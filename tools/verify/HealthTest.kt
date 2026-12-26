import com.mote.app.features.glass.*
import java.util.Locale

var passed = 0
val failures = ArrayList<String>()
fun <T> eq(name: String, got: T, want: T) { if (got == want) { passed++; println("ok   $name") } else { failures.add("$name: got <$got> want <$want>"); println("FAIL $name: got <$got> want <$want>") } }
fun check(name: String, c: Boolean) = eq(name, c, true)

fun main() {
    // ---------------- step counter folding ----------------
    val D1 = 20000L; val D2 = 20001L
    var s: StepState? = null
    check("no state -> no steps", StepMath.steps(s, D1) == null)
    s = StepMath.apply(s, 5000, D1, 1000)
    eq("first reading of the day starts at 0 (earlier steps unknown)", StepMath.steps(s, D1), 0L)
    s = StepMath.apply(s, 5400, D1, 2000)
    eq("steps grow with the counter", StepMath.steps(s, D1), 400L)
    s = StepMath.apply(s, 5400, D1, 3000)
    eq("same reading changes nothing", StepMath.steps(s, D1), 400L)
    s = StepMath.apply(s, 6000, D1, 4000)
    eq("later reading", StepMath.steps(s, D1), 1000L)
    // reboot: counter restarts near 0
    s = StepMath.apply(s, 120, D1, 5000)
    eq("reboot keeps what was counted and adds the new steps", StepMath.steps(s, D1), 1120L)
    s = StepMath.apply(s, 620, D1, 6000)
    eq("after reboot it keeps counting", StepMath.steps(s, D1), 1620L)
    s = StepMath.apply(s, 50, D1, 7000)
    eq("second reboot in one day", StepMath.steps(s, D1), 1620L + 50L)
    eq("yesterday's number is never shown today", StepMath.steps(s, D2), null)
    val next = StepMath.apply(s, 900, D2, 8000)
    eq("new day starts from the first reading", StepMath.steps(next, D2), 0L)
    eq("new day resets the carried steps", next.carried, 0L)
    eq("negative raw is clamped", StepMath.steps(StepMath.apply(null, -5, D1, 0), D1), 0L)
    eq("fraction capped at 1", StepMath.fraction(15000, 10000), 1f)
    eq("fraction half", StepMath.fraction(5000, 10000), 0.5f)
    eq("remaining never negative", StepMath.remaining(12000, 10000), 0L)
    eq("remaining", StepMath.remaining(2356, 10000), 7644L)
    check("goal limits", StepMath.goalOk(1000) && StepMath.goalOk(100000) && !StepMath.goalOk(999) && !StepMath.goalOk(100001))
    check("step state json round trip", StepState.fromJson(next.toJson()) == next)
    check("bad step state rejected", StepState.fromJson(org.json.JSONObject("""{"day":1,"base":10,"last":5}""")) == null)

    // ---------------- water ----------------
    var w = WaterState()
    eq("empty water is 0 today", WaterMath.today(w, D1), 0)
    w = WaterMath.add(w, D1, 250); w = WaterMath.add(w, D1, 250)
    eq("two servings", WaterMath.today(w, D1), 500)
    eq("next day is 0 again", WaterMath.today(w, D2), 0)
    eq("adding on a new day starts from 0", WaterMath.today(WaterMath.add(w, D2, 250), D2), 250)
    eq("undo removes a serving", WaterMath.today(WaterMath.add(w, D1, -250), D1), 250)
    eq("undo never goes below 0", WaterMath.today(WaterMath.add(w, D1, -5000), D1), 0)
    eq("daily total is capped", WaterMath.today(WaterMath.add(w, D1, 999999), D1), WaterMath.MAX_DAY)
    eq("set exact amount", WaterMath.today(WaterMath.set(D1, 1750), D1), 1750)
    eq("percent 1500/3000", WaterMath.percent(1500, 3000), 50)
    eq("percent 1500/2500", WaterMath.percent(1500, 2500), 60)
    eq("percent can pass 100", WaterMath.percent(2500, 2000), 125)
    eq("fraction capped", WaterMath.fraction(2500, 2000), 1f)
    eq("remaining", WaterMath.remaining(1500, 2500), 1000)
    eq("remaining never negative", WaterMath.remaining(3000, 2000), 0)

    // ---------------- formatting ----------------
    eq("1500 ml", HealthFmt.liters(1500), "1.5L"); eq("1000 ml", HealthFmt.liters(1000), "1L"); eq("0 ml", HealthFmt.liters(0), "0L")
    eq("1250 ml", HealthFmt.liters(1250), "1.25L"); eq("750 ml", HealthFmt.liters(750), "0.75L"); eq("2050 ml", HealthFmt.liters(2050), "2.05L"); eq("2250 ml", HealthFmt.liters(2250), "2.25L")
    eq("ml text", HealthFmt.millilitres(2250), "2250 ml")
    eq("grouped en-US", HealthFmt.grouped(10000, Locale.US), "10,000")
    eq("grouped de-DE", HealthFmt.grouped(10000, Locale.GERMANY), "10.000")
    eq("dots empty", HealthFmt.dots(0f, 30), 0); eq("dots full", HealthFmt.dots(1f, 30), 30)
    eq("dots never full before goal", HealthFmt.dots(0.999f, 30), 29); eq("dots half", HealthFmt.dots(0.5f, 30), 15)

    // ---------------- persistence ----------------
    val hd = HealthData(8000, next, 2500, 300, WaterState(D1, 900))
    check("health json round trip", HealthData.decode(hd.encode()) == hd)
    eq("blank -> defaults", HealthData.decode(null), HealthData())
    eq("garbage -> defaults", HealthData.decode("{oops"), HealthData())
    eq("out-of-range goals fall back", HealthData.decode("""{"stepGoal":5,"waterGoal":9,"serving":1}""").let { Triple(it.stepGoal, it.waterGoal, it.serving) }, Triple(10000, 2000, 250))
    eq("absurd water amount clamped", HealthData.decode("""{"water":{"day":1,"ml":999999}}""").water.ml, WaterMath.MAX_DAY)
    val f = java.io.File.createTempFile("health", ".json"); f.writeText(hd.encode())
    check("survives a file write and re-read (restart)", HealthData.decode(f.readText()) == hd); f.delete()

    // ---------------- Bluetooth battery ----------------
    eq("BAS byte 82", BtMath.parseBatteryLevel(byteArrayOf(82)), 82)
    eq("BAS byte 100", BtMath.parseBatteryLevel(byteArrayOf(100)), 100)
    eq("BAS byte 0", BtMath.parseBatteryLevel(byteArrayOf(0)), 0)
    eq("BAS byte 101 is not a percentage", BtMath.parseBatteryLevel(byteArrayOf(101)), null)
    eq("BAS byte 255 (0xFF) rejected", BtMath.parseBatteryLevel(byteArrayOf(-1)), null)
    eq("BAS empty/null", listOf(BtMath.parseBatteryLevel(byteArrayOf()), BtMath.parseBatteryLevel(null)), listOf(null, null))
    val now = 10_000_000_000L
    val cache = BtBatteryCache("Buds Pro", listOf(80, 64), now - 60_000)
    eq("lowest of several values is shown", BtMath.shown(cache, "Buds Pro", now), 64)
    eq("other device -> N/A", BtMath.shown(cache, "Other", now), null)
    eq("no device -> N/A", BtMath.shown(cache, null, now), null)
    eq("stale cache -> N/A", BtMath.shown(cache.copy(at = now - BtMath.MAX_AGE_MS - 1), "Buds Pro", now), null)
    eq("future timestamp -> N/A", BtMath.shown(cache.copy(at = now + 5000), "Buds Pro", now), null)
    eq("device without battery service -> N/A", BtMath.shown(BtBatteryCache("X", emptyList(), now), "X", now), null)
    check("read when no cache", BtMath.shouldRead(null, "Buds Pro", now))
    check("do not read when nothing is connected", !BtMath.shouldRead(null, null, now))
    check("do not re-read within 15 minutes", !BtMath.shouldRead(cache, "Buds Pro", now))
    check("re-read after 15 minutes", BtMath.shouldRead(cache.copy(at = now - BtMath.MIN_RETRY_MS - 1), "Buds Pro", now))
    check("read when the device changed", BtMath.shouldRead(cache, "Other", now))
    check("a failed read (no levels) also throttles retries", !BtMath.shouldRead(BtBatteryCache("Buds Pro", emptyList(), now - 1000), "Buds Pro", now))
    eq("dots", listOf(100, 67, 66, 34, 33, 1, 0).map { BtMath.dots(it) } + BtMath.dots(null), listOf(3, 3, 2, 2, 1, 1, 0, 0))
    eq("text", listOf(BtMath.text(82), BtMath.text(null)), listOf("82%", "N/A"))
    check("battery cache json round trip", BtBatteryCache.decode(cache.toJson().toString()) == cache)
    eq("cache drops out-of-range levels", BtBatteryCache.decode("""{"device":"a","at":1,"levels":[50,300,-3]}""")!!.levels, listOf(50))
    eq("garbage cache -> null", BtBatteryCache.decode("nope"), null)

    println()
    if (failures.isEmpty()) println("ALL PASSED ($passed checks)") else { println("FAILED ${failures.size}:"); failures.forEach { println("  $it") }; System.exit(1) }
}
