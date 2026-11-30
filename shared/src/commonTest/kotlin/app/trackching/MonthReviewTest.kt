package app.trackching

import app.trackching.db.History
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MonthReviewTest {

    private val zone = TimeZone.of("Asia/Manila")
    private fun at(m: Int, d: Int, h: Int = 12) = LocalDateTime(2026, m, d, h, 0).toInstant(zone).toEpochMilliseconds()
    private fun row(
        id: Long,
        kind: String,
        centavos: Long,
        at: Long,
        category: String? = null,
        main: String? = null,
        note: String = "",
    ) = History(id, kind, centavos, at, category, "BPI", null, 1, null, main, null, note, 0, null)

    private val oct = LocalDate(2026, 10, 15)

    private val rows = listOf(
        row(1, "INCOME", 30_000_00, at(10, 1), "Salary"),
        row(2, "EXPENSE", 5_000_00, at(10, 3), "Groceries", main = "Food"),
        row(3, "EXPENSE", 2_000_00, at(10, 3), "Dining", main = "Food"),
        row(4, "EXPENSE", 8_000_00, at(10, 5), "Rent"),
        row(5, "EXPENSE", 1_000_00, at(10, 3), "Grab", main = "Transport"),
        row(6, "TRANSFER", 9_000_00, at(10, 3)),
        row(7, "INCOME", 32_10, at(10, 31, 23), "Savings", main = "Interest"),
        row(8, "EXPENSE", 450_00, at(10, 20), "Interest", main = "Fees & Charges"),
        row(9, "EXPENSE", 99_999_00, at(11, 1, 0)), // November, just after midnight
        row(10, "EXPENSE", 10_000_00, at(9, 30, 23)), // September
        row(11, "INCOME", 20_000_00, at(9, 15)),
    )

    @Test
    fun theMonthsFlowLeavesOutOtherMonthsAndTransfers() {
        val r = monthReview(rows, oct, zone)
        assertEquals(LocalDate(2026, 10, 1), r.month)
        assertEquals(30_032_10, r.flow.income)
        assertEquals(16_450_00, r.flow.expenses)
        assertEquals(7, r.flow.count)
        assertEquals(1, r.flow.others)
        assertFalse(r.empty)
    }

    @Test
    fun theChangeIsAgainstTheWholeMonthBefore() {
        val r = monthReview(rows, oct, zone)
        assertEquals(10_000_00, r.before.expenses)
        val spent = vsMonthBefore(r, AmountKind.Expense)!!
        assertEquals(Change.More, spent.change)
        assertEquals(6_450_00, spent.difference)
        assertEquals("▲ ₱ 6,450.00 vs Sep", vsText(spent, chip = true, hidden = false))
        assertEquals(LocalDate(2026, 9, 30), spent.days.second)
        assertTrue(vsMonthBefore(r, AmountKind.Income)!!.good)
    }

    @Test
    fun theTopCategoriesAreMainsWithTheirShare() {
        val top = monthReview(rows, oct, zone).top
        assertEquals(listOf("Rent", "Food", "Transport", "Fees & Charges"), top.map { it.name })
        assertEquals(7_000_00, top[1].centavos) // Groceries and Dining together
        assertEquals("49%", top[0].share) // 8,000 of 16,450
    }

    @Test
    fun onlyTheTopFiveShow() {
        val many = (1..7).map { row(it.toLong(), "EXPENSE", it * 100_00L, at(10, 2), "Cat $it") }
        val top = monthReview(many, oct, zone).top
        assertEquals(5, top.size)
        assertEquals("Cat 7", top.first().name)
        assertEquals("Cat 3", top.last().name)
    }

    @Test
    fun theBiggestExpenseAndTheBusiestDay() {
        val r = monthReview(rows, oct, zone)
        assertEquals(4L, r.biggest!!.id)
        assertEquals("Rent · Oct 5", biggestLabel(r.biggest!!, zone))
        assertEquals(BusiestDay(LocalDate(2026, 10, 3), 3), r.busiest) // the transfer doesn't count
        assertEquals("Oct 3 · 3 transactions", busiestLabel(r.busiest!!))
    }

    @Test
    fun interestComesFromTheInterestCategories() {
        val r = monthReview(rows, oct, zone, interestEarnedIds = setOf(7), interestPaidIds = setOf(8, 9))
        assertEquals(32_10, r.interestEarned)
        assertEquals(450_00, r.interestPaid) // 9 is in November
        assertEquals(0, monthReview(rows, oct, zone).interestEarned)
    }

    @Test
    fun anEmptyMonth() {
        val r = monthReview(rows, LocalDate(2026, 8, 1), zone)
        assertTrue(r.empty)
        assertNull(r.biggest)
        assertNull(r.busiest)
        assertTrue(r.top.isEmpty())
    }

    @Test
    fun aMonthWithOnlyTransfersIsEmpty() {
        assertTrue(monthReview(listOf(row(1, "TRANSFER", 100_00, at(10, 2))), oct, zone).empty)
    }

    @Test
    fun aBiggestExpenseWithoutACategoryUsesItsNote() {
        assertEquals("Haircut · Oct 2", biggestLabel(row(1, "EXPENSE", 100_00, at(10, 2), note = "Haircut"), zone))
        assertEquals("No category · Oct 2", biggestLabel(row(1, "EXPENSE", 100_00, at(10, 2)), zone))
    }

    @Test
    fun monthsBetween() {
        assertEquals(0, monthsBetween(LocalDate(2026, 11, 5), LocalDate(2026, 11, 30)))
        assertEquals(1, monthsBetween(LocalDate(2026, 10, 31), LocalDate(2026, 11, 1)))
        assertEquals(13, monthsBetween(LocalDate(2025, 10, 1), LocalDate(2026, 11, 1)))
        assertEquals(0, monthsBetween(LocalDate(2027, 1, 1), LocalDate(2026, 11, 1)))
    }

    @Test
    fun titleAndBucket() {
        assertEquals("October 2026", monthTitle(LocalDate(2026, 10, 1)))
        val b = monthBucket(LocalDate(2026, 10, 1), zone, running = false)
        assertEquals("Oct", b.label)
        assertEquals(at(10, 1, 0), b.from)
        assertEquals(at(11, 1, 0), b.until)
    }

    // IOUs
    private fun iou(id: Long, kind: IouKind, centavos: Long, opened: LocalDate, interest: Interest = Interest.None) =
        ReviewIou(id, kind, IouTerms(centavos, interest, opened, null))

    private val ious = listOf(
        iou(1, IouKind.OWED, 5_000_00, LocalDate(2026, 10, 2)), // lent in October
        iou(2, IouKind.OWE, 2_000_00, LocalDate(2026, 10, 31)), // borrowed on the last day
        iou(3, IouKind.OWED, 1_000_00, LocalDate(2026, 9, 1), Interest.Flat(100_00)), // lent before
        iou(4, IouKind.OWE, 3_000_00, LocalDate(2026, 11, 1)), // November
    )
    private val payments = listOf(
        ReviewPayment(1, at(10, 10), Paid(1_000_00, 0)),
        ReviewPayment(3, at(10, 15), Paid(500_00, 100_00)),
        ReviewPayment(1, at(11, 2), Paid(4_000_00, 0)), // November
        ReviewPayment(2, at(10, 31, 23), Paid(500_00, 0)),
    )

    @Test
    fun lentBorrowedAndPaidBackThatMonth() {
        val m = iouMonth(ious, payments, oct, zone)
        assertEquals(5_000_00, m.lent)
        assertEquals(2_000_00, m.borrowed)
        assertEquals(1_600_00, m.paidToMe) // interest included
        assertEquals(500_00, m.paidByMe)
    }

    @Test
    fun whatWasStillOwedAtMonthEnd() {
        val m = iouMonth(ious, payments, oct, zone)
        assertEquals(4_000_00 + 500_00, m.owedToMe) // 5,000 − 1,000, and 1,100 − 600
        assertEquals(1_500_00, m.iOwe) // November's IOU doesn't count yet
        assertFalse(m.empty)
    }

    @Test
    fun aMonthBeforeAnyIouIsEmpty() {
        assertTrue(iouMonth(ious, payments, LocalDate(2026, 8, 1), zone).empty)
    }
}
