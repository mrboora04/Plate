package com.mrboora.plate.data

import kotlin.math.roundToInt

/**
 * A homemade dish from before Plate kept what went into it (2.16.8 and older) has a name and calories,
 * so its vitamins read "No info" (board RebuildMix). Its ingredients can be added later. The name and
 * the weight of a serving stay, so the diary's old rows find the new numbers ([MicroFill]).
 */
object DishRebuild {
    /** A dish made in Plate with nothing known about what's in it. */
    fun needs(food: FoodItem): Boolean =
        food.source == FoodItem.Source.CUSTOM && HomemadeAmount.isHomemade(food) && food.micros.isEmpty() && food.recipe == null

    /**
     * How many servings the pot makes. The old dish didn't keep it, so it's worked out from the calories:
     * a 1,400 kcal pot of what was 460 kcal a serving makes 3.
     */
    fun servings(old: FoodItem, potKcal: Float): Int = if (old.kcal100 <= 0f) 1 else (potKcal / old.kcal100).roundToInt().coerceIn(1, MOST)
    const val MOST = 30

    /** The same dish, with its numbers from [parts]. */
    fun build(old: FoodItem, parts: List<Mix.Part>, servings: Int): FoodItem {
        val new = Mix.build(old.name, CookingLoss.ways(Templates.forText(old.name), parts.map { "" to it }, old.name), servings)
        return old.copy(
            kcal100 = new.kcal100, protein100 = new.protein100, carbs100 = new.carbs100, fat100 = new.fat100,
            micros = new.micros, recipe = new.recipe, estimated = new.estimated, unknown = new.unknown,
        )
    }
}
