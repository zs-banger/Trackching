package app.trackching

import kotlin.test.Test
import kotlin.test.assertEquals

class SpokenAmountTest {
    @Test fun expenseSaysMinus() = assertEquals("minus 1,232 pesos", spokenAmount(123200, AmountKind.Expense))
    @Test fun incomeSaysPlus() = assertEquals("plus 5 pesos and 50 centavos", spokenAmount(550, AmountKind.Income))
    @Test fun transferHasNoSign() = assertEquals("20 pesos", spokenAmount(2000, AmountKind.Transfer))
    @Test fun oneOfEachIsSingular() = assertEquals("1 peso and 1 centavo", spokenAmount(101, AmountKind.Transfer))
    @Test fun centavosOnly() = assertEquals("0 pesos and 25 centavos", spokenAmount(25, AmountKind.Transfer))
    @Test fun aNegativeNumberUsesTheKindForItsSign() = assertEquals("minus 3 pesos", spokenAmount(-300, AmountKind.Expense))
    @Test fun hiddenNeverSaysTheNumber() = assertEquals("Amount hidden", spokenAmount(123200, AmountKind.Expense, hidden = true))
}
