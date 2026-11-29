package app.trackching

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SwipeToDeleteTest {

    @Test
    fun aShortSwipeSpringsBack() = assertFalse(swipeDeletes(dragged = -100f, width = 1000f))

    @Test
    fun aSwipePastFortyPercentDeletes() {
        assertTrue(swipeDeletes(dragged = -400f, width = 1000f))
        assertTrue(swipeDeletes(dragged = -1000f, width = 1000f))
    }

    @Test
    fun aRowNotLaidOutYetNeverDeletes() = assertFalse(swipeDeletes(dragged = -10f, width = 0f))
}
