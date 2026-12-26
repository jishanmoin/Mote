import com.mote.app.features.glass.*
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

var passed = 0
val failures = ArrayList<String>()
fun check(name: String, cond: Boolean) { if (cond) { passed++; println("ok   $name") } else { failures.add(name); println("FAIL $name") } }
fun <T> eq(name: String, got: T, want: T) { if (got == want) { passed++; println("ok   $name") } else { failures.add("$name: got <$got> want <$want>"); println("FAIL $name: got <$got> want <$want>") } }
fun d(s: String) = LocalDate.parse(s)

fun main() {
    // ---------------- URL validation / bookmarks ----------------
    fun url(s: String) = UrlRules.normalize(s)
    eq("url bare host gets https", url("example.com").value, "https://example.com")
    eq("url keeps path+query+fragment", url("Example.COM/a/b?x=1&y=2#top").value, "https://example.com/a/b?x=1&y=2#top")
    eq("url http kept", url("http://example.com").value, "http://example.com")
    eq("url uppercase scheme lowered", url("HTTPS://Example.com/Path").value, "https://example.com/Path")
    eq("url with port", url("localhost:8080/x").value, "https://localhost:8080/x")
    eq("url ipv4", url("192.168.1.10/admin").value, "https://192.168.1.10/admin")
    eq("url trims", url("  example.org  ").value, "https://example.org")
    check("url empty rejected", !url("").ok && !url("   ").ok)
    check("url javascript rejected", !url("javascript:alert(1)").ok)
    check("url file rejected", !url("file:///sdcard/x").ok && !url("file://x.com/a").ok)
    check("url intent/data/ftp/mailto rejected", listOf("intent://x#Intent;end", "data:text/html,hi", "ftp://example.com", "mailto:a@b.co", "tel:12345").none { url(it).ok })
    check("url spaces rejected", !url("exa mple.com").ok && !url("https://example.com/a b").ok)
    check("url no tld rejected", !url("intranet").ok && !url("https://foo").ok)
    check("url numeric tld rejected", !url("1.2.3.999").ok && !url("example.123").ok)
    check("url bad host chars rejected", !url("exa_mple.com").ok && !url("-bad.com").ok && !url("a..com").ok)
    check("url userinfo rejected", !url("https://google.com@evil.com").ok)
    check("url bad port rejected", !url("example.com:99999").ok && !url("https://example.com:0").ok)
    check("url too long rejected", !url("a.com/" + "x".repeat(2100)).ok)
    check("url error messages exist", url("").error != null && url("javascript:1").error != null)
    eq("display host strips www", UrlRules.displayHost("https://www.example.com/a"), "example.com")

    val bm = Bookmark.check(null, " Docs ", "example.com/docs", 0)
    check("bookmark ok", bm.ok && bm.value!!.title == "Docs" && bm.value!!.url == "https://example.com/docs")
    eq("bookmark empty title uses host", Bookmark.check(null, "", "www.example.com", 0).value!!.title, "example.com")
    check("bookmark bad url rejected", !Bookmark.check(null, "x", "javascript:1", 0).ok)
    check("bookmark too many rejected", !Bookmark.check(null, "x", "example.com", Limits.BOOKMARKS).ok)
    check("bookmark edit allowed at limit", Bookmark.check("abc", "x", "example.com", Limits.BOOKMARKS).ok)
    check("bookmark long title rejected", !Bookmark.check(null, "t".repeat(41), "example.com", 0).ok)
    eq("bookmark edit keeps id", Bookmark.check("abc", "x", "example.com", 3).value!!.id, "abc")

    // ---------------- QR payloads ----------------
    eq("qr text", QrPayload.build(QrKind.TEXT, mapOf("text" to "  hello ")).value, "hello")
    check("qr empty text rejected", !QrPayload.build(QrKind.TEXT, mapOf("text" to "  ")).ok)
    eq("qr url normalised", QrPayload.build(QrKind.URL, mapOf("url" to "example.com")).value, "https://example.com")
    check("qr bad url rejected", !QrPayload.build(QrKind.URL, mapOf("url" to "javascript:1")).ok)
    eq("qr email", QrPayload.build(QrKind.EMAIL, mapOf("to" to "a.b@example.com")).value, "mailto:a.b@example.com")
    eq("qr email subject encoded", QrPayload.build(QrKind.EMAIL, mapOf("to" to "a@b.co", "subject" to "Hi there & \u00E9")).value, "mailto:a@b.co?subject=Hi%20there%20%26%20%C3%A9")
    check("qr bad email rejected", listOf("nope", "a@b", "a b@c.de", "@x.com").none { QrPayload.build(QrKind.EMAIL, mapOf("to" to it)).ok })
    eq("qr phone cleaned", QrPayload.build(QrKind.PHONE, mapOf("number" to "+91 (123) 456-7890")).value, "tel:+911234567890")
    check("qr bad phone rejected", listOf("123", "abc12345", "12+3456789", "1".repeat(16)).none { QrPayload.build(QrKind.PHONE, mapOf("number" to it)).ok })
    eq("qr wifi wpa", QrPayload.build(QrKind.WIFI, mapOf("ssid" to "Home", "password" to "secret123", "security" to "WPA")).value, "WIFI:T:WPA;S:Home;P:secret123;;")
    eq("qr wifi escaping", QrPayload.build(QrKind.WIFI, mapOf("ssid" to "A;B:C", "password" to "p\\w,d\"1234")).value, "WIFI:T:WPA;S:A\\;B\\:C;P:p\\\\w\\,d\\\"1234;;")
    eq("qr wifi open hidden", QrPayload.build(QrKind.WIFI, mapOf("ssid" to "Cafe", "security" to "nopass", "hidden" to "true")).value, "WIFI:T:nopass;S:Cafe;H:true;;")
    check("qr wifi short password rejected", !QrPayload.build(QrKind.WIFI, mapOf("ssid" to "x", "password" to "short")).ok)
    check("qr wifi empty/long ssid rejected", !QrPayload.build(QrKind.WIFI, mapOf("ssid" to "", "password" to "12345678")).ok && !QrPayload.build(QrKind.WIFI, mapOf("ssid" to "s".repeat(33), "password" to "12345678")).ok)
    check("qr too long rejected", !QrPayload.build(QrKind.TEXT, mapOf("text" to "x".repeat(QrPayload.MAX_BYTES + 1))).ok)
    check("qr max length accepted and encodes", QrPayload.build(QrKind.TEXT, mapOf("text" to "x".repeat(QrPayload.MAX_BYTES))).ok &&
        QrCode.encode("x".repeat(QrPayload.MAX_BYTES), QrEcc.MEDIUM) != null)
    check("qr multibyte counted in bytes", !QrPayload.build(QrKind.TEXT, mapOf("text" to "\u65E5".repeat(210))).ok) // 630 bytes
    val item = QrItem("q1", "Pay", QrKind.URL, mapOf("url" to "example.com/pay"))
    check("qr item makes a symbol", item.code() != null && item.code()!!.size >= 21)
    check("qr invalid item makes none", QrItem("q2", "", QrKind.URL, mapOf("url" to "javascript:1")).code() == null)
    check("qr encoder rejects empty", QrCode.encode("") == null)
    check("qr encoder rejects over capacity", QrCode.encode("x".repeat(3000), QrEcc.LOW) == null && QrCode.encode("x".repeat(1274), QrEcc.HIGH) == null)
    eq("qr capacity v1 L", QrCode.capacityBytes(1, QrEcc.LOW), 17)
    eq("qr capacity v1 M", QrCode.capacityBytes(1, QrEcc.MEDIUM), 14)
    eq("qr capacity v10 Q", QrCode.capacityBytes(10, QrEcc.QUARTILE), 151)
    eq("qr capacity v40 L", QrCode.capacityBytes(40, QrEcc.LOW), 2953)
    eq("qr capacity v40 H", QrCode.capacityBytes(40, QrEcc.HIGH), 1273)
    eq("qr smallest version chosen", QrCode.encode("a".repeat(15), QrEcc.MEDIUM)!!.version, 2)
    val q = QrCode.encode("https://example.com", QrEcc.MEDIUM)!!
    check("qr finder patterns in 3 corners", listOf(0 to 0, q.size - 7 to 0, 0 to q.size - 7).all { (x, y) -> q.get(x, y) && q.get(x + 6, y + 6) && !q.get(x + 1, y + 1) && q.get(x + 3, y + 3) })
    check("qr dark module present", q.get(8, q.size - 8))
    check("qr out of range is light", !q.get(-1, 0) && !q.get(q.size, 0))

    // ---------------- countdown ----------------
    eq("days until same day", CountdownMath.daysUntil(d("2026-12-23"), d("2026-12-23")), 0L)
    eq("days until tomorrow", CountdownMath.daysUntil(d("2026-12-23"), d("2026-12-24")), 1L)
    eq("days across new year", CountdownMath.daysUntil(d("2026-12-23"), d("2027-01-01")), 9L)
    eq("days across leap day", CountdownMath.daysUntil(d("2027-12-31"), d("2028-03-01")), 61L)
    eq("days 28 Feb to 29 Feb leap", CountdownMath.daysUntil(d("2028-02-28"), d("2028-02-29")), 1L)
    eq("days 28 Feb to 1 Mar non-leap", CountdownMath.daysUntil(d("2027-02-28"), d("2027-03-01")), 1L)
    eq("days across a full leap year", CountdownMath.daysUntil(d("2028-01-01"), d("2029-01-01")), 366L)
    eq("days across a full normal year", CountdownMath.daysUntil(d("2027-01-01"), d("2028-01-01")), 365L)
    eq("days in the past are negative", CountdownMath.daysUntil(d("2026-12-23"), d("2026-12-20")), -3L)
    val oneOff = EventItem("e1", "Trip", d("2027-03-01"), false, d("2026-12-01"))
    eq("one-off remaining", CountdownMath.remaining(d("2026-12-23"), oneOff).days, 68L)
    val next = CountdownMath.remaining(d("2026-12-24"), oneOff).days
    eq("auto update when the date changes", next, 67L)
    check("one-off progress between", CountdownMath.remaining(d("2027-01-15"), oneOff).progress in 0.4f..0.6f)
    eq("one-off progress 0 at start", CountdownMath.remaining(d("2026-12-01"), oneOff).progress, 0f)
    eq("one-off progress 1 at the day", CountdownMath.remaining(d("2027-03-01"), oneOff).progress, 1f)
    check("one-off past: negative, flagged", CountdownMath.remaining(d("2027-03-05"), oneOff).let { it.days == -4L && it.isPast && !it.isToday })
    check("one-off today flagged", CountdownMath.remaining(d("2027-03-01"), oneOff).isToday)
    eq("fraction empty span is complete", CountdownMath.fraction(d("2026-01-01"), d("2026-01-01"), d("2026-01-01")), 1f)
    eq("fraction inverted span is complete", CountdownMath.fraction(d("2026-01-05"), d("2026-01-09"), d("2026-01-01")), 1f)
    val bday = EventItem("b", "Birthday", d("1990-06-15"), true)
    eq("yearly later this year", CountdownMath.remaining(d("2026-06-10"), bday).days, 5L)
    eq("yearly today is 0", CountdownMath.remaining(d("2026-06-15"), bday).days, 0L)
    eq("yearly day after rolls to next year", CountdownMath.remaining(d("2026-06-16"), bday).target, d("2027-06-15"))
    eq("yearly day after = 364", CountdownMath.remaining(d("2026-06-16"), bday).days, 364L)
    eq("yearly never negative", CountdownMath.remaining(d("2026-12-31"), bday).days >= 0, true)
    val leapBday = EventItem("l", "Leap", d("2000-02-29"), true)
    eq("leap birthday in leap year", CountdownMath.remaining(d("2028-02-01"), leapBday).target, d("2028-02-29"))
    eq("leap birthday observed 28 Feb otherwise", CountdownMath.remaining(d("2027-02-01"), leapBday).target, d("2027-02-28"))
    eq("leap birthday after 28 Feb 2027 -> 29 Feb 2028", CountdownMath.remaining(d("2027-03-01"), leapBday).target, d("2028-02-29"))
    eq("yearly progress mid-year ~ half", CountdownMath.remaining(d("2026-12-15"), EventItem("n", "x", d("2000-06-15"), true)).progress.let { it in 0.4f..0.6f }, true)
    eq("yearly progress 1 on the day", CountdownMath.remaining(d("2026-06-15"), bday).progress, 1f)
    check("occurrenceIn clamps day", CountdownMath.occurrenceIn(2027, 2, 29) == d("2027-02-28") && CountdownMath.occurrenceIn(2028, 2, 29) == d("2028-02-29"))
    check("event validation", CountdownMath.validate("", 0) != null && CountdownMath.validate("x", 0) == null && CountdownMath.validate("x", Limits.EVENTS) != null && CountdownMath.validate("n".repeat(41), 0) != null)

    // ---------------- year progress / leap years ----------------
    eq("year progress 2026-10-01 is 75.1%", YearMath.percentText(d("2026-10-01")), "75.1%")
    eq("year progress day text", YearMath.dayText(d("2026-10-01")), "Day 274 / 365")
    eq("year progress 1 Jan 2027", YearMath.percentText(d("2027-01-01")), "0.3%")
    eq("year progress 31 Dec 2027 is 100.0%", YearMath.percentText(d("2027-12-31")), "100.0%")
    eq("year progress 29 Feb 2028", YearMath.percentText(d("2028-02-29")), "16.4%")
    eq("year progress 31 Dec 2028 (leap) 100.0%", YearMath.percentText(d("2028-12-31")), "100.0%")
    eq("leap year text 366", YearMath.dayText(d("2028-12-31")), "Day 366 / 366")
    eq("leap year mid", YearMath.dayText(d("2028-03-01")), "Day 61 / 366")
    check("year fraction in range every day of 2026-2029", generateSequence(d("2026-01-01")) { it.plusDays(1) }.takeWhile { it.year <= 2029 }.all { YearMath.fraction(it) in 0f..1f && YearMath.tenthsPercent(it) in 0..1000 })
    eq("leap years: 2028 yes, 2100 no, 2000 yes", listOf(2028, 2100, 2000, 2027).map { d("$it-01-01").isLeapYear }, listOf(true, false, true, false))
    check("year progress monotonic", generateSequence(d("2028-01-01")) { it.plusDays(1) }.takeWhile { it.year == 2028 }.zipWithNext().all { (a, b) -> YearMath.tenthsPercent(b) >= YearMath.tenthsPercent(a) })
    eq("remaining days in year consistent", 366 - d("2028-03-01").dayOfYear, CalendarMath.daysLeftInYear(d("2028-03-01")))

    // ---------------- habit streaks ----------------
    fun ep(s: String) = d(s).toEpochDay()
    val today = ep("2026-12-23")
    eq("streak empty", HabitMath.currentStreak(emptySet(), today), 0)
    eq("streak today only", HabitMath.currentStreak(setOf(today), today), 1)
    eq("streak three days incl today", HabitMath.currentStreak(setOf(today, today - 1, today - 2), today), 3)
    eq("streak alive when today not yet done", HabitMath.currentStreak(setOf(today - 1, today - 2), today), 2)
    eq("streak broken by a missed day", HabitMath.currentStreak(setOf(today - 2, today - 3), today), 0)
    eq("streak ignores older gap", HabitMath.currentStreak(setOf(today, today - 1, today - 3, today - 4, today - 5), today), 2)
    eq("streak across month and year boundary", HabitMath.currentStreak(setOf("2027-01-02", "2027-01-01", "2026-12-31", "2026-12-30").map(::ep).toSet(), ep("2027-01-02")), 4)
    eq("streak across leap day", HabitMath.currentStreak(setOf("2028-02-27", "2028-02-28", "2028-02-29", "2028-03-01").map(::ep).toSet(), ep("2028-03-01")), 4)
    eq("streak across non-leap Feb/Mar", HabitMath.currentStreak(setOf("2027-02-28", "2027-03-01").map(::ep).toSet(), ep("2027-03-01")), 2)
    eq("streak 400 days", HabitMath.currentStreak((0L until 400L).map { today - it }.toSet(), today), 400)
    eq("longest streak", HabitMath.longestStreak(setOf(1L, 2L, 3L, 10L, 11L, 12L, 13L, 20L)), 4)
    eq("longest streak empty", HabitMath.longestStreak(emptySet()), 0)
    eq("toggle adds", HabitMath.toggle(emptySet(), today, today), setOf(today))
    eq("toggle twice removes", HabitMath.toggle(setOf(today), today, today), emptySet<Long>())
    eq("toggle future ignored", HabitMath.toggle(emptySet(), today + 1, today), emptySet<Long>())
    eq("toggle past works", HabitMath.toggle(setOf(today), today - 1, today), setOf(today, today - 1))
    eq("prune drops very old", HabitMath.prune(setOf(today, today - Limits.HABIT_HISTORY_DAYS - 1), today), setOf(today))
    eq("streak text singular/plural", listOf(HabitMath.streakText(0), HabitMath.streakText(1), HabitMath.streakText(7)), listOf("0 DAYS", "1 DAY", "7 DAYS"))
    val row = HabitMath.weekRow(setOf(ep("2026-12-21"), ep("2026-12-23")), d("2026-12-23"), DayOfWeek.MONDAY)
    check("week row has 7 days Mon..Sun", row.size == 7 && row.first().date == d("2026-12-21") && row.last().date == d("2026-12-27"))
    check("week row flags", row[0].done && !row[1].done && row[2].done && row[2].isToday && row[3].isFuture && !row[1].isFuture)
    val rowSun = HabitMath.weekRow(emptySet(), d("2026-12-23"), DayOfWeek.SUNDAY)
    check("week row Sunday first", rowSun.first().date == d("2026-12-20") && rowSun.first().date.dayOfWeek == DayOfWeek.SUNDAY)
    // simulate a person checking in on consecutive days, with the app restarted between days
    var habit = Habit("h", "Workout")
    var stored = PersonalData(habits = listOf(habit)).encode()
    var day = d("2026-12-20")
    for (i in 0 until 5) {
        val data = PersonalData.decode(stored)             // "restart": reload from storage
        val h = data.habit("h")!!
        val upd = h.copy(done = HabitMath.toggle(h.done, day.toEpochDay(), day.toEpochDay()))
        stored = data.copy(habits = listOf(upd)).encode()
        day = day.plusDays(1)
    }
    eq("streak survives restarts", HabitMath.currentStreak(PersonalData.decode(stored).habit("h")!!.done, d("2026-12-24").toEpochDay()), 5)

    // ---------------- text plate ----------------
    eq("plate upper case", PlateText.lines("your text", Locale.US), listOf("YOUR TEXT"))
    eq("plate trims blank lines", PlateText.lines("  a \n\n b  ", Locale.US), listOf("A", "B"))
    eq("plate max 3 lines", PlateText.lines("a\nb\nc\nd", Locale.US).size, 3)
    eq("plate line cut to 20", PlateText.lines("x".repeat(30), Locale.US)[0].length, 20)
    check("plate validation", PlateText.validate("") != null && PlateText.validate("ok") == null && PlateText.validate("a\nb\nc\nd") != null && PlateText.validate("x".repeat(21)) != null)
    eq("plate Turkish dotted i follows locale", PlateText.lines("i", Locale("tr"))[0], "\u0130")

    // ---------------- personal card ----------------
    val card = PersonalCard("Asha", "Designer", listOf(CardLink(CardLinkKind.WEB, "example.com/asha"), CardLink(CardLinkKind.EMAIL, "asha@example.com"), CardLink(CardLinkKind.PHONE, "+91 98765 43210")), 123L)
    check("card valid", PersonalCard.validate(card) == null)
    eq("card link uris", card.links.map { it.uri() }, listOf("https://example.com/asha", "mailto:asha@example.com", "tel:+919876543210"))
    check("card needs a name", PersonalCard.validate(card.copy(name = " ")) != null)
    check("card bad link rejected", PersonalCard.validate(card.copy(links = listOf(CardLink(CardLinkKind.WEB, "javascript:1")))) != null)
    check("card long bio rejected", PersonalCard.validate(card.copy(bio = "b".repeat(61))) != null)
    check("card photo flag", card.hasPhoto && !card.copy(photoStamp = 0).hasPhoto)
    check("card json round trip", PersonalCard.fromJson(card.toJson()) == card)
    check("card keeps at most 3 links", PersonalCard.fromJson(card.copy(links = card.links + card.links).toJson()).links.size == 3)

    // ---------------- persistence ----------------
    val data = PersonalData(
        card,
        listOf(oneOff, bday, leapBday),
        listOf(Habit("h1", "Workout", setOf(today, today - 1)), Habit("h2", "Read", emptySet())),
        listOf(Bookmark("b1", "Docs", "https://example.com/docs"), Bookmark("b2", "Mail", "https://mail.example.org")),
        listOf(item, QrItem("q3", "Wifi", QrKind.WIFI, mapOf("ssid" to "Home", "password" to "secret123", "security" to "WPA", "hidden" to "false"), QrEcc.HIGH))
    )
    val round = PersonalData.decode(data.encode())
    check("persistence: full round trip equal", round == data)
    check("persistence: events keep fields", round.event("e1") == oneOff && round.event("b")!!.yearly && round.event("e1")!!.start == d("2026-12-01"))
    check("persistence: habit history kept", round.habit("h1")!!.done == setOf(today, today - 1))
    check("persistence: qr keeps ecc and fields", round.qr("q3")!!.ecc == QrEcc.HIGH && round.qr("q3")!!.fields["ssid"] == "Home")
    val file = File.createTempFile("personal", ".json"); file.writeText(data.encode())
    check("persistence: survives a file write and re-read (restart)", PersonalData.decode(file.readText()) == data)
    file.delete()
    eq("persistence: null/blank -> empty", PersonalData.decode(null), PersonalData())
    eq("persistence: garbage -> empty", PersonalData.decode("{not json"), PersonalData())
    eq("persistence: wrong shape -> empty lists", PersonalData.decode("{\"events\": 5, \"habits\": \"x\"}").events, emptyList<EventItem>())
    check("persistence: bad entries skipped, good kept",
        PersonalData.decode("""{"events":[{"id":"a","name":"ok","date":"2027-01-01"},{"id":"b","name":"bad","date":"not-a-date"},{"name":"noid","date":"2027-01-01"},7]}""").events.map { it.id } == listOf("a"))
    check("persistence: bookmark with unsafe url dropped on load",
        PersonalData.decode("""{"bookmarks":[{"id":"1","title":"x","url":"javascript:alert(1)"},{"id":"2","title":"y","url":"https://ok.com"}]}""").bookmarks.map { it.id } == listOf("2"))
    check("persistence: unknown fields ignored", PersonalData.decode("""{"v":99,"future":{"a":1},"events":[]}""") == PersonalData())
    check("persistence: list limits enforced", PersonalData.decode(PersonalData(events = (0 until 80).map { EventItem("e$it", "n", d("2027-01-01")) }).encode()).events.size == Limits.EVENTS)
    val big = Habit("big", "x", (0L until 3660L).map { today - it }.toSet())
    check("persistence: large habit history round trip", PersonalData.decode(PersonalData(habits = listOf(big)).encode()).habits[0].done == big.done)
    check("persistence: unicode text", PersonalData.decode(PersonalData(card = PersonalCard("\u65E5\u672C \uD83D\uDE00", "caf\u00E9")).encode()).card.name == "\u65E5\u672C \uD83D\uDE00")
    check("persistence: ids look unique", (0 until 200).map { EventItem().id }.toSet().size == 200)

    println()
    if (failures.isEmpty()) println("ALL PASSED ($passed checks)") else { println("FAILED ${failures.size}:"); failures.forEach { println("  $it") }; System.exit(1) }
}
