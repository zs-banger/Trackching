package app.trackching

import app.trackching.db.History
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InterestRecordTest {

    private val zone = TimeZone.of("Asia/Manila")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = LocalDateTime(y, m, d, h, 0).toInstant(zone).toEpochMilliseconds()
    private fun row(id: Long, kind: String, centavos: Long, at: Long, account: String = "MariBank") =
        History(id, kind, centavos, at, null, account, null, 1, null, null, null, "", 0, null)

    private val rows = listOf(
        row(1, "INCOME", 32_10, at(2026, 10, 31, 23)), // savings interest, the last hour of October
        row(2, "INCOME", 30_000_00, at(2026, 10, 1)), // salary, not interest
        row(3, "EXPENSE", 450_00, at(2026, 10, 20), account = "BPI Card"), // card interest
        row(4, "INCOME", 31_00, at(2026, 11, 30)),
        row(5, "INCOME", 25_00, at(2025, 12, 31)), // last year
    )
    private val parts = listOf(
        IouInterestPart(at(2026, 11, 5), 100_00, IouKind.OWED, "Juan"), // Juan paid me interest
        IouInterestPart(at(2026, 11, 6), 50_00, IouKind.OWE, "Ana"), // I paid Ana interest
    )
    private val entries = interestEntries(rows, earnedIds = setOf(1, 4, 5), paidIds = setOf(3), iouParts = parts)

    @Test
    fun entriesComeFromTheInterestCategoriesAndIouPayments() {
        assertEquals(6, entries.size)
        assertTrue(entries.none { it.centavos == 30_000_00L })
        assertEquals(InterestEntry(at(2026, 11, 30), 31_00, earned = true, "MariBank"), entries.first()) // newest first
        assertEquals("BPI Card", entries.single { !it.earned && it.centavos == 450_00L }.source)
        assertEquals("Juan", entries.single { it.earned && it.centavos == 100_00L }.source)
        assertEquals("Ana", entries.single { !it.earned && it.centavos == 50_00L }.source)
    }

    @Test
    fun anIdOfTheWrongKindDoesntCount() {
        assertTrue(interestEntries(rows, earnedIds = setOf(3), paidIds = setOf(1), iouParts = emptyList()).isEmpty())
    }

    @Test
    fun holdingMoneyHasNoInterest() {
        val holding = listOf(IouInterestPart(1, 10_00, IouKind.HOLDING, "Ben"))
        assertTrue(interestEntries(emptyList(), emptySet(), emptySet(), holding).isEmpty())
    }

    @Test
    fun monthByMonthNewestFirst() {
        val months = interestByMonth(entries, zone)
        assertEquals(listOf(LocalDate(2026, 11, 1), LocalDate(2026, 10, 1), LocalDate(2025, 12, 1)), months.map { it.month })
        assertEquals(InterestSum(131_00, 50_00), months[0].sum)
        assertEquals(InterestSum(32_10, 450_00), months[1].sum) // 11 PM on Oct 31 stays in October
        assertEquals(-417_90, months[1].sum.net)
        assertEquals(3, months[0].entries.size)
    }

    @Test
    fun thisYearAndAllTime() {
        val year = interestThisYear(entries, LocalDate(2026, 11, 30), zone)
        assertEquals(InterestSum(163_10, 500_00), year)
        assertEquals(InterestSum(188_10, 500_00), interestSum(entries))
        assertEquals(-311_90, interestSum(entries).net)
    }

    @Test
    fun oneMonthForMonthInReview() {
        assertEquals(InterestSum(32_10, 450_00), interestIn(entries, LocalDate(2026, 10, 15), zone))
        assertEquals(InterestSum(0, 0), interestIn(entries, LocalDate(2026, 9, 1), zone))
    }

    @Test
    fun noInterestYet() {
        assertTrue(interestByMonth(emptyList(), zone).isEmpty())
        assertEquals(InterestSum(0, 0), interestSum(emptyList()))
    }
}
