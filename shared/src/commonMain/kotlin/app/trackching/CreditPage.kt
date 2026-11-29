package app.trackching

/**
 * P4-16 LEFT TO PAY. [left] is what's owed now plus plan interest still to come,
 * [paid] is every bill payment so far, and [total] is the two together.
 */
data class LeftToPay(val left: Long, val paid: Long) {
    val total: Long get() = left + paid

    /** How much of the bar is paid, from 0 to 1. */
    val paidShare: Float get() = if (total <= 0L) 0f else (paid.toDouble() / total).toFloat().coerceIn(0f, 1f)
}

fun leftToPay(owedNow: Long, waitingInterest: Long, payments: List<Long>): LeftToPay =
    LeftToPay(left = maxOf(owedNow, 0L) + maxOf(waitingInterest, 0L), paid = payments.sumOf { maxOf(it, 0L) })

/** "Due Nov 15 · in 12 days · Minimum ₱ 850.00". The minimum is left out when there's none. */
fun creditTermsLine(dueLine: String, minimum: String?): String =
    if (minimum == null) dueLine else "$dueLine · Minimum $minimum"


/** The due day typed on the pencil's form: null when blank, -1 when it isn't 1 to 31. */
fun typedDueDay(text: String): Int? {
    if (text.isBlank()) return null
    return text.trim().toIntOrNull()?.takeIf { it in 1..31 } ?: -1
}

/** The minimum typed on the pencil's form: null when blank, -1 when it isn't a number. */
fun typedMinimum(text: String): Long? {
    if (text.isBlank()) return null
    return parseCentavos(text)?.takeIf { it >= 0 } ?: -1
}
