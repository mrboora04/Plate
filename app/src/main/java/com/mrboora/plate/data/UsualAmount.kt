package com.mrboora.plate.data

import kotlin.math.roundToInt

/**
 * The one amount a food you've had before is offered at, everywhere on Add food (board MealTop): the
 * amount in [SAME] of its last [OF] logs at this meal, else last time's at this meal, else last time's
 * at any meal. A food not had in [DAYS] days goes back to its standard serving.
 */
class UsualAmount(history: List<FoodEntry>, val meal: Meal) {
    /** [usual]: a real habit at this meal, not only last time. */
    data class Had(val amount: Float, val usual: Boolean)

    private val byKey = history.filter { it.unit != MissedDays.UNIT && it.grams > 0f }.groupBy { MicroFill.key(it) }

    /** Null when it wasn't had, or was logged in another unit than it's measured in now. */
    fun of(food: FoodItem): Had? {
        val unit = unit(food)
        val had = byKey[food.key].orEmpty().filter { it.unit == unit }.sortedByDescending { it.createdAt }
        val here = had.filter { it.meal == meal }
        here.take(OF).groupBy { (it.grams * 100f).roundToInt() }.values.firstOrNull { it.size >= SAME }?.let { return Had(it[0].grams, true) }
        return (here.firstOrNull() ?: had.firstOrNull())?.let { Had(it.grams, false) }
    }

    /** "Your usual at lunch · 1 bowl · 200 g", "Same as last time · ½ bowl · 100 g". */
    fun say(food: FoodItem, had: Had): String =
        (if (!had.usual) "Same as last time" else if (meal == Meal.SNACK) "Your usual for snacks" else "Your usual at ${meal.label.lowercase()}") +
            " · " + Yours.say(food, had.amount)

    companion object {
        const val DAYS = 60L
        const val OF = 5
        const val SAME = 3

        /** The unit a food is logged in. */
        fun unit(food: FoodItem) = if (food.perItem) "item" else if (Portions.isDrink(food)) "ml" else "g"
    }
}
