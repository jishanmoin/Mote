import com.mote.app.features.glass.CalendarMath
import java.time.DayOfWeek
import java.time.LocalDate

var fails = 0
fun check(name: String, ok: Boolean) { if (!ok) { fails++; println("FAIL $name") } else println("ok   $name") }

fun main() {
    // December 2026 starts on a Tuesday. Monday-first: offset 1, 31 days, 5 weeks.
    val g = CalendarMath.MonthGrid(java.time.YearMonth.of(2026, 12), DayOfWeek.MONDAY)
    check("dec2026 offset", g.offset == 1)
    check("dec2026 weeks", g.weeks == 5)
    check("dec2026 day1 position", g.dayAt(0, 1) == 1 && g.dayAt(0, 0) == null)
    check("dec2026 last", g.dayAt(4, 3) == 31 && g.dayAt(4, 4) == null)
    // Sunday-first for the same month: offset 2.
    check("dec2026 sunday-first", CalendarMath.MonthGrid(java.time.YearMonth.of(2026, 12), DayOfWeek.SUNDAY).offset == 2)
    // February 2026: starts Sunday, 28 days, Monday-first -> offset 6, 5 weeks; Sunday-first -> 4 weeks.
    check("feb2026 mon", CalendarMath.MonthGrid(java.time.YearMonth.of(2026, 2), DayOfWeek.MONDAY).let { it.offset == 6 && it.weeks == 5 })
    check("feb2026 sun", CalendarMath.MonthGrid(java.time.YearMonth.of(2026, 2), DayOfWeek.SUNDAY).let { it.offset == 0 && it.weeks == 4 })
    // Month offsets cross the year boundary.
    val t = LocalDate.of(2026, 12, 21)
    check("viewMonth +1", CalendarMath.viewMonth(t, 1).toString() == "2027-01")
    check("viewMonth -12", CalendarMath.viewMonth(t, -12).toString() == "2025-12")
    // Year progress: 21 Dec 2026 is day 355 of 365.
    check("dayOfYear", CalendarMath.yearElapsed(t) == 355)
    check("daysLeft", CalendarMath.daysLeftInYear(t) == 10)
    check("daysLeft leap", CalendarMath.daysLeftInYear(LocalDate.of(2028, 12, 31)) == 0)
    check("percent", CalendarMath.percent(355, 365) == 97)
    check("percent zero total", CalendarMath.percent(1, 0) == 0)
    check("filled 112", CalendarMath.filledCells(355, 365, 112) == 109)
    check("filled clamp", CalendarMath.filledCells(400, 365, 35) == 35)
    // Week helpers: Monday 21 Dec 2026 -> position 1 (Monday-first), 2 (Sunday-first).
    check("weekpos mon", CalendarMath.weekdayPosition(t, DayOfWeek.MONDAY) == 1)
    check("weekpos sun", CalendarMath.weekdayPosition(t, DayOfWeek.SUNDAY) == 2)
    val wk = CalendarMath.weekDates(LocalDate.of(2026, 12, 23), DayOfWeek.MONDAY)
    check("week dates", wk.first() == LocalDate.of(2026, 12, 21) && wk.last() == LocalDate.of(2026, 12, 27))
    // Sunday-first week containing Sunday 27 Dec starts that same day.
    check("week sunday-first", CalendarMath.weekDates(LocalDate.of(2026, 12, 27), DayOfWeek.SUNDAY).first() == LocalDate.of(2026, 12, 27))
    if (fails > 0) { println("$fails FAILED"); kotlin.system.exitProcess(1) } else println("ALL PASSED")
}
