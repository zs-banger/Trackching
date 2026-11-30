package app.trackching

import app.trackching.db.History
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TxnFilterTest {
    private fun row(
        id: Long,
        centavos: Long = 50_000,
        kind: String = "EXPENSE",
        category: String? = "Meals",
        main: String? = "Food & Beverages",
        account: String = "GCash",
        accountId: Long = 1,
        toAccount: String? = null,
        toAccountId: Long? = null,
        event: String? = null,
        note: String = "",
        fee: Long? = null,
    ) = History(id, kind, centavos, 0, category, account, toAccount, accountId, toAccountId, main, event, note, 0, fee)

    @Test fun amountsInTheSearch() {
        assertEquals(50_000, searchAmount("500"))
        assertEquals(150_000, searchAmount("₱1,500"))
        assertEquals(1_250, searchAmount("12.5"))
        assertEquals(1_205, searchAmount(" 12.05 "))
        assertNull(searchAmount("lunch"))
        assertNull(searchAmount("12.345"))
        assertNull(searchAmount(""))
    }

    @Test fun searchIgnoresCase() {
        assertTrue(matchesSearch(row(1, note = "Lunch with Ana"), "lunch", amountsHidden = false))
        assertTrue(matchesSearch(row(1), "MEALS", amountsHidden = false))
    }

    @Test fun searchLooksAtEveryName() {
        assertTrue(matchesSearch(row(1), "food", false))      // the main category
        assertTrue(matchesSearch(row(1), "gcash", false))     // the account
        assertTrue(matchesSearch(row(1, toAccount = "BPI"), "bpi", false))
        assertTrue(matchesSearch(row(1, event = "Baguio trip"), "baguio", false))
        assertFalse(matchesSearch(row(1), "rent", false))
    }

    @Test fun searchFindsAnAmount() {
        assertTrue(matchesSearch(row(1, centavos = 50_000), "500", false))
        assertTrue(matchesSearch(row(1, centavos = -50_000), "500", false))
        assertTrue(matchesSearch(row(1, centavos = 100_000, kind = "TRANSFER", fee = 1_500), "15", false))
        assertFalse(matchesSearch(row(1, centavos = 50_100), "500", false))
    }

    @Test fun hiddenAmountsAreNeverMatchedByNumber() =
        assertFalse(matchesSearch(row(1, centavos = 50_000), "500", amountsHidden = true))

    private val rows = listOf(
        row(1, accountId = 1, note = "lunch"),
        row(2, accountId = 2, note = "dinner"),
        row(3, kind = "TRANSFER", category = null, main = null, accountId = 2, toAccount = "GCash", toAccountId = 1),
    )

    @Test fun noFilterKeepsEverything() = assertEquals(rows, applyFilter(rows, TxnFilter(), emptySet(), emptySet(), false))

    @Test fun anAccountIncludesTransfersIntoIt() =
        assertEquals(listOf(1L, 3L), applyFilter(rows, TxnFilter(accountId = 1), emptySet(), emptySet(), false).map { it.id })

    @Test fun categoryAndEventUseTheDatabasesIds() {
        assertEquals(listOf(2L), applyFilter(rows, TxnFilter(categoryId = 9), setOf(2L), emptySet(), false).map { it.id })
        assertEquals(listOf(1L), applyFilter(rows, TxnFilter(eventId = 4), emptySet(), setOf(1L), false).map { it.id })
    }

    @Test fun filtersStack() {
        val filter = TxnFilter(query = "dinner", accountId = 2, categoryId = 9)
        assertEquals(listOf(2L), applyFilter(rows, filter, setOf(1L, 2L), emptySet(), false).map { it.id })
        assertEquals(emptyList(), applyFilter(rows, filter.copy(accountId = 1), setOf(1L, 2L), emptySet(), false).map { it.id })
    }

    @Test fun onlyTheAccountFilterKeepsIouPayments() {
        assertTrue(TxnFilter(accountId = 1).keepsIouMoves)
        assertFalse(TxnFilter(categoryId = 1).keepsIouMoves)
        assertFalse(TxnFilter(query = "x").keepsIouMoves)
    }

    @Test fun aBlankSearchIsNotAFilter() = assertFalse(TxnFilter(query = "  ").any)
}
