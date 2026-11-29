package app.trackching

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InterestTest {
    @Test fun aDayOfInterestIsTheBalanceTimesTheRateOver365() =
        assertEquals(890L, dailyInterest(10_000_000, 3250, taxed = false)) // ₱100,000 at 3.25%: ₱8.90

    @Test fun taxTakesAFifthFirst() = assertEquals(712L, dailyInterest(10_000_000, 3250, taxed = true)) // 890 − 178

    @Test fun nothingOnAnEmptyOrNegativeBalance() {
        assertEquals(0L, dailyInterest(0, 3250, true))
        assertEquals(0L, dailyInterest(-50_000, 3250, true))
    }

    @Test fun aSmallBalanceCanRoundToNothing() = assertEquals(0L, dailyInterest(1_000, 3250, true)) // ₱10

    @Test fun ratesAreReadToAThousandthOfAPercent() {
        assertEquals(3250L, parseRate("3.25"))
        assertEquals(3250L, parseRate(" 3.25% "))
        assertEquals(4000L, parseRate("4"))
        assertEquals(500L, parseRate(".5"))
        assertEquals(3875L, parseRate("3.875"))
    }

    @Test fun badRatesAreRefused() {
        assertNull(parseRate(""))
        assertNull(parseRate("0"))
        assertNull(parseRate("3.2501"))
        assertNull(parseRate("26"))
        assertNull(parseRate("3,25"))
        assertNull(parseRate("1.2.3"))
    }

    @Test fun ratesShowWithoutExtraZeros() {
        assertEquals("3.25", rateText(3250))
        assertEquals("4", rateText(4000))
        assertEquals("0.5", rateText(500))
        assertEquals("3.875", rateText(3875))
    }

    @Test fun theCardSaysTheRateAndTax() {
        assertEquals("3.25% a year · 20% tax withheld", interestLine(3250, true))
        assertEquals("4% a year · no tax", interestLine(4000, false))
    }

    @Test fun theMessageCountsDays() {
        assertEquals("Saved 1 day of interest, ₱ 0.71", interestSavedMessage(1, "₱ 0.71"))
        assertEquals("Saved 3 days of interest, ₱ 4.20", interestSavedMessage(3, "₱ 4.20"))
    }

    @Test fun theFormIsFineBlankAndNamesABadRate() {
        val form = InterestForm()
        assertNull(form.error)
        form.rate = "abc"
        assertEquals(RateError, form.error)
        form.rate = "3.25"
        assertNull(form.error)
        assertEquals(3250L, form.rateThousandths)
    }

    @Test fun onlyBanksAndEWalletsAskForARate() {
        val form = AccountForm(emptySet())
        form.name = "Wallet"
        form.starting = "100"
        form.interest.rate = "abc"
        form.type = AccountType.Cash
        assertNull(form.error)
        assertNull(form.interestRate)
        form.type = AccountType.Bank
        assertEquals(RateError, form.error)
        form.interest.rate = "3.25"
        assertEquals(3250L, form.interestRate)
    }
}
