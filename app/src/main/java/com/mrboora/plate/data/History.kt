package com.mrboora.plate.data

import kotlin.math.roundToInt

/** How a day went against the calorie target. */
enum class DayStatus { ON_TARGET, OVER, UNDER, NOT_LOGGED }

/**
 * How far over the goal a day is, in four steps (board RedLine; nutrition's limits, Dec 31). On target up to
 * goal × 1.05. The darkest starts past what the body burns, max(burn × 1.05, goal × 1.20), with three equal
 * steps before it. The app, the calendar and the widget all ask this.
 */
object OverSteps {
    /** The most kcal that is still on target, then the most of each of the first three steps. */
    fun limits(goal: Int, burn: Int): List<Int> {
        // In hundredths of a kcal, so no rounding creeps in.
        val low = goal * 105
        val dark = maxOf(burn * 105, goal * 120)
        return listOf((low + 50) / 100, (2 * low + dark) / 300, (low + 2 * dark) / 300, (dark + 50) / 100)
    }

    /** 0 while it's on target (or under), 1 a bit over, 4 a lot. [burn] is the day's burn before the pace is taken off. */
    fun of(eaten: Float, goal: Int, burn: Int): Int = if (goal <= 0 || eaten.isNaN()) 0 else limits(goal, burn).count { eaten.roundToInt() > it }
    fun of(eaten: Float, t: Targets): Int = of(eaten, t.kcal, t.tdee)
}

/**
 * How far under the goal a finished day is, in four steps (board SoftSteps; nutrition's limits, Jan 2): under
 * 70% of the goal, 62.5%, 55% and 47.5%.
 */
object UnderSteps {
    /** 0 while it's on target (or over), 1 a bit under, 4 a lot. */
    fun of(eaten: Float, goal: Int): Int =
        if (goal <= 0 || eaten.isNaN() || eaten <= 0f) 0 else listOf(700, 625, 550, 475).count { eaten * 1000f < goal.toFloat() * it }
}

/** How a logged day is coloured on Progress. */
enum class DayTone {
    ON_TARGET, OVER, UNDER,
    /** Under half of resting energy: almost always half-logged, so it says nothing about the day's food. */
    LITTLE,
    /** Today while it's still under: the day isn't over. */
    OPEN;

    companion object {
        /** [minKcal] is [Forecast.halfLoggedBelow]. */
        fun of(d: DaySummary, today: Long, minKcal: Float): DayTone = when {
            d.status == DayStatus.OVER -> OVER
            d.status == DayStatus.ON_TARGET -> ON_TARGET
            d.day >= today -> OPEN
            d.little(minKcal) -> LITTLE
            else -> UNDER
        }
    }
}

/** One day of the diary, summarised for the Progress screen. */
data class DaySummary(
    val day: Long,
    val kcal: Float,
    val protein: Float,
    val carbs: Float,
    val fat: Float,
    val waterMl: Int,
    val weightKg: Float?,
    /** Foods eaten that day, biggest first (same food added up). */
    val foods: List<Pair<String, Float>>,
    val status: DayStatus,
    /** Not logged: filled in with an estimate ([MissedDays]). Counts in the forecast, never in [BodyCheck]. */
    val estimated: Boolean = false,
    /** [OverSteps]: how far over that day's own goal, 0 to 4. */
    val over: Int = 0,
    /** That day's own goal, so a day can say how much it was over. */
    val goal: Int = 0,
    /** One of its meals is a usual one filled in ([UsualMeal]): in the forecast, never in [BodyCheck]. */
    val partly: Boolean = false,
    /** Something real was logged, not only estimates. */
    val logged: Boolean = true,
    /** What the person said when Plate asked if that was all ([DayAnswers]). */
    val answer: DayAnswers.Answer? = null,
) {
    /** So little that some of it is probably missing, and nobody said that was all. */
    fun little(minKcal: Float) = kcal < minKcal && answer != DayAnswers.Answer.ALL && answer != DayAnswers.Answer.ADDED
}

object History {
    /**
     * On target: from 70% of the goal up to 5% over it. Over: more than 5% over.
     * Under: less than 70%, since eating far too little isn't the goal either.
     */
    fun status(kcal: Float, target: Int): DayStatus = when {
        kcal <= 0f || target <= 0 -> DayStatus.NOT_LOGGED
        OverSteps.of(kcal, target, 0) > 0 -> DayStatus.OVER
        kcal < target * 0.70f -> DayStatus.UNDER
        else -> DayStatus.ON_TARGET
    }

    fun summarise(
        entries: List<FoodEntry>,
        water: List<Water>,
        weights: List<WeightEntry>,
        target: Int,
        /** What the body burned that day, for how red it gets. */
        burnOf: (Long) -> Int = { 0 },
        /** The aim of a day that had its own (an irregular day); [target] for every other day. */
        targetOf: (Long) -> Int = { target },
    ): List<DaySummary> {
        val waterByDay = water.associate { it.day to it.ml }
        val weightByDay = weights.associate { it.day to it.kg }
        return entries.groupBy { it.day }.map { (day, list) ->
            val kcal = list.sumOf { it.kcal.toDouble() }.toFloat()
            DaySummary(
                day = day,
                kcal = kcal,
                protein = list.sumOf { it.protein.toDouble() }.toFloat(),
                carbs = list.sumOf { it.carbs.toDouble() }.toFloat(),
                fat = list.sumOf { it.fat.toDouble() }.toFloat(),
                waterMl = waterByDay[day] ?: 0,
                weightKg = weightByDay[day],
                foods = list.groupBy { it.name }.map { (n, es) -> n to es.sumOf { it.kcal.toDouble() }.toFloat() }
                    .sortedByDescending { it.second },
                status = status(kcal, targetOf(day)),
                estimated = list.any { it.unit == MissedDays.UNIT && !UsualMeal.isOne(it) },
                partly = list.any(UsualMeal::isOne), logged = list.any { it.unit != MissedDays.UNIT },
                over = OverSteps.of(kcal, targetOf(day), burnOf(day)),
                goal = targetOf(day),
            )
        }.sortedByDescending { it.day }
    }
}
