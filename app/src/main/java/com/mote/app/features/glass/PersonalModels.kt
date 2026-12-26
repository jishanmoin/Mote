package com.mote.app.features.glass

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

// =================================================================================================
// Phase 2D: personalise and productivity. Everything in this file is pure Kotlin plus org.json, so
// it runs on a plain JVM and is covered by tools/verify (PersonalTest.kt). All of it is stored on
// the phone only; nothing here touches the network.
// =================================================================================================

private fun newId(): String = UUID.randomUUID().toString().substring(0, 8)

/** Result of checking something the person typed: either a clean value or a message to show. */
class Checked<T> private constructor(val value: T?, val error: String?) {
    val ok: Boolean get() = value != null
    companion object {
        fun <T> ok(v: T) = Checked(v, null)
        fun <T> bad(msg: String) = Checked<T>(null, msg)
    }
}

// ---- web addresses (bookmarks, QR links, personal card buttons) ---------------------------------

object UrlRules {
    const val MAX_LENGTH = 2048
    private val SCHEME_NOT_PORT = Regex("^[A-Za-z][A-Za-z0-9+.-]*:(?!\\d)")
    private val LABEL = Regex("^[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?$")
    private val IPV4 = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    /**
     * Turns what was typed into an http(s) address, or explains what is wrong.
     * "example.com/a" becomes "https://example.com/a". Other schemes (javascript:, file:, intent:,
     * data:, ...) are refused, so a bookmark can never run script or open a local file.
     */
    fun normalize(input: String): Checked<String> {
        val raw = input.trim()
        if (raw.isEmpty()) return Checked.bad("Enter a web address.")
        if (raw.length > MAX_LENGTH) return Checked.bad("That address is too long.")
        if (raw.any { it.isWhitespace() || it.isISOControl() }) return Checked.bad("An address cannot contain spaces.")
        val withScheme = when {
            raw.contains("://") -> raw
            SCHEME_NOT_PORT.containsMatchIn(raw) -> return Checked.bad("Only http and https addresses are supported.")
            else -> "https://$raw"
        }
        val uri = try {
            URI(withScheme)
        } catch (e: Exception) {
            return Checked.bad("That is not a valid web address.")
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return Checked.bad("Only http and https addresses are supported.")
        if (uri.rawUserInfo != null) return Checked.bad("Addresses with a user name or password are not supported.")
        val host = uri.host?.lowercase(Locale.ROOT) ?: return Checked.bad("That address has no valid host name.")
        if (!validHost(host)) return Checked.bad("That host name does not look right.")
        if (uri.port != -1 && uri.port !in 1..65535) return Checked.bad("That port number is not valid.")
        val sb = StringBuilder(scheme).append("://").append(host)
        if (uri.port != -1) sb.append(':').append(uri.port)
        sb.append(uri.rawPath ?: "")
        uri.rawQuery?.let { sb.append('?').append(it) }
        uri.rawFragment?.let { sb.append('#').append(it) }
        return Checked.ok(sb.toString())
    }

    private fun validHost(host: String): Boolean {
        if (host.length > 253) return false
        if (host == "localhost") return true
        val v4 = IPV4.matchEntire(host)
        if (v4 != null) return v4.groupValues.drop(1).all { it.toInt() in 0..255 }
        val labels = host.split('.')
        if (labels.size < 2) return false
        if (labels.any { it.isEmpty() || it.length > 63 || !LABEL.matches(it) }) return false
        val tld = labels.last()
        return tld.length >= 2 && !tld.all { it.isDigit() }
    }

    /** "https://www.example.com/path" -> "example.com", for the small grey line under a bookmark title. */
    fun displayHost(url: String): String = try {
        URI(url).host?.removePrefix("www.") ?: url
    } catch (e: Exception) {
        url
    }
}

// ---- QR payloads -------------------------------------------------------------------------------

enum class QrKind(val label: String) {
    TEXT("Text"), URL("Web link"), EMAIL("Email"), PHONE("Phone"), WIFI("Wi-Fi")
}

object QrPayload {
    /** Longest payload Mote draws into a widget: bigger symbols have modules too small to scan on a home screen. */
    const val MAX_BYTES = 600

    private val EMAIL = Regex("^[^@\\s:,;<>]+@[^@\\s:,;<>]+\\.[A-Za-z0-9-]{2,}$")

    private fun escapeWifi(s: String): String =
        buildString { for (c in s) { if (c == '\\' || c == ';' || c == ',' || c == ':' || c == '"') append('\\'); append(c) } }

    /** Builds the text to encode from the form fields of [kind], or explains what is missing. */
    fun build(kind: QrKind, f: Map<String, String>): Checked<String> {
        val payload: String = when (kind) {
            QrKind.TEXT -> {
                val t = f["text"].orEmpty().trim()
                if (t.isEmpty()) return Checked.bad("Enter the text for the QR code.")
                t
            }
            QrKind.URL -> {
                val u = UrlRules.normalize(f["url"].orEmpty())
                if (!u.ok) return Checked.bad(u.error!!)
                u.value!!
            }
            QrKind.EMAIL -> {
                val to = f["to"].orEmpty().trim()
                if (!EMAIL.matches(to)) return Checked.bad("Enter a valid email address.")
                val subject = f["subject"].orEmpty().trim()
                if (subject.isEmpty()) "mailto:$to" else "mailto:$to?subject=" + percent(subject)
            }
            QrKind.PHONE -> {
                val raw = f["number"].orEmpty().trim()
                val digits = raw.count { it.isDigit() }
                if (digits < 5 || digits > 15 || raw.any { !(it.isDigit() || it in "+-() .") } || raw.drop(1).contains('+')) {
                    return Checked.bad("Enter a phone number with 5 to 15 digits.")
                }
                "tel:" + raw.filter { it.isDigit() || it == '+' }
            }
            QrKind.WIFI -> {
                val ssid = f["ssid"].orEmpty()
                if (ssid.isEmpty() || ssid.toByteArray(Charsets.UTF_8).size > 32) return Checked.bad("The network name must be 1 to 32 characters.")
                val security = f["security"].orEmpty().ifEmpty { "WPA" }
                val pass = f["password"].orEmpty()
                if (security == "nopass") {
                    "WIFI:T:nopass;S:${escapeWifi(ssid)};" + (if (f["hidden"] == "true") "H:true;" else "") + ";"
                } else {
                    if (pass.length !in 8..63) return Checked.bad("A WPA password must be 8 to 63 characters.")
                    "WIFI:T:WPA;S:${escapeWifi(ssid)};P:${escapeWifi(pass)};" + (if (f["hidden"] == "true") "H:true;" else "") + ";"
                }
            }
        }
        val bytes = payload.toByteArray(Charsets.UTF_8).size
        if (bytes > MAX_BYTES) return Checked.bad("That is too long for a QR code on a widget ($bytes of $MAX_BYTES bytes).")
        return Checked.ok(payload)
    }

    private fun percent(s: String): String {
        val sb = StringBuilder()
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xFF
            if ((c in 0x30..0x39) || (c in 0x41..0x5A) || (c in 0x61..0x7A) || c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code) sb.append(c.toChar())
            else sb.append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
        }
        return sb.toString()
    }
}

data class QrItem(
    val id: String = newId(),
    val title: String = "",
    val kind: QrKind = QrKind.TEXT,
    val fields: Map<String, String> = emptyMap(),
    val ecc: QrEcc = QrEcc.MEDIUM
) {
    /** The encoded text, or the reason there is none. */
    fun payload(): Checked<String> = QrPayload.build(kind, fields)

    /** The symbol itself; null when the content is invalid or too long. */
    fun code(): QrCode? {
        val p = payload().value ?: return null
        return QrCode.encode(p, ecc)
    }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("kind", kind.name).put("ecc", ecc.name)
        .put("fields", JSONObject().also { o -> fields.forEach { (k, v) -> o.put(k, v) } })

    companion object {
        fun fromJson(o: JSONObject?): QrItem? {
            o ?: return null
            val id = o.optString("id").ifBlank { return null }
            val f = HashMap<String, String>()
            o.optJSONObject("fields")?.let { fo -> fo.keys().forEach { k -> f[k] = fo.optString(k) } }
            return QrItem(
                id, o.optString("title").take(Limits.TITLE),
                QrKind.values().firstOrNull { it.name == o.optString("kind") } ?: QrKind.TEXT, f,
                QrEcc.values().firstOrNull { it.name == o.optString("ecc") } ?: QrEcc.MEDIUM
            )
        }
    }
}

object Limits {
    const val TITLE = 40
    const val NAME = 40
    const val BIO = 60
    const val PLATE_LINES = 3
    const val PLATE_LINE = 20
    const val EVENTS = 50
    const val HABITS = 20
    const val BOOKMARKS = 50
    const val QRS = 30
    /** Check-ins older than this many days are dropped, so the stored list cannot grow without end. */
    const val HABIT_HISTORY_DAYS = 3660L
}

// ---- events and countdowns ---------------------------------------------------------------------

/**
 * One countdown target. [yearly] events (birthdays, anniversaries) repeat on the same month and
 * day every year; a 29 February event is observed on 28 February in years that are not leap years.
 * [start] is when the countdown began, used for the progress bar of one-off events.
 */
data class EventItem(
    val id: String = newId(),
    val name: String = "",
    val date: LocalDate = LocalDate.now(),
    val yearly: Boolean = false,
    val start: LocalDate? = null
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("date", date.toString())
        .put("yearly", yearly).also { o -> start?.let { o.put("start", it.toString()) } }

    companion object {
        fun fromJson(o: JSONObject?): EventItem? {
            o ?: return null
            val id = o.optString("id").ifBlank { return null }
            val date = parseDate(o.optString("date")) ?: return null
            return EventItem(id, o.optString("name").take(Limits.NAME), date, o.optBoolean("yearly", false), parseDate(o.optString("start")))
        }

        fun parseDate(s: String?): LocalDate? = try {
            if (s.isNullOrBlank()) null else LocalDate.parse(s)
        } catch (e: Exception) {
            null
        }
    }
}

/** What a countdown shows. [days] is 0 on the day itself and negative once a one-off event is over. */
class Remaining(val days: Long, val target: LocalDate, val progress: Float) {
    val isToday: Boolean get() = days == 0L
    val isPast: Boolean get() = days < 0L
}

object CountdownMath {
    fun daysUntil(today: LocalDate, target: LocalDate): Long = ChronoUnit.DAYS.between(today, target)

    /** The date of the yearly event in [year] (29 February becomes 28 February in non-leap years). */
    fun occurrenceIn(year: Int, month: Int, day: Int): LocalDate {
        val ym = java.time.YearMonth.of(year, month)
        return ym.atDay(day.coerceAtMost(ym.lengthOfMonth()))
    }

    /** First occurrence on or after [today]. */
    fun nextOccurrence(today: LocalDate, event: LocalDate): LocalDate {
        val thisYear = occurrenceIn(today.year, event.monthValue, event.dayOfMonth)
        return if (!thisYear.isBefore(today)) thisYear else occurrenceIn(today.year + 1, event.monthValue, event.dayOfMonth)
    }

    fun remaining(today: LocalDate, e: EventItem): Remaining {
        if (e.yearly) {
            val next = nextOccurrence(today, e.date)
            val prev = occurrenceIn(next.year - 1, e.date.monthValue, e.date.dayOfMonth)
            return Remaining(daysUntil(today, next), next, fraction(today, prev, next))
        }
        val start = e.start ?: today
        return Remaining(daysUntil(today, e.date), e.date, fraction(today, start, e.date))
    }

    /** How far [today] is between [start] and [end], 0..1. A zero-length or inverted span counts as complete. */
    fun fraction(today: LocalDate, start: LocalDate, end: LocalDate): Float {
        val span = ChronoUnit.DAYS.between(start, end)
        if (span <= 0L) return 1f
        val done = ChronoUnit.DAYS.between(start, today)
        return (done.toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }

    /** Check of the event editor's input. */
    fun validate(name: String, existing: Int): String? = when {
        name.trim().isEmpty() -> "Give the event a name."
        name.trim().length > Limits.NAME -> "Keep the name under ${Limits.NAME} characters."
        existing >= Limits.EVENTS -> "You can keep up to ${Limits.EVENTS} events."
        else -> null
    }
}

// ---- year progress -----------------------------------------------------------------------------

object YearMath {
    /** Tenths of a percent, rounded half up, using integers only: day 274 of 365 is 751 (75.1%). */
    fun tenthsPercent(today: LocalDate): Int {
        val len = today.lengthOfYear()
        return (today.dayOfYear * 1000 + len / 2) / len
    }

    fun percentText(today: LocalDate): String {
        val t = tenthsPercent(today)
        return "${t / 10}.${t % 10}%"
    }

    fun fraction(today: LocalDate): Float = today.dayOfYear.toFloat() / today.lengthOfYear().toFloat()

    fun dayText(today: LocalDate): String = "Day ${today.dayOfYear} / ${today.lengthOfYear()}"
}

// ---- habits ------------------------------------------------------------------------------------

/** A habit and the days it was done, as epoch days (days since 1970-01-01), so no time zone is involved. */
data class Habit(
    val id: String = newId(),
    val name: String = "",
    val done: Set<Long> = emptySet()
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name)
        .put("done", JSONArray().also { a -> done.sorted().forEach { a.put(it) } })

    companion object {
        fun fromJson(o: JSONObject?): Habit? {
            o ?: return null
            val id = o.optString("id").ifBlank { return null }
            val d = HashSet<Long>()
            o.optJSONArray("done")?.let { a -> for (i in 0 until a.length()) d.add(a.optLong(i)) }
            return Habit(id, o.optString("name").take(Limits.NAME), d)
        }
    }
}

object HabitMath {
    /**
     * Consecutive days ending today. If today is not done yet the streak is still alive (it ends
     * yesterday), so it only drops to 0 once a whole day has been missed.
     */
    fun currentStreak(done: Set<Long>, today: Long): Int {
        var d = if (today in done) today else today - 1
        var n = 0
        while (d in done) { n++; d-- }
        return n
    }

    fun longestStreak(done: Set<Long>): Int {
        var best = 0
        var run = 0
        var prev = Long.MIN_VALUE
        for (d in done.sorted()) {
            run = if (prev != Long.MIN_VALUE && d == prev + 1) run + 1 else 1
            if (run > best) best = run
            prev = d
        }
        return best
    }

    fun toggle(done: Set<Long>, day: Long, today: Long): Set<Long> {
        if (day > today) return done // the future cannot be ticked off
        val out = HashSet(done)
        if (!out.add(day)) out.remove(day)
        return prune(out, today)
    }

    fun prune(done: Set<Long>, today: Long): Set<Long> = done.filterTo(HashSet()) { it >= today - Limits.HABIT_HISTORY_DAYS && it <= today }

    fun streakText(n: Int): String = if (n == 1) "1 DAY" else "$n DAYS"

    /** One cell of the seven-day row. */
    class Cell(val date: LocalDate, val done: Boolean, val isToday: Boolean, val isFuture: Boolean)

    fun weekRow(done: Set<Long>, today: LocalDate, first: java.time.DayOfWeek): List<Cell> =
        CalendarMath.weekDates(today, first).map { d -> Cell(d, d.toEpochDay() in done, d == today, d.isAfter(today)) }
}

// ---- text plate --------------------------------------------------------------------------------

object PlateText {
    /** Lines to draw: trimmed, blank lines dropped, upper case like the reference design. */
    fun lines(raw: String, locale: Locale = Locale.getDefault()): List<String> =
        raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            .take(Limits.PLATE_LINES).map { it.take(Limits.PLATE_LINE).uppercase(locale) }

    fun validate(raw: String): String? = when {
        raw.isBlank() -> "Enter some text."
        raw.split('\n').count { it.isNotBlank() } > Limits.PLATE_LINES -> "Use at most ${Limits.PLATE_LINES} lines."
        raw.split('\n').any { it.trim().length > Limits.PLATE_LINE } -> "Each line can have up to ${Limits.PLATE_LINE} characters."
        else -> null
    }
}

// ---- personal card and bookmarks ---------------------------------------------------------------

enum class CardLinkKind(val label: String) { WEB("Web link"), EMAIL("Email"), PHONE("Phone") }

/** One round button on the personal card. [target] is a web address, an email address or a phone number. */
data class CardLink(val kind: CardLinkKind, val target: String) {
    /** The address to open, or null when [target] is not valid for [kind]. */
    fun uri(): String? = when (kind) {
        CardLinkKind.WEB -> UrlRules.normalize(target).value
        CardLinkKind.EMAIL -> QrPayload.build(QrKind.EMAIL, mapOf("to" to target)).value
        CardLinkKind.PHONE -> QrPayload.build(QrKind.PHONE, mapOf("number" to target)).value
    }

    fun toJson(): JSONObject = JSONObject().put("kind", kind.name).put("target", target)

    companion object {
        fun fromJson(o: JSONObject?): CardLink? {
            o ?: return null
            val k = CardLinkKind.values().firstOrNull { it.name == o.optString("kind") } ?: return null
            val t = o.optString("target")
            return if (t.isBlank()) null else CardLink(k, t)
        }
    }
}

data class PersonalCard(
    val name: String = "",
    val bio: String = "",
    val links: List<CardLink> = emptyList(),
    /** Bumped every time the photo changes, so widgets know to redraw. */
    val photoStamp: Long = 0L
) {
    val hasPhoto: Boolean get() = photoStamp != 0L

    fun toJson(): JSONObject = JSONObject().put("name", name).put("bio", bio).put("photo", photoStamp)
        .put("links", JSONArray().also { a -> links.forEach { a.put(it.toJson()) } })

    companion object {
        const val MAX_LINKS = 3

        fun fromJson(o: JSONObject?): PersonalCard {
            o ?: return PersonalCard()
            val links = ArrayList<CardLink>()
            o.optJSONArray("links")?.let { a -> for (i in 0 until a.length()) CardLink.fromJson(a.optJSONObject(i))?.let(links::add) }
            return PersonalCard(o.optString("name").take(Limits.NAME), o.optString("bio").take(Limits.BIO), links.take(MAX_LINKS), o.optLong("photo", 0L))
        }

        fun validate(c: PersonalCard): String? {
            if (c.name.trim().isEmpty()) return "Enter your name."
            if (c.name.trim().length > Limits.NAME) return "Keep the name under ${Limits.NAME} characters."
            if (c.bio.length > Limits.BIO) return "Keep the description under ${Limits.BIO} characters."
            c.links.forEachIndexed { i, l -> if (l.uri() == null) return "Button ${i + 1} is not valid. Check the ${l.kind.label.lowercase(Locale.ROOT)}." }
            return null
        }
    }
}

data class Bookmark(val id: String = newId(), val title: String = "", val url: String = "") {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("url", url)

    companion object {
        fun fromJson(o: JSONObject?): Bookmark? {
            o ?: return null
            val id = o.optString("id").ifBlank { return null }
            val url = UrlRules.normalize(o.optString("url")).value ?: return null
            return Bookmark(id, o.optString("title").take(Limits.TITLE), url)
        }

        /** Validates the editor's fields and returns the bookmark to save, or what to fix. */
        fun check(id: String?, title: String, url: String, existing: Int): Checked<Bookmark> {
            val u = UrlRules.normalize(url)
            if (!u.ok) return Checked.bad(u.error!!)
            if (id == null && existing >= Limits.BOOKMARKS) return Checked.bad("You can keep up to ${Limits.BOOKMARKS} bookmarks.")
            val t = title.trim().ifEmpty { UrlRules.displayHost(u.value!!) }
            if (t.length > Limits.TITLE) return Checked.bad("Keep the title under ${Limits.TITLE} characters.")
            return Checked.ok(Bookmark(id ?: newId(), t, u.value!!))
        }
    }
}

// ---- everything the person stored, as one value ------------------------------------------------

/**
 * All personal data of the new widgets. [encode] / [decode] are what the DataStore keeps; they are
 * tolerant on purpose: a damaged or newer file yields empty lists, never a crash.
 */
data class PersonalData(
    val card: PersonalCard = PersonalCard(),
    val events: List<EventItem> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val qrs: List<QrItem> = emptyList()
) {
    fun encode(): String = JSONObject()
        .put("v", 1)
        .put("card", card.toJson())
        .put("events", JSONArray().also { a -> events.forEach { a.put(it.toJson()) } })
        .put("habits", JSONArray().also { a -> habits.forEach { a.put(it.toJson()) } })
        .put("bookmarks", JSONArray().also { a -> bookmarks.forEach { a.put(it.toJson()) } })
        .put("qrs", JSONArray().also { a -> qrs.forEach { a.put(it.toJson()) } })
        .toString()

    fun event(id: String?): EventItem? = events.firstOrNull { it.id == id }
    fun habit(id: String?): Habit? = habits.firstOrNull { it.id == id }
    fun qr(id: String?): QrItem? = qrs.firstOrNull { it.id == id }

    companion object {
        private fun <T> list(a: JSONArray?, f: (JSONObject?) -> T?): List<T> {
            a ?: return emptyList()
            val out = ArrayList<T>()
            for (i in 0 until a.length()) f(a.optJSONObject(i))?.let(out::add)
            return out
        }

        fun decode(s: String?): PersonalData {
            if (s.isNullOrBlank()) return PersonalData()
            return try {
                val o = JSONObject(s)
                PersonalData(
                    PersonalCard.fromJson(o.optJSONObject("card")),
                    list(o.optJSONArray("events"), EventItem::fromJson).take(Limits.EVENTS),
                    list(o.optJSONArray("habits"), Habit::fromJson).take(Limits.HABITS),
                    list(o.optJSONArray("bookmarks"), Bookmark::fromJson).take(Limits.BOOKMARKS),
                    list(o.optJSONArray("qrs"), QrItem::fromJson).take(Limits.QRS)
                )
            } catch (e: Exception) {
                PersonalData()
            }
        }
    }
}
