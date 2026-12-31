package com.mrboora.plate.data

import kotlin.math.roundToInt

/**
 * Workout calories from type and minutes, using MET values from the Compendium of Physical
 * Activities. Plate counts only the extra burn, (MET − 1) × kg × hours, because resting energy
 * is already in the day's burn.
 */
object Workouts {
    /** [steps]: a phone counts steps while doing it, so it may already be in the day's steps. */
    data class Kind(val name: String, val met: Float, val steps: Boolean = false)

    val kinds = listOf(
        Kind("Walk", 3.5f, true),
        Kind("Brisk walk", 4.3f, true),
        Kind("Run", 9.8f, true),
        Kind("Cycling", 7.5f),
        Kind("Gym / weights", 5.0f),
        Kind("HIIT", 8.0f, true),
        Kind("Swimming", 7.0f),
        Kind("Sports", 7.0f, true),
        Kind("Dance", 5.0f, true),
        Kind("Yoga", 2.5f),
    )

    fun inSteps(kind: String): Boolean = kinds.any { it.name == kind && it.steps }

    fun kcal(kind: Kind, minutes: Int, kg: Float): Int = ((kind.met - 1f) * kg * minutes / 60f).roundToInt()
}
