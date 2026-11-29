package app.trackching

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Today's date that moves on by itself (Phase 4 audit #5): at midnight while the app is open,
 * and each time the app comes back to the front.
 */
@OptIn(ExperimentalTime::class)
@Composable
fun rememberToday(zone: TimeZone = TimeZone.currentSystemDefault()): LocalDate {
    var today by remember { mutableStateOf(Clock.System.todayIn(zone)) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { today = Clock.System.todayIn(zone) }
    LaunchedEffect(today) {
        val midnight = today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
        delay((midnight - Clock.System.now()).inWholeMilliseconds.coerceAtLeast(0) + 1_000)
        today = Clock.System.todayIn(zone)
    }
    return today
}
