package app.trackching

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import app.trackching.db.DueCardPayments
import app.trackching.db.DueInstallments

enum class RowState { Waiting, Saved, Skipped }

/** One open check-in sheet. [rows] is the due list, oldest first, read once when the sheet opened. */
class CheckIn(val rows: List<DueRepeat>) {
    private val states = mutableStateListOf<RowState>().apply { repeat(rows.size) { add(RowState.Waiting) } }
    private val amounts = mutableStateMapOf<Int, Long>()

    fun stateOf(i: Int): RowState = states[i]

    /** The amount to save for row [i]: what you typed in Edit, or the repeat's own. */
    fun amountOf(i: Int): Long = amounts[i] ?: rows[i].rule.centavos

    /** Edit: changes this time only (decision 4). */
    fun setAmount(i: Int, centavos: Long) {
        require(centavos > 0) { "An amount must be more than ₱0.00" }
        amounts[i] = centavos
    }

    fun mark(i: Int, state: RowState) {
        states[i] = state
    }

    /** The earlier row of the same repeat that's still waiting, if any. Row [i] has to wait for it. */
    fun blockedBy(i: Int): DueRepeat? =
        (0 until i).firstOrNull { rows[it].rule.id == rows[i].rule.id && states[it] == RowState.Waiting }
            ?.let { rows[it] }

    /** Save, Skip and Edit show only when this is true. */
    fun canAct(i: Int): Boolean = states[i] == RowState.Waiting && blockedBy(i) == null

    val waiting: Int get() = states.count { it == RowState.Waiting }
}

/**
 * The check-in's IOU installments (P3-17): each due part, oldest first, read once when the sheet opened.
 * Same rules as repeats: Save, Skip or Edit, and an IOU's later part waits for its earlier one.
 */
class InstallmentCheckIn(val rows: List<DueInstallments>) {
    private val states = mutableStateListOf<RowState>().apply { repeat(rows.size) { add(RowState.Waiting) } }
    private val amounts = mutableStateMapOf<Int, Long>()

    fun stateOf(i: Int): RowState = states[i]

    /** What to pay for row [i]: what you typed in Edit, or the part's own amount. */
    fun amountOf(i: Int): Long = amounts[i] ?: rows[i].centavos

    /** Edit: changes this payment only. The rest of the plan stays. */
    fun setAmount(i: Int, centavos: Long) {
        require(centavos > 0) { "An amount must be more than ₱0.00" }
        amounts[i] = centavos
    }

    fun mark(i: Int, state: RowState) {
        states[i] = state
    }

    /** The same IOU's earlier part that's still waiting, if any. */
    fun blockedBy(i: Int): DueInstallments? =
        (0 until i).firstOrNull { rows[it].iou_id == rows[i].iou_id && states[it] == RowState.Waiting }
            ?.let { rows[it] }

    fun canAct(i: Int): Boolean = states[i] == RowState.Waiting && blockedBy(i) == null

    val waiting: Int get() = states.count { it == RowState.Waiting }
}

/**
 * The check-in's card payments (P3-15). They can't be skipped: Not yet leaves one here until it's paid.
 * A plan's later payment waits for its earlier one.
 */
class CardCheckIn(val rows: List<DueCardPayments>) {
    private val states = mutableStateListOf<RowState>().apply { repeat(rows.size) { add(RowState.Waiting) } }
    private val notYet = mutableStateListOf<Int>()

    fun stateOf(i: Int): RowState = states[i]

    fun isNotYet(i: Int): Boolean = i in notYet

    fun markSaved(i: Int) {
        states[i] = RowState.Saved
        notYet.remove(i)
    }

    /** "It stays here until you pay it." Nothing is saved, and Save all leaves it. */
    fun markNotYet(i: Int) {
        if (i !in notYet) notYet.add(i)
    }

    /** The same plan's earlier payment that isn't paid yet. */
    fun blockedBy(i: Int): DueCardPayments? =
        (0 until i).firstOrNull { rows[it].plan_id == rows[i].plan_id && states[it] != RowState.Saved }?.let { rows[it] }

    fun canAct(i: Int): Boolean = states[i] == RowState.Waiting && blockedBy(i) == null

    /** For Save all: waiting, and not put off with Not yet. */
    fun canSaveAll(i: Int): Boolean = canAct(i) && !isNotYet(i)

    val waiting: Int get() = rows.indices.count { states[it] == RowState.Waiting && !isNotYet(it) }
}

/** P4-18: the check-in's words under its title. */
const val CameDueNote = "These repeats came due. Nothing is saved until you say so, and each one is saved on its due date."

/** P4-18: "Was due Sat, Oct 31" for a missed day, "Due today", or "Due Mon, Nov 2" for one coming up. */
fun dueWhenLabel(date: kotlinx.datetime.LocalDate, today: kotlinx.datetime.LocalDate): String = when {
    date < today -> "Was due ${weekdayDate(date)}"
    date == today -> "Due today"
    else -> "Due ${weekdayDate(date)}"
}

/** "Sat, Oct 31" */
fun weekdayDate(date: kotlinx.datetime.LocalDate): String =
    date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() } + ", " + monthDay(date)

/** P4-18: the big button's words. */
fun saveAllLabel(waiting: Int): String = if (waiting == 1) "SAVE 1" else "SAVE ALL $waiting"
