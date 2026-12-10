package com.codetrio.spatialflow.nook

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The colours used all over the Nook. */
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

/** One choosable theme: a light and a dark version of the same look. */
class NookThemeDef(
    val id: String,
    val label: String,
    val emoji: String,
    val light: NookPalette,
    val dark: NookPalette
)

private fun pal(
    bg: Long, bg2: Long, card: Long, ink: Long, soft: Long,
    pink: Long, pink2: Long, mine: Long, theirs: Long, line: Long
) = NookPalette(
    Color(bg), Color(bg2), Color(card), Color(ink), Color(soft),
    Color(pink), Color(pink2), Color(mine), Color(theirs), Color(line)
)

val NookLight = pal(
    0xFFFFF5F7, 0xFFFFE3EC, 0xFFFFFFFF, 0xFF5A3B45, 0xFFA77B8A,
    0xFFFF8FB1, 0xFFFF6F9C, 0xFFFFD1DF, 0xFFFFFFFF, 0xFFFFD9E4
)

val NookDark = pal(
    0xFF2A1B24, 0xFF36212D, 0xFF3A2631, 0xFFFFE6EE, 0xFFD7AEBD,
    0xFFFF8FB1, 0xFFFF6F9C, 0xFF7A3F58, 0xFF45303B, 0xFF5A3A48
)

private val MidnightDark = pal(
    0xFF120F24, 0xFF1D1840, 0xFF241E4D, 0xFFEDE9FF, 0xFFA9A2D6,
    0xFFFFD27A, 0xFFFFB84A, 0xFF4B3F8F, 0xFF2F2763, 0xFF3E3580
)

object NookThemes {
    val all: List<NookThemeDef> = listOf(
        NookThemeDef("strawberry", "Strawberry", "🍓", NookLight, NookDark),
        NookThemeDef(
            "lavender", "Lavender", "💜",
            pal(0xFFF6F0FF, 0xFFE6DAFF, 0xFFFFFFFF, 0xFF473B63, 0xFF8C7FB0,
                0xFFB79CFF, 0xFF9A7BFF, 0xFFDCCFFF, 0xFFFFFFFF, 0xFFE3D8FF),
            pal(0xFF1E1A2E, 0xFF2A2340, 0xFF302848, 0xFFF0E9FF, 0xFFBFB1E0,
                0xFFB79CFF, 0xFF9A7BFF, 0xFF5A4A8C, 0xFF3A3157, 0xFF4A3F70)
        ),
        NookThemeDef(
            "mint", "Mint", "🌿",
            pal(0xFFF0FBF5, 0xFFD7F3E3, 0xFFFFFFFF, 0xFF2F5444, 0xFF6F9B88,
                0xFF7FD6A6, 0xFF4FBF86, 0xFFC8EEDB, 0xFFFFFFFF, 0xFFCDEBDD),
            pal(0xFF15231C, 0xFF1D3228, 0xFF223A2E, 0xFFE3F8EC, 0xFF9CC7B1,
                0xFF7FD6A6, 0xFF4FBF86, 0xFF2F6A4D, 0xFF2B4638, 0xFF35604A)
        ),
        NookThemeDef(
            "peach", "Peach", "🍑",
            pal(0xFFFFF6EE, 0xFFFFE2CC, 0xFFFFFFFF, 0xFF5E3D2E, 0xFFB08068,
                0xFFFFA97A, 0xFFFF8A50, 0xFFFFD7BC, 0xFFFFFFFF, 0xFFFFDDC8),
            pal(0xFF2A1D16, 0xFF3A2619, 0xFF402C20, 0xFFFFEBDD, 0xFFD9B49C,
                0xFFFFA97A, 0xFFFF8A50, 0xFF8A4A2A, 0xFF4A3427, 0xFF66402D)
        ),
        NookThemeDef(
            "ocean", "Ocean", "🌊",
            pal(0xFFF0F8FF, 0xFFD6ECFB, 0xFFFFFFFF, 0xFF2D4A63, 0xFF6E94B3,
                0xFF7CC4F5, 0xFF4AA8EA, 0xFFC9E6FA, 0xFFFFFFFF, 0xFFCFE5F5),
            pal(0xFF101D2A, 0xFF172A3C, 0xFF1C3348, 0xFFE3F2FF, 0xFF9CBDD8,
                0xFF7CC4F5, 0xFF4AA8EA, 0xFF2C5F8A, 0xFF26435C, 0xFF2F5675)
        ),
        NookThemeDef(
            "cocoa", "Cocoa", "☕",
            pal(0xFFFBF3EA, 0xFFEBD8C3, 0xFFFFFBF6, 0xFF4B3426, 0xFF9A7A63,
                0xFFC98F63, 0xFFB5703F, 0xFFEBCFB3, 0xFFFFFBF6, 0xFFE6D2BC),
            pal(0xFF231A14, 0xFF31241B, 0xFF3A2B20, 0xFFF5E8DA, 0xFFCDB199,
                0xFFC98F63, 0xFFD98A4A, 0xFF6B4A33, 0xFF46352A, 0xFF5C4433)
        ),
        // Midnight is always dark, whatever the phone is set to.
        NookThemeDef("midnight", "Midnight", "🌙", MidnightDark, MidnightDark)
    )

    fun byId(id: String): NookThemeDef = all.firstOrNull { it.id == id } ?: all.first()
}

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

/** [darkMode] is "auto" (follow the phone), "light" or "dark". */
@Composable
fun NookTheme(
    themeId: String = "strawberry",
    darkMode: String = "auto",
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (darkMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val def = NookThemes.byId(themeId)
    val palette = if (dark) def.dark else def.light
    CompositionLocalProvider(LocalNook provides palette, content = content)
}
