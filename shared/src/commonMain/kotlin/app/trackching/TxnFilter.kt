package app.trackching

import app.trackching.db.History
import kotlin.math.abs

/** P6-1: what Transactions is narrowed to, on top of the period. Null means "all". */
data class TxnFilter(
    val query: String = "",
    val accountId: Long? = null,
    val categoryId: Long? = null, // a main category; its subcategories count too
    val eventId: Long? = null,
) {
    /** Anything set besides the period: the filter button shows a dot, and Clear appears. */
    val any: Boolean get() = query.isNotBlank() || accountId != null || categoryId != null || eventId != null

    /**
     * IOU payments have no category, event or note to match, so the flow card only keeps them
     * when nothing but the account is filtered.
     */
    val keepsIouMoves: Boolean get() = query.isBlank() && categoryId == null && eventId == null
}

/** "500", "₱1,500" or "12.5" as centavos (50000, 150000, 1250), or null when the search isn't an amount. */
fun searchAmount(query: String): Long? {
    val text = query.trim().removePrefix("₱").trim().replace(",", "")
    if (!Regex("""\d{1,12}(\.\d{1,2})?""").matches(text)) return null
    val pesos = text.substringBefore('.').toLong()
    val cents = text.substringAfter('.', "").padEnd(2, '0').toLong()
    return pesos * 100 + cents
}

/**
 * Whether [row] matches the search: its note, category, main category, account, other account or event
 * contains the words (upper or lower case), or the search is its amount. With amounts hidden, an amount
 * never matches, so a search can't reveal one.
 */
fun matchesSearch(row: History, query: String, amountsHidden: Boolean): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    val texts = listOfNotNull(row.note, row.category_name, row.main_name, row.account_name, row.to_account_name, row.event_name)
    if (texts.any { it.contains(q, ignoreCase = true) }) return true
    if (amountsHidden) return false
    val amount = searchAmount(q) ?: return false
    return abs(row.centavos) == amount || row.fee == amount
}

/**
 * The rows that pass every part of [filter]. [inCategory] and [inEvent] are the transaction ids
 * the database found for the picked category and event (unused when that part isn't set).
 */
fun applyFilter(
    rows: List<History>,
    filter: TxnFilter,
    inCategory: Set<Long>,
    inEvent: Set<Long>,
    amountsHidden: Boolean,
): List<History> {
    if (!filter.any) return rows
    return rows.filter { row ->
        (filter.accountId == null || row.account_id == filter.accountId || row.to_account_id == filter.accountId) &&
            (filter.categoryId == null || row.id in inCategory) &&
            (filter.eventId == null || row.id in inEvent) &&
            matchesSearch(row, filter.query, amountsHidden)
    }
}

/** One choice in a filter's picker: an account, a main category or an event. */
data class FilterOption(val id: Long, val name: String)
