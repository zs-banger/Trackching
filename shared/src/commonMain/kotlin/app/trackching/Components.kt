package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

internal val StickerText: TextStyle
    @Composable get() = TextStyle(
        fontSize = 20.sp,
        lineHeight = 22.sp,
        fontFamily = TrackchingTheme.fonts.condensed,
        fontWeight = FontWeight.ExtraBold,
    )

/** Draws a solid copy of this box, shifted right and down: the "sticker" edge. */
fun Modifier.offsetShadow(color: Color, x: Dp = 6.dp, y: Dp = 5.dp): Modifier =
    drawBehind {
        drawRect(color = color, topLeft = Offset(x.toPx(), y.toPx()), size = size)
    }

/**
 * Section and report label: a blue sticker with an orange edge and white text.
 * Always one line. v59 dropped the stacked blue-over-orange tag.
 */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier) {
    val c = TrackchingTheme.colors
    Text(
        text.uppercase(),
        modifier = modifier
            .semantics { heading() } // P5-2: TalkBack can jump from section to section
            .padding(end = 6.dp, bottom = 5.dp) // room for the edge
            .offsetShadow(c.orange)
            .background(c.blue)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        color = c.onBlue,
        style = StickerText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The big title under the header on a tab: a blue sticker with an orange edge (P4-3). */
@Composable
fun StickerTitle(text: String, modifier: Modifier = Modifier, start: Dp = 16.dp) {
    val c = TrackchingTheme.colors
    Text(
        text.uppercase(),
        modifier = modifier
            .padding(start = start, top = 8.dp, bottom = 4.dp)
            .semantics { heading() } // TalkBack can jump between headings
            .padding(end = 8.dp, bottom = 6.dp) // room for the edge
            .offsetShadow(c.orange, x = 8.dp, y = 6.dp)
            .background(c.blue)
            .padding(horizontal = 14.dp, vertical = 2.dp),
        color = c.onBlue,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        fontFamily = TrackchingTheme.fonts.condensed,
        fontWeight = FontWeight.ExtraBold,
        // No maxLines (P5-2): at the largest text sizes a long title wraps instead of being cut off.
    )
}

/**
 * A section in a box (P4-3): the screen's darkest color with a blue border,
 * and its Tag centered on the top edge. Light mode uses the light colors.
 */
@Composable
fun BoxedSection(
    tag: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = TrackchingTheme.colors
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 16.dp) // the top half of the tag sits above the box
                .background(c.band)
                .border(2.dp, c.blue)
                .padding(start = 12.dp, end = 12.dp, top = 28.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
        Tag(tag, Modifier.align(Alignment.TopCenter))
    }
}

/** The letter on a category's square: its first letter or digit, capitalized. "?" if there's none. */
fun categoryLetter(name: String): String =
    name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"

/** A category's colored square with its first letter (P4-10). Pass the main's color for a subcategory. */
@Composable
fun LetterSquare(name: String, color: Color, modifier: Modifier = Modifier, size: Dp = 28.dp) {
    // clearAndSetSemantics (P5-2): only decoration, so TalkBack says "Food", not "F, Food".
    Box(modifier.size(size).background(color).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Text(
            categoryLetter(name),
            color = Color.White,
            fontSize = (size.value * 0.55f).sp,
            fontFamily = TrackchingTheme.fonts.condensed,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

/** A solid block with an offset edge, used for big buttons and highlights. */
@Composable
fun OffsetBlock(
    modifier: Modifier = Modifier,
    color: Color = TrackchingTheme.colors.orange,
    edge: Color = TrackchingTheme.colors.blue,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .padding(end = 6.dp, bottom = 5.dp)
            .offsetShadow(edge)
            .background(color),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** P7-5: the empty part of every bar: black, with an orange outline. */
@Composable
fun Modifier.barTrack(): Modifier {
    val c = TrackchingTheme.colors
    return this.background(c.track).border(1.5.dp, c.orange)
}

/**
 * The text color inside a [Bar]: dark over the orange fill, white over the black track.
 * Use it for the amount in a bar's `content`, so it stays readable on both parts.
 */
val LocalBarInk = staticCompositionLocalOf { Color(0xFF111111) }

/**
 * A share bar: orange fill over a black track with an orange outline, and a blue edge.
 * `fraction` is 0f to 1f. Put the amount (and anything else) in `content`, colored with [LocalBarInk].
 * `held` is the striped end of the fill: the part of it that's held for others (P3-10), 0f to 1f of the fill.
 */
@Composable
fun Bar(
    fraction: Float,
    modifier: Modifier = Modifier,
    label: String? = null,
    height: Dp = 44.dp,
    held: Float = 0f,
    content: @Composable RowScope.() -> Unit = {},
) {
    val c = TrackchingTheme.colors
    Column(modifier) {
        if (label != null) {
            Text(
                label,
                modifier = Modifier
                    .fillMaxWidth(0.66f)
                    .zIndex(1f)
                    .background(c.blue)
                    .padding(horizontal = 8.dp, vertical = 1.dp),
                color = c.onBlue,
                fontFamily = TrackchingTheme.fonts.condensed,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // heightIn, not height (P5-2): at large text sizes the bar grows to fit its amount.
        Box(
            Modifier
                .padding(start = 6.dp, end = 7.dp, bottom = 6.dp)
                .fillMaxWidth()
                .heightIn(min = height)
                .offsetShadow(c.blue, x = 7.dp, y = 6.dp)
                .barTrack(),
        ) {
            // The fill takes the bar's size, whatever the content row below makes it.
            Box(Modifier.matchParentSize()) {
                Row(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f))) {
                    val striped = held.coerceIn(0f, 1f)
                    if (striped < 1f) Box(Modifier.fillMaxHeight().weight(1f - striped).background(c.orange))
                    if (striped > 0f) Box(Modifier.fillMaxHeight().weight(striped).heldStripes(c.orange, c.track))
                }
            }
            // P7-5: the content is drawn twice. The first copy, white, shows only over the black track.
            // The second, dark, shows only over the fill. TalkBack reads the first copy only.
            val split = fraction.coerceIn(0f, 1f)
            CompositionLocalProvider(LocalBarInk provides c.onTrack) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = height)
                        .drawWithContent { clipRect(left = size.width * split) { this@drawWithContent.drawContent() } }
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
            CompositionLocalProvider(LocalBarInk provides c.onOrange) {
                Row(
                    Modifier
                        .matchParentSize()
                        .clearAndSetSemantics { }
                        .drawWithContent { clipRect(right = size.width * split) { this@drawWithContent.drawContent() } }
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

/** A tappable filter or option. Blue when selected. */
@Composable
fun Chip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dot: Color? = null,
) {
    val c = TrackchingTheme.colors
    Row(
        modifier
            .minimumInteractiveComponentSize() // at least 48 dp to tap
            .background(if (selected) c.blue else c.field)
            .selectable(selected = selected, onClick = onClick, role = Role.Checkbox)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) Box(Modifier.size(8.dp).background(dot, CircleShape))
        Text(
            text,
            color = if (selected) c.onBlue else c.ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Diagonal stripes: how money held for others looks on a bar and in its key. */
fun Modifier.heldStripes(stripe: Color, gap: Color): Modifier = this.clipToBounds().background(gap).drawBehind {
    val step = 8.dp.toPx()
    val width = 4.dp.toPx()
    var x = -size.height
    while (x < size.width) {
        drawLine(stripe, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = width)
        x += step
    }
}

/** How big a [StickerAction] is. Small sits in a row of its own size; the others fill their width. */
enum class StickerSize(val font: TextUnit, val vertical: Dp) {
    Small(14.sp, 8.dp),   // the check-in's Save, Skip and Edit
    Medium(15.sp, 10.dp), // three in a row, like the credit page's actions
    Large(17.sp, 12.dp),  // one or two in a row, like Settings' Back up now
}

/**
 * The sticker button (Phase 4 audit #9: one for the check-in, the credit page and Settings).
 * Orange when [primary], the card color otherwise, and grey while not [enabled].
 */
@Composable
fun StickerAction(
    label: String,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: StickerSize = StickerSize.Large,
    onClick: () -> Unit,
) {
    val c = TrackchingTheme.colors
    OffsetBlock(
        modifier
            .minimumInteractiveComponentSize() // P5-2: at least 48 dp to tap, even the small ones
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        color = when { !enabled -> c.line; primary -> c.orange; else -> c.band },
        edge = if (enabled) c.blue else c.line,
    ) {
        Text(
            label.uppercase(),
            if (size == StickerSize.Small) Modifier.padding(horizontal = 14.dp, vertical = size.vertical)
            else Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = size.vertical),
            color = when { !enabled -> c.ink2; primary -> c.onOrange; else -> c.ink },
            fontSize = size.font,
            fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** A setting's name and the line explaining it, with its switch. The whole row toggles. */
@Composable
fun SwitchRow(label: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = TrackchingTheme.colors
    Row(
        // toggleable, not clickable (P5-2): TalkBack also says whether it's on or off.
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, color = c.ink, fontWeight = FontWeight.Bold)
            Text(detail, color = c.ink2, fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** The big orange button at the bottom of a sheet, like SAVE ACCOUNT. Grey while it can't save. */
@Composable
fun SaveBlock(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    OffsetBlock(
        modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        color = if (enabled) c.orange else c.line,
        edge = if (enabled) c.blue else c.line,
    ) {
        Text(
            label.uppercase(),
            Modifier.padding(12.dp),
            color = if (enabled) c.onOrange else c.ink2,
            fontSize = 20.sp,
            fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
        )
    }
}
