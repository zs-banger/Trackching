package app.trackching

import app.trackching.db.IouList
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** One IOU, ready for a list: what's left and whether it's overdue are already worked out. */
data class IouRow(
    val id: Long,
    val kind: IouKind,
    val personId: Long,
    val person: String,
    val whatFor: String,
    val left: Long,
    val due: LocalDate?,
    val overdue: Boolean,
    val paid: Long = 0, // P4-17: paid so far, for the person page's Paid and Total
) {
    val settled: Boolean get() = left <= 0
}

/** Past the due date and not paid off. The due date itself isn't overdue yet. */
fun isOverdue(due: LocalDate?, left: Long, today: LocalDate): Boolean = due != null && left > 0 && today > due

fun IouList.toRow(today: LocalDate): IouRow {
    val due = due_on?.let(LocalDate::parse)
    val terms = IouTerms(centavos, interestFrom(interest_kind, interest_value), LocalDate.parse(opened_on), due)
    val left = leftOf(terms, listOf(Paid(paid, 0))) // only the total paid matters here
    return IouRow(id, IouKind.valueOf(kind), person_id, person, what_for, left, due, isOverdue(due, left, today), paid = paid)
}

/**
 * One person on a tab: everything they still owe (or I owe them), added up.
 * [wasDue] is the oldest due date that has passed; [nextDue] the soonest one still ahead.
 */
data class PersonLine(
    val personId: Long,
    val person: String,
    val left: Long,
    val overdue: Boolean,
    val count: Int,
    val wasDue: LocalDate? = null,
    val nextDue: LocalDate? = null,
)

/** What one tab (I owe, Owed to me, Holding) shows. */
data class IouTab(val total: Long, val people: List<PersonLine>, val settled: List<IouRow>)

/**
 * People with something left, overdue first, then the biggest amount first.
 * Settled IOUs go in their own list, newest first, for the collapsed "Settled" row.
 */
fun tabOf(rows: List<IouRow>, kind: IouKind): IouTab {
    val mine = rows.filter { it.kind == kind }
    val open = mine.filterNot { it.settled }
    val people = open.groupBy { it.personId }.map { (personId, ious) ->
        PersonLine(
            personId, ious.first().person, ious.sumOf { it.left }, ious.any { it.overdue }, ious.size,
            wasDue = ious.filter { it.overdue }.mapNotNull { it.due }.minOrNull(),
            nextDue = ious.filterNot { it.overdue }.mapNotNull { it.due }.minOrNull(),
        )
    }.sortedWith(compareByDescending<PersonLine> { it.overdue }.thenByDescending { it.left })
    return IouTab(open.sumOf { it.left }, people, mine.filter { it.settled }.sortedByDescending { it.id })
}

/** Everything with a due date and something left, soonest first. Holding never has a due date. */
fun dueSoon(rows: List<IouRow>): List<IouRow> =
    rows.filter { it.kind != IouKind.HOLDING && it.due != null && !it.settled }.sortedBy { it.due }

/** The tab names the screen and the issue use. */
fun IouKind.tabLabel(): String = when (this) {
    IouKind.OWE -> "I owe"
    IouKind.OWED -> "Owed to me"
    IouKind.HOLDING -> "Holding"
}

/** P4-15: each tab card's total. I owe adds what's owed on credit accounts, since they sit under it. */
fun tabTotals(rows: List<IouRow>, creditOwed: Long): Map<IouKind, Long> =
    IouKind.entries.associateWith { kind ->
        tabOf(rows, kind).total + if (kind == IouKind.OWE) creditOwed else 0L
    }

/** P4-15: the line under a person's name: overdue first, then the next due date, else how many IOUs. */
fun personStatus(line: PersonLine, today: LocalDate): String {
    line.wasDue?.let { return "▲ Overdue · was due ${monthDay(it)}" }
    line.nextDue?.let { return "Due ${monthDay(it)} · ${dueIn(today.daysUntil(it))}" }
    return if (line.count == 1) "1 IOU" else "${line.count} IOUs"
}

/** The box above each tab's people. */
fun peopleBoxTitle(kind: IouKind): String = when (kind) {
    IouKind.OWE -> "People I owe"
    IouKind.OWED -> "People who owe me"
    IouKind.HOLDING -> "Holding for"
}

/** P4-17: the person page's tab names. */
fun IouKind.personTab(): String = when (this) {
    IouKind.OWE -> "I owe them"
    IouKind.OWED -> "They owe me"
    IouKind.HOLDING -> "Holding"
}

/** P4-17: the box with what's left, and the box with each IOU. */
fun leftBoxTitle(kind: IouKind): String = when (kind) {
    IouKind.OWE -> "Left to pay"
    IouKind.OWED -> "Left to get"
    IouKind.HOLDING -> "Left to hand back"
}

fun whatBoxTitle(kind: IouKind): String = when (kind) {
    IouKind.OWE -> "What I owe"
    IouKind.OWED -> "What they owe"
    IouKind.HOLDING -> "What I'm holding"
}

/** P4-17: the kinds one person has, in tab order, each with what's left. */
fun personKinds(rows: List<IouRow>, personId: Long): Map<IouKind, Long> {
    val mine = rows.filter { it.personId == personId }
    return IouKind.entries.filter { k -> mine.any { it.kind == k } }
        .associateWith { k -> mine.filter { it.kind == k }.sumOf { maxOf(it.left, 0L) } }
}

/** P4-17: Left, Paid and Total for one person and kind, settled IOUs included in Paid. */
fun personLeft(rows: List<IouRow>, personId: Long, kind: IouKind): LeftToPay {
    val mine = rows.filter { it.personId == personId && it.kind == kind }
    return LeftToPay(left = mine.sumOf { maxOf(it.left, 0L) }, paid = mine.sumOf { maxOf(it.paid, 0L) })
}

/** P4-17: "▲ Overdue 3 days · was due Oct 31", "Due Nov 15 · in 12 days", "No due date" or "Settled". */
fun iouDueLine(row: IouRow, today: LocalDate): String {
    val due = row.due
    return when {
        row.settled -> "Settled"
        due == null -> "No due date"
        row.overdue -> {
            val late = due.daysUntil(today)
            "▲ Overdue ${if (late == 1) "1 day" else "$late days"} · was due ${monthDay(due)}"
        }
        else -> "Due ${monthDay(due)} · ${dueIn(today.daysUntil(due))}"
    }
}
