package com.lhacenmed.chessreview.games

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    private val today = LocalDate.of(2026, 12, 31) // a Thursday
    private fun read(text: String) = meant(text, today).fold(GameFilter()) { all, one -> all + one.filter }
    private fun day(text: String) = LocalDate.parse(text)

    @Test
    fun aSentenceIsUnderstood() {
        assertEquals(GameFilter(listOf("magnus"), Outcome.WON, Ended.RESIGNED, "blitz", white = false, ratings = 2000..4000, from = day("2025-03-01"), to = day("2025-03-31")),
            read("Won by resignation as black against Magnus 2000+ blitz in March 2025"))
        assertEquals(GameFilter(listOf("sicilian"), Outcome.LOST, Ended.TIME), read("sicilian lost on time"))
    }

    @Test
    fun namesStayNames() {
        assertEquals(listOf("blackmate", "wonder"), read("BlackMate wonder").words) // whole words only
        assertEquals(GameFilter(listOf("White Knight")), read("\"White Knight\""))
        assertEquals(GameFilter(), read("  against  \"\" "))
    }

    @Test
    fun ratingsAreUnderstood() {
        assertEquals(1500..1800, read("1800-1500").ratings)
        assertEquals(100..1200, read("<1200").ratings)
        assertEquals(1900..4000, read(">1900").ratings)
    }

    @Test
    fun daysAreUnderstood() {
        for ((text, days) in mapOf(
            "today" to ("2026-12-31" to "2026-12-31"), "yesterday" to ("2026-12-30" to "2026-12-30"), "this week" to ("2026-12-28" to "2026-12-31"),
            "last week" to ("2026-12-21" to "2026-12-27"), "last month" to ("2026-11-01" to "2026-11-30"), "last 7 days" to ("2026-12-25" to "2026-12-31"),
            "2024" to ("2024-01-01" to "2024-12-31"), "feb 2024" to ("2024-02-01" to "2024-02-29"), "14 march 2025" to ("2025-03-14" to "2025-03-14"),
            "March 14, 2025" to ("2025-03-14" to "2025-03-14"), "2025-03-14" to ("2025-03-14" to "2025-03-14"), "2025-03" to ("2025-03-01" to "2025-03-31"),
        )) assertEquals(text, day(days.first) to day(days.second), read(text).let { it.from to it.to })
        assertEquals(day("2025-06-01") to null, read("since june 2025").let { it.from to it.to })
        assertEquals(null to day("2023-12-31"), read("before 2024").let { it.from to it.to })
        val january = LocalDate.of(2026, 1, 5) // March is still to come: last year's
        assertEquals(day("2025-03-01"), meant("march", january).single().filter.from)
        assertEquals(listOf("31"), read("31 february").words) // there is no such day: only the month is one
    }

    @Test
    fun thePartsAreWhereTheyWereTyped() {
        val text = "hikaru won last month"
        assertEquals(listOf("hikaru", "won", "last month"), meant(text, today).map { text.substring(it.at) })
    }

    @Test
    fun onlyMonthsThatCanHaveThemAreLoaded() {
        val march = read("march 2025")
        assertTrue(march.mayHave("2025/03"))
        assertFalse(march.mayHave("2025/05"))
        assertTrue(GameFilter().mayHave("2010/01"))
    }

    @Test
    fun theConditionHasAValueForEachMark() {
        val all = GameFilter(listOf("a_b", "c"), Outcome.LOST, Ended.MATERIAL, "rapid", true, true, 1000..1200, today, today, true)
        for (filter in listOf(all, GameFilter()) + Outcome.entries.map { GameFilter(outcome = it) }) filter.where("me").let { (where, values) -> assertEquals(where.count { it == '?' }, values.size) }
    }
}
