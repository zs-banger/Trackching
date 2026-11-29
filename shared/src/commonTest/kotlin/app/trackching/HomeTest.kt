package app.trackching

import app.trackching.db.Balances
import app.trackching.db.History
import app.trackching.db.MonthTotals
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomeTest {

    @Test
    fun totalAddsEveryAccountIncludingNegatives() {
        val accounts = listOf(
            Balances(1, "Cash", 0, 100_000, "CASH"),
            Balances(2, "GCash", 0, 50_000, "CASH"),
            Balances(3, "BPI", 0, -20_000, "CASH"),
        )
        assertEquals(130_000L, totalBalance(accounts))
    }

    private fun group(id: Long, name: String, total: Long) =
        CategoryGroup(MonthTotals(id, name, 0, "🏷️", null, total), emptyList(), total)

    @Test
    fun topCategoriesAreTheBiggestThree() {
        val groups = listOf(
            group(1, "Food", 50_000), group(2, "Transport", 10_000), group(3, "Bills", 80_000),
            group(4, "Health", 30_000), group(5, "Fun", 0),
        )
        assertEquals(listOf("Bills", "Food", "Health"), topCategories(groups).map { it.main.name })
    }

    @Test
    fun unusedCategoriesNeverShowAsTop() {
        assertTrue(topCategories(listOf(group(1, "Food", 0))).isEmpty())
    }

    private val hour = 60L * 60 * 1000
    private fun row(id: Long, at: Long) = History(id, "EXPENSE", 100, at, "Meals", "Cash", null, 1, null, null, null, "", 0, null)

    @Test
    fun todayOnlyKeepsToday() {
        val day2 = 24 * hour
        val rows = listOf(row(3, day2 + 5 * hour), row(2, day2 + hour), row(1, hour))
        val today = LocalDate(1970, 1, 2)
        assertEquals(listOf(3L, 2L), todayRows(rows, today, TimeZone.UTC).map { it.id })
    }

    @Test
    fun nothingTodayIsEmpty() {
        assertTrue(todayRows(listOf(row(1, hour)), LocalDate(1970, 1, 5), TimeZone.UTC).isEmpty())
    }

    // P4-5: WHAT'S UP! lines

    private fun event(start: LocalDate, end: LocalDate?, repeat: EventRepeat? = null, occasional: Boolean = false) =
        EventRow(1, "E", start, end, 0, repeat, occasional)

    private val nov4 = LocalDate(2026, 11, 4) // a Wednesday

    @Test
    fun eventTypesFollowTheirRepeat() {
        assertEquals(EventType.Dailies, eventType(event(nov4, null, EventRepeat(1, RepeatUnit.DAY))))
        assertEquals(EventType.Repeating, eventType(event(nov4, null, EventRepeat(2, RepeatUnit.DAY))))
        assertEquals(EventType.Repeating, eventType(event(nov4, null, EventRepeat(1, RepeatUnit.WEEK))))
        assertEquals(EventType.Occasional, eventType(event(nov4, nov4, occasional = true)))
        assertEquals(EventType.OneTime, eventType(event(nov4, null)))
        assertEquals("One-time", EventType.OneTime.label)
    }

    @Test
    fun aOneTimeEventEndsOnItsEndDate() {
        val end = LocalDate(2026, 11, 6)
        assertEquals(end, endsOn(event(LocalDate(2026, 11, 1), end), nov4, DayOfWeek.MONDAY))
        assertNull(endsOn(event(LocalDate(2026, 11, 1), null), nov4, DayOfWeek.MONDAY))
    }

    @Test
    fun aRepeatingEventEndsWithItsCurrentPeriod() {
        val weekly = event(LocalDate(2026, 10, 1), null, EventRepeat(1, RepeatUnit.WEEK))
        assertEquals(LocalDate(2026, 11, 8), endsOn(weekly, nov4, DayOfWeek.MONDAY)) // Mon 2 – Sun 8
        assertEquals(LocalDate(2026, 11, 7), endsOn(weekly, nov4, DayOfWeek.SUNDAY)) // Sun 1 – Sat 7
        val daily = event(LocalDate(2026, 10, 1), null, EventRepeat(1, RepeatUnit.DAY))
        assertEquals(nov4, endsOn(daily, nov4, DayOfWeek.MONDAY))
    }

    @Test
    fun aPeriodNeverEndsAfterTheEventDoes() {
        val monthly = event(LocalDate(2026, 10, 1), LocalDate(2026, 11, 10), EventRepeat(1, RepeatUnit.MONTH))
        assertEquals(LocalDate(2026, 11, 10), endsOn(monthly, nov4, DayOfWeek.MONDAY))
    }

    @Test
    fun endsLabels() {
        assertEquals("Ends Fri, 11/06", endsLabel(LocalDate(2026, 11, 6), nov4))
        assertEquals("Ends today", endsLabel(nov4, nov4))
        assertEquals("No end date", endsLabel(null, nov4))
        assertEquals("NOV", monthStamp(nov4))
    }
}
