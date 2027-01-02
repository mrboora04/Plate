package com.mrboora.plate.data

import android.content.Context
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Days with nothing logged. Forgetting a day is normal; leaving it empty makes the forecast think
 * nothing was eaten, and guessing it silently would make the log less honest. So the person
 * chooses, per day: **skip** (stays unlogged) or **use an estimate** (Boora, Dec 7):
 *
 * - The estimate is the median kcal of the last [WINDOW] fully logged days, or of the same
 *   weekday when this person's weekends clearly differ from weekdays ([WEEKEND_DIFF]).
 * - It is saved as one diary entry marked as an estimate ([UNIT]), shown with ≈, and can be
 *   edited or deleted later like any entry.
 * - Estimated days count in the forecast, but never in [BodyCheck]: an estimate is made from the
 *   log, so measuring the log against the scale with it would be circular.
 * - No estimates until there are [MIN_REAL_DAYS] fully logged days, and at most [MAX_IN_A_ROW]
 *   estimated days in a row: after that, days stay unlogged.
 *
 * Logic only; the prompt's wording and look come from the UI/UX thread.
 */
object MissedDays {
    /** [FoodEntry.unit] of an estimated day's entry. */
    const val UNIT = "estimate"
    const val NAME = "Usual day (estimate)"
    const val WINDOW = 14
    const val MIN_REAL_DAYS = 7
    const val MAX_IN_A_ROW = 5
    /** How far back Plate asks about missed days. */
    const val ASK_BACK = 7
    /** Weekends "differ" when their median is this much above or below weekdays'. */
    const val WEEKEND_DIFF = 0.15f
    /** Same-weekday days needed to use them instead of the last [WINDOW] days. */
    private const val MIN_SAME_WEEKDAY = 2

    data class Estimate(val kcal: Float, val protein: Float, val carbs: Float, val fat: Float, val sameWeekday: Boolean)

    private fun weekend(day: Long) = LocalDate.ofEpochDay(day).dayOfWeek.let { it == DayOfWeek.SATURDAY || it == DayOfWeek.SUNDAY }
    private fun weekday(day: Long) = LocalDate.ofEpochDay(day).dayOfWeek

    private fun median(xs: List<Float>): Float {
        val s = xs.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2f
    }

    /** Real, fully logged days before [day] (estimates and half-logged days left out). */
    private fun realDays(history: List<DaySummary>, day: Long, minKcal: Float) =
        history.filter { it.day < day && !it.estimated && !it.partly && it.kcal >= minKcal }.sortedByDescending { it.day }

    /**
     * Days before [today] with nothing logged, newest first, from the last [ASK_BACK] days and
     * not before the first day ever logged. Days already answered (skipped) are left out.
     */
    fun missed(history: List<DaySummary>, today: Long, answered: Set<Long> = emptySet()): List<Long> {
        val first = history.minOfOrNull { it.day } ?: return emptyList()
        val logged = history.filter { it.kcal > 0f || it.estimated }.map { it.day }.toSet()
        return ((today - ASK_BACK) until today).filter { it >= first && it !in logged && it !in answered }.sortedDescending()
    }

    /** Estimated days in a row right before [day]. */
    fun estimatedInARow(history: List<DaySummary>, day: Long): Int {
        val byDay = history.associateBy { it.day }
        var n = 0
        var d = day - 1
        while (byDay[d]?.estimated == true) { n++; d-- }
        return n
    }

    /**
     * The estimate for [day], or null when Plate shouldn't offer one: fewer than [MIN_REAL_DAYS]
     * fully logged days, or [MAX_IN_A_ROW] estimated days already in a row before it.
     * [minKcal] is what counts as fully logged ([Forecast.halfLoggedBelow]).
     */
    fun estimate(history: List<DaySummary>, day: Long, minKcal: Float): Estimate? {
        val real = realDays(history, day, minKcal)
        if (real.size < MIN_REAL_DAYS) return null
        if (estimatedInARow(history, day) >= MAX_IN_A_ROW) return null
        val recent = real.take(WINDOW)
        val ends = recent.filter { weekend(it.day) }
        val weeks = recent.filterNot { weekend(it.day) }
        val differ = ends.isNotEmpty() && weeks.isNotEmpty() &&
            kotlin.math.abs(median(ends.map { it.kcal }) - median(weeks.map { it.kcal })) > WEEKEND_DIFF * median(weeks.map { it.kcal })
        // Same weekday from the last 8 weeks, when weekends differ and there are enough of them.
        val same = real.filter { weekday(it.day) == weekday(day) && it.day >= day - 56 }
        val use = if (differ && same.size >= MIN_SAME_WEEKDAY) same else recent
        return Estimate(
            kcal = median(use.map { it.kcal }),
            protein = median(use.map { it.protein }),
            carbs = median(use.map { it.carbs }),
            fat = median(use.map { it.fat }),
            sameWeekday = use === same,
        )
    }

    /** The diary entry an estimate is saved as: one entry, marked, editable later. */
    fun entry(day: Long, e: Estimate): FoodEntry = FoodEntry(
        day = day, meal = Meal.SNACK, name = NAME, brand = "", grams = 1f,
        kcal = e.kcal, protein = e.protein, carbs = e.carbs, fat = e.fat, unit = UNIT, portion = 1f,
    )

    private fun prefs(c: Context) = c.getSharedPreferences("plate_missed_days", Context.MODE_PRIVATE)

    /** Days the person chose to skip: not asked about again. */
    fun skipped(c: Context): Set<Long> = prefs(c).getStringSet("skipped", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    fun skip(c: Context, day: Long) {
        prefs(c).edit().putStringSet("skipped", (skipped(c) + day).map { it.toString() }.toSet()).apply()
    }

    /**
     * "Later", or the sheet closed by tapping outside: not asked again today, so it doesn't come
     * back on every launch (2.15.28 test). Days still unanswered are asked about tomorrow.
     */
    fun putOff(c: Context, today: Long) = prefs(c).edit().putLong("put_off_on", today).apply()

    fun putOffToday(c: Context, today: Long): Boolean = prefs(c).getLong("put_off_on", Long.MIN_VALUE) == today
}
