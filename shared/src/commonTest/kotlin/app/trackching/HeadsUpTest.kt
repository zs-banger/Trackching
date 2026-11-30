package app.trackching

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HeadsUpTest {

    private val today = LocalDate(2026, 11, 20)
    private val yesterday = LocalDate(2026, 11, 19)

    private fun line(key: String, rule: InsightRule, title: String = "Title", detail: String = "Detail") =
        Insight(key, rule, title, detail, InsightTarget.Ious)

    private fun thing(key: String, due: LocalDate, centavos: Long = 500_00) =
        DueThing(key, due, "IOU due today", "You owe Maria ₱ 5.00", ReminderTarget.Ious, "IOU overdue", centavos, 7)

    /** Two overdue IOUs and a backup line, so grouping and the other tiers both show. */
    private fun input() = InsightInput(
        due = listOf(thing("a", LocalDate(2026, 11, 17)), thing("b", LocalDate(2026, 11, 18))),
        lastBackup = null,
        zone = TimeZone.UTC,
    )

    // P6-7: when a dismissed line comes back

    @Test
    fun actNowAndSoonComeBackTheNextDay() {
        val overdue = line("overdue:a", InsightRule.Overdue)
        val low = line("running-low:acc-1", InsightRule.RunningLow)
        assertTrue(isDismissed(overdue, mapOf(overdue.key to today), today))
        assertFalse(isDismissed(overdue, mapOf(overdue.key to yesterday), today))
        assertTrue(isDismissed(low, mapOf(low.key to today), today))
        assertFalse(isDismissed(low, mapOf(low.key to yesterday), today))
    }

    @Test
    fun patternsAndGoodToKnowStayHiddenUntilTheKeyChanges() {
        val up = line("above-usual:cat-12:2026-11", InsightRule.CategoryAbove)
        assertTrue(isDismissed(up, mapOf(up.key to LocalDate(2026, 11, 8)), today))
        // a new month is a new key, so it shows again
        assertFalse(isDismissed(line("above-usual:cat-12:2026-12", InsightRule.CategoryAbove), mapOf(up.key to today), today))
        val backup = line("backup:none", InsightRule.Backup)
        assertTrue(isDismissed(backup, mapOf(backup.key to LocalDate(2026, 10, 1)), today))
    }

    @Test
    fun notDismissedShows() {
        assertFalse(isDismissed(line("overdue:a", InsightRule.Overdue), emptyMap(), today))
    }

    @Test
    fun pruningForgetsWhatNoLongerApplies() {
        val dismissed = mapOf(
            "overdue:a" to today, // still true, dismissed today: kept
            "overdue:b" to yesterday, // would come back anyway: dropped
            "above-usual:cat-12:2026-10" to LocalDate(2026, 10, 9), // last month's key: dropped
            "above-usual:cat-12:2026-11" to LocalDate(2026, 11, 9), // still true: kept
            "backup:none" to today, // no longer applies (a backup was made): dropped
            "made-up:1" to today, // not a rule: dropped
        )
        val current = setOf("overdue:a", "overdue:b", "above-usual:cat-12:2026-11")
        assertEquals(
            mapOf("overdue:a" to today, "above-usual:cat-12:2026-11" to LocalDate(2026, 11, 9)),
            pruneDismissed(dismissed, current, today),
        )
    }

    @Test
    fun ruleOfKeyNeedsTheWholeId() {
        assertEquals(InsightRule.SpendingAbove, ruleOfKey("spending-up:2026-11"))
        assertEquals(InsightRule.Overdue, ruleOfKey("overdue:group:a+b"))
        assertNull(ruleOfKey("overdue"))
        assertNull(ruleOfKey("spending:2026-11"))
    }

    @Test
    fun dismissedRoundTrip() {
        val dismissed = mapOf("overdue:iou-7-2026-11-17" to today, "above-usual:cat-12:2026-11" to yesterday)
        val text = dismissedText(dismissed)
        assertEquals("above-usual:cat-12:2026-11|2026-11-19\noverdue:iou-7-2026-11-17|2026-11-20", text)
        assertEquals(dismissed, parseDismissed(text))
        assertEquals(emptyMap(), parseDismissed(null))
        assertEquals(emptyMap(), parseDismissed(""))
        assertEquals(mapOf("overdue:a" to today), parseDismissed("garbage\noverdue:a|2026-11-20\n|2026-11-20\nx|not a day"))
    }

    // P6-7: dismissing a grouped line, through insightsOf

    @Test
    fun aGroupedLineKeepsItsParts() {
        val group = insightsOf(input(), today).first()
        assertEquals("2 things are overdue", group.title)
        assertEquals(listOf("overdue:a", "overdue:b"), group.keys)
        assertEquals(listOf("backup:none"), insightsOf(input(), today).last().keys)
    }

    @Test
    fun dismissingAGroupHidesEachOfItsLines() {
        val group = insightsOf(input(), today).first()
        val after = insightsOf(input(), today, group.keys.associateWith { today })
        assertEquals(listOf(InsightRule.Backup), after.map { it.rule })
        // the next day they're back, still overdue
        assertEquals(2, insightsOf(input(), LocalDate(2026, 11, 21), group.keys.associateWith { today }).size)
    }

    @Test
    fun aNewLineAfterADismissedGroupShowsOnItsOwn() {
        val more = input().copy(due = input().due + thing("c", LocalDate(2026, 11, 16)))
        val left = insightsOf(more, today, mapOf("overdue:a" to today, "overdue:b" to today)).first()
        assertEquals("overdue:c", left.key)
        assertEquals("You owe Maria ₱ 5.00", left.title)
    }

    // P6-7: counts

    @Test
    fun countsRoundTripAndNeverGoBelowZero() {
        assertEquals(InsightCounts(), parseCounts(null))
        assertEquals(InsightCounts(12, 3, 1), parseCounts("12,3,1"))
        assertEquals(InsightCounts(5, 0, 0), parseCounts("5"))
        assertEquals("12,3,1", countsText(InsightCounts(12, 3, 1)))
        val c = InsightCounts().plus(Counted.Shown).plus(Counted.Tapped).plus(Counted.Dismissed)
        assertEquals(InsightCounts(1, 1, 1), c)
        assertEquals(InsightCounts(1, 1, 0), c.plus(Counted.Dismissed, -1))
        assertEquals(InsightCounts(1, 1, 0), c.plus(Counted.Dismissed, -5))
    }

    // P6-6: the box

    @Test
    fun seeAllOnlyWithMoreThanThree() {
        assertNull(seeAllLabel(0))
        assertNull(seeAllLabel(3))
        assertEquals("See all (4)", seeAllLabel(4))
    }

    @Test
    fun seeAllGroupsByTierInOrder() {
        val lines = listOf(
            line("backup:none", InsightRule.Backup),
            line("overdue:a", InsightRule.Overdue),
            line("waiting:2026-11-10", InsightRule.Waiting),
        )
        val groups = byTier(lines)
        assertEquals(listOf(Tier.ActNow, Tier.GoodToKnow), groups.map { it.first })
        assertEquals(listOf("backup:none", "waiting:2026-11-10"), groups[1].second.map { it.key })
    }

    @Test
    fun talkBackReadsOneItemWithItsTier() {
        val owe = line("overdue:a", InsightRule.Overdue, "You owe Maria ₱ 500.00", "3 days overdue")
        assertEquals("Act now: You owe Maria 500 pesos, 3 days overdue", spokenInsight(owe))
        val low = line("running-low:acc-1", InsightRule.RunningLow, "GCash runs low in about 5 days", "₱ 1,240.50 left · about ₱ 250.00 a day lately")
        assertEquals(
            "Soon: GCash runs low in about 5 days, 1,240 pesos and 50 centavos left, about 250 pesos a day lately",
            spokenInsight(low),
        )
        val below = line("below-zero:acc-1", InsightRule.BelowZero, "GCash is below zero", "− ₱ 20.00. A transaction may be missing")
        assertEquals("Act now: GCash is below zero, minus 20 pesos. A transaction may be missing", spokenInsight(below))
    }

    @Test
    fun talkBackNeverSaysAHiddenAmount() {
        val hidden = line("overdue:a", InsightRule.Overdue, "You owe Maria $MaskedAmount", "3 days overdue")
        assertEquals("Act now: You owe Maria amount hidden, 3 days overdue", spokenInsight(hidden))
    }
}
