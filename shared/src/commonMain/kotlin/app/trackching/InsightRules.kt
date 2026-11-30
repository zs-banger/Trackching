package app.trackching

/*
 * P6-5: every threshold Heads up uses, in one place, so tuning one is a one-line change.
 * The rules themselves are in p6-insights.md and Insights.kt. Amounts are in centavos.
 */

/** R4: due in 1 to this many days. */
const val DueSoonDays = 3

/** R5: an account needs this many days of history before it can run low. */
const val RunningLowMinAgeDays = 14

/** R5: and at least this many outgoing transactions in the window. */
const val RunningLowMinOutgoing = 5

/** R5: the pace is worked out over this many days. */
const val RunningLowWindowDays = 30

/** R5: runs low when the balance lasts this many days or fewer at the pace. */
const val RunningLowDays = 7

/** R6, R7: quiet before this day of the month, when a few days say little. */
const val AboveUsualFromDay = 7

/** R10: quiet before this day of the month. */
const val BelowUsualFromDay = 15

/** R6, R7, R10: "usual" is the same days of this many earlier months. */
const val UsualMonths = 3

/** R6, R7, R10: and needs spending in at least this many of them. */
const val UsualMinMonths = 2

/** R6: a category fires at usual × 1.3 … */
const val CategoryAbovePercent = 130

/** … and at least ₱ 500 above it. */
const val CategoryAboveMin = 500_00L

/** R6: at most this many categories show. */
const val CategoryAboveMax = 2

/** R7: all spending fires at usual × 1.2 … */
const val SpendingAbovePercent = 120

/** … and at least ₱ 1,000 above it. */
const val SpendingAboveMin = 1_000_00L

/** R7 stays quiet when the R6 lines explain this share of its gap, in %. */
const val SpendingExplainedPercent = 70

/** R10: spending fires at usual × 0.8 … */
const val SpendingBelowPercent = 80

/** … and at least ₱ 1,000 below it. */
const val SpendingBelowMin = 1_000_00L

/** R8: expenses from the last this-many days are checked. */
const val CheckAmountDays = 3

/** R8: against the category's median over this many days. */
const val CheckAmountWindowDays = 90

/** R8: fires at this many times the median … */
const val CheckAmountTimes = 5

/** … and at least ₱ 1,000. */
const val CheckAmountMin = 1_000_00L

/** R8: needs at least this many expenses in the category to know its usual. */
const val CheckAmountMinCount = 10

/** R9: shows on days 1 to this of a month. */
const val MonthClosedDays = 5

/** R11: nudges about check-in items that have waited this many days or more. */
const val WaitingDays = 2

/** R12: same as the monthly backup reminder. */
const val BackupDays = 30
