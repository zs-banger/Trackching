package app.trackching

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
    fun boxesComeInTheDesignsOrderAndEmptyOnesStay() {
        val events = listOf(event(1), event(2, EventRepeat(1, RepeatUnit.MONTH)), event(3, EventRepeat(1, RepeatUnit.DAY)))
        val boxes = byType(events)
        assertEquals(
            listOf(EventType.Dailies, EventType.Repeating, EventType.Occasional, EventType.OneTime),
            boxes.map { it.first },
        )
        assertEquals(emptyList(), boxes[2].second) // no occasional events, but the box is there
        assertEquals(listOf(1L), boxes[3].second.map { it.id })
    }

    @Test
    fun noEventsStillMakesFourEmptyBoxes() {
        val boxes = byType(emptyList())
        assertEquals(EventType.entries, boxes.map { it.first })
        assertTrue(boxes.all { it.second.isEmpty() })
    }

    @Test
    fun emptyLinesFollowTheTab() {
        assertEquals(
            "No occasional event is on today. Use one for something you do now and then, like a date day, and give it new dates each time.",
            emptyLine(EventType.Occasional, EventStatus.Active),
        )
        assertEquals("No dailies coming up.", emptyLine(EventType.Dailies, EventStatus.Upcoming))
        assertEquals("No one-time events finished yet.", emptyLine(EventType.OneTime, EventStatus.Past))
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

    // P4-13: the event screen's banner

    @Test
    fun bannerTags() {
        assertEquals("Ends today", bannerTag(Shown(nov3, nov3), nov3))
        assertEquals("Ends Fri, 11/06", bannerTag(Shown(LocalDate(2026, 11, 1), LocalDate(2026, 11, 6)), nov3))
        assertEquals("Starts Tue, 12/01", bannerTag(Shown(LocalDate(2026, 12, 1), null), nov3))
        assertEquals("Ended Sat, 10/31", bannerTag(Shown(LocalDate(2026, 10, 1), LocalDate(2026, 10, 31)), nov3))
        assertNull(bannerTag(Shown(LocalDate(2026, 10, 1), null), nov3))
    }

    @Test
    fun stampAndPeriodNames() {
        assertEquals("NOV 3", stampDate(nov3))
        assertEquals("Today", periodName(EventPeriod(nov3, nov3), nov3))
        assertEquals("Nov 2", periodName(EventPeriod(LocalDate(2026, 11, 2), LocalDate(2026, 11, 2)), nov3))
        assertEquals("Nov 2–8", periodName(EventPeriod(LocalDate(2026, 11, 2), LocalDate(2026, 11, 8)), nov3))
    }
}
