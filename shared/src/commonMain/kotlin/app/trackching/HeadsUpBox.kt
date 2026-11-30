package app.trackching

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * P6-6, P6-7: the HEADS UP box on Home and its SEE ALL sheet.
 * What goes in it is worked out in Insights.kt and HeadsUp.kt; this file only draws it.
 */

/** HEADS UP: the top 3 lines, and SEE ALL (N) when there are more. Not shown at all when [lines] is empty. */
@Composable
fun HeadsUpBox(lines: List<Insight>, onOpen: (Insight) -> Unit, onDismiss: (Insight) -> Unit, onSeeAll: () -> Unit) {
    if (lines.isEmpty()) return
    BoxedSection("Heads up") {
        lines.take(HeadsUpShown).forEach { line ->
            HeadsUpRow(line, onOpen = { onOpen(line) }, onDismiss = { onDismiss(line) })
        }
        seeAllLabel(lines.size)?.let { label ->
            StickerAction(label, size = StickerSize.Medium, onClick = onSeeAll)
        }
    }
}

/** SEE ALL: every line, under ACT NOW, SOON, PATTERNS and GOOD TO KNOW. */
@Composable
fun HeadsUpSheet(lines: List<Insight>, onOpen: (Insight) -> Unit, onDismiss: (Insight) -> Unit, onClose: () -> Unit) {
    val c = TrackchingTheme.colors
    TrackchingSheet(title = "Heads up", onDismiss = onClose) { _ ->
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            byTier(lines).forEachIndexed { i, (tier, rows) ->
                Text(
                    tier.label.uppercase(),
                    Modifier.padding(top = if (i == 0) 0.dp else 8.dp).semantics { heading() },
                    color = c.ink2,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                rows.forEach { line ->
                    HeadsUpRow(line, onOpen = { onOpen(line) }, onDismiss = { onDismiss(line) })
                }
            }
        }
    }
}

/** The tier's marker: red, orange, blue, grey. */
@Composable
fun tierColor(tier: Tier): Color {
    val c = TrackchingTheme.colors
    return when (tier) {
        Tier.ActNow -> c.alert
        Tier.Soon -> c.orange
        Tier.Patterns -> c.blue
        Tier.GoodToKnow -> c.ink2
    }
}

/**
 * One line: the tier's marker, a title in Barlow Condensed, a detail line in Barlow, and an × to dismiss.
 * Tap opens it; a long-press dismisses it too. TalkBack reads it as one item, with Dismiss as an action.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeadsUpRow(line: Insight, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val c = TrackchingTheme.colors
    val fonts = TrackchingTheme.fonts
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "Open",
                onLongClickLabel = "Dismiss",
                onLongClick = onDismiss,
                onClick = onOpen,
            )
            .clearAndSetSemantics {
                contentDescription = spokenInsight(line)
                role = Role.Button
                onClick("Open") { onOpen(); true }
                customActions = listOf(CustomAccessibilityAction("Dismiss") { onDismiss(); true })
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(6.dp).fillMaxHeight().padding(vertical = 6.dp).background(tierColor(line.tier)))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(
                withPesoFont(line.title, fonts.peso),
                color = c.ink,
                fontFamily = fonts.condensed,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                withPesoFont(line.detail, fonts.peso),
                color = c.ink2,
                fontFamily = fonts.body,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 48 dp, so it's easy to hit without opening the line by mistake.
        Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onDismiss), contentAlignment = Alignment.Center) {
            Text("×", color = c.ink2, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
    }
}
