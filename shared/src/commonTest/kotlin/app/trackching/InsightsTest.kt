package app.trackching

import app.trackching.db.History
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InsightsTest {

    private val zone = TimeZone.of("Asia/Manila")
    private val today = LocalDate(2026, 11, 20) // a Friday
    private fun d(m: Int, day: Int, y: Int = 2026) = LocalDate(y, m, day)
    private fun at(day: LocalDate, h: Int = 12) = LocalDateTime(day.year, day.month, day.day, h, 0).toInstant(zone).toEpochMilliseconds()

    private var nextId = 1L
    private fun expense(
        centavos: Long,
        day: LocalDate,
        category: String = "Groceries",
        main: String? = "Food",
        account: Long = 1,
    ) = History(nextId++, "EXPENSE", centavos, at(day), category, "GCash", null, account, null, main, null, "", 0, null)

    private fun row(kind: String, centavos: Long, day: LocalDate, account: Long = 1, to: Long? = null) =
        History(nextId++, kind, centavos, at(day), null, "GCash", null, account, to, null, null, "", 0, null)

    /** No backup line, so a test only sees the rule it's about. */
    private fun input(
        history: List<History> = emptyList(),
        due: List<DueThing> = emptyList(),
        accounts: List<InsightAccount> = emptyList(),
        waiting: List<LocalDate> = emptyList(),
        lastBackup: LocalDate? = today,
        hidden: Boolean = false,
        interest: List<InterestEntry> = emptyList(),
    ) = InsightInput(due, accounts, history, mapOf("Food" to 12L, "Transport" to 13L), waiting, lastBackup, interest, hidden, zone)

    private fun rules(i: InsightInput, on: LocalDate = today) = insightsOf(i, on).map { it.rule }

    // R1, R2, R4

    private fun thing(key: String, due: LocalDate, centavos: Long = 500_00, iou: Long? = 7, target: ReminderTarget = ReminderTarget.Ious) =
        DueThing(key, due, "IOU due today", "You owe Maria ₱ 5.00", target, "IOU overdue", centavos, iou)

    @Test
    fun overdueDueTodayAndDueSoon() {
        val lines = insightsOf(input(due = listOf(thing("a", d(11, 17)))), today)
        assertEquals(InsightRule.Overdue, lines.single().rule)
        assertEquals("3 days overdue", lines.single().detail)
        assertEquals(InsightTarget.Iou(7), lines.single().target)
        assertEquals("overdue:a", lines.single().key)

        val dueToday = insightsOf(input(due = listOf(thing("b", today))), today).single()
        assertEquals(InsightRule.DueToday, dueToday.rule)
        assertEquals("IOU due today", dueToday.title)

        val soon = insightsOf(input(due = listOf(thing("c", d(11, 23)))), today).single()
        assertEquals(InsightRule.DueSoon, soon.rule)
        assertEquals("Due Mon, Nov 23 · in 3 days", soon.detail)
        assertEquals("Due Sat, Nov 21 · tomorrow", insightsOf(input(due = listOf(thing("c", d(11, 21)))), today).single().detail)
    }

    @Test
    fun fourDaysAwayIsNotDueSoon() {
        assertTrue(insightsOf(input(due = listOf(thing("c", d(11, 24)))), today).isEmpty())
    }

    @Test
    fun aPartOpensTheCheckIn() {
        val line = insightsOf(input(due = listOf(thing("p", d(11, 19), iou = null, target = ReminderTarget.CheckIn))), today).single()
        assertEquals(InsightTarget.CheckIn, line.target)
        assertEquals("1 day overdue", line.detail)
    }

    // R3

    @Test
    fun belowZeroSkipsCreditAccounts() {
        val lines = insightsOf(
            input(accounts = listOf(InsightAccount(1, "GCash", -120_00, false), InsightAccount(2, "BPI Card", -5_000_00, true))),
            today,
        )
        assertEquals("GCash is below zero", lines.single().title)
        assertEquals("− ₱ 120.00. A transaction may be missing", lines.single().detail)
        assertTrue(insightsOf(input(accounts = listOf(InsightAccount(1, "GCash", 0, false))), today).isEmpty())
    }

    // R5

    /** 10 spends of ₱ 300 in the last 30 days and an old first transaction: ₱ 100 a day. */
    private fun spender(): List<History> =
        listOf(row("INCOME", 10_000_00, d(9, 1))) + (0 until 10).map { expense(300_00, today.minus(it * 3, DateTimeUnit.DAY), main = null) }

    @Test
    fun runningLowAtSevenDays() {
        val at7 = insightsOf(input(history = spender(), accounts = listOf(InsightAccount(1, "GCash", 700_00, false))), today)
        assertEquals("GCash runs low in about 7 days", at7.single().title)
        assertEquals("₱ 700.00 left · about ₱ 100.00 a day lately", at7.single().detail)
        assertTrue(insightsOf(input(history = spender(), accounts = listOf(InsightAccount(1, "GCash", 800_00, false))), today).isEmpty())
    }

    @Test
    fun runningLowNeedsHistory() {
        val young = (0 until 10).map { expense(300_00, today.minus(it, DateTimeUnit.DAY), main = null) } // first one 9 days ago
        assertTrue(insightsOf(input(history = young, accounts = listOf(InsightAccount(1, "GCash", 100_00, false))), today).isEmpty())
        val few = listOf(row("INCOME", 1_000_00, d(9, 1))) + (0 until 4).map { expense(3_000_00, today.minus(it, DateTimeUnit.DAY), main = null) }
        assertTrue(insightsOf(input(history = few, accounts = listOf(InsightAccount(1, "GCash", 100_00, false))), today).isEmpty())
        assertTrue(insightsOf(input(history = spender(), accounts = listOf(InsightAccount(1, "Card", 100_00, true))), today).isEmpty())
    }

    @Test
    fun theFirstTransactionIsAtLeastFourteenDaysOld() {
        val at14 = (0 until 10).map { expense(300_00, today.minus(it, DateTimeUnit.DAY), main = null) } + row("INCOME", 1_00, today.minus(14, DateTimeUnit.DAY))
        assertEquals(1, insightsOf(input(history = at14, accounts = listOf(InsightAccount(1, "GCash", 100_00, false))), today).size)
        val at13 = (0 until 10).map { expense(300_00, today.minus(it, DateTimeUnit.DAY), main = null) } + row("INCOME", 1_00, today.minus(13, DateTimeUnit.DAY))
        assertTrue(insightsOf(input(history = at13, accounts = listOf(InsightAccount(1, "GCash", 100_00, false))), today).isEmpty())
    }

    @Test
    fun paceIsNetOfMoneyComingIn() {
        val rows = listOf(
            row("EXPENSE", 3_000_00, today), row("TRANSFER", 1_000_00, today, account = 1, to = 2),
            row("INCOME", 500_00, today), row("TRANSFER", 500_00, today, account = 2, to = 1),
            row("ADJUSTMENT", 9_000_00, today),
        )
        assertEquals(100_00, paceOf(rows, 1, Long.MIN_VALUE, Long.MAX_VALUE)) // (3,000 + 1,000 − 500 − 500) ÷ 30
    }

    // R6, R7, R10

    /** The same days of Aug, Sep and Oct at ₱ [usual] each, and this month at ₱ [now]. */
    private fun months(now: Long, usual: Long, category: String = "Groceries", main: String? = "Food", on: LocalDate = today) =
        (1..3).map { expense(usual, sameDaysMonthsAgo(on, it).first, category, main) } + expense(now, firstOfMonth(on), category, main)

    @Test
    fun aCategoryAboveUsual() {
        val lines = insightsOf(input(history = months(now = 2_600_00, usual = 2_000_00)), today)
        val food = lines.first { it.rule == InsightRule.CategoryAbove }
        assertEquals("Food is up 30%", food.title)
        assertEquals("₱ 2,600.00 so far · about ₱ 600.00 more than usual by Nov 20", food.detail)
        assertEquals("above-usual:cat-12:2026-11", food.key)
        assertEquals(InsightTarget.Spending(12, "Food"), food.target)
    }

    @Test
    fun aCategoryJustUnderIsQuiet() {
        assertFalse(InsightRule.CategoryAbove in rules(input(history = months(now = 2_599_00, usual = 2_000_00)))) // 1 centavo under 130%
        assertFalse(InsightRule.CategoryAbove in rules(input(history = months(now = 1_299_00, usual = 999_00)))) // 30% up, but under ₱ 500
    }

    @Test
    fun aCategoryNeedsTwoMonthsOfHistory() {
        val one = listOf(expense(1_000_00, sameDaysMonthsAgo(today, 1).first), expense(9_000_00, firstOfMonth(today)))
        assertTrue(insightsOf(input(history = one), today).isEmpty())
    }

    @Test
    fun atMostTwoCategories() {
        val rows = months(3_000_00, 1_000_00, "Groceries", "Food") +
            months(4_000_00, 1_000_00, "Grab", "Transport") +
            months(5_000_00, 1_000_00, "Movies", null)
        val shown = insightsOf(input(history = rows), today).filter { it.rule == InsightRule.CategoryAbove }
        assertEquals(1, shown.size) // the two lines are grouped
        assertEquals("2 categories are above usual", shown.single().title)
        assertEquals("Movies, Transport", shown.single().detail) // the biggest gaps
    }

    @Test
    fun spendingAboveUsualWhenNoCategoryExplainsIt() {
        // Six categories each up ₱ 400: none fires alone, but spending is up ₱ 2,400 (20%).
        val rows = (1..6).flatMap { months(2_400_00, 2_000_00, "Cat $it", null) }
        val line = insightsOf(input(history = rows), today).single()
        assertEquals(InsightRule.SpendingAbove, line.rule)
        assertEquals("Spending is up 20% this month", line.title)
        assertEquals("₱ 2,400.00 more than usual by Nov 20", line.detail)
    }

    @Test
    fun spendingAboveStaysQuietWhenACategoryExplainsIt() {
        val rows = months(4_000_00, 2_000_00) + months(1_000_00, 1_000_00, "Grab", "Transport")
        assertEquals(listOf(InsightRule.CategoryAbove), rules(input(history = rows)))
    }

    @Test
    fun theFirstSixDaysAreQuiet() {
        val day6 = d(11, 6)
        val rows = months(9_000_00, 1_000_00, on = day6)
        assertTrue(insightsOf(input(history = rows), day6).none { it.rule.tier == Tier.Patterns })
        assertTrue(InsightRule.CategoryAbove in rules(input(history = months(9_000_00, 1_000_00, on = d(11, 7))), d(11, 7)))
    }

    @Test
    fun spendingBelowUsualFromDayFifteen() {
        val rows = months(now = 4_000_00, usual = 5_000_00)
        val line = insightsOf(input(history = rows), today).single()
        assertEquals("Spending is down 20% this month", line.title)
        assertEquals("₱ 1,000.00 less than usual by Nov 20", line.detail)
        assertTrue(insightsOf(input(history = months(4_000_00, 5_000_00, on = d(11, 14))), d(11, 14)).isEmpty())
        assertTrue(insightsOf(input(history = months(4_001_00, 5_000_00)), today).isEmpty()) // just over 80%
    }

    @Test
    fun theThirtyFirstComparesWithShorterMonths() {
        val day31 = d(12, 31)
        assertEquals(d(11, 1) to d(11, 30), sameDaysMonthsAgo(day31, 1))
        assertEquals(d(10, 1) to d(10, 31), sameDaysMonthsAgo(day31, 2))
        assertEquals(d(2, 1) to d(2, 28), sameDaysMonthsAgo(d(3, 31), 1))
        assertEquals(d(2, 1, 2028) to d(2, 29, 2028), sameDaysMonthsAgo(d(3, 31, 2028), 1))
        // Nov 30 is in the usual for Dec 31, so its spending counts.
        val rows = listOf(expense(1_000_00, d(11, 30)), expense(1_000_00, d(10, 31)), expense(1_000_00, d(9, 30)), expense(5_000_00, day31))
        assertEquals(Usual(5_000_00, 1_000_00, 3), usualOf(rows, day31, zone))
    }

    // R8

    private fun meals(n: Int, centavos: Long = 150_00) = (1..n).map { expense(centavos, today.minus(10 + it, DateTimeUnit.DAY), "Meals", "Food") }

    @Test
    fun checkThisAmount() {
        val big = expense(1_000_00, today.minus(1, DateTimeUnit.DAY), "Meals", "Food")
        val line = insightsOf(input(history = meals(10, 200_00) + big), today).single()
        assertEquals("Check this: ₱ 1,000.00 on Meals", line.title)
        assertEquals("Yesterday · your usual Food is about ₱ 200.00", line.detail)
        assertEquals(InsightTarget.Transaction(big.id), line.target)
    }

    @Test
    fun checkThisAmountNeedsTenAndFiveTimesAndAThousand() {
        val big = expense(1_000_00, today, "Meals", "Food")
        assertTrue(insightsOf(input(history = meals(9, 200_00) + big), today).isEmpty())
        assertTrue(insightsOf(input(history = meals(10, 201_00) + big), today).isEmpty()) // under 5 times
        assertTrue(insightsOf(input(history = meals(10, 100_00) + expense(999_00, today, "Meals", "Food")), today).isEmpty())
        val old = expense(5_000_00, today.minus(3, DateTimeUnit.DAY), "Meals", "Food") // 4 days back counting today
        assertTrue(insightsOf(input(history = meals(10) + old), today).isEmpty())
    }

    @Test
    fun medians() {
        assertEquals(3, medianOf(listOf(5, 1, 3)))
        assertEquals(2, medianOf(listOf(1, 2, 3, 4)))
    }

    // R9

    @Test
    fun monthClosedOnDaysOneToFive() {
        val rows = listOf(row("INCOME", 22_000_00, d(10, 3)), row("EXPENSE", 18_400_00, d(10, 10)))
        val interest = listOf(InterestEntry(at(d(10, 31)), 32_10, earned = true, "MariBank"))
        val line = insightsOf(input(history = rows, interest = interest), d(11, 5)).single()
        assertEquals("October is in", line.title)
        assertEquals("Spent ₱ 18,400.00 · earned ₱ 22,000.00 · saved 16% · ₱ 32.10 interest", line.detail)
        assertEquals("month-closed:2026-10", line.key)
        assertEquals(InsightTarget.MonthReview, line.target)
        assertTrue(insightsOf(input(history = rows), d(11, 6)).isEmpty())
        assertTrue(insightsOf(input(history = listOf(row("TRANSFER", 1_00, d(10, 3)))), d(11, 1)).isEmpty())
    }

    // R11, R12

    @Test
    fun waitingTwoDaysOrMore() {
        val line = insightsOf(input(waiting = listOf(d(11, 18), d(11, 19), d(11, 16))), today).single()
        assertEquals("2 things have waited since Mon", line.title)
        assertTrue(insightsOf(input(waiting = listOf(d(11, 19), today)), today).isEmpty())
    }

    @Test
    fun backupAtThirtyDays() {
        assertEquals("Last backup 30 days ago", insightsOf(input(lastBackup = d(10, 21)), today).single().title)
        assertTrue(insightsOf(input(lastBackup = d(10, 22)), today).isEmpty())
        assertEquals("No backup yet", insightsOf(input(lastBackup = null), today).single().title)
    }

    // Ranking and grouping

    @Test
    fun tiersComeInOrder() {
        val lines = insightsOf(
            input(
                due = listOf(thing("soon", d(11, 22)), thing("late", d(11, 18))),
                accounts = listOf(InsightAccount(1, "GCash", -1_00, false)),
                lastBackup = null,
            ),
            today,
        )
        assertEquals(listOf(InsightRule.Overdue, InsightRule.BelowZero, InsightRule.DueSoon, InsightRule.Backup), lines.map { it.rule })
    }

    @Test
    fun oneRuleWithManyLinesIsGrouped() {
        val due = listOf(thing("a", d(11, 18), 500_00), thing("b", d(11, 15), 1_000_00), thing("c", d(11, 19), 800_00))
        val line = insightsOf(input(due = due), today).single()
        assertEquals("3 things are overdue", line.title)
        assertEquals("₱ 2,300.00 in all", line.detail)
        assertEquals(InsightTarget.Ious, line.target)
        assertEquals("overdue:group:b+a+c", line.key) // oldest first
    }

    @Test
    fun dueThingsOldestFirstThenBigger() {
        val due = listOf(thing("small", d(11, 22), 100_00), thing("big", d(11, 22), 900_00), thing("later", d(11, 23), 5_000_00))
        val line = insightsOf(input(due = due), today).single()
        assertEquals("due-soon:group:big+small+later", line.key)
        assertEquals("₱ 6,000.00 in all · first on Sun, Nov 22", line.detail)
    }

    @Test
    fun theOrderIsTheSameEveryTime() {
        val i = input(due = listOf(thing("x", d(11, 18))), accounts = listOf(InsightAccount(3, "BDO", -1_00, false)), lastBackup = null)
        assertEquals(insightsOf(i, today), insightsOf(i.copy(due = i.due.reversed()), today))
    }

    @Test
    fun amountsAreMaskedWhenHidden() {
        val lines = insightsOf(
            input(due = listOf(thing("a", d(11, 18)), thing("b", d(11, 17))), accounts = listOf(InsightAccount(1, "GCash", -120_00, false)), hidden = true),
            today,
        )
        assertTrue(lines.none { "₱ 1" in it.title || "₱ 1" in it.detail || "₱ 5" in it.detail }, lines.toString())
        assertTrue(lines.any { MaskedAmount in it.detail })
    }

    @Test
    fun nothingToSay() {
        assertTrue(insightsOf(input(), today).isEmpty())
        assertNull(insightsOf(input(), today).firstOrNull())
    }
}
