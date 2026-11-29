package app.trackching

import kotlin.test.Test
import kotlin.test.assertEquals

class LetterSquareTest {

    @Test
    fun theFirstLetterCapitalized() {
        assertEquals("M", categoryLetter("Meals"))
        assertEquals("G", categoryLetter("gcash load"))
    }

    @Test
    fun emojiAndSpacesAreSkipped() {
        assertEquals("F", categoryLetter("🍔 Food"))
        assertEquals("3", categoryLetter(" 3rd party"))
    }

    @Test
    fun noLetterAtAll() = assertEquals("?", categoryLetter("🎉"))
}
