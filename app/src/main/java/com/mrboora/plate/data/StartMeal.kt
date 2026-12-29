package com.mrboora.plate.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * The meal Add food opens on, and why (board MealTop): what you usually log about now, else the
 * clock; on a past day, the first of breakfast, lunch and dinner with nothing logged.
 */
object StartMeal {
    data class Start(val meal: Meal, val why: String)

    const val PICKED = "You picked this."
    const val ORDER = "Picked from the time of your order."

    /** Days a habit takes, out of the last [BACK], within [NEAR] minutes of this time. */
    const val DAYS = 3
    const val BACK = 14
    const val NEAR = 60

    /** The meal by the hour. India eats later: lunch to 4 PM, snacks to 7 PM, dinner to midnight. */
    fun clock(hour: Int, india: Boolean): Meal = if (!india) Meal.forNow(hour) else when (hour) {
        in 6..10 -> Meal.BREAKFAST
        in 11..15 -> Meal.LUNCH
        in 16..18 -> Meal.SNACK
        in 19..23 -> Meal.DINNER
        else -> Meal.SNACK
    }

    private fun byClock(hour: Int, india: Boolean): Start = clock(hour, india).let { m ->
        Start(m, when (m) {
            Meal.BREAKFAST -> "Picked because it's morning."
            Meal.LUNCH -> "Picked because it's lunchtime."
            Meal.DINNER -> "Picked because it's evening."
            Meal.SNACK -> if (hour in 16..18) "Picked because it's between lunch and dinner." else "Picked because it's late."
        })
    }

    /** [entries]: the diary of the last [BACK] days and of [day], the day being added to. */
    fun of(entries: List<FoodEntry>, day: Long, now: ZonedDateTime, india: Boolean): Start {
        val today = now.toLocalDate().toEpochDay()
        val real = entries.filter { it.unit != MissedDays.UNIT }
        if (day != today) {
            val has = real.filter { it.day == day }.map { it.meal }.toSet()
            val name = if (day == today - 1) "yesterday" else LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
            val empty = listOf(Meal.BREAKFAST, Meal.LUNCH, Meal.DINNER).firstOrNull { it !in has }
                ?: return Start(Meal.SNACK, "Picked because $name has its three meals already.")
            return Start(empty, "Picked because $name has no ${empty.label.lowercase()} yet.")
        }
        val clock = byClock(now.hour, india)
        val days = real.filter { it.day in (today - BACK) until today && about(it, now) }
            .groupBy { it.meal }.mapValues { (_, l) -> l.map { it.day }.distinct().size }
            .filterValues { it >= DAYS }
        // As often one as the other: the clock's.
        val meal = days.maxWithOrNull(compareBy({ it.value }, { it.key == clock.meal }))?.key ?: return clock
        return Start(meal, "Picked because you often have ${meal.label.lowercase()} around now.")
    }

    /** Logged on the day it was eaten, near this time: a past day filled in later says nothing about the time. */
    private fun about(e: FoodEntry, now: ZonedDateTime): Boolean {
        val at = Instant.ofEpochMilli(e.createdAt).atZone(now.zone)
        if (at.toLocalDate().toEpochDay() != e.day) return false
        val apart = abs((at.hour * 60 + at.minute) - (now.hour * 60 + now.minute))
        return minOf(apart, 24 * 60 - apart) <= NEAR
    }
}
