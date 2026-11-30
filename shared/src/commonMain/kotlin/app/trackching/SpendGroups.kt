package app.trackching

/**
 * P6-14: how much of a main expense category's spending I can change.
 * `dbName` is what the category table keeps in `spend_group`.
 */
enum class SpendGroup(val dbName: String, val label: String, val hint: String) {
    Variable("VARIABLE", "Variable", "Changes month to month, like food or shopping"),
    Fixed("FIXED", "Fixed", "About the same every month, like rent or bills"),
    NonMonthly("NON_MONTHLY", "Non-monthly", "Once in a while, like insurance or school fees");

    companion object {
        /** Anything unknown is Variable, like an old backup or a category the app made. */
        fun of(dbName: String?): SpendGroup = entries.firstOrNull { it.dbName == dbName } ?: Variable
    }
}

/** One group's header on Categories: its main categories, their total, and its share of all spending. */
data class SpendSection(val group: SpendGroup, val categories: List<CategoryGroup>, val total: Long, val share: String)

/**
 * The main expense categories under their group's header, Variable first, then Fixed, then Non-monthly.
 * Each group keeps the categories' own order. Groups with no categories are left out.
 * [groupOf] maps a main's id to its group; a missing one is Variable. Pure, so it's easy to test.
 */
fun spendSections(groups: List<CategoryGroup>, groupOf: Map<Long, SpendGroup>): List<SpendSection> {
    val all = allTotal(groups)
    return SpendGroup.entries.mapNotNull { group ->
        val inIt = groups.filter { (groupOf[it.main.id] ?: SpendGroup.Variable) == group }
        if (inIt.isEmpty()) null
        else inIt.sumOf { maxOf(it.total, 0L) }.let { total -> SpendSection(group, inIt, total, shareLabel(total, all)) }
    }
}

/** "62% of all spending", or "None yet" when nothing was spent. */
fun shareOfSpending(share: String): String = if (share == "—") "None yet" else "$share of all spending"
