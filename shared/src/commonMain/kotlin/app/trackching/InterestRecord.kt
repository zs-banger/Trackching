package app.trackching

import app.trackching.db.History
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** P6-11: the interest part of one IOU payment. OWED = they paid me interest, OWE = I paid them. */
data class IouInterestPart(val occurredAt: Long, val centavos: Long, val kind: IouKind, val person: String)

/** One bit of interest, earned or paid. `source` is the bank account, the card, or the person. */
data class InterestEntry(val occurredAt: Long, val centavos: Long, val earned: Boolean, val source: String)

/**
 * Every bit of interest, newest first:
 * - incomes under Income › Interest ([earnedIds]), from the account they went into,
 * - spending under Fees & Charges › Interest ([paidIds]), from the card or account it came out of,
 * - and the interest part of IOU payments, from the person. Money I was holding never has any.
 * Pure, so it's easy to test.
 */
fun interestEntries(
    rows: List<History>,
    earnedIds: Set<Long>,
    paidIds: Set<Long>,
    iouParts: List<IouInterestPart>,
): List<InterestEntry> {
    val fromTxns = rows.mapNotNull { row ->
        when {
            row.kind == "INCOME" && row.id in earnedIds -> InterestEntry(row.occurred_at, row.centavos, earned = true, row.account_name)
            row.kind == "EXPENSE" && row.id in paidIds -> InterestEntry(row.occurred_at, row.centavos, earned = false, row.account_name)
            else -> null
        }
    }
    val fromIous = iouParts.filter { it.kind != IouKind.HOLDING && it.centavos > 0 }
        .map { InterestEntry(it.occurredAt, it.centavos, earned = it.kind == IouKind.OWED, it.person) }
    return (fromTxns + fromIous).sortedByDescending { it.occurredAt }
}

/** Earned and paid, and earned minus paid. */
data class InterestSum(val earned: Long, val paid: Long) {
    val net: Long get() = earned - paid
}

fun interestSum(entries: List<InterestEntry>): InterestSum =
    InterestSum(entries.filter { it.earned }.sumOf { it.centavos }, entries.filter { !it.earned }.sumOf { it.centavos })

/** One month of the record: its sums, and its entries newest first. */
data class InterestMonth(val month: LocalDate, val sum: InterestSum, val entries: List<InterestEntry>)

/** The months that had any interest, newest first. */
fun interestByMonth(entries: List<InterestEntry>, zone: TimeZone): List<InterestMonth> =
    entries.groupBy { firstOfMonth(dayOf(it.occurredAt, zone)) }
        .map { (month, list) -> InterestMonth(month, interestSum(list), list.sortedByDescending { it.occurredAt }) }
        .sortedByDescending { it.month }

/** This year's sums, for the totals at the top. All time is `interestSum(entries)`. */
fun interestThisYear(entries: List<InterestEntry>, today: LocalDate, zone: TimeZone): InterestSum =
    interestSum(entries.filter { dayOf(it.occurredAt, zone).year == today.year })

/** Interest in one month, for Month in review (P6-2). Zeros when there was none. */
fun interestIn(entries: List<InterestEntry>, month: LocalDate, zone: TimeZone): InterestSum {
    val first = firstOfMonth(month)
    return interestSum(entries.filter { firstOfMonth(dayOf(it.occurredAt, zone)) == first })
}

const val NoInterestYet =
    "No interest yet. Add a rate to a bank or e-wallet, or interest to an IOU, and what you earn and pay shows here."
