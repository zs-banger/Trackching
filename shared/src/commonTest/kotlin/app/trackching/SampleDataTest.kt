package app.trackching

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SampleDataTest {
    private val zone = TimeZone.of("Asia/Manila")
    private val today = LocalDate(2026, 11, 29)
    private val rows = sampleTransactions(today, zone)

    @Test
    fun aboutTenThousandForFiveYears() = assertTrue(rows.size in 9_000..11_000, "${rows.size} rows")

    @Test
    fun theSameSeedGivesTheSameList() = assertEquals(rows, sampleTransactions(today, zone))

    @Test
    fun everyAmountIsAboveZero() = assertTrue(rows.all { it.centavos > 0 })

    @Test
    fun allInTheLastFiveYearsAndNothingToday() {
        val from = LocalDate(2021, 11, 29).atStartOfDayIn(zone).toEpochMilliseconds()
        val todayStart = today.atStartOfDayIn(zone).toEpochMilliseconds()
        assertTrue(rows.all { it.occurredAt in from until todayStart })
    }

    @Test
    fun hasAllThreeKinds() = assertEquals(setOf("EXPENSE", "INCOME", "TRANSFER"), rows.map { it.kind }.toSet())

    @Test
    fun onlyTransfersHaveAToAccount() = assertTrue(rows.all { (it.kind == "TRANSFER") == (it.toAccount != null) })
}
