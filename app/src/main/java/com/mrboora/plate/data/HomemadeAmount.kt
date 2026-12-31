package com.mrboora.plate.data

import kotlin.math.roundToInt

/**
 * "How much did you have?" for a saved homemade dish (design 1.2, Dec 11): the last amount you
 * had, your own bowl, and an amount that fits what's left of your day.
 */
object HomemadeAmount {
    /** Meal shares when there are fewer than [MIN_DAYS] fully logged days to learn from. */
    val DEFAULT_SHARES = mapOf(Meal.BREAKFAST to 0.25f, Meal.LUNCH to 0.35f, Meal.DINNER to 0.30f, Meal.SNACK to 0.10f)
    const val MIN_DAYS = 7
    const val WINDOW_DAYS = 14
    /** Under this much left, "Fits your day" isn't offered. */
    const val MIN_LEFT = 150f

    /** A saved homemade dish: counted in servings of [FoodItem.servingG] grams. */
    fun isHomemade(food: FoodItem): Boolean = food.perItem && food.brand == "Homemade" && food.servingG > 0f

    private val IN_THE_HAND = Regex("""\b(sandwich(es)?|toasts?|burgers?|wraps?|rolls?|rotis?|parathas?|naans?|omelett?e?s?|tacos?|burritos?|quesadillas?|cakes?|cookies|ladd?oos?|shakes?|milkshakes?|smoothies?|lassi|juice|chai|tea|coffee)\b""")
    private val SPOONED = Regex("""\b(dal|daal|dahl|sabji|sabzi|subzi|curry|curries|soup|stew|rice|salad|khichdi|raita|bowl|meal)\b""")

    /**
     * Whether a dish is had by the bowl, so your katori is worth offering: not a pizza, a sandwich
     * or a shake (Boora, Dec 27). "Toast with egg curry" still is.
     */
    fun fromABowl(name: String): Boolean = name.lowercase().let { n ->
        !Regex("""\bpizzas?\b""").containsMatchIn(n) && (SPOONED.containsMatchIn(n) || !IN_THE_HAND.containsMatchIn(n))
    }

    /**
     * How each meal shares a day: the median share over the fully logged days in the last
     * [WINDOW_DAYS] before [today] (a day with an estimated entry isn't fully logged, and neither
     * is one under [minKcal]). Fewer than [MIN_DAYS] such days: [DEFAULT_SHARES].
     */
    fun shares(entries: List<FoodEntry>, today: Long, minKcal: Float): Map<Meal, Float> {
        val days = entries.filter { it.day in (today - WINDOW_DAYS) until today }.groupBy { it.day }.values
            .filter { d -> d.none { it.unit == MissedDays.UNIT } && d.sumOf { it.kcal.toDouble() } >= minKcal }
        if (days.size < MIN_DAYS) return DEFAULT_SHARES
        val medians = Meal.entries.associateWith { m ->
            days.map { d -> d.filter { it.meal == m }.sumOf { it.kcal.toDouble() }.toFloat() / d.sumOf { it.kcal.toDouble() }.toFloat() }.median()
        }
        val sum = medians.values.sum()
        return if (sum <= 0f) DEFAULT_SHARES else medians.mapValues { it.value / sum }
    }

    private fun List<Float>.median(): Float = sorted().let { s -> if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2f }

    /**
     * Grams of [food] that fit the rest of the day: what's left × this meal's share ÷ the shares
     * of this meal and the ones still to come, rounded to 10 g and kept to 0.5–1.5× the usual
     * serving. Null with no target, under [MIN_LEFT] left, or already over.
     */
    fun fits(food: FoodItem, targetKcal: Int?, loggedToday: Float, meal: Meal, shares: Map<Meal, Float>, still: Set<Meal> = after(meal)): Float? {
        val budget = budget(targetKcal, loggedToday, meal, shares, still) ?: return null
        val kcalPerGram = food.kcal100 / food.servingG
        if (kcalPerGram <= 0f) return null
        val grams = ((budget / kcalPerGram) / 10f).roundToInt() * 10f
        return grams.coerceIn(food.servingG * 0.5f, food.servingG * 1.5f).let { (it / 10f).roundToInt() * 10f }
    }

    private fun after(meal: Meal): Set<Meal> = Meal.entries.filter { it.ordinal >= meal.ordinal }.toSet()

    /**
     * The meals today's calories must still cover, [meal] included. A snack keeps room for the meals that
     * aren't logged yet and whose time isn't over; after dinner time it gets the rest (nutrition, Dec 29).
     */
    fun still(meal: Meal, had: Set<Meal>, hour: Int, india: Boolean): Set<Meal> {
        if (meal != Meal.SNACK) return after(meal)
        val ahead = (hour..23).map { StartMeal.clock(it, india) }.toSet()
        return (ahead - had) + Meal.SNACK
    }

    /** The calories [meal] has room for: what's left × its share ÷ the shares still to come. Null as in [fits]. */
    fun budget(targetKcal: Int?, loggedToday: Float, meal: Meal, shares: Map<Meal, Float>, still: Set<Meal> = after(meal)): Float? {
        if (targetKcal == null || targetKcal <= 0) return null
        val left = targetKcal - loggedToday
        if (left < MIN_LEFT) return null
        val share = shares[meal] ?: return null
        val toCome = still.sumOf { (shares[it] ?: 0f).toDouble() }.toFloat()
        if (toCome <= 0f) return null
        return left * share / toCome
    }

    /** "Tuesday dinner", "yesterday's dinner", "today's lunch". */
    fun whenLabel(day: Long, meal: Meal, today: Long): String {
        val m = meal.label.lowercase().removeSuffix("s")
        return when (day) {
            today -> "today's $m"
            today - 1 -> "yesterday's $m"
            else -> java.time.LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH) + " $m"
        }
    }
}

/**
 * What the homemade amount screen offers: the last amount (grams and when) and what fits the day. For a
 * dish that's counted ([CountedDish]): how many last time, the calories this meal has room for, and one's.
 */
data class HomemadeHelp(
    val lastGrams: Float? = null, val lastWhen: String = "", val fitsGrams: Float? = null,
    val lastCount: Float? = null, val kcalLeft: Float? = null, val kcalEach: Float = 0f,
)
