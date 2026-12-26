import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.mote.app.features.glass.*
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import javax.imageio.ImageIO

// Renders the Phase 2D designs with the REAL design code through the Java2D stand-in.
// The names, events and links below are made-up preview values typed in like a person would; they exist only in these test images.
fun main(args: Array<String>) {
    val out = File(args[0]); out.mkdirs()
    val ctx = Context()
    val today = LocalDate.of(2026, 12, 24)
    val t = today.toEpochDay()
    val avatar = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); val p = Paint(); p.color = 0xFF7A6CFF.toInt(); c.drawCircle(128f, 128f, 128f, p)
        p.color = 0xFFFFD2A8.toInt(); c.drawCircle(128f, 100f, 52f, p); p.color = 0xFF3B2F7A.toInt(); c.drawCircle(128f, 240f, 90f, p)
    }
    val card = PersonalCard("Asha Verma", "Product Designer", listOf(CardLink(CardLinkKind.WEB, "example.com/asha"), CardLink(CardLinkKind.EMAIL, "asha@example.com"), CardLink(CardLinkKind.PHONE, "+91 98765 43210")), 1L)
    val birthday = EventItem("b", "Birthday", LocalDate.of(2028, 3, 31), false, LocalDate.of(2026, 12, 24))
    val anniv = EventItem("a", "Anniversary", LocalDate.of(1998, 4, 11), true)
    val newYear = EventItem("n", "New Year", LocalDate.of(2027, 1, 1), false, LocalDate.of(2026, 12, 1))
    val habit = Habit("h", "Daily Workout", setOf(t - 3, t - 2, t - 1))
    val habitDone = habit.copy(done = habit.done + t)
    val bms = listOf("Docs" to "docs.example.com/start", "Mail" to "mail.example.org", "Maps" to "maps.example.net", "A very long bookmark title here" to "example.com/x/y", "Fifth" to "example.com/5", "Sixth" to "example.com/6").mapIndexed { i, (a, b) -> Bookmark("b$i", a, UrlRules.normalize(b).value!!) }
    val qrUrl = QrItem("q", "Pay me", QrKind.URL, mapOf("url" to "https://example.com/pay?ref=MOTE-1234"))
    val qrWifi = QrItem("w", "Guest Wi-Fi", QrKind.WIFI, mapOf("ssid" to "Home", "password" to "secret1234", "security" to "WPA"))
    val qrBad = QrItem("x", "Broken", QrKind.URL, mapOf("url" to "javascript:1"))

    class Case(val name: String, val design: GlassDesign, val v: PersonalView, val w: Int, val h: Int)
    val cases = ArrayList<Case>()
    fun add(n: String, d: GlassDesign, v: PersonalView, w: Int, h: Int) = cases.add(Case(n, d, v, w, h))
    val card1 = PersonalDesigns.personalCard[0]
    add("card_photo", card1, PersonalView(card = card, avatar = avatar), 840, 220)
    add("card_initial", card1, PersonalView(card = card), 840, 220)
    add("card_one_link", card1, PersonalView(card = card.copy(links = card.links.take(1))), 840, 220)
    add("card_longname", card1, PersonalView(card = card.copy(name = "Alexandria Montgomery-Featherstonehaugh", bio = "Senior Principal Staff Engineer of Things")), 840, 220)
    add("card_empty", card1, PersonalView(), 840, 220)
    for (d in PersonalDesigns.countdown) {
        add("${d.id}", d, PersonalView(event = birthday), 440, 440)
        add("${d.id}_yearly", d, PersonalView(event = anniv), 440, 440)
        add("${d.id}_today", d, PersonalView(event = EventItem("t", "Launch", today)), 440, 440)
        add("${d.id}_past", d, PersonalView(event = EventItem("p", "Trip", LocalDate.of(2026, 12, 20))), 440, 440)
        add("${d.id}_empty", d, PersonalView(), 440, 440)
    }
    add("event_bar", PersonalDesigns.eventCountdown[0], PersonalView(event = newYear), 440, 440)
    add("event_bar_yearly", PersonalDesigns.eventCountdown[0], PersonalView(event = anniv), 440, 440)
    add("event_bar_today", PersonalDesigns.eventCountdown[0], PersonalView(event = EventItem("t", "Launch", today)), 440, 440)
    add("event_bar_empty", PersonalDesigns.eventCountdown[0], PersonalView(), 440, 440)
    add("plate_wide", PersonalDesigns.plateWide[0], PersonalView(plate = listOf("YOUR TEXT")), 600, 280)
    add("plate_wide_3", PersonalDesigns.plateWide[0], PersonalView(plate = listOf("GOOD", "VIBES", "ONLY")), 600, 280)
    add("plate_wide_long", PersonalDesigns.plateWide[0], PersonalView(plate = listOf("A VERY LONG LINE OF TEXT HERE")), 600, 280)
    add("plate_square", PersonalDesigns.plateSquare[0], PersonalView(plate = listOf("YOUR TEXT")), 440, 440)
    add("plate_square_2", PersonalDesigns.plateSquare[0], PersonalView(plate = listOf("STAY", "FOCUSED")), 440, 440)
    add("habit", PersonalDesigns.habitStreak[0], PersonalView(habit = habit), 800, 280)
    add("habit_done", PersonalDesigns.habitStreak[0], PersonalView(habit = habitDone), 800, 280)
    add("habit_none", PersonalDesigns.habitStreak[0], PersonalView(habit = Habit("z", "Read 20 pages")), 800, 280)
    add("habit_empty", PersonalDesigns.habitStreak[0], PersonalView(), 800, 280)
    add("year", PersonalDesigns.yearProgress[0], PersonalView(), 840, 260)
    for (d in PersonalDesigns.qrCode) {
        add("${d.id}", d, PersonalView(qr = qrUrl.code(), qrTitle = qrUrl.title), 600, 600)
        add("${d.id}_wifi", d, PersonalView(qr = qrWifi.code(), qrTitle = qrWifi.title), 600, 600)
        add("${d.id}_bad", d, PersonalView(qrProblem = qrBad.payload().error, qrTitle = qrBad.title), 440, 440)
        add("${d.id}_empty", d, PersonalView(), 440, 440)
    }
    add("bookmarks", PersonalDesigns.bookmarks[0], PersonalView(bookmarks = bms), 440, 440)
    add("bookmarks_two", PersonalDesigns.bookmarks[0], PersonalView(bookmarks = bms.take(2)), 440, 440)
    add("bookmarks_empty", PersonalDesigns.bookmarks[0], PersonalView(), 440, 440)

    var n = 0
    for (c in cases) {
        val d = c.design as BitmapDesign
        val data = DesignData(today, 0, DayOfWeek.MONDAY, Locale.ENGLISH, d.defaultColor, null, c.v)
        val bmp = GlassRender.render(ctx, c.w, c.h, 2.75f, d.vw, d.vh) { sc -> d.draw(sc, data) }!!
        ImageIO.write(bmp.img, "png", File(out, "${c.name}.png")); n++
        // the zones must stay inside the design and never be empty
        d.zones?.invoke(data)?.forEach { z -> check(z.rect.left >= 0 && z.rect.top >= 0 && z.rect.right <= d.vw && z.rect.bottom <= d.vh && z.rect.width() > 4 && z.rect.height() > 4) { "bad zone in ${c.name}" } }
    }
    println("rendered $n personal designs")
}
