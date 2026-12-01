package app.trackching

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Trackching's own color names, taken from the prototype. */
@Immutable
data class TrackchingColors(
    val band: Color,      // cards and list boxes
    val band2: Color,     // screen background
    val sheet: Color,     // bottom sheets
    val field: Color,     // inputs and unselected chips
    val ink: Color,       // main text
    val ink2: Color,      // secondary text
    val line: Color,      // dividers
    val blue: Color,
    val orange: Color,
    val orangeInk: Color, // orange used AS TEXT; darker in light mode so it stays readable
    val track: Color,     // the empty part of a bar: black with an orange outline (P7-5), see barTrack()
    val income: Color,
    val expense: Color,
    val alert: Color,     // red behind white text, like the overdue label and the swipe's Delete
    val alertInk: Color,  // red used AS TEXT, like ERASE ALL DATA; lighter in dark mode so it stays readable
    val blueInk: Color,   // blue used AS TEXT, like a link; lighter in dark mode so it stays readable
    val onBlue: Color = Color(0xFFFFFFFF),   // text on blue
    val onOrange: Color = Color(0xFF111111), // text on orange
    val onTrack: Color = Color(0xFFFFFFFF),  // text on a bar's black empty part (P7-5)
)

val DarkColors = TrackchingColors(
    band = Color(0xFF000000),
    band2 = Color(0xFF262626),
    sheet = Color(0xFF17181C),
    field = Color(0xFF24262C),
    ink = Color(0xFFFFFFFF),
    ink2 = Color(0xFFA9ADB7),
    line = Color(0xFF34363D),
    blue = Color(0xFF1663FF),
    orange = Color(0xFFFFAB00),
    orangeInk = Color(0xFFFFAB00),
    track = Color(0xFF000000),
    income = Color(0xFF3DDC6A),
    expense = Color(0xFFFF5A50), // P5-2: a touch lighter than FF3B30, so it passes 4.5:1 on the grey background
    alert = Color(0xFFD42A20),
    alertInk = Color(0xFFFF6259),
    blueInk = Color(0xFF5C93FF),
)

val LightColors = TrackchingColors(
    band = Color(0xFFFFFFFF),
    band2 = Color(0xFFE4E6EB),
    sheet = Color(0xFFFFFFFF),
    field = Color(0xFFF1F2F5),
    ink = Color(0xFF111216),
    ink2 = Color(0xFF5A5F6B),
    line = Color(0xFFD6D9E0),
    blue = Color(0xFF1663FF),
    orange = Color(0xFFFFAB00),
    orangeInk = Color(0xFF8A5200),
    track = Color(0xFF000000),
    income = Color(0xFF0D7331),  // P5-2: darker than 11873A, so it passes 4.5:1 on the grey background
    expense = Color(0xFFC0261D), // P5-2: darker than D42A20, for the same reason
    alert = Color(0xFFD42A20),
    alertInk = Color(0xFFC0261D),
    blueInk = Color(0xFF0F4CCB),
)

val LocalTrackchingColors = staticCompositionLocalOf { DarkColors }
