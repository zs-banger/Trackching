package app.trackching

import kotlinx.datetime.LocalDate

/*
 * P6-6, P6-7: what the HEADS UP box on Home shows, and the lines you've dismissed.
 * Pure, like Insights.kt: the box only draws what these return.
 */

/** Home shows this many lines. The rest are under SEE ALL. */
const val HeadsUpShown = 3

/** The setting that holds the dismissed lines, one "key|2026-11-30" per line. */
const val DismissedSetting = "heads_up_dismissed"

/** One setting per rule holds its counts: "heads_up_count_overdue" = "12,3,1" (shown, tapped, dismissed). */
const val CountSettingPrefix = "heads_up_count_"

/** The rule a key belongs to: every key starts with its rule's id and a colon. */
fun ruleOfKey(key: String): InsightRule? = InsightRule.entries.find { key.startsWith(it.id + ":") }

/** Act now and Soon lines come back the next day if they're still true. The others stay hidden until their key changes. */
fun comesBack(tier: Tier): Boolean = tier == Tier.ActNow || tier == Tier.Soon

/** Hidden by a dismiss: an Act now or Soon line only on the day it was dismissed, any other line for good. */
fun isDismissed(line: Insight, dismissed: Map<String, LocalDate>, today: LocalDate): Boolean {
    val day = dismissed[line.key] ?: return false
    return !comesBack(line.tier) || day >= today
}

/**
 * The dismissed lines still worth keeping: their line still applies (its key is in [current]),
 * and an Act now or Soon line was dismissed today. The rest would never hide anything again.
 */
fun pruneDismissed(dismissed: Map<String, LocalDate>, current: Set<String>, today: LocalDate): Map<String, LocalDate> =
    dismissed.filter { (key, day) ->
        val rule = ruleOfKey(key) ?: return@filter false
        key in current && (!comesBack(rule.tier) || day >= today)
    }

/** Reads [DismissedSetting]. A line that can't be read is skipped. */
fun parseDismissed(text: String?): Map<String, LocalDate> =
    text.orEmpty().lines().mapNotNull { line ->
        val key = line.substringBeforeLast("|", "")
        val day = runCatching { LocalDate.parse(line.substringAfterLast("|")) }.getOrNull()
        if (key.isBlank() || day == null) null else key to day
    }.toMap()

/** Writes [DismissedSetting], sorted, so the same lines always save the same text. */
fun dismissedText(dismissed: Map<String, LocalDate>): String =
    dismissed.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}|${it.value}" }

/** P6-7: how often a rule's lines were shown on Home, tapped and dismissed. Kept on the phone for tuning later. */
data class InsightCounts(val shown: Long = 0, val tapped: Long = 0, val dismissed: Long = 0)

enum class Counted { Shown, Tapped, Dismissed }

fun parseCounts(text: String?): InsightCounts {
    val n = text.orEmpty().split(",").map { it.trim().toLongOrNull() ?: 0L }
    return InsightCounts(n.getOrElse(0) { 0 }, n.getOrElse(1) { 0 }, n.getOrElse(2) { 0 })
}

fun countsText(counts: InsightCounts): String = "${counts.shown},${counts.tapped},${counts.dismissed}"

/** Adds [by] (−1 for Undo) to one count. Never below 0. */
fun InsightCounts.plus(what: Counted, by: Long = 1): InsightCounts = when (what) {
    Counted.Shown -> copy(shown = (shown + by).coerceAtLeast(0))
    Counted.Tapped -> copy(tapped = (tapped + by).coerceAtLeast(0))
    Counted.Dismissed -> copy(dismissed = (dismissed + by).coerceAtLeast(0))
}

/** SEE ALL's sheet: every line under its tier, in order. Tiers with nothing are left out. */
fun byTier(lines: List<Insight>): List<Pair<Tier, List<Insight>>> =
    Tier.entries.mapNotNull { tier -> lines.filter { it.tier == tier }.takeIf { it.isNotEmpty() }?.let { tier to it } }

/** "SEE ALL (5)" when there are more than [HeadsUpShown] lines, otherwise null. */
fun seeAllLabel(count: Int): String? = if (count > HeadsUpShown) "See all ($count)" else null

private val MoneyPattern = Regex("""(− |\+ )?₱ ([0-9,]+)\.([0-9]{2})""")

/**
 * What TalkBack reads for a line, as one item with its tier:
 * "Act now: You owe Maria 500 pesos, 3 days overdue". Amounts are said in words, and hidden ones as "amount hidden".
 */
fun spokenInsight(line: Insight): String {
    fun say(text: String) = MoneyPattern.replace(text.replace(MaskedAmount, "amount hidden")) { m ->
        val pesos = m.groupValues[2].replace(",", "").toLongOrNull() ?: 0
        val cents = m.groupValues[3].toLongOrNull() ?: 0
        val kind = when (m.groupValues[1]) {
            "− " -> AmountKind.Expense
            "+ " -> AmountKind.Income
            else -> AmountKind.Transfer
        }
        spokenAmount(pesos * 100 + cents, kind)
    }.replace(" · ", ", ")
    return "${line.tier.label}: ${say(line.title)}, ${say(line.detail)}"
}
