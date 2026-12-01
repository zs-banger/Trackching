package app.trackching

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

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

/** One IOU, for Month in review. Holding money is left out: it was never lent or borrowed. */
data class ReviewIou(val id: Long, val kind: IouKind, val terms: IouTerms, val person: String = "", val whatFor: String = "")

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
