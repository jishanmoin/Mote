package com.mote.app.features.glass

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * Pure date maths for the calendar designs. No Android classes, so it can be run and checked on a
 * plain JVM. Every number a calendar widget shows comes from here and from the device clock.
 */
object CalendarMath {

    /** One month laid out as weeks, starting on [first]. */
    class MonthGrid(val ym: YearMonth, val first: DayOfWeek) {
        /** Empty cells before day 1. */
        val offset: Int = (ym.atDay(1).dayOfWeek.value - first.value + 7) % 7
        val days: Int = ym.lengthOfMonth()
        val weeks: Int = (offset + days + 6) / 7

        /** Day number in the cell, or null for padding cells. */
        fun dayAt(week: Int, col: Int): Int? {
            val d = week * 7 + col - offset + 1
            return if (d in 1..days) d else null
        }
    }

    /** The month being shown: this month moved by [monthOffset] months. */
    fun viewMonth(today: LocalDate, monthOffset: Int): YearMonth =
        YearMonth.from(today).plusMonths(monthOffset.toLong())

    /** Whole percent, rounded down, clamped to 0..100. */
    fun percent(elapsed: Int, total: Int): Int =
        if (total <= 0) 0 else (elapsed.toLong() * 100 / total).toInt().coerceIn(0, 100)

    /** How many of [cells] dots to light for progress elapsed/total (rounded to nearest). */
    fun filledCells(elapsed: Int, total: Int, cells: Int): Int =
        if (total <= 0) 0 else ((elapsed.toLong() * cells + total / 2) / total).toInt().coerceIn(0, cells)

    /** Day of month, counting today as elapsed. */
    fun monthElapsed(today: LocalDate): Int = today.dayOfMonth

    fun monthLength(today: LocalDate): Int = today.lengthOfMonth()

    fun yearElapsed(today: LocalDate): Int = today.dayOfYear

    fun yearLength(today: LocalDate): Int = today.lengthOfYear()

    /** Full days after today until the next 1 January. */
    fun daysLeftInYear(today: LocalDate): Int = today.lengthOfYear() - today.dayOfYear

    /** 1..7: position of today inside its week when weeks start on [first]. */
    fun weekdayPosition(today: LocalDate, first: DayOfWeek): Int =
        (today.dayOfWeek.value - first.value + 7) % 7 + 1

    /** The seven dates of the week containing [today]. */
    fun weekDates(today: LocalDate, first: DayOfWeek): List<LocalDate> {
        val start = today.minusDays((weekdayPosition(today, first) - 1).toLong())
        return (0 until 7).map { start.plusDays(it.toLong()) }
    }
}
