package app.trackching

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class VsLastMonthTest {

    private fun d(y: Int, m: Int, day: Int) = LocalDate(y, m, day)

    @Test
    fun theSameDaysOfLastMonth() {
        assertEquals(d(2026, 10, 1) to d(2026, 10, 3), sameDaysLastMonth(d(2026, 11, 3)))
        assertEquals(d(2026, 10, 1) to d(2026, 10, 1), sameDaysLastMonth(d(2026, 11, 1)))
    }

    @Test
    fun theThirtyFirstIsCutAtLastMonthsEnd() {
        assertEquals(d(2026, 2, 1) to d(2026, 2, 28), sameDaysLastMonth(d(2026, 3, 31)))
        assertEquals(d(2026, 11, 1) to d(2026, 11, 30), sameDaysLastMonth(d(2026, 12, 31)))
        assertEquals(d(2026, 6, 1) to d(2026, 6, 30), sameDaysLastMonth(d(2026, 7, 31)))
    }

    @Test
    fun februaryInALeapYear() {
        assertEquals(d(2028, 2, 1) to d(2028, 2, 29), sameDaysLastMonth(d(2028, 3, 31)))
        assertEquals(d(2028, 2, 1) to d(2028, 2, 29), sameDaysLastMonth(d(2028, 3, 29)))
        assertEquals(d(2028, 1, 1) to d(2028, 1, 29), sameDaysLastMonth(d(2028, 2, 29)))
    }

    @Test
    fun januaryComparesWithLastYearsDecember() {
        assertEquals(d(2026, 12, 1) to d(2026, 12, 15), sameDaysLastMonth(d(2027, 1, 15)))
    }

    @Test
    fun theRangeIncludesTheWholeLastDay() {
        val zone = TimeZone.of("Asia/Manila")
        val (from, until) = sameDaysLastMonthRange(d(2026, 11, 3), zone)
        assertEquals(d(2026, 10, 1).atStartOfDayIn(zone).toEpochMilliseconds(), from)
        assertEquals(d(2026, 10, 4).atStartOfDayIn(zone).toEpochMilliseconds(), until)
    }

    @Test
    fun labels() {
        assertEquals("Oct 1–3", sameDaysLabel(d(2026, 10, 1) to d(2026, 10, 3)))
        assertEquals("Oct 1", sameDaysLabel(d(2026, 10, 1) to d(2026, 10, 1)))
        assertEquals("October 1 to 3", spokenSameDays(d(2026, 10, 1) to d(2026, 10, 3)))
    }

    private val oct = d(2026, 10, 1) to d(2026, 10, 3)

    @Test
    fun nothingLastMonthMeansNoLine() {
        assertNull(vsLastMonth(500_00, 0, AmountKind.Expense, oct))
    }

    @Test
    fun spendingLessIsGood() {
        val vs = vsLastMonth(1_000_00, 3_896_00, AmountKind.Expense, oct)!!
        assertEquals(2_896_00, vs.difference)
        assertEquals(Change.Less, vs.change)
        assertTrue(vs.good)
        assertEquals("₱ 2,896.00 less vs Oct 1–3", vsText(vs, chip = false, hidden = false))
        assertEquals("▼ ₱ 2,896.00 vs Oct", vsText(vs, chip = true, hidden = false))
        assertEquals("2,896 pesos less than October 1 to 3", spokenVs(vs, hidden = false))
    }

    @Test
    fun spendingMoreIsBad() {
        val vs = vsLastMonth(1_420_00, 1_000_00, AmountKind.Expense, oct)!!
        assertEquals(Change.More, vs.change)
        assertFalse(vs.good)
        assertEquals("▲ ₱ 420.00 vs Oct", vsText(vs, chip = true, hidden = false))
    }

    @Test
    fun earningMoreIsGoodAndLessIsBad() {
        assertTrue(vsLastMonth(2_000_00, 1_000_00, AmountKind.Income, oct)!!.good)
        assertFalse(vsLastMonth(500_00, 1_000_00, AmountKind.Income, oct)!!.good)
    }

    @Test
    fun theSameAmount() {
        val vs = vsLastMonth(1_000_00, 1_000_00, AmountKind.Expense, oct)!!
        assertEquals(Change.Same, vs.change)
        assertFalse(vs.good)
        assertEquals("Same as Oct 1–3", vsText(vs, chip = false, hidden = false))
        assertEquals("Same as Oct", vsText(vs, chip = true, hidden = false))
    }

    @Test
    fun hiddenAmountsAreMasked() {
        val vs = vsLastMonth(1_000_00, 3_896_00, AmountKind.Expense, oct)!!
        assertEquals("₱ •••• less vs Oct 1–3", vsText(vs, chip = false, hidden = true))
        assertEquals("Amount hidden, less than October 1 to 3", spokenVs(vs, hidden = true))
    }
}
