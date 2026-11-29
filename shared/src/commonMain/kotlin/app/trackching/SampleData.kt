package app.trackching

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.random.Random

/**
 * One made-up transaction for the Dev app's sample data (P5-3).
 * [account], [toAccount] and [category] are positions in the lists the Ledger picks from,
 * so this file never needs the database and its test is plain Kotlin.
 */
data class SampleTxn(
    val kind: String,
    val centavos: Long,
    val account: Int,
    val toAccount: Int?,
    val category: Int,
    val occurredAt: Long,
)

/**
 * About 5 years of everyday money, ending yesterday: 3 to 7 expenses a day, pay on the
 * 15th and the 30th, and a transfer every Monday. About 10,000 rows for 5 years.
 * The same [seed] always gives the same list, so a slow screen can be tried again on the same data.
 */
fun sampleTransactions(today: LocalDate, zone: TimeZone, years: Int = 5, seed: Int = 59): List<SampleTxn> {
    val random = Random(seed)
    val start = today.minus(years, DateTimeUnit.YEAR)
    val days = start.daysUntil(today) // up to yesterday: nothing lands later today
    val out = ArrayList<SampleTxn>(days * 6)
    for (d in 0 until days) {
        val date = start.plus(d, DateTimeUnit.DAY)
        val midnight = date.atStartOfDayIn(zone).toEpochMilliseconds()
        fun at(hour: Int) = midnight + (hour * 60 + random.nextInt(60)) * 60_000L

        repeat(random.nextInt(3, 8)) {
            out += SampleTxn(
                kind = "EXPENSE",
                centavos = random.nextLong(20, 1_500) * 100 + random.nextInt(4) * 25, // ₱20.00 to ₱1,499.75
                account = random.nextInt(3),
                toAccount = null,
                category = random.nextInt(20),
                occurredAt = at(random.nextInt(7, 22)),
            )
        }
        if (date.day == 15 || date.day == 30) {
            out += SampleTxn("INCOME", random.nextLong(18_000, 25_000) * 100, 0, null, random.nextInt(5), at(9))
        }
        if (date.dayOfWeek == DayOfWeek.MONDAY) {
            out += SampleTxn("TRANSFER", random.nextLong(5, 50) * 10_000, 0, 1, 0, at(8))
        }
    }
    return out
}
