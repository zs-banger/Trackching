package app.trackching

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** Letting go past this share of the row's width deletes it (P4-9). */
const val SwipeDeleteShare = 0.4f

/** True when a row dragged left by [dragged] px (a negative number) out of [width] px should delete. */
fun swipeDeletes(dragged: Float, width: Float): Boolean = width > 0f && -dragged >= width * SwipeDeleteShare

/**
 * Swipe left to show a red Delete; letting go far enough calls [onDelete] (P4-9).
 * [onDelete] returns false when the row can't go (a linked transaction), and the row springs back.
 * Null [onDelete] = no swipe at all, like a balance adjustment. TalkBack gets a "Delete" action instead.
 */
@Composable
fun SwipeToDelete(onDelete: (() -> Boolean)?, content: @Composable () -> Unit) {
    if (onDelete == null) {
        content()
        return
    }
    val c = TrackchingTheme.colors
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val delete by rememberUpdatedState<() -> Boolean>(onDelete) // the gesture below starts once; this keeps it on the latest
    Box(
        Modifier.fillMaxWidth().semantics {
            customActions = listOf(CustomAccessibilityAction("Delete") { onDelete() })
        },
    ) {
        // Under the row: red, with Delete on the right, uncovered as the row slides left.
        Box(Modifier.matchParentSize().background(c.expense), contentAlignment = Alignment.CenterEnd) {
            Text("Delete", Modifier.padding(end = 16.dp), color = c.onBlue, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offset.value }
                .background(c.band)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            // Left only: never past 0 to the right.
                            scope.launch { offset.snapTo((offset.value + amount).coerceIn(-size.width.toFloat(), 0f)) }
                        },
                        onDragEnd = {
                            val width = size.width.toFloat()
                            scope.launch {
                                if (swipeDeletes(offset.value, width) && delete()) {
                                    offset.animateTo(-width) // gone; the list drops the row
                                } else {
                                    offset.animateTo(0f) // spring back
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    )
                },
        ) {
            content()
        }
    }
}
