package app.trackching

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/*
 * P7-2: keep the field I'm typing in above the keyboard.
 */

/** True while Android's keyboard is on screen. */
@Composable
fun keyboardOpen(): Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0

/** Room left under a focused field, so its helper text ("12 / 60") shows too, not just the box. */
private val RoomUnder = 32.dp

/**
 * Scrolls a text field into view while it has focus and the keyboard is open, with [RoomUnder] below it.
 * Compose already scrolls to a focused field, but only to the box itself, and only once:
 * the keyboard is still sliding up then, so the field can end up behind it.
 * This asks again each time the keyboard's height changes, until it stops.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.keepInView(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime.getBottom(density)
    LaunchedEffect(focused, keyboard) {
        if (focused && keyboard > 0) {
            val room = with(density) { RoomUnder.toPx() }
            requester.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + room))
        }
    }
    return this
        .bringIntoViewRequester(requester)
        .onSizeChanged { size = it }
        .onFocusChanged { focused = it.hasFocus }
}
