package app.trackching

import app.trackching.db.MonthTotals
import kotlin.test.Test
import kotlin.test.assertEquals

class SpendGroupsTest {

    private fun main(id: Long, total: Long) =
        CategoryGroup(MonthTotals(id, "Cat $id", 0xFF000000, "🏷️", null, total), emptyList(), total)

    private val groups = listOf(main(1, 6_000_00), main(2, 3_000_00), main(3, 1_000_00), main(4, 0))

    @Test
    fun sectionsGoVariableFixedNonMonthly() {
        val sections = spendSections(groups, mapOf(1L to SpendGroup.Fixed, 3L to SpendGroup.NonMonthly))
        assertEquals(listOf(SpendGroup.Variable, SpendGroup.Fixed, SpendGroup.NonMonthly), sections.map { it.group })
        assertEquals(listOf(2L, 4L), sections[0].categories.map { it.main.id }) // a missing group is Variable
        assertEquals(listOf(3_000_00L, 6_000_00L, 1_000_00L), sections.map { it.total })
        assertEquals(listOf("30%", "60%", "10%"), sections.map { it.share })
    }

    @Test
    fun anEmptyGroupHasNoHeader() {
        val sections = spendSections(groups, emptyMap())
        assertEquals(listOf(SpendGroup.Variable), sections.map { it.group })
        assertEquals("100%", sections.single().share)
    }

    @Test
    fun nothingSpentYet() {
        val section = spendSections(listOf(main(1, 0)), emptyMap()).single()
        assertEquals("—", section.share)
        assertEquals("None yet", shareOfSpending(section.share))
        assertEquals("62% of all spending", shareOfSpending("62%"))
    }

    @Test
    fun unknownGroupsAreVariable() {
        assertEquals(SpendGroup.Fixed, SpendGroup.of("FIXED"))
        assertEquals(SpendGroup.NonMonthly, SpendGroup.of("NON_MONTHLY"))
        assertEquals(SpendGroup.Variable, SpendGroup.of(null))
        assertEquals(SpendGroup.Variable, SpendGroup.of("SOMETHING"))
    }
}
