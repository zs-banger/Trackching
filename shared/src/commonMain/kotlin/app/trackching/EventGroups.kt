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
    EventType.Dailies -> "Dailies reset every day and count as everyday spending, not event spending."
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

/** The days the event screen is showing (P4-13): a period, a run, or the whole event. Null [last] = ongoing. */
data class Shown(val first: LocalDate, val last: LocalDate?)

/** The banner's orange tag: "Starts Mon, 12/01", "Ends today", "Ends Fri, 11/06", "Ended Fri, 11/06", or none when ongoing. */
fun bannerTag(shown: Shown, today: LocalDate): String? = when {
    today < shown.first -> "Starts ${shortDate(shown.first)}"
    shown.last == null -> null
    shown.last < today -> "Ended ${shortDate(shown.last)}"
    else -> endsLabel(shown.last, today)
}

/** The blue stamp's date: "NOV 3", the first day shown. */
fun stampDate(date: LocalDate): String = "${date.month.name.take(3)} ${date.day}"

/** "Today" for a one-day period that is today, else the period's dates ("Nov 3–9"). */
fun periodName(p: EventPeriod, today: LocalDate): String =
    if (p.first == p.last && p.first == today) "Today" else periodLabel(p)
