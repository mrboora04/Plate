package com.mrboora.plate.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.mrboora.plate.data.DayStatus
import com.mrboora.plate.ui.theme.PlateColors

/**
 * A day's colours, the same everywhere (day cards, the month calendar, Today): green on target,
 * red over, blue under. [strong] is for bars, badges and text; [soft] fills a whole card with a
 * light wash of it, mixed into the card colour so it works in light and dark mode.
 */
object StatusColors {
    /** How much of the strong colour goes into a card: light enough to read on. */
    const val WASH = 0.22f

    fun strong(s: DayStatus, c: PlateColors): Color = when (s) {
        DayStatus.ON_TARGET -> c.good
        DayStatus.OVER -> c.over
        DayStatus.UNDER -> c.water
        DayStatus.NOT_LOGGED -> c.muted
    }

    fun soft(s: DayStatus, c: PlateColors): Color =
        if (s == DayStatus.NOT_LOGGED) c.card else lerp(c.card, strong(s, c), WASH)

    /** One of the four reds ([com.mrboora.plate.data.OverSteps], board RedLine): the calendar's day and its number, a bar or ring, a whole card. */
    class Red(val fill: Color, val text: Color, val bar: Color, val card: Color)

    fun red(step: Int, c: PlateColors): Red = (if (c.ground.luminance() < 0.5f) DARK else LIGHT)[(step - 1).coerceIn(0, 3)].let { Red(it[0], if (it[1] == INK) c.ink else it[1], it[2], it[3]) }

    private val INK = Color.Unspecified
    private val LIGHT = listOf(
        listOf(Color(0xFFFBE3DD), INK, Color(0xFFE98F83), Color(0xFFFCEBE7)), listOf(Color(0xFFF3B9AE), INK, Color(0xFFDC6458), Color(0xFFF9DCD5)),
        listOf(Color(0xFFE27F73), INK, Color(0xFFC93C33), Color(0xFFF6CEC5)), listOf(Color(0xFFB3261E), Color.White, Color(0xFFB3261E), Color(0xFFF1B8AD)),
    )
    private val DARK = listOf(
        listOf(Color(0xFF4B3331), INK, Color(0xFFA8605A), Color(0xFF3D2F2F)), listOf(Color(0xFF743B36), INK, Color(0xFFCB6A62), Color(0xFF4A3331)),
        listOf(Color(0xFFA0423A), Color.White, Color(0xFFE9776E), Color(0xFF573430)), listOf(Color(0xFFD0443A), Color.White, Color(0xFFFF8A80), Color(0xFF6B342F)),
    )
}
