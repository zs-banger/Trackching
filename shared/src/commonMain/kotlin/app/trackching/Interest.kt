package app.trackching

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** P4-22: the highest rate the app takes, in % a year. */
const val MaxInterestRate = 25

/** What the app saved on open: the new incomes, how many days they cover, and their total. */
data class InterestSaved(val txnIds: List<Long>, val days: Int, val centavos: Long)

/**
 * One day's interest in centavos: the day's closing [balance] × rate ÷ 365, rounded to the centavo.
 * [rateThousandths] is % a year × 1000 (3.25% is 3250). When [taxed], 20% of it is taken out first.
 * Nothing on a balance of zero or below.
 */
fun dailyInterest(balance: Long, rateThousandths: Long, taxed: Boolean): Long {
    if (balance <= 0 || rateThousandths <= 0) return 0
    val perYear = 100L * 1000 * 365
    val gross = (balance * rateThousandths * 2 + perYear) / (2 * perYear)
    val tax = if (taxed) (gross * 20 + 50) / 100 else 0
    return gross - tax
}

/** "3.25" → 3250. Up to 3 decimals, more than 0 and at most [MaxInterestRate]. Null when it's not a rate. */
fun parseRate(text: String): Long? {
    val clean = text.trim().removeSuffix("%").trim()
    if (clean.isEmpty() || clean.any { it != '.' && it !in '0'..'9' }) return null
    val parts = clean.split(".")
    if (parts.size > 2 || parts[0].length > 3 || parts.getOrElse(1) { "" }.length > 3) return null
    val whole = parts[0].ifEmpty { "0" }.toLongOrNull() ?: return null
    val decimals = parts.getOrElse(1) { "" }.padEnd(3, '0').toLongOrNull() ?: return null
    return (whole * 1000 + decimals).takeIf { it in 1..MaxInterestRate * 1000L }
}

/** 3250 → "3.25". For the field and the card. */
fun rateText(rateThousandths: Long): String {
    val whole = rateThousandths / 1000
    val decimals = (rateThousandths % 1000).toString().padStart(3, '0').trimEnd('0')
    return if (decimals.isEmpty()) "$whole" else "$whole.$decimals"
}

/** The card on a bank or e-wallet's page. */
fun interestLine(rateThousandths: Long, taxed: Boolean): String =
    "${rateText(rateThousandths)}% a year" + if (taxed) " · 20% tax withheld" else " · no tax"

/** The message after the app saves interest. [amount] is already formatted, or masked. */
fun interestSavedMessage(days: Int, amount: String): String =
    "Saved ${if (days == 1) "1 day" else "$days days"} of interest, $amount"

const val DailyInterestNote = "Daily interest"
const val InterestOff = "Off. Add the rate and the interest is saved for you every day."
const val InterestSavesItself =
    "Each day's interest is saved as income under Interest › Savings, without asking. It starts tomorrow, for today."
const val InterestTaxDetail = "Most banks take this out before they pay you"
const val RateError = "The rate is a number from 0.001 to $MaxInterestRate, like 3.25"

/** P4-22: the rate and tax switch, on New account and on the Daily interest sheet. Blank = no interest. */
class InterestForm(rate: String = "", taxed: Boolean = true) {
    var rate by mutableStateOf(rate)
    var taxed by mutableStateOf(taxed)

    val rateThousandths: Long? get() = parseRate(rate)
    val error: String? get() = if (rate.isNotBlank() && rateThousandths == null) RateError else null
}
