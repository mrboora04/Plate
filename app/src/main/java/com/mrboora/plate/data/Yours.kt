package com.mrboora.plate.data

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * "Yours · usual around lunch" on Add food (board AddHome): your own foods and dishes in one list,
 * ordered by what you usually have at this meal, each at the amount you usually have.
 */
object Yours {
    /** One row: + adds exactly [amount] (g, ml or items), which is what [sub] says. */
    data class Row(val food: FoodItem, val amount: Float, val sub: String)

    const val DAYS = 60L
    /** Shown before "Show all your foods". */
    const val TOP = 5

    /** [saved] most recently used first; [history] is the diary of the last [DAYS] days. */
    fun rows(saved: List<FoodItem>, history: List<FoodEntry>, meal: Meal): List<Row> {
        val byKey = history.filter { it.unit != MissedDays.UNIT && it.grams > 0f }.groupBy { MicroFill.key(it) }
        return saved.map { f ->
            val had = byKey[f.key].orEmpty().filter { (it.unit == "item") == f.perItem }
            // The amount logged most often; on a tie, the latest.
            val usual = had.groupBy { it.grams }.values.maxWithOrNull(compareBy({ it.size }, { l -> l.maxOf { it.createdAt } }))?.first()?.grams
            val score = 3 * had.count { it.meal == meal } + had.size
            score to row(f, usual)
        }.sortedByDescending { it.first }.map { it.second }
    }

    /** [usual] null: never logged in the window, so the food's own serving. */
    fun row(food: FoodItem, usual: Float? = null): Row {
        val amount = usual ?: Portions.usual(food).second
        val said = say(food, amount)
        val sub = when {
            isDish(food) -> "Your dish · " + (if (usual != null) "usually " else "") + said
            food.brand.isNotBlank() && !Sources.platesOwn(food) -> "$said · ${food.brand}"
            else -> said
        }
        return Row(food, amount, sub)
    }

    private fun isDish(food: FoodItem) = food.brand == "Homemade"

    /** An amount in kitchen words: "540 g" of a dish, "1 cup · 250 ml", "2 roti", "¾ bowl · 150 g". */
    fun say(food: FoodItem, amount: Float): String {
        val (label, usual) = Portions.usual(food)
        return when {
            CountedDish.of(food) != null -> CountedDish.say(CountedDish.of(food)!!, amount)
            HomemadeAmount.isHomemade(food) -> "${(amount * food.servingG).roundToInt()} g"
            abs(usual - amount) < 0.01f -> label
            Portions.isDrink(food) && !food.perItem -> if (amount == 250f) "1 cup · 250 ml" else "${amount.roundToInt()} ml"
            else -> MealIdeas.amount(MealIdeas.Part(food, amount))
        }
    }
}
