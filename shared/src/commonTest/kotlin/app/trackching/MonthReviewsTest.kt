package app.trackching

import app.trackching.db.History
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** P7-8 to P7-11: the numbers behind each tab's Month in review. */
class MonthReviewsTest {

    private val zone = TimeZone.of("Asia/Manila")
    private fun at(m: Int, d: Int, h: Int = 12) = LocalDateTime(2026, m, d, h, 0).toInstant(zone).toEpochMilliseconds()
    private val nov = LocalDate(2026, 11, 1)
    private val today = LocalDate(2026, 11, 3)

    // ---------- Shared ----------

    @Test
    fun thisMonthIsComparedWithTheSameDaysOfLastMonth() {
        val cmp = comparisonFor(nov, today, zone)
        assertEquals(LocalDate(2026, 10, 1) to LocalDate(2026, 10, 3), cmp.days)
        assertEquals(sameDaysLastMonthRange(today, zone), cmp.millis)
    }

    @Test
    fun anEarlierMonthIsComparedWithTheWholeMonthBefore() {
        val cmp = comparisonFor(LocalDate(2026, 10, 1), today, zone)
        assertEquals(LocalDate(2026, 9, 1) to LocalDate(2026, 9, 30), cmp.days)
        assertEquals(monthMillis(LocalDate(2026, 9, 1), zone), cmp.millis)
    }

    @Test
    fun dayOfMonthLabelOnlyForThisMonth() {
        assertEquals("Day 3 of 30", dayOfMonthLabel(nov, today))
        assertNull(dayOfMonthLabel(LocalDate(2026, 10, 1), today))
    }

    @Test
    fun savingsChangeNeedsBothMonths() {
        assertEquals(18, savingsChange(40, 22))
        assertEquals(-5, savingsChange(10, 15))
        assertNull(savingsChange(null, 15))
        assertNull(savingsChange(10, null))
    }

    // ---------- Transactions (P7-8) ----------

    private fun row(id: Long, kind: String, centavos: Long, at: Long) =
        History(id, kind, centavos, at, null, "BPI", null, 1, null, null, null, "", 0, null)

    @Test
    fun topExpensesAreBiggestFirstAndOnlyExpenses() {
        val rows = listOf(
            row(1, "EXPENSE", 100_00, at(11, 2)),
            row(2, "INCOME", 9_000_00, at(11, 1)),
            row(3, "EXPENSE", 500_00, at(11, 3)),
            row(4, "EXPENSE", 100_00, at(11, 1)), // same as 1, but earlier
            row(5, "TRANSFER", 7_000_00, at(11, 1)),
        )
        assertEquals(listOf(3L, 4L, 1L), topExpenses(rows).map { it.id })
        assertEquals(listOf(3L), topExpenses(rows, count = 1).map { it.id })
    }

    // ---------- Events (P7-9) ----------

    private val events = mapOf(
        1L to ("Baguio trip" to EventType.OneTime),
        2L to ("Lunch" to EventType.Dailies),
        3L to ("Gym" to EventType.Repeating),
        4L to ("Birthday" to EventType.Occasional),
    )
    private val range = monthMillis(nov, zone)

    @Test
    fun dailiesCountAsEverydaySpending() {
        val moves = listOf(
            EventMove(1, "EXPENSE", at(11, 2), 3_000_00),
            EventMove(2, "EXPENSE", at(11, 2), 200_00), // dailies
            EventMove(3, "EXPENSE", at(11, 1), 1_000_00),
            EventMove(1, "INCOME", at(11, 2), 500_00),
        )
        val m = eventsMonth(moves, events, allSpent = 5_000_00, range = range)
        assertEquals(4_000_00, m.spent)
        assertEquals(500_00, m.earned)
        assertEquals(1_000_00, m.everyday) // the 200 on dailies plus 800 with no event
        assertEquals(5_000_00, m.allSpent)
    }

    @Test
    fun onlyTheMonthsMovesCount() {
        val moves = listOf(
            EventMove(1, "EXPENSE", at(10, 31, 23), 9_000_00), // October
            EventMove(1, "EXPENSE", at(11, 5), 100_00),
        )
        assertEquals(100_00, eventsMonth(moves, events, 100_00, range).spent)
    }

    @Test
    fun topEventsAreBiggestFirstWithTheirShare() {
        val moves = listOf(
            EventMove(3, "EXPENSE", at(11, 1), 1_000_00),
            EventMove(1, "EXPENSE", at(11, 2), 2_000_00),
            EventMove(1, "EXPENSE", at(11, 3), 1_000_00),
            EventMove(4, "EXPENSE", at(11, 3), 1_000_00),
        )
        val top = eventsMonth(moves, events, allSpent = 10_000_00, range = range).top
        assertEquals(listOf("Baguio trip", "Birthday", "Gym"), top.map { it.name }) // a tie goes by name
        assertEquals(3_000_00, top[0].spent)
        assertEquals(shareLabel(3_000_00, 10_000_00), top[0].share)
        assertEquals(EventType.OneTime, top[0].type)
    }

    @Test
    fun noEventsMeansEverythingIsEveryday() {
        val m = eventsMonth(emptyList(), events, allSpent = 700_00, range = range)
        assertEquals(0, m.spent)
        assertEquals(700_00, m.everyday)
        assertEquals(emptyList(), m.top)
    }

    // ---------- IOUs (P7-11) ----------

    @Test
    fun labelsSayWhoPaidWhom() {
        assertEquals("Paid Ana back", paymentLabel(IouKind.OWE, "Ana"))
        assertEquals("Ben paid you back", paymentLabel(IouKind.OWED, "Ben"))
        assertEquals("Lent to Ben · Pizza share", newIouLabel(IouKind.OWED, "Ben", "Pizza share"))
        assertEquals("Borrowed from Ana", newIouLabel(IouKind.OWE, "Ana", " "))
    }

    private fun iou(id: Long, kind: IouKind, opened: LocalDate) =
        ReviewIou(id, kind, IouTerms(1_000_00, Interest.None, opened, null), person = "P$id")

    @Test
    fun iousMonthListsTheMonthsPaymentsAndNewIous() {
        val ious = listOf(
            iou(1, IouKind.OWE, LocalDate(2026, 9, 1)),
            iou(2, IouKind.OWED, LocalDate(2026, 11, 2)),
            iou(3, IouKind.OWED, LocalDate(2026, 11, 20)),
            iou(4, IouKind.OWE, LocalDate(2026, 10, 31)),
        )
        val payments = listOf(
            ReviewPayment(1, at(11, 1), Paid(300_00, 20_00)),
            ReviewPayment(2, at(11, 10), Paid(100_00, 0)),
            ReviewPayment(1, at(10, 31, 23), Paid(50_00, 0)), // October
        )
        val m = iousMonth(ious, payments, nov, zone)
        assertEquals(listOf(2L, 1L), m.payments.map { it.iou.id }) // newest first
        assertEquals(320_00, m.payments[1].centavos) // interest included
        assertEquals(listOf(3L, 2L), m.started.map { it.id })
    }
}
