package app.trackching

import app.trackching.db.History
import app.trackching.db.MonthTotals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CategoryDetailTest {

    private fun total(id: Long, name: String, parent: Long?, total: Long, color: Long = 0xFF000000) =
        MonthTotals(id, name, color, "🏷️", parent, total)

    private val rows = listOf(
        total(1, "Food", null, 500_00),
        total(2, "Groceries", 1, 3_000_00, 0xFF111111),
        total(3, "Dining", 1, 1_200_00, 0xFF222222),
        total(4, "Snacks", 1, 0),
        total(5, "Transport", null, 900_00),
    )

    @Test
    fun subsLargestFirstWithMoneyOnTheMainItself() {
        val shares = subShares(rows, 1)
        assertEquals(listOf("Groceries", "Dining", "Food (directly)"), shares.map { it.name })
        assertEquals(listOf(2L, 3L, 1L), shares.map { it.id })
        assertEquals(0xFF111111, shares.first().color)
    }

    @Test
    fun aMainWithoutSubsIsOneRow() {
        assertEquals(listOf(SubShare(5, "Transport", 900_00, 0xFF000000)), subShares(rows, 5))
    }

    @Test
    fun theTotalIsTheMainAndItsSubs() {
        assertEquals(4_700_00, categoryTotal(rows, 1))
        assertEquals(0, categoryTotal(rows, 99))
        assertTrue(subShares(rows, 99).isEmpty())
    }

    private val zone = TimeZone.of("Asia/Manila")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = LocalDateTime(y, m, d, h, 0).toInstant(zone).toEpochMilliseconds()
    private fun row(id: Long, centavos: Long, at: Long) =
        History(id, "EXPENSE", centavos, at, "Groceries", "BPI", null, 1, null, "Food", null, "", 0, null)

    private val history = listOf(
        row(1, 1_000_00, at(2026, 11, 2)),
        row(2, 2_000_00, at(2026, 10, 31, 23)),
        row(3, 500_00, at(2026, 10, 1)),
        row(4, 4_000_00, at(2026, 6, 15)),
        row(5, 9_000_00, at(2026, 5, 31)), // 7 months back: not on the chart
    )

    @Test
    fun theLastSixMonthsOldestFirst() {
        val bars = monthlyTrend(history, LocalDate(2026, 11, 30), zone)
        assertEquals(listOf("Jun", "Jul", "Aug", "Sep", "Oct", "Nov"), bars.map { it.label })
        assertEquals(listOf(4_000_00L, 0, 0, 0, 2_500_00, 1_000_00), bars.map { it.centavos })
        assertEquals(listOf(false, false, false, false, false, true), bars.map { it.running })
    }

    @Test
    fun theAverageLeavesOutThisMonth() {
        val bars = monthlyTrend(history, LocalDate(2026, 11, 30), zone)
        assertEquals(1_300_00, trendAverage(bars)) // (4,000 + 2,500) ÷ 5
        assertNull(trendAverage(bars.filter { it.running }))
    }

    @Test
    fun theAverageRoundsToTheCentavo() {
        val bars = listOf(
            TrendBar(LocalDate(2026, 9, 1), "Sep", 100, false),
            TrendBar(LocalDate(2026, 10, 1), "Oct", 0, false),
            TrendBar(LocalDate(2026, 11, 1), "Nov", 0, false),
        )
        assertEquals(33, trendAverage(bars))
    }

    @Test
    fun theYearRollsOver() {
        assertEquals(listOf("Aug", "Sep", "Oct", "Nov", "Dec", "Jan"), monthlyTrend(emptyList(), LocalDate(2027, 1, 5), zone).map { it.label })
    }

    @Test
    fun talkBackReadsEachBar() {
        val bars = monthlyTrend(history, LocalDate(2026, 11, 30), zone)
        assertEquals("October, 2,500 pesos", spokenBar(bars[4], hidden = false))
        assertEquals("November so far, 1,000 pesos", spokenBar(bars[5], hidden = false))
        assertEquals("October, Amount hidden", spokenBar(bars[4], hidden = true))
    }

    @Test
    fun words() {
        assertEquals("Spent", spentWord("EXPENSE"))
        assertEquals("Earned", spentWord("INCOME"))
    }
}
