package com.mrboora.plate.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/** The two small extras on Today that can be turned off in Profile: dish pictures and the usual-time pop-up. */
object TodayExtras {
    private fun prefs(c: Context) = c.getSharedPreferences("plate_today", Context.MODE_PRIVATE)
    val pictures = mutableStateOf(true)
    val usual = mutableStateOf(true)

    fun load(c: Context) {
        pictures.value = prefs(c).getBoolean("pictures", true)
        usual.value = prefs(c).getBoolean("usual", true)
    }
    fun setPictures(c: Context, on: Boolean) { prefs(c).edit().putBoolean("pictures", on).apply(); pictures.value = on }
    fun setUsual(c: Context, on: Boolean) { prefs(c).edit().putBoolean("usual", on).apply(); usual.value = on }

    /** The pop-up shows once a day for each meal, and not again on a day it was closed with ×. */
    fun mayShow(c: Context, day: Long, meal: Meal): Boolean =
        usual.value && prefs(c).getLong("closed", -1) != day && prefs(c).getLong("shown ${meal.name}", -1) != day
    fun shown(c: Context, day: Long, meal: Meal) = prefs(c).edit().putLong("shown ${meal.name}", day).apply()
    fun closed(c: Context, day: Long) = prefs(c).edit().putLong("closed", day).apply()
}

/**
 * "You often have this about now" (board UsualTime): a food logged on at least [DAYS] of the last
 * [BACK] days within [NEAR] minutes of this time. Worked out on the phone from the diary.
 */
object UsualTime {
    const val DAYS = 3
    const val BACK = 14
    const val NEAR = 45

    /** [last] is logged again as it was; [days] is how many days it was had about now. */
    data class Food(val last: FoodEntry, val days: Int)

    fun find(entries: List<FoodEntry>, now: ZonedDateTime): List<Food> {
        val today = now.toLocalDate().toEpochDay()
        fun key(e: FoodEntry) = (e.brand.trim() + "|" + e.name.trim()).lowercase()
        val had = entries.filter { it.day == today }.map(::key).toSet()
        return entries.asSequence()
            .filter { it.day in (today - BACK) until today && it.unit != MissedDays.UNIT && key(it) !in had }
            // Logged on the day it was eaten: a past day filled in later says nothing about the time.
            .filter { on(it, now.zone).toLocalDate().toEpochDay() == it.day && near(on(it, now.zone), now) }
            .groupBy(::key).values
            .map { l -> Food(l.maxBy { it.createdAt }, l.map { it.day }.distinct().size) }
            .filter { it.days >= DAYS }
            .sortedWith(compareByDescending<Food> { it.days }.thenByDescending { it.last.createdAt })
            .take(2)
    }

    private fun on(e: FoodEntry, zone: ZoneId) = Instant.ofEpochMilli(e.createdAt).atZone(zone)
    private fun near(a: ZonedDateTime, b: ZonedDateTime): Boolean {
        val apart = abs((a.hour * 60 + a.minute) - (b.hour * 60 + b.minute))
        return minOf(apart, 24 * 60 - apart) <= NEAR
    }
}
