package app.trackching

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * P6-3: the same days of last month. Day 1 up to today's day, cut at that month's end,
 * so Mar 31 compares with Feb 1–28 (or Feb 1–29 in a leap year). Both days are included.
 * Heads up (P6-5) uses it too.
 */
fun sameDaysLastMonth(today: LocalDate): Pair<LocalDate, LocalDate> {
    val first = LocalDate(today.year, today.month, 1).minus(1, DateTimeUnit.MONTH)
    val lastDay = LocalDate(today.year, today.month, 1).minus(1, DateTimeUnit.DAY).day // that month's end
    return first to LocalDate(first.year, first.month, minOf(today.day, lastDay))
}

/** The same days of last month in milliseconds: from (included) and until (not included), like `periodRange`. */
fun sameDaysLastMonthRange(today: LocalDate, zone: TimeZone): Pair<Long, Long> {
    val (first, last) = sameDaysLastMonth(today)
    return first.atStartOfDayIn(zone).toEpochMilliseconds() to
        last.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds()
}

/** "Oct 1–3", or "Oct 1" when it's only one day. */
fun sameDaysLabel(days: Pair<LocalDate, LocalDate>): String =
    if (days.first == days.second) monthDay(days.first) else "${monthDay(days.first)}–${days.second.day}"

/** "October 1 to 3", what TalkBack says for [sameDaysLabel]. */
fun spokenSameDays(days: Pair<LocalDate, LocalDate>): String {
    val month = days.first.month.name.lowercase().replaceFirstChar { it.uppercase() }
    return if (days.first == days.second) "$month ${days.first.day}" else "$month ${days.first.day} to ${days.second.day}"
}

enum class Change { More, Less, Same }

/**
 * This month against the same days of last month, for one kind (Expense or Income).
 * `difference` is never below zero; `change` says which way. `good` is spending less or earning more.
 */
data class VsLastMonth(
    val difference: Long,
    val change: Change,
    val good: Boolean,
    val days: Pair<LocalDate, LocalDate>,
)

/** Null when last month has nothing of this kind on those days, so there's nothing fair to compare with. */
fun vsLastMonth(now: Long, before: Long, kind: AmountKind, days: Pair<LocalDate, LocalDate>): VsLastMonth? {
    if (before == 0L) return null
    val change = when {
        now > before -> Change.More
        now < before -> Change.Less
        else -> Change.Same
    }
    val good = when (kind) {
        AmountKind.Expense -> change == Change.Less
        AmountKind.Income -> change == Change.More
        AmountKind.Transfer -> false
    }
    return VsLastMonth(if (now > before) now - before else before - now, change, good, days)
}

/** Home: "₱ 2,896.00 less vs Oct 1–3". The chip: "▼ ₱ 420.00 vs Oct". Pure, so it's easy to test. */
fun vsText(vs: VsLastMonth, chip: Boolean, hidden: Boolean): String {
    val amount = masked(formatAmount(vs.difference, AmountKind.Transfer), hidden)
    val month = vs.days.first.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    return when {
        vs.change == Change.Same -> if (chip) "Same as $month" else "Same as ${sameDaysLabel(vs.days)}"
        chip -> "${if (vs.change == Change.More) "▲" else "▼"} $amount vs $month"
        else -> "$amount ${if (vs.change == Change.More) "more" else "less"} vs ${sameDaysLabel(vs.days)}"
    }
}

/** TalkBack: "2,896 pesos less than October 1 to 3". A hidden amount says "Amount hidden, less than …" instead. */
fun spokenVs(vs: VsLastMonth, hidden: Boolean): String = when (vs.change) {
    Change.Same -> "Same as ${spokenSameDays(vs.days)}"
    else -> "${spokenAmount(vs.difference, AmountKind.Transfer, hidden)}${if (hidden) "," else ""} " +
        "${if (vs.change == Change.More) "more" else "less"} than ${spokenSameDays(vs.days)}"
}

/** The line under a month total (Home), or the shorter chip (the flow card). Green when it's good news, red when not. */
@Composable
fun VsLastMonthText(vs: VsLastMonth, chip: Boolean, modifier: Modifier = Modifier) {
    val c = TrackchingTheme.colors
    val hidden = LocalAmountsHidden.current
    val color = when {
        vs.change == Change.Same -> c.ink2
        vs.good -> c.income
        else -> c.expense
    }
    Text(
        withPesoFont(vsText(vs, chip, hidden), TrackchingTheme.fonts.peso),
        modifier.clearAndSetSemantics { contentDescription = spokenVs(vs, hidden) },
        color = color,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        textAlign = if (chip) TextAlign.Start else TextAlign.Center,
        maxLines = if (chip) 1 else 2, // Home's half-width column can need two lines at large font sizes
    )
}
