package app.trackching

import kotlin.test.Test
import kotlin.test.assertEquals

class CreditPageTest {

    @Test
    fun leftCountsInterestStillToCome() {
        val l = leftToPay(owedNow = 9_000_00, waitingInterest = 450_00, payments = listOf(1_000_00, 500_00))
        assertEquals(9_450_00, l.left)
        assertEquals(1_500_00, l.paid)
        assertEquals(10_950_00, l.total)
    }

    @Test
    fun theBarIsThePaidShare() {
        assertEquals(0.25f, leftToPay(300, 0, listOf(100)).paidShare)
        assertEquals(1f, leftToPay(0, 0, listOf(100)).paidShare)
        assertEquals(0f, leftToPay(0, 0, emptyList()).paidShare) // nothing yet
    }

    @Test
    fun overpaidIsNothingLeft() {
        assertEquals(0, leftToPay(-200, 0, listOf(1_000)).left)
    }

    @Test
    fun termsLineAddsTheMinimum() {
        assertEquals("Due Nov 15 · in 12 days · Minimum ₱ 850.00", creditTermsLine("Due Nov 15 · in 12 days", "₱ 850.00"))
        assertEquals("No due day set", creditTermsLine("No due day set", null))
    }

    @Test
    fun dueDayIsBlankOrOneToThirtyOne() {
        assertEquals(null, typedDueDay(" "))
        assertEquals(15, typedDueDay("15"))
        assertEquals(-1, typedDueDay("32"))
        assertEquals(-1, typedDueDay("0"))
    }

    @Test
    fun minimumIsBlankOrANumber() {
        assertEquals(null, typedMinimum(""))
        assertEquals(850_00, typedMinimum("850"))
        assertEquals(-1, typedMinimum("abc"))
    }
}
