package app.trackching

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IouListTest {
    private fun d(m: Int, day: Int) = LocalDate(2026, m, day)
    private val today = d(3, 10)

    private fun row(
        id: Long, kind: IouKind = IouKind.OWE, personId: Long = 1, person: String = "Juan",
        left: Long = 10_000, due: LocalDate? = null,
    ) = IouRow(id, kind, personId, person, "", left, due, isOverdue(due, left, today))

    @Test
    fun overdueStartsTheDayAfterTheDueDate() {
        assertFalse(isOverdue(d(3, 10), 10_000, today))
        assertTrue(isOverdue(d(3, 9), 10_000, today))
    }

    @Test
    fun aPaidOffIouIsNeverOverdue() = assertFalse(isOverdue(d(1, 1), 0, today))

    @Test
    fun noDueDateIsNeverOverdue() = assertFalse(isOverdue(null, 10_000, today))

    @Test
    fun aTabAddsUpOnlyItsOwnKind() {
        val rows = listOf(row(1, left = 10_000), row(2, IouKind.OWED, left = 99_000), row(3, left = 5_000, personId = 2, person = "Maria"))
        assertEquals(15_000, tabOf(rows, IouKind.OWE).total)
    }

    @Test
    fun onePersonIsOneLineWithTheirTotal() {
        val tab = tabOf(listOf(row(1, left = 10_000), row(2, left = 2_500)), IouKind.OWE)
        assertEquals(listOf(PersonLine(1, "Juan", 12_500, overdue = false, count = 2)), tab.people)
    }

    @Test
    fun overduePeopleComeFirstThenTheBiggest() {
        val rows = listOf(
            row(1, personId = 1, person = "Big", left = 90_000),
            row(2, personId = 2, person = "Late", left = 1_000, due = d(3, 1)),
            row(3, personId = 3, person = "Small", left = 2_000),
        )
        assertEquals(listOf("Late", "Big", "Small"), tabOf(rows, IouKind.OWE).people.map { it.person })
    }

    @Test
    fun settledIousLeaveThePeopleListAndTheTotal() {
        val tab = tabOf(listOf(row(1, left = 0), row(2, left = 3_000)), IouKind.OWE)
        assertEquals(3_000, tab.total)
        assertEquals(listOf(1L), tab.settled.map { it.id })
        assertEquals(1, tab.people.single().count)
    }

    @Test
    fun dueSoonIsSoonestFirstWithoutHoldingOrSettled() {
        val rows = listOf(
            row(1, due = d(5, 1)),
            row(2, IouKind.OWED, due = d(4, 1)),
            row(3, due = d(3, 1), left = 0),   // settled
            row(4, due = null),                // no due date
            row(5, IouKind.HOLDING),
        )
        assertEquals(listOf(2L, 1L), dueSoon(rows).map { it.id })
    }

    @Test
    fun aPersonKeepsTheOldestMissedDateAndTheNextOne() {
        val line = tabOf(
            listOf(row(1, due = d(3, 5)), row(2, due = d(2, 28)), row(3, due = d(3, 20)), row(4, due = d(3, 15))),
            IouKind.OWE,
        ).people.single()
        assertEquals(d(2, 28), line.wasDue)
        assertEquals(d(3, 15), line.nextDue)
    }

    @Test
    fun overdueIsWhatTheRowSays() {
        val line = PersonLine(1, "Juan", 10_000, overdue = true, count = 2, wasDue = d(2, 28), nextDue = d(3, 15))
        assertEquals("▲ Overdue · was due Feb 28", personStatus(line, today))
    }

    @Test
    fun otherwiseTheNextPayment() {
        assertEquals("Due Mar 22 · in 12 days", personStatus(PersonLine(1, "Juan", 1, false, 1, nextDue = d(3, 22)), today))
        assertEquals("Due Mar 10 · today", personStatus(PersonLine(1, "Juan", 1, false, 1, nextDue = d(3, 10)), today))
    }

    @Test
    fun noDueDateCountsTheIous() {
        assertEquals("1 IOU", personStatus(PersonLine(1, "Juan", 1, false, 1), today))
        assertEquals("3 IOUs", personStatus(PersonLine(1, "Juan", 1, false, 3), today))
    }

    @Test
    fun iOweAddsCreditAccounts() {
        val rows = listOf(row(1, left = 10_000), row(2, IouKind.OWED, left = 4_000), row(3, IouKind.HOLDING, left = 500))
        val totals = tabTotals(rows, creditOwed = 25_000)
        assertEquals(35_000, totals[IouKind.OWE])
        assertEquals(4_000, totals[IouKind.OWED])
        assertEquals(500, totals[IouKind.HOLDING])
    }

    // P4-17: the person page

    @Test
    fun aPersonsTabsAreOnlyTheKindsTheyHave() {
        val rows = listOf(row(1, left = 10_000), row(2, IouKind.HOLDING, left = 0), row(3, IouKind.OWED, personId = 2, left = 5_000))
        assertEquals(mapOf(IouKind.OWE to 10_000L, IouKind.HOLDING to 0L), personKinds(rows, 1))
    }

    @Test
    fun paidCountsSettledIousToo() {
        val rows = listOf(
            row(1, left = 6_000).copy(paid = 4_000),
            row(2, left = 0).copy(paid = 2_500),
            row(3, IouKind.OWED, left = 9_000),
        )
        val l = personLeft(rows, 1, IouKind.OWE)
        assertEquals(6_000, l.left)
        assertEquals(6_500, l.paid)
        assertEquals(12_500, l.total)
    }

    @Test
    fun overdueSaysHowManyDaysLate() {
        assertEquals("▲ Overdue 3 days · was due Mar 7", iouDueLine(row(1, due = d(3, 7)), today))
        assertEquals("▲ Overdue 1 day · was due Mar 9", iouDueLine(row(1, due = d(3, 9)), today))
    }

    @Test
    fun theOtherDueLines() {
        assertEquals("Due Mar 15 · in 5 days", iouDueLine(row(1, due = d(3, 15)), today))
        assertEquals("Due Mar 10 · today", iouDueLine(row(1, due = d(3, 10)), today))
        assertEquals("No due date", iouDueLine(row(1), today))
        assertEquals("Settled", iouDueLine(row(1, left = 0, due = d(3, 1)), today))
    }

    @Test
    fun boxTitlesFollowTheKind() {
        assertEquals("Left to get", leftBoxTitle(IouKind.OWED))
        assertEquals("What I'm holding", whatBoxTitle(IouKind.HOLDING))
        assertEquals("I owe them", IouKind.OWE.personTab())
    }
}
