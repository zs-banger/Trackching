package app.trackching

/** What the bottom of Categories says the shares count. */
const val SharesExplained = "Shares count everything you've logged since your first transaction, not just this month."

/**
 * A category's share of all spending (or income) as a label: "—" when it has none,
 * "<1%" under one percent, otherwise the rounded whole percent.
 */
fun shareLabel(part: Long, all: Long): String {
    if (part <= 0L || all <= 0L) return "—"
    if (part * 100 < all) return "<1%"
    val rounded = (part * 200 + all) / (all * 2) // half rounds up
    return "${rounded.coerceAtMost(100)}%"
}

/** How much of the share bar to fill, from 0 to 1. */
fun shareFraction(part: Long, all: Long): Float =
    if (part <= 0L || all <= 0L) 0f else (part.toDouble() / all).toFloat().coerceIn(0f, 1f)

/** Everything logged on one kind, summed over every main (subs included). Negatives count as 0. */
fun allTotal(groups: List<CategoryGroup>): Long = groups.sumOf { maxOf(it.total, 0L) }
