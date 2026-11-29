package app.trackching

import app.trackching.db.History
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class TxnRowsTest {

    // 12:10 PM on Jan 1, 1970, in UTC
    private val noon10 = (12 * 60 + 10) * 60_000L

    private fun row(
        category: String? = "Meals",
        main: String? = "Food & Beverages",
        event: String? = null,
        note: String = "",
        to: String? = null,
        kind: String = "EXPENSE",
        id: Long = 1,
    ) = History(id, kind, 100, noon10, category, "GCash", to, 1, null, main, event, note, 0, null)

    @Test
    fun aSubShowsUnderItsMain() = assertEquals("Food & Beverages > Meals", rowTitle(row()))

    @Test
    fun aMainShowsAlone() = assertEquals("Salary", rowTitle(row(category = "Salary", main = null, kind = "INCOME")))

    @Test
    fun transfersAndAdjustmentsKeepTheirNames() {
        assertEquals("Transfer", rowTitle(row(category = null, main = null, kind = "TRANSFER", to = "BPI")))
        assertEquals("Balance adjustment", rowTitle(row(category = null, main = null, kind = ADJUSTMENT)))
    }

    @Test
    fun aTransferShowsItsFee() = assertEquals(
        "GCash → BPI · ₱ 10.00 fee · 12:10 PM",
        rowDetails(row(category = null, main = null, kind = "TRANSFER", to = "BPI"), TimeZone.UTC, "₱ 10.00"),
    )

    @Test
    fun detailsLeaveOutWhatsEmpty() {
        assertEquals("GCash · Workday · Lunch with Ana · 12:10 PM", rowDetails(row(event = "Workday", note = "Lunch with Ana"), TimeZone.UTC))
        assertEquals("GCash · 12:10 PM", rowDetails(row(), TimeZone.UTC))
        assertEquals("GCash → BPI · 12:10 PM", rowDetails(row(category = null, main = null, kind = "TRANSFER", to = "BPI"), TimeZone.UTC))
    }

    @Test
    fun clockLabels() {
        assertEquals("12:00 AM", clockLabel(LocalTime(0, 0)))
        assertEquals("9:05 AM", clockLabel(LocalTime(9, 5)))
        assertEquals("12:10 PM", clockLabel(LocalTime(12, 10)))
        assertEquals("11:59 PM", clockLabel(LocalTime(23, 59)))
    }

    @Test
    fun historyShowsTwentyThenTheRestOnSeeMore() {
        val rows = (1L..45L).map { row(id = it) }
        assertEquals(20 to 25, firstRows(rows, HistoryPage).let { it.first.size to it.second })
        assertEquals(40 to 5, firstRows(rows, 2 * HistoryPage).let { it.first.size to it.second })
        assertEquals(45 to 0, firstRows(rows, 3 * HistoryPage).let { it.first.size to it.second })
    }
}
