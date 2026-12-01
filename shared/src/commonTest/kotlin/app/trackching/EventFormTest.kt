package app.trackching

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EventFormTest {
    private val nov9 = LocalDate(2026, 11, 9)

    @Test
    fun needsAName() {
        val form = EventForm(nov9)
        assertFalse(form.canSave)
        form.name = "  "
        assertFalse(form.canSave)
        form.name = "Baguio trip"
        assertTrue(form.canSave)
    }

    @Test
    fun startsTodayWithNoEnd() {
        val form = EventForm(nov9)
        assertEquals(nov9, form.start)
        assertNull(form.end)
    }

    @Test
    fun endBeforeStartIsBlocked() {
        val form = EventForm(nov9).apply { name = "Trip"; end = LocalDate(2026, 11, 8) }
        assertNotNull(form.error)
        assertFalse(form.canSave)
    }

    @Test
    fun sameDayIsFine() {
        val form = EventForm(nov9).apply { name = "Party"; end = nov9 }
        assertNull(form.error)
        assertTrue(form.canSave)
    }

    // P7-13: the kind comes first

    @Test
    fun newEventStartsWithNoKind() = assertNull(EventForm(nov9).kind)

    @Test
    fun repeatingStartsAtEveryWeek() {
        val form = EventForm(nov9).apply { choose(EventKind.Repeating) }
        assertEquals(EventRepeat(1, RepeatUnit.WEEK), form.repeat)
        assertFalse(form.occasional)
        assertFalse(form.isDaily)
    }

    @Test
    fun everyOneDayIsADaily() {
        val form = EventForm(nov9).apply { choose(EventKind.Repeating); repeatUnit = RepeatUnit.DAY }
        assertTrue(form.isDaily)
        form.stepEvery(1)
        assertFalse(form.isDaily)
    }

    @Test
    fun goingBackKeepsWhatWasTyped() {
        val form = EventForm(nov9).apply {
            choose(EventKind.Repeating)
            name = "House bills"
            repeatUnit = RepeatUnit.MONTH
            kind = null // ‹ Kind
            choose(EventKind.OneTime)
        }
        assertEquals("House bills", form.name)
        assertNull(form.repeat) // a one-time event doesn't repeat
        form.choose(EventKind.Repeating)
        assertEquals(EventRepeat(1, RepeatUnit.MONTH), form.repeat) // the repeat you set is still there
    }

    @Test
    fun occasionalNeverRepeatsAndNeedsAnEnd() {
        val form = EventForm(nov9).apply { choose(EventKind.Repeating); choose(EventKind.Occasional); name = "Date day" }
        assertTrue(form.occasional)
        assertNull(form.repeat)
        assertFalse(form.canSave)
        form.end = nov9
        assertTrue(form.canSave)
    }

    @Test
    fun editKnowsTheKind() {
        val start = LocalDate(2026, 10, 1)
        assertEquals(EventKind.OneTime, eventKindOf(EventRow(1, "Trip", start, null, 0, null, false)))
        assertEquals(EventKind.Repeating, eventKindOf(EventRow(2, "Workday", start, null, 0, EventRepeat(1, RepeatUnit.DAY), false)))
        assertEquals(EventKind.Occasional, eventKindOf(EventRow(3, "Date day", start, start, 0, null, true)))
    }

    @Test
    fun labelReadsLikeADate() {
        assertEquals("Dec 20, 2026", dateLabel(LocalDate(2026, 12, 20)))
    }
}
