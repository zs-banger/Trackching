package app.trackching

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MonthReviewTest {

    private val zone = TimeZone.of("Asia/Manila")
    private fun at(m: Int, d: Int, h: Int = 12) = LocalDateTime(2026, m, d, h, 0).toInstant(zone).toEpochMilliseconds()
    private val oct = LocalDate(2026, 10, 15)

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
