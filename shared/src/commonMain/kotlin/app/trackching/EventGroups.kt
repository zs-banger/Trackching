package app.trackching

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** The Events tabs' names (P4-12). "Past" reads as "Finished". */
fun tabName(status: EventStatus): String = when (status) {
    EventStatus.Active -> "Active"
    EventStatus.Upcoming -> "Upcoming"
    EventStatus.Past -> "Finished"
}

/** "ACTIVE 3" */
fun tabLabel(status: EventStatus, count: Int): String = "${tabName(status).uppercase()} $count"

/** A type's box inside a tab: its title, and the line under it on Active. */
fun boxTitle(type: EventType): String = when (type) {
    EventType.Dailies -> "Dailies"
    EventType.Repeating -> "Repeating events"
    EventType.Occasional -> "Occasional events"
    EventType.OneTime -> "One-time events"
}

fun boxExplanation(type: EventType): String = when (type) {
    EventType.Dailies -> "Dailies reset every day and count as everyday spending."
    EventType.Repeating -> "Repeating events start over every week or month, like a budget."
    EventType.Occasional -> "Occasional events come back now and then, like a trip. Each time keeps its own total."
    EventType.OneTime -> "One-time events happen once, like a birthday or a big purchase."
}

/** What Active's Occasional box says when none is on. */
const val NoOccasionalOn = "No occasional event is on right now. Start one from its event screen when it comes around."

/**
 * One tab's events in boxes by type, in the design's order: Dailies, Repeating, Occasional, One-time.
 * An empty type is left out, except Occasional on Active when [keepOccasional] (P4-12).
 */
fun byType(events: List<EventRow>, keepOccasional: Boolean = false): List<Pair<EventType, List<EventRow>>> {
    val grouped = events.groupBy(::eventType)
    return EventType.entries.mapNotNull { type ->
        val rows = grouped[type].orEmpty()
        if (rows.isEmpty() && !(keepOccasional && type == EventType.Occasional)) null else type to rows
    }
}

/** "28 days left", "1 day left" or "Ends today". Null when there's no end. */
fun daysLeftLabel(end: LocalDate?, today: LocalDate): String? {
    if (end == null) return null
    val days = today.daysUntil(end)
    return when {
        days <= 0 -> "Ends today"
        days == 1 -> "1 day left"
        else -> "$days days left"
    }
}

/**
 * A row's dates (P4-12): "Every month · Nov 1–30" for a repeating event (its current period),
 * else the event's own dates.
 */
fun eventDatesLabel(event: EventRow, today: LocalDate, weekStart: DayOfWeek): String {
    val repeat = event.repeat ?: return rangeLabel(event.start, event.end)
    val periods = EventPeriods(event.start, repeat, weekStart)
    val index = currentIndex(periods, event.end, today) ?: return repeatLabel(repeat)
    return "${repeatLabel(repeat)} · ${periodLabel(periods.period(index))}"
}
