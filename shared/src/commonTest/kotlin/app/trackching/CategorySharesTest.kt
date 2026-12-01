package app.trackching

import app.trackching.db.MonthTotals
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate

class CategorySharesTest {

    private fun cat(id: Long, name: String, total: Long, parent: Long? = null) =
        MonthTotals(id, name, 0xFF1663FF, "•", parent, total)

    @Test
    fun noneYetIsADash() {
        assertEquals("—", shareLabel(0, 500_00))
        assertEquals("—", shareLabel(0, 0)) // nothing logged at all
    }

    @Test
    fun underOnePercentSaysSo() {
        assertEquals("<1%", shareLabel(1, 1_000))
        assertEquals("<1%", shareLabel(9, 1_000))
        assertEquals("1%", shareLabel(10, 1_000))
    }

    @Test
    fun otherSharesRound() {
        assertEquals("33%", shareLabel(1, 3))
        assertEquals("67%", shareLabel(2, 3))
        assertEquals("50%", shareLabel(500, 1_000))
        assertEquals("100%", shareLabel(1_000, 1_000))
    }

    @Test
    fun halfRoundsUp() {
        assertEquals("3%", shareLabel(25, 1_000)) // 2.5%
    }

    @Test
    fun barStaysBetweenEmptyAndFull() {
        assertEquals(0f, shareFraction(0, 100))
        assertEquals(0f, shareFraction(-5, 100))
        assertEquals(0.25f, shareFraction(25, 100))
        assertEquals(1f, shareFraction(150, 100))
    }

    @Test
    fun allTotalAddsMainsWithTheirSubs() {
        val groups = groupCategories(listOf(
            cat(1, "Food", 100_00),
            cat(2, "Groceries", 300_00, parent = 1),
            cat(3, "Bills", 600_00),
            cat(4, "Refunds", -50_00),
        ))
        assertEquals(1_000_00L, allTotal(groups))
        assertEquals("40%", shareLabel(groups[0].total, allTotal(groups)))
        assertEquals("30%", shareLabel(groups[0].subs[0].total, allTotal(groups)))
    }

    @Test
    fun sinceSaysTheMonthThisYear() =
        assertEquals("JUNE", sinceLabel(LocalDate(2026, 6, 14), LocalDate(2026, 12, 1)))

    @Test
    fun sinceAddsTheYearForAnEarlierYear() =
        assertEquals("NOVEMBER 2025", sinceLabel(LocalDate(2025, 11, 3), LocalDate(2026, 12, 1)))
}
