package com.mrboora.plate.data

import kotlin.math.max
import kotlin.math.roundToInt

data class Targets(val kcal: Int, val proteinG: Int, val carbsG: Int, val fatG: Int, val bmr: Int, val tdee: Int)

object Nutrition {
    /** About 7,700 kcal per kg of body fat. */
    private const val KCAL_PER_KG = 7700f

    /** Mifflin-St Jeor resting energy. */
    fun bmr(sex: Sex, weightKg: Float, heightCm: Float, age: Int): Float =
        10f * weightKg + 6.25f * heightCm - 5f * age + if (sex == Sex.MALE) 5f else -161f

    /** Under this body mass index Plate gives no lower target (nutrition thread, Dec 29). */
    const val LEAST_BMI = 18.5f
    const val ADULT = 18

    /** Under [ADULT] no screen shows a calorie target, or anything worked out from one (boards TodayTeen, TeenRest). */
    fun noTarget(p: Profile): Boolean = p.age < ADULT

    /** True when losing isn't for this person now: their weight is at or under [LEAST_BMI]. Adults only; [planned] covers the rest. */
    fun thin(weightKg: Float, heightCm: Float): Boolean = bmi(weightKg, heightCm) <= LEAST_BMI

    /**
     * The profile the target is worked out from. Under [ADULT] there's no planned change, and nobody at or
     * under [LEAST_BMI] is given a lower target, also when they get there by losing: both stay at maintain.
     */
    fun planned(p: Profile): Profile =
        if (p.age < ADULT || p.goal == Goal.LOSE && thin(p.weightKg, p.heightCm)) p.copy(goal = Goal.MAINTAIN, paceKgPerWeek = 0f) else p

    /**
     * [burnFactor]: the person's own adjustment from "your log vs your scale" ([BurnFactor]), 1 by default.
     * [activityFactor]: the regular day's level ([WeekBurn], premium); their profile level by default.
     * [extraKcal]: what an irregular day's steps add ([WeekBurn]), before the lowest aim is applied.
     */
    fun targets(p: Profile, burnFactor: Float = 1f, activityFactor: Float = p.activity.factor, extraKcal: Int = 0): Targets {
        @Suppress("NAME_SHADOWING") val p = planned(p)
        val bmr = bmr(p.sex, p.weightKg, p.heightCm, p.age)
        val tdee = bmr * activityFactor * burnFactor + extraKcal
        val raw = wanted(p, burnFactor, activityFactor) + extraKcal
        val kcal = (max(raw, lowest(p).toFloat()) / 10f).roundToInt() * 10

        // Protein g per kg by the profile's activity (not the week's level, so it doesn't jump day to day),
        // plus 0.2 when losing weight; capped at 2.2 g/kg of goal weight. Fat 28% of energy, carbs the rest.
        val proteinG = minOf(proteinPerKg(p) * p.weightKg, 2.2f * p.goalWeightKg).roundToInt()
        val fatG = (kcal * 0.28f / 9f).roundToInt()
        val carbsG = max(0, ((kcal - proteinG * 4 - fatG * 9) / 4f).roundToInt())
        return Targets(kcal, proteinG, carbsG, fatG, bmr.roundToInt(), tdee.roundToInt())
    }

    /** The lowest aim Plate gives. */
    fun lowest(p: Profile): Int = if (p.sex == Sex.MALE) 1500 else 1200

    /** True when the goal's pace asks for less than [lowest], so the aim isn't the pace that was chosen. */
    fun atLowest(p: Profile, t: Targets): Boolean {
        @Suppress("NAME_SHADOWING") val p = planned(p)
        val delta = p.paceKgPerWeek * KCAL_PER_KG / 7f
        return t.tdee + when (p.goal) { Goal.LOSE -> -delta; Goal.MAINTAIN -> 0f; Goal.GAIN -> delta } < lowest(p)
    }

    /** The aim for the goal's pace, before the lowest aim Plate gives. */
    fun wanted(p: Profile, burnFactor: Float, activityFactor: Float): Float {
        @Suppress("NAME_SHADOWING") val p = planned(p)
        val tdee = bmr(p.sex, p.weightKg, p.heightCm, p.age) * activityFactor * burnFactor
        val delta = p.paceKgPerWeek * KCAL_PER_KG / 7f
        return when (p.goal) {
            Goal.LOSE -> tdee - delta
            Goal.MAINTAIN -> tdee
            Goal.GAIN -> tdee + delta
        }
    }

    /** Grams of protein per kg of body weight for the profile's activity level (+0.2 when losing). */
    fun proteinPerKg(p: Profile): Float {
        val base = when (p.activity) {
            Activity.SEDENTARY -> 1.0f
            Activity.LIGHT -> 1.2f
            Activity.MODERATE -> 1.4f
            Activity.VERY, Activity.EXTRA -> 1.6f
        }
        return if (p.goal == Goal.LOSE) base + 0.2f else base
    }

    fun bmi(weightKg: Float, heightCm: Float): Float {
        val m = heightCm / 100f
        return if (m <= 0f) 0f else weightKg / (m * m)
    }

    fun bmiLabel(bmi: Float): String = when {
        bmi <= 0f -> "—"
        bmi < 18.5f -> "Underweight"
        bmi < 25f -> "Healthy range"
        bmi < 30f -> "Overweight"
        else -> "Obese range"
    }

    /** Weeks to reach the goal weight at the chosen pace, or null if not applicable. */
    fun weeksToGoal(p: Profile, currentKg: Float): Int? {
        @Suppress("NAME_SHADOWING") val p = planned(p.copy(weightKg = currentKg))
        if (p.goal == Goal.MAINTAIN || p.paceKgPerWeek <= 0f) return null
        val diff = if (p.goal == Goal.LOSE) currentKg - p.goalWeightKg else p.goalWeightKg - currentKg
        if (diff <= 0f) return 0
        return kotlin.math.ceil(diff / p.paceKgPerWeek).toInt()
    }
}
