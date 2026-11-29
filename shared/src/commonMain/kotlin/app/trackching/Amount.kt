package app.trackching

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Shows an amount as "− ₱ 1,232.00" on one line, in Barlow Condensed.
 * If it doesn't fit, the text shrinks (down to 12 sp) instead of being cut off.
 */
@Composable
fun Amount(
    centavos: Long,
    kind: AmountKind,
    modifier: Modifier = Modifier,
    maxFontSize: TextUnit = 32.sp,
    alwaysShow: Boolean = false,
) {
    val fonts = TrackchingTheme.fonts
    val text = formatAmount(centavos, kind)
    val hidden = !alwaysShow && LocalAmountsHidden.current
    BasicText(
        text = withPesoFont(if (alwaysShow) text else shown(text), fonts.peso),
        modifier = modifier.semantics { contentDescription = spokenAmount(centavos, kind, hidden) },
        style = TextStyle(
            fontFamily = fonts.condensed,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
        ),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = maxFontSize),
    )
}

/**
 * An amount inside a row or card (P5-2): one line that shrinks to fit at large text sizes
 * instead of being cut off, hidden when amounts are, and read out in words by TalkBack.
 */
@Composable
fun AmountText(
    centavos: Long,
    kind: AmountKind,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val fonts = TrackchingTheme.fonts
    val hidden = LocalAmountsHidden.current
    BasicText(
        text = withPesoFont(masked(formatAmount(centavos, kind), hidden), fonts.peso),
        modifier = modifier.semantics { contentDescription = spokenAmount(centavos, kind, hidden) },
        style = TextStyle(fontFamily = fonts.condensed, fontWeight = FontWeight.ExtraBold, color = color),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = fontSize),
    )
}

/**
 * What TalkBack says for an amount (P5-2): "minus 1,232 pesos and 50 centavos".
 * Hidden amounts say "Amount hidden", never the number. Pure, so it's easy to test.
 */
fun spokenAmount(centavos: Long, kind: AmountKind, hidden: Boolean = false): String {
    if (hidden) return "Amount hidden"
    val abs = if (centavos < 0) -centavos else centavos
    val pesos = formatCentavos(abs).substringBefore(".") // "1,232"
    val cents = abs % 100
    val sign = when (kind) {
        AmountKind.Expense -> "minus "
        AmountKind.Income -> "plus "
        AmountKind.Transfer -> ""
    }
    val pesoWord = if (abs / 100 == 1L) "peso" else "pesos"
    val centWord = if (cents == 1L) "centavo" else "centavos"
    return if (cents == 0L) "$sign$pesos $pesoWord" else "$sign$pesos $pesoWord and $cents $centWord"
}

/** Draws every ₱ in [peso], because Barlow has no ₱ sign. Pure, so it's easy to test. */
fun withPesoFont(text: String, peso: FontFamily): AnnotatedString = buildAnnotatedString {
    text.forEach { ch ->
        if (ch == '₱') withStyle(SpanStyle(fontFamily = peso)) { append(ch) } else append(ch)
    }
}
