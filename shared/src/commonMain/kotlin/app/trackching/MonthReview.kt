package app.trackching

import app.trackching.db.History
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

/** P6-2: one main category's spending in a month, and its share of all spending that month ("38%"). */
data class TopCategory(val name: String, val centavos: Long, val share: String)

/** The day with the most income and expense transactions. */
data class BusiestDay(val date: LocalDate, val count: Int)

/**
 * Everything Month in review shows about the transactions of one month.
 * `before` is the whole month before, for the change. `interestEarned` and `interestPaid` are 0 when there was none.
 */
data class MonthReview(
    val month: LocalDate,
    val flow: Flow,
    val before: Flow,
    val top: List<TopCategory>,
    val biggest: History?,
    val busiest: BusiestDay?,
    val interestEarned: Long,
    val interestPaid: Long,
) {
    /** Nothing earned or spent. Transfers alone don't count. */
    val empty: Boolean get() = flow.count == 0
}

/** The first day of the month [date] is in. */
fun firstOfMonth(date: LocalDate): LocalDate = LocalDate(date.year, date.month, 1)

/** [first] to the month's last day, both included. */
fun wholeMonth(first: LocalDate): Pair<LocalDate, LocalDate> =
    first to first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)

/** A month in milliseconds: from (included) and until (not included). */
fun monthMillis(first: LocalDate, zone: TimeZone): Pair<Long, Long> =
    first.atStartOfDayIn(zone).toEpochMilliseconds() to first.plus(1, DateTimeUnit.MONTH).atStartOfDayIn(zone).toEpochMilliseconds()

/** "October 2026" */
fun monthTitle(first: LocalDate): String =
    first.month.name.lowercase().replaceFirstChar { it.uppercase() } + " ${first.year}"

/** The month as a Bucket, so its Flow tiles can open Transactions for it like Income vs Expenses does. */
fun monthBucket(first: LocalDate, zone: TimeZone, running: Boolean): Bucket {
    val (from, until) = monthMillis(first, zone)
    return Bucket(first.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }, monthTitle(first), from, until, running)
}

/**
 * The numbers for Month in review, from the history rows. [month] is any day in the month.
 * [interestEarnedIds] and [interestPaidIds] are the transactions under Income › Interest and
 * Fees & Charges › Interest. Pure, so it's easy to test.
 */
fun monthReview(
    rows: List<History>,
    month: LocalDate,
    zone: TimeZone,
    interestEarnedIds: Set<Long> = emptySet(),
    interestPaidIds: Set<Long> = emptySet(),
): MonthReview {
    val first = firstOfMonth(month)
    val inMonth = inRange(rows, monthMillis(first, zone))
    val flow = flowOf(inMonth)
    val before = flowOf(inRange(rows, monthMillis(first.minus(1, DateTimeUnit.MONTH), zone)))
    val expenses = inMonth.filter { it.kind == "EXPENSE" }

    val top = expenses
        .groupBy { it.main_name ?: it.category_name ?: "No category" }
        .map { (name, list) -> name to list.sumOf { it.centavos } }
        .sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })
        .take(5)
        .map { (name, total) -> TopCategory(name, total, shareLabel(total, flow.expenses)) }

    // The biggest one; the earliest when two are the same.
    val biggest = expenses.sortedWith(compareByDescending<History> { it.centavos }.thenBy { it.occurred_at }).firstOrNull()

    val busiest = inMonth.filter { it.kind == "EXPENSE" || it.kind == "INCOME" }
        .groupBy { dayOf(it.occurred_at, zone) }
        .map { (day, list) -> BusiestDay(day, list.size) }
        .sortedWith(compareByDescending<BusiestDay> { it.count }.thenBy { it.date })
        .firstOrNull()

    return MonthReview(
        month = first,
        flow = flow,
        before = before,
        top = top,
        biggest = biggest,
        busiest = busiest,
        interestEarned = inMonth.filter { it.kind == "INCOME" && it.id in interestEarnedIds }.sumOf { it.centavos },
        interestPaid = expenses.filter { it.id in interestPaidIds }.sumOf { it.centavos },
    )
}

/** Each part of the flow card against the whole month before: "▼ ₱ 420.00 vs Sep". Null when the month before had none. */
fun vsMonthBefore(review: MonthReview, kind: AmountKind): VsLastMonth? {
    val days = wholeMonth(review.month.minus(1, DateTimeUnit.MONTH))
    return if (kind == AmountKind.Income) vsLastMonth(review.flow.income, review.before.income, kind, days)
    else vsLastMonth(review.flow.expenses, review.before.expenses, kind, days)
}

/** One IOU, for Month in review. Holding money is left out: it was never lent or borrowed. */
data class ReviewIou(val id: Long, val kind: IouKind, val terms: IouTerms)

/** One payment on an IOU, with when it was made. */
data class ReviewPayment(val iouId: Long, val occurredAt: Long, val paid: Paid)

/**
 * The IOUs part of Month in review. `paidToMe` and `paidByMe` include interest.
 * `owedToMe` and `iOwe` are what was still left at the end of the month, interest included.
 */
data class IouMonth(
    val lent: Long,
    val borrowed: Long,
    val paidToMe: Long,
    val paidByMe: Long,
    val owedToMe: Long,
    val iOwe: Long,
) {
    val empty: Boolean get() = lent == 0L && borrowed == 0L && paidToMe == 0L && paidByMe == 0L && owedToMe == 0L && iOwe == 0L
}

/** Lent, borrowed and paid back in the month of [month], and what was still owed when it ended. Pure. */
fun iouMonth(ious: List<ReviewIou>, payments: List<ReviewPayment>, month: LocalDate, zone: TimeZone): IouMonth {
    val first = firstOfMonth(month)
    val (from, until) = monthMillis(first, zone)
    val last = wholeMonth(first).second
    val kindOf = ious.associate { it.id to it.kind }
    fun opened(kind: IouKind) = ious.filter { it.kind == kind && it.terms.openedOn >= first && it.terms.openedOn <= last }.sumOf { it.terms.centavos }
    fun paidIn(kind: IouKind) = payments.filter { kindOf[it.iouId] == kind && it.occurredAt >= from && it.occurredAt < until }
        .sumOf { it.paid.principal + it.paid.interest }
    fun leftAtEnd(kind: IouKind) = ious.filter { it.kind == kind && it.terms.openedOn <= last }.sumOf { iou ->
        val paidBy = payments.filter { it.iouId == iou.id && it.occurredAt < until }.map { it.paid }
        leftOf(iou.terms, paidBy).coerceAtLeast(0)
    }
    return IouMonth(
        lent = opened(IouKind.OWED),
        borrowed = opened(IouKind.OWE),
        paidToMe = paidIn(IouKind.OWED),
        paidByMe = paidIn(IouKind.OWE),
        owedToMe = leftAtEnd(IouKind.OWED),
        iOwe = leftAtEnd(IouKind.OWE),
    )
}

/** How many months [first] is before [thisMonth], 0 when it's the same month or later. Both are any day in the month. */
fun monthsBetween(first: LocalDate, thisMonth: LocalDate): Int =
    ((thisMonth.year * 12 + thisMonth.month.number) - (first.year * 12 + first.month.number)).coerceAtLeast(0)

/** What the biggest expense was: "Groceries · Oct 12", or its note when it has no category. */
fun biggestLabel(row: History, zone: TimeZone): String {
    val what = row.category_name ?: row.note.takeIf { it.isNotBlank() } ?: "No category"
    return "$what · ${monthDay(dayOf(row.occurred_at, zone))}"
}

/** "Oct 12 · 7 transactions" */
fun busiestLabel(day: BusiestDay): String =
    "${monthDay(day.date)} · ${day.count} ${if (day.count == 1) "transaction" else "transactions"}"
