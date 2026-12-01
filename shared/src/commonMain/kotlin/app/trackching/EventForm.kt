package app.trackching

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.datetime.LocalDate

/**
 * P7-13: what New event asks first. Each kind shows only its own fields.
 * A daily is a Repeating event that repeats every 1 day.
 */
enum class EventKind(val label: String, val hint: String) {
    OneTime("One-time", "A trip, a party or a project with its own dates."),
    Repeating("Repeating", "Every week or month, like monthly bills. Every day makes it a daily."),
    Occasional("Occasional", "Something you do now and then, given new dates each time."),
}

/** The kind an event already is, for Edit event (P7-13). A daily is Repeating. */
fun eventKindOf(event: EventRow): EventKind = when {
    event.occasional -> EventKind.Occasional
    event.repeat != null -> EventKind.Repeating
    else -> EventKind.OneTime
}

/** The New event sheet's state and rules. `today` is passed in so tests can pick any day. */
class EventForm(today: LocalDate) {
    var name by mutableStateOf("")
    var start by mutableStateOf(today)
    var end by mutableStateOf<LocalDate?>(null)

    /** Null = doesn't repeat. Days, weeks or months otherwise (never years). */
    var repeatUnit by mutableStateOf<RepeatUnit?>(null)
    var repeatEvery by mutableStateOf(1)

    fun stepEvery(by: Int) {
        repeatEvery = (repeatEvery + by).coerceIn(1, 99)
    }

    /** Happens now and then, with its own runs of dates (P3-19). It never repeats. */
    var occasional by mutableStateOf(false)

    /** P7-13: the kind picked first. Null while New event still shows the choice. */
    var kind by mutableStateOf<EventKind?>(null)

    /**
     * Picks [kind]. Going back and picking another keeps the name, dates and repeat you set:
     * only [repeat] and [occasional] follow the kind. Repeating starts at every week.
     */
    fun choose(kind: EventKind) {
        this.kind = kind
        occasional = kind == EventKind.Occasional
        if (kind == EventKind.Repeating && repeatUnit == null) repeatUnit = RepeatUnit.WEEK
    }

    /** True when the repeat makes it a daily: every 1 day. */
    val isDaily: Boolean get() = kind == EventKind.Repeating && repeatUnit == RepeatUnit.DAY && repeatEvery == 1

    /** What to save: null when it doesn't repeat. Only a Repeating event repeats. */
    val repeat: EventRepeat?
        get() = when (kind) {
            EventKind.OneTime, EventKind.Occasional -> null
            EventKind.Repeating -> repeatUnit?.let { EventRepeat(repeatEvery, it) }
            null -> if (occasional) null else repeatUnit?.let { EventRepeat(repeatEvery, it) }
        }

    val error: String?
        get() {
            val e = end
            return when {
                e != null && e < start -> "The end date can't be before the start date"
                occasional && e == null -> "An occasional event needs an end date"
                else -> null
            }
        }

    val canSave: Boolean get() = name.isNotBlank() && error == null
}

/** "Nov 9, 2026" */
fun dateLabel(date: LocalDate): String {
    val month = date.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    return "$month ${date.day}, ${date.year}"
}
