package com.codetrio.spatialflow.nook

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The pastel palette from the web version, with a dark variant. */
class NookPalette(
    val bg: Color,
    val bg2: Color,
    val card: Color,
    val ink: Color,
    val soft: Color,
    val pink: Color,
    val pink2: Color,
    val mine: Color,
    val theirs: Color,
    val line: Color
)

val NookLight = NookPalette(
    bg = Color(0xFFFFF5F7),
    bg2 = Color(0xFFFFE3EC),
    card = Color(0xFFFFFFFF),
    ink = Color(0xFF5A3B45),
    soft = Color(0xFFA77B8A),
    pink = Color(0xFFFF8FB1),
    pink2 = Color(0xFFFF6F9C),
    mine = Color(0xFFFFD1DF),
    theirs = Color(0xFFFFFFFF),
    line = Color(0xFFFFD9E4)
)

val NookDark = NookPalette(
    bg = Color(0xFF2A1B24),
    bg2 = Color(0xFF36212D),
    card = Color(0xFF3A2631),
    ink = Color(0xFFFFE6EE),
    soft = Color(0xFFD7AEBD),
    pink = Color(0xFFFF8FB1),
    pink2 = Color(0xFFFF6F9C),
    mine = Color(0xFF7A3F58),
    theirs = Color(0xFF45303B),
    line = Color(0xFF5A3A48)
)

val LocalNook = staticCompositionLocalOf { NookLight }

object NookLayout {
    /**
     * Space kept free at the bottom for the app's mini player while a song is loaded.
     * If the composer or lists look too high or too low on your phone, tune this number.
     */
    val miniPlayerClearance: Dp = 92.dp

    /** Used instead of the clearance when no song is loaded. */
    val idleBottomPadding: Dp = 8.dp
}

@Composable
fun NookTheme(content: @Composable () -> Unit) {
    val palette = if (isSystemInDarkTheme()) NookDark else NookLight
    CompositionLocalProvider(LocalNook provides palette, content = content)
}
