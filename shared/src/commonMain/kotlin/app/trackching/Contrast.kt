package app.trackching

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/** WCAG AA: normal text needs 4.5:1 against its background (P5-2). */
const val MinTextContrast = 4.5

/** WCAG AA for large text (24 sp, or about 19 sp bold) and for icons. */
const val MinLargeTextContrast = 3.0

/**
 * How far apart two colors are in brightness, from 1:1 (the same) to 21:1 (black on white).
 * The WCAG 2 formula. Pure, so a unit test can check every text color the theme uses.
 */
fun contrastRatio(a: Color, b: Color): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

private fun relativeLuminance(color: Color): Double {
    fun channel(c: Float): Double {
        val v = c.toDouble()
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
}
