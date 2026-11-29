package app.trackching

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EventGroupsTest {

    private val nov3 = LocalDate(2026, 11, 3)

    private fun event(id: Long, repeat: EventRepeat? = null, occasional: Boolean = false, end: LocalDate? = null) =
        EventRow(id, "E$id", LocalDate(2026, 10, 1), end, 0, repeat, occasional)

    @Test
    fun tabsSayFinishedWithTheirCount() {
        assertEquals("ACTIVE 3", tabLabel(EventStatus.Active, 3))
        assertEquals("FINISHED 4", tabLabel(EventStatus.Past, 4))
    }

    @Test
    fun boxesComeInTheDesignsOrderAndEmptyOnesAreHidden() {
        val events = listOf(event(1), event(2, EventRepeat(1, RepeatUnit.MONTH)), event(3, EventRepeat(1, RepeatUnit.DAY)))
        assertEquals(
            listOf(EventType.Dailies, EventType.Repeating, EventType.OneTime),
            byType(events).map { it.first },
        )
    }

    @Test
    fun activeKeepsAnEmptyOccasionalBox() {
        val boxes = byType(listOf(event(1)), keepOccasional = true)
        assertEquals(listOf(EventType.Occasional, EventType.OneTime), boxes.map { it.first })
        assertEquals(emptyList(), boxes.first().second)
    }

    @Test
    fun daysLeft() {
        assertEquals("28 days left", daysLeftLabel(LocalDate(2026, 12, 1), nov3))
        assertEquals("1 day left", daysLeftLabel(LocalDate(2026, 11, 4), nov3))
        assertEquals("Ends today", daysLeftLabel(nov3, nov3))
        assertNull(daysLeftLabel(null, nov3))
    }

    @Test
    fun aRepeatingRowShowsItsCurrentPeriod() {
        val monthly = event(1, EventRepeat(1, RepeatUnit.MONTH))
        assertEquals("Every month · Nov 1–30", eventDatesLabel(monthly, nov3, DayOfWeek.MONDAY))
    }

    @Test
    fun aOneTimeRowShowsItsDates() =
        assertEquals("Since Oct 1, 2026", eventDatesLabel(event(1), nov3, DayOfWeek.MONDAY))
}
