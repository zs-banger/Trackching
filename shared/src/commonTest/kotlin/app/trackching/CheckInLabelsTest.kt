package app.trackching

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class CheckInLabelsTest {
    private val today = LocalDate(2026, 11, 2) // a Monday

    @Test
    fun aMissedDaySaysWasDue() = assertEquals("Was due Sat, Oct 31", dueWhenLabel(LocalDate(2026, 10, 31), today))

    @Test
    fun todaySaysDueToday() = assertEquals("Due today", dueWhenLabel(today, today))

    @Test
    fun comingUpSaysItsDay() = assertEquals("Due Fri, Nov 6", dueWhenLabel(LocalDate(2026, 11, 6), today))

    @Test
    fun theBigButtonCounts() {
        assertEquals("SAVE ALL 3", saveAllLabel(3))
        assertEquals("SAVE 1", saveAllLabel(1))
    }
}
