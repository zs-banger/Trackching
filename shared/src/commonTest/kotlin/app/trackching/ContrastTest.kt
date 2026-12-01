package app.trackching

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContrastTest {

    @Test
    fun blackOnWhiteIs21() = assertEquals(21.0, contrastRatio(Color.Black, Color.White), 0.01)

    @Test
    fun theSameColorIs1() = assertEquals(1.0, contrastRatio(Color.Red, Color.Red), 0.01)

    @Test
    fun theOrderDoesNotMatter() =
        assertEquals(contrastRatio(Color.Black, Color.Gray), contrastRatio(Color.Gray, Color.Black), 0.0001)

    @Test
    fun darkTextColorsAreReadable() = checkTextColors("Dark", DarkColors)

    @Test
    fun lightTextColorsAreReadable() = checkTextColors("Light", LightColors)

    /** Every color used for text, on every background text sits on. */
    private fun checkTextColors(theme: String, c: TrackchingColors) {
        val text = mapOf(
            "ink" to c.ink, "ink2" to c.ink2, "orangeInk" to c.orangeInk, "income" to c.income,
            "expense" to c.expense, "alertInk" to c.alertInk, "blueInk" to c.blueInk,
        )
        val backgrounds = mapOf("band" to c.band, "band2" to c.band2, "sheet" to c.sheet, "field" to c.field)
        val pairs = text.flatMap { (t, fg) -> backgrounds.map { (b, bg) -> Triple("$t on $b", fg, bg) } } +
            listOf(
                Triple("onBlue on blue", c.onBlue, c.blue),
                Triple("onOrange on orange", c.onOrange, c.orange),
                Triple("onTrack on track", c.onTrack, c.track), // P7-5: white amounts on the black part of a bar
                Triple("onBlue on alert", c.onBlue, c.alert),
            )
        val failing = pairs.filter { (_, fg, bg) -> contrastRatio(fg, bg) < MinTextContrast }.map { it.first }
        assertTrue(failing.isEmpty(), "$theme theme, under 4.5:1: $failing")
    }
}
