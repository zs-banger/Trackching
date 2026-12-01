package app.trackching

import app.trackching.db.History
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

/*
 * P6-5 Heads up: the few things that most need attention right now, worked out on the phone.
 * Rules R1 to R12 are in p6-insights.md; their thresholds are in InsightRules.kt.
 * Everything here is pure: no database and no Compose, so each rule is unit tested with fixed inputs.
 */

/** The four tiers, most urgent first. */
enum class Tier(val label: String) { ActNow("Act now"), Soon("Soon"), Patterns("Patterns"), GoodToKnow("Good to know") }

/** Each rule, with the id its keys start with and its tier. */
enum class InsightRule(val id: String, val tier: Tier) {
    Overdue("overdue", Tier.ActNow), // R1
    DueToday("due-today", Tier.ActNow), // R2
    BelowZero("below-zero", Tier.ActNow), // R3
    Update("update", Tier.Soon), // P7-12: a new version is out, first in Soon
    DueSoon("due-soon", Tier.Soon), // R4
    RunningLow("running-low", Tier.Soon), // R5
    CategoryAbove("above-usual", Tier.Patterns), // R6
    SpendingAbove("spending-up", Tier.Patterns), // R7
    CheckAmount("check-amount", Tier.Patterns), // R8
    MonthClosed("month-closed", Tier.GoodToKnow), // R9
    SpendingBelow("spending-down", Tier.GoodToKnow), // R10
    Waiting("waiting", Tier.GoodToKnow), // R11
    Backup("backup", Tier.GoodToKnow), // R12
}

/** Where tapping a line goes. Home (P6-6) opens the screen for each one. */
sealed interface InsightTarget {
    data class Iou(val id: Long) : InsightTarget
    data object Ious : InsightTarget
    data object CheckIn : InsightTarget
    data class Account(val id: Long, val name: String) : InsightTarget
    data object Accounts : InsightTarget
    /** Transactions › Expenses › This month, filtered to a main category when there is one. */
    data class Spending(val categoryId: Long? = null, val name: String? = null) : InsightTarget
    data class Transaction(val id: Long) : InsightTarget
    data object MonthReview : InsightTarget
    data object Backup : InsightTarget
    /** P7-12: Home opens the update sheet itself: What's new, Later and Download. */
    data object Update : InsightTarget
}

/**
 * One line. [key] is rule + subject + period ("above-usual:cat-12:2026-11"), the same on every open.
 * [order] then [then] put lines in order inside a tier, smallest first. [amount] and [subject] feed grouped lines.
 */
data class Insight(
    val key: String,
    val rule: InsightRule,
    val title: String,
    val detail: String,
    val target: InsightTarget,
    val order: Long = 0,
    val then: Long = 0,
    val amount: Long = 0,
    val subject: String = "",
    /** P6-7: a grouped line's own lines, by key, so dismissing it dismisses each of them. Empty for a single line. */
    val parts: List<String> = emptyList(),
) {
    val tier: Tier get() = rule.tier

    /** The keys a dismiss saves: the line's own, or each grouped line's. */
    val keys: List<String> get() = parts.ifEmpty { listOf(key) }
}

/** An account as Heads up sees it. What a credit account holds is owed, so R3 and R5 skip them. */
data class InsightAccount(val id: Long, val name: String, val balance: Long, val credit: Boolean)

/** Everything the rules read. `Ledger.insightInput()` builds it from the database. */
data class InsightInput(
    val due: List<DueThing> = emptyList(),
    val accounts: List<InsightAccount> = emptyList(),
    val history: List<History> = emptyList(),
    /** Main expense categories by name, for keys and the Transactions filter. */
    val categoryIds: Map<String, Long> = emptyMap(),
    /** The due dates of what waits in the check-in. */
    val waiting: List<LocalDate> = emptyList(),
    val lastBackup: LocalDate? = null,
    val interest: List<InterestEntry> = emptyList(),
    val hidden: Boolean = false,
    val zone: TimeZone = TimeZone.UTC,
)

/**
 * Every line that applies [today], ranked and grouped. Home shows the first 3.
 * P6-7: lines in [dismissed] are left out before grouping, so a group only counts what's still showing.
 */
fun insightsOf(input: InsightInput, today: LocalDate, dismissed: Map<String, LocalDate> = emptyMap()): List<Insight> =
    ranked(insightLines(input, today).filterNot { isDismissed(it, dismissed, today) }, input.hidden)

/** Every line that applies [today], one per subject, before grouping and ranking. */
fun insightLines(input: InsightInput, today: LocalDate): List<Insight> =
    dueLines(input, today) + belowZero(input) + runningLow(input, today) +
        patterns(input, today) + checkAmounts(input, today) +
        listOfNotNull(monthClosed(input, today), spendingBelow(input, today), waiting(input, today), backup(input, today))

/** Groups each rule's lines and puts everything in order. */
fun ranked(lines: List<Insight>, hidden: Boolean): List<Insight> =
    lines.groupBy { it.rule }.values
        .map { sameRule -> if (sameRule.size == 1) sameRule.single() else grouped(sameRule, hidden) }
        .sortedWith(InsightOrder)

/** Tier first, then the rule's own order, then the key, so nothing jumps between opens. */
val InsightOrder: Comparator<Insight> =
    compareBy<Insight>({ it.tier.ordinal }, { it.order }, { it.then }, { it.key })

private fun money(centavos: Long, hidden: Boolean) = masked(formatAmount(centavos, AmountKind.Transfer), hidden)

private fun LocalDate.epochDay(): Long = toEpochDays()

private fun start(day: LocalDate, zone: TimeZone) = day.atStartOfDayIn(zone).toEpochMilliseconds()

/** "2026-11" */
private fun monthKey(day: LocalDate) = "${day.year}-${day.month.number.toString().padStart(2, '0')}"

/** "Wed, Dec 2" */
fun weekdayDay(day: LocalDate): String =
    day.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() } + ", " + monthDay(day)

// R1, R2, R4: things with a due date

private fun dueLines(input: InsightInput, today: LocalDate): List<Insight> = input.due.mapNotNull { t ->
    val days = today.daysUntil(t.due)
    val target = t.iouId?.let { InsightTarget.Iou(it) }
        ?: if (t.target == ReminderTarget.CheckIn) InsightTarget.CheckIn else InsightTarget.Ious
    fun line(rule: InsightRule, title: String, detail: String) =
        Insight("${rule.id}:${t.key}", rule, title, detail, target, t.due.epochDay(), -t.centavos, t.centavos, t.text)
    when {
        days < 0 -> line(InsightRule.Overdue, t.text, if (days == -1) "1 day overdue" else "${-days} days overdue")
        days == 0 -> line(InsightRule.DueToday, t.dueTitle, t.text)
        days <= DueSoonDays -> line(
            InsightRule.DueSoon, t.text,
            "Due ${weekdayDay(t.due)} · ${if (days == 1) "tomorrow" else "in $days days"}",
        )
        else -> null
    }
}

// R3: below zero

private fun belowZero(input: InsightInput): List<Insight> = input.accounts.filter { !it.credit && it.balance < 0 }.map { a ->
    Insight(
        "${InsightRule.BelowZero.id}:acc-${a.id}", InsightRule.BelowZero,
        "${a.name} is below zero",
        "${masked(formatAmount(a.balance, AmountKind.Expense), input.hidden)}. A transaction may be missing",
        InsightTarget.Account(a.id, a.name),
        order = Long.MAX_VALUE, then = a.balance, amount = a.balance, subject = a.name,
    )
}

// R5: running low

/** What an account spends a day lately, net of what came in. 0 or less: it isn't going down. */
fun paceOf(rows: List<History>, accountId: Long, from: Long, end: Long): Long {
    var out = 0L
    rows.filter { it.occurred_at in from until end }.forEach { r ->
        when {
            r.kind == "EXPENSE" && r.account_id == accountId -> out += r.centavos
            r.kind == "TRANSFER" && r.account_id == accountId -> out += r.centavos
            r.kind == "INCOME" && r.account_id == accountId -> out -= r.centavos
            r.kind == "TRANSFER" && r.to_account_id == accountId -> out -= r.centavos
        }
    }
    return out / RunningLowWindowDays
}

private fun runningLow(input: InsightInput, today: LocalDate): List<Insight> {
    val from = start(today.minus(RunningLowWindowDays - 1, DateTimeUnit.DAY), input.zone)
    val end = start(today.plus(1, DateTimeUnit.DAY), input.zone)
    return input.accounts.filter { !it.credit && it.balance > 0 }.mapNotNull { a ->
        val mine = input.history.filter { it.account_id == a.id || it.to_account_id == a.id }
        val first = mine.minOfOrNull { it.occurred_at } ?: return@mapNotNull null
        if (dayOf(first, input.zone).daysUntil(today) < RunningLowMinAgeDays) return@mapNotNull null
        val outgoing = mine.count {
            it.occurred_at in from until end && it.account_id == a.id && (it.kind == "EXPENSE" || it.kind == "TRANSFER")
        }
        if (outgoing < RunningLowMinOutgoing) return@mapNotNull null
        val pace = paceOf(mine, a.id, from, end)
        if (pace <= 0) return@mapNotNull null
        val days = a.balance / pace
        if (days > RunningLowDays) return@mapNotNull null
        val shown = days.coerceAtLeast(1)
        Insight(
            "${InsightRule.RunningLow.id}:acc-${a.id}", InsightRule.RunningLow,
            "${a.name} runs low in about ${if (shown == 1L) "1 day" else "$shown days"}",
            "${money(a.balance, input.hidden)} left · about ${money(pace, input.hidden)} a day lately",
            InsightTarget.Account(a.id, a.name),
            order = Long.MAX_VALUE, then = days, amount = a.balance, subject = a.name,
        )
    }
}

// R6, R7, R10: against the usual

/** Day 1 up to today's day of the month [monthsAgo] months back, cut at that month's end. Both included. */
fun sameDaysMonthsAgo(today: LocalDate, monthsAgo: Int): Pair<LocalDate, LocalDate> {
    val first = firstOfMonth(today).minus(monthsAgo, DateTimeUnit.MONTH)
    val lastDay = wholeMonth(first).second.day
    return first to LocalDate(first.year, first.month, minOf(today.day, lastDay))
}

/** This month so far, and the average of the same days of the last [UsualMonths] months. */
data class Usual(val now: Long, val usual: Long, val monthsWithSpending: Int) {
    /** Enough history to say what usual is. */
    val known: Boolean get() = monthsWithSpending >= UsualMinMonths && usual > 0
    val gap: Long get() = now - usual

    /** How far from usual, as a whole %. */
    val percent: Long get() = if (usual <= 0) 0 else ((if (gap < 0) -gap else gap) * 100 + usual / 2) / usual
}

fun usualOf(expenses: List<History>, today: LocalDate, zone: TimeZone): Usual {
    fun sum(days: Pair<LocalDate, LocalDate>) =
        inRange(expenses, start(days.first, zone) to start(days.second.plus(1, DateTimeUnit.DAY), zone)).sumOf { it.centavos }
    val now = sum(firstOfMonth(today) to today)
    val before = (1..UsualMonths).map { sum(sameDaysMonthsAgo(today, it)) }
    val total = before.sum()
    return Usual(now, (total * 2 + UsualMonths) / (UsualMonths * 2), before.count { it > 0 })
}

private fun patterns(input: InsightInput, today: LocalDate): List<Insight> {
    if (today.day < AboveUsualFromDay) return emptyList()
    val expenses = input.history.filter { it.kind == "EXPENSE" }
    val period = monthKey(today)
    val by = monthDay(today)

    val categories = expenses.groupBy { it.main_name ?: it.category_name }
        .mapNotNull { (name, rows) ->
            if (name == null) return@mapNotNull null
            val u = usualOf(rows, today, input.zone)
            if (!u.known || u.now * 100 < u.usual * CategoryAbovePercent || u.gap < CategoryAboveMin) null else name to u
        }
        .sortedWith(compareByDescending<Pair<String, Usual>> { it.second.gap }.thenBy { it.first })
        .take(CategoryAboveMax)
        .map { (name, u) ->
            val id = input.categoryIds[name]
            Insight(
                "${InsightRule.CategoryAbove.id}:${id?.let { "cat-$it" } ?: name}:$period", InsightRule.CategoryAbove,
                "$name is up ${u.percent}%",
                "${money(u.now, input.hidden)} so far · about ${money(u.gap, input.hidden)} more than usual by $by",
                InsightTarget.Spending(id, name),
                order = -u.gap, amount = u.gap, subject = name,
            )
        }

    val all = usualOf(expenses, today, input.zone)
    val explained = categories.sumOf { it.amount }
    val spending = if (
        all.known && all.now * 100 >= all.usual * SpendingAbovePercent && all.gap >= SpendingAboveMin &&
        explained * 100 < all.gap * SpendingExplainedPercent
    ) {
        Insight(
            "${InsightRule.SpendingAbove.id}:$period", InsightRule.SpendingAbove,
            "Spending is up ${all.percent}% this month",
            "${money(all.gap, input.hidden)} more than usual by $by",
            InsightTarget.Spending(), order = -all.gap, amount = all.gap,
        )
    } else null
    return categories + listOfNotNull(spending)
}

private fun spendingBelow(input: InsightInput, today: LocalDate): Insight? {
    if (today.day < BelowUsualFromDay) return null
    val u = usualOf(input.history.filter { it.kind == "EXPENSE" }, today, input.zone)
    if (!u.known || u.now * 100 > u.usual * SpendingBelowPercent || -u.gap < SpendingBelowMin) return null
    return Insight(
        "${InsightRule.SpendingBelow.id}:${monthKey(today)}", InsightRule.SpendingBelow,
        "Spending is down ${u.percent}% this month",
        "${money(-u.gap, input.hidden)} less than usual by ${monthDay(today)}",
        InsightTarget.Spending(), order = 10, amount = -u.gap,
    )
}

// R8: check this amount

/** The middle value; the average of the two middle ones when the count is even. */
fun medianOf(values: List<Long>): Long {
    val sorted = values.sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
}

private fun checkAmounts(input: InsightInput, today: LocalDate): List<Insight> {
    val zone = input.zone
    val expenses = input.history.filter { it.kind == "EXPENSE" }
    val recentFrom = start(today.minus(CheckAmountDays - 1, DateTimeUnit.DAY), zone)
    val windowFrom = start(today.minus(CheckAmountWindowDays - 1, DateTimeUnit.DAY), zone)
    val end = start(today.plus(1, DateTimeUnit.DAY), zone)
    return expenses.filter { it.occurred_at in recentFrom until end && it.centavos >= CheckAmountMin }.mapNotNull { e ->
        val main = e.main_name ?: e.category_name ?: return@mapNotNull null
        val others = expenses.filter {
            it.id != e.id && (it.main_name ?: it.category_name) == main && it.occurred_at in windowFrom until end
        }
        if (others.size < CheckAmountMinCount) return@mapNotNull null
        val median = medianOf(others.map { it.centavos })
        if (e.centavos < median * CheckAmountTimes) return@mapNotNull null
        val day = dayOf(e.occurred_at, zone)
        val dayWord = when (day.daysUntil(today)) {
            0 -> "Today"
            1 -> "Yesterday"
            else -> monthDay(day)
        }
        val name = e.category_name ?: main
        Insight(
            "${InsightRule.CheckAmount.id}:txn-${e.id}", InsightRule.CheckAmount,
            "Check this: ${money(e.centavos, input.hidden)} on $name",
            "$dayWord · your usual $main is about ${money(median, input.hidden)}",
            InsightTarget.Transaction(e.id),
            order = -(e.centavos - median), amount = e.centavos, subject = name,
        )
    }
}

// R9: month closed

private fun monthClosed(input: InsightInput, today: LocalDate): Insight? {
    if (today.day > MonthClosedDays) return null
    val last = firstOfMonth(today).minus(1, DateTimeUnit.MONTH)
    val flow = flowOf(inRange(input.history, monthMillis(last, input.zone)))
    if (flow.count == 0) return null
    val rate = savingsRate(flow)?.let { " · saved $it%" }.orEmpty()
    val interest = interestIn(input.interest, last, input.zone).earned
    val interestPart = if (interest > 0) " · ${money(interest, input.hidden)} interest" else ""
    return Insight(
        "${InsightRule.MonthClosed.id}:${monthKey(last)}", InsightRule.MonthClosed,
        "${last.month.name.lowercase().replaceFirstChar { it.uppercase() }} is in",
        "Spent ${money(flow.expenses, input.hidden)} · earned ${money(flow.income, input.hidden)}$rate$interestPart",
        InsightTarget.MonthReview, order = 9,
    )
}

// R11: waiting a while

private fun waiting(input: InsightInput, today: LocalDate): Insight? {
    val old = input.waiting.filter { it.daysUntil(today) >= WaitingDays }
    val oldest = old.minOrNull() ?: return null
    val since = if (oldest.daysUntil(today) < 7) oldest.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    else monthDay(oldest)
    return Insight(
        "${InsightRule.Waiting.id}:$oldest", InsightRule.Waiting,
        if (old.size == 1) "1 thing has waited since $since" else "${old.size} things have waited since $since",
        "Repeats and payments wait for your OK",
        InsightTarget.CheckIn, order = 11,
    )
}

// R12: backup

private fun backup(input: InsightInput, today: LocalDate): Insight? {
    val age = input.lastBackup?.daysUntil(today)
    if (age != null && age < BackupDays) return null
    return Insight(
        "${InsightRule.Backup.id}:${input.lastBackup ?: "none"}", InsightRule.Backup,
        if (age == null) "No backup yet" else "Last backup $age days ago",
        "Save a copy in Settings",
        InsightTarget.Backup, order = 12,
    )
}

// Grouping

/** Two or more lines from one rule become one, so a busy rule can't fill every slot. */
private fun grouped(lines: List<Insight>, hidden: Boolean): Insight {
    val sorted = lines.sortedWith(InsightOrder)
    val first = sorted.first()
    val n = lines.size
    val total = lines.sumOf { it.amount }
    val names = sorted.map { it.subject }.filter { it.isNotBlank() }.distinct().joinToString(", ")
    val dueTarget = if (lines.all { it.target == InsightTarget.CheckIn }) InsightTarget.CheckIn else InsightTarget.Ious
    val (title, detail, target) = when (first.rule) {
        InsightRule.Overdue -> Triple("$n things are overdue", "${money(total, hidden)} in all", dueTarget)
        InsightRule.DueToday -> Triple("$n things are due today", "${money(total, hidden)} in all", dueTarget)
        InsightRule.DueSoon -> Triple(
            "$n things are due soon",
            "${money(total, hidden)} in all · first on ${weekdayDay(LocalDate.fromEpochDays(first.order))}",
            dueTarget,
        )
        InsightRule.BelowZero -> Triple("$n accounts are below zero", names, InsightTarget.Accounts)
        InsightRule.RunningLow -> Triple("$n accounts are running low", names, InsightTarget.Accounts)
        InsightRule.CategoryAbove -> Triple("$n categories are above usual", names, InsightTarget.Spending())
        InsightRule.CheckAmount -> Triple("Check $n amounts", names, InsightTarget.Spending())
        else -> return first // the other rules make one line at most
    }
    return Insight(
        "${first.rule.id}:group:" + sorted.joinToString("+") { it.key.removePrefix("${first.rule.id}:") },
        first.rule, title, detail, target, first.order, first.then, total, names,
        parts = sorted.map { it.key },
    )
}
