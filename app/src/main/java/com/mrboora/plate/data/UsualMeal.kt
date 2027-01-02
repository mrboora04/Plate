package com.mrboora.plate.data

/**
 * "Usual dinner ≈ 620" (board ForecastWait): a forgotten breakfast, lunch or dinner, filled in with the middle one of
 * the last [WINDOW] real ones. Offered from [MIN] of them, and only when that day has no such meal. Saved like a
 * whole-day estimate ([MissedDays.UNIT]: shown with ≈, never used to learn from) but marked as one meal.
 */
object UsualMeal {
    const val KIND = "usual_meal"
    const val WINDOW = 14
    const val MIN = 7
    /** How far back those meals may be. */
    const val BACK = 60L

    data class Estimate(val meal: Meal, val kcal: Float, val protein: Float, val carbs: Float, val fat: Float)

    fun isOne(e: FoodEntry) = e.unit == MissedDays.UNIT && e.kind == KIND

    fun of(entries: List<FoodEntry>, day: Long, meal: Meal, today: Long): Estimate? {
        if (meal == Meal.SNACK || entries.any { it.day == day && it.meal == meal }) return null
        val real = entries.filter { it.meal == meal && it.unit != MissedDays.UNIT && it.day < today && it.kcal > 0f }
            .groupBy { it.day }.toList().sortedByDescending { it.first }.take(WINDOW).map { it.second }
        if (real.size < MIN) return null
        fun middle(of: (FoodEntry) -> Float): Float = real.map { l -> l.sumOf { of(it).toDouble() }.toFloat() }.sorted()
            .let { if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2f }
        return Estimate(meal, middle { it.kcal }, middle { it.protein }, middle { it.carbs }, middle { it.fat })
    }

    fun entry(day: Long, e: Estimate, at: Long) = FoodEntry(
        day = day, meal = e.meal, name = "Usual ${e.meal.label.lowercase()} (estimate)", brand = "", grams = 1f, createdAt = at,
        kcal = e.kcal, protein = e.protein, carbs = e.carbs, fat = e.fat, unit = MissedDays.UNIT, portion = 1f, kind = KIND,
    )
}
