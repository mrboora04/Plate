package com.mrboora.plate.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.mrboora.plate.data.DayStatus
import com.mrboora.plate.ui.theme.PlateColors

/**
 * A day's colours, the same everywhere (day cards, the month calendar, Today): green on target,
 * red over, blue under. Over and under come in four steps ([red], [blue]). [soft] is a light wash of
 * [strong] in the card colour: days on target, and the nutrient months.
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

    /** One step of red or blue (board SoftSteps): the calendar's day, a bar or ring, a whole card. Numbers on them stay ink. */
    class Step(val fill: Color, val bar: Color, val card: Color)

    /** [step] 1 to 4 over the goal ([com.mrboora.plate.data.OverSteps]). */
    fun red(step: Int, c: PlateColors): Step = (if (dark(c)) RED_DARK else RED)[(step - 1).coerceIn(0, 3)]
    /** [step] 1 to 4 under the goal ([com.mrboora.plate.data.UnderSteps]). */
    fun blue(step: Int, c: PlateColors): Step = (if (dark(c)) BLUE_DARK else BLUE)[(step - 1).coerceIn(0, 3)]

    private fun dark(c: PlateColors) = c.ground.luminance() < 0.5f
    private fun steps(vararg s: Triple<Long, Long, Long>) = s.map { (fill, bar, card) -> Step(Color(fill), Color(bar), Color(card)) }
    private val RED = steps(
        Triple(0xFFFBE7E1, 0xFFEBA79C, 0xFFFDF1ED), Triple(0xFFF6D0C7, 0xFFDF877A, 0xFFFBE5DF), Triple(0xFFEEB3A7, 0xFFD06B5F, 0xFFF7D8D0), Triple(0xFFE29285, 0xFFBF5348, 0xFFF2C8BE),
    )
    private val RED_DARK = steps(
        Triple(0xFF4D3C3C, 0xFFB0756E, 0xFF3B3233), Triple(0xFF5F4644, 0xFFC88079, 0xFF453738), Triple(0xFF7A534F, 0xFFDE8F87, 0xFF503D3C), Triple(0xFF96625C, 0xFFF0A59D, 0xFF5D4543),
    )
    private val BLUE = steps(
        Triple(0xFFECF0FC, 0xFFB7C4EE, 0xFFF4F6FD), Triple(0xFFDAE2F8, 0xFFA3B3E8, 0xFFECF0FB), Triple(0xFFC5D0F3, 0xFF8FA2E0, 0xFFE3E9F9), Triple(0xFFAFBDEC, 0xFF7A90D8, 0xFFDAE2F7),
    )
    private val BLUE_DARK = steps(
        Triple(0xFF3A4158, 0xFF7E8CC0, 0xFF33353F), Triple(0xFF424C6A, 0xFF93A2D6, 0xFF383C4D), Triple(0xFF4B577D, 0xFFA8B7E8, 0xFF3F455D), Triple(0xFF566493, 0xFFBFCBF6, 0xFF474F6E),
    )
}
