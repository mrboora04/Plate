package com.mrboora.plate.data

import kotlin.math.abs

/**
 * Body-weight forecast, worked out offline from the diary, step by step:
 *
 * 1. **You eat**: average kcal over your recent fully logged days (today is left out; it isn't over).
 * 2. **You burn**: resting energy (Mifflin-St Jeor) × your activity factor, at today's weight.
 * 3. **Balance**: eat − burn, per day.
 * 4. **Pace**: about 7,700 kcal is 1 kg of body weight, so balance × 7 ÷ 7,700 = kg per week.
 * 5. **Forecast**: simulated day by day. As you get lighter you burn a little less (and more when
 *    heavier), so weight curves toward a **settling point**, where burn equals what you eat.
 * 6. **Scale check**: the trend of your actual weigh-ins, to compare with what the log predicts.
 */
object Forecast {
    const val KCAL_PER_KG = 7700f
    /** Days of diary used for "you eat". */
    const val WINDOW_DAYS = 14
    /** Fewer fully logged days than this and the average isn't trusted. */
    const val MIN_DAYS = 3
    private const val MAX_DAYS = 730

    data class Result(
        val currentKg: Float,
        /** kcal per day used for the forecast (your average, or the what-if value). */
        val intake: Float,
        val burn: Float,
        val balance: Float,
        val kgPerWeek: Float,
        val in4Weeks: Float,
        val in12Weeks: Float,
        /** Day the goal is reached at this intake, or null if it isn't. */
        val goalDay: Long?,
        /** Where weight levels off at this intake. */
        val settlesKg: Float,
        /** Weight at the end of each week for 12 weeks (index 0 = now). */
        val curve: List<Float>,
    )

    fun burn(p: Profile, kg: Float): Float = Nutrition.bmr(p.sex, kg, p.heightCm, p.age) * p.activity.factor

    /** Weight at which burn equals [intake]: solve (10·w + 6.25·h − 5·age + s) × activity = intake. */
    fun settlingKg(p: Profile, intake: Float): Float {
        val s = if (p.sex == Sex.MALE) 5f else -161f
        return (intake / p.activity.factor - 6.25f * p.heightCm + 5f * p.age - s) / 10f
    }

    /** Why there's a date, or why not yet (board ForecastWait; nutrition's limits, Jan 2). */
    enum class State {
        /** Fewer than [MIN_DAYS] finished days. */ WAIT,
        /** The average is under the lowest goal Plate sets: meals are missing, or it's too little to promise a date on. */ TOO_LITTLE,
        /** More than [MAX_KG_A_WEEK]. */ TOO_FAST,
        READY,
    }
    /** To one decimal: a goal of 1 kg a week, rounded to 10 kcal, isn't "more than 1 kg". */
    const val MAX_KG_A_WEEK = 1.05f

    fun state(p: Profile, b: Basis, r: Result): State = when {
        b.full < MIN_DAYS -> State.WAIT
        b.intake < Nutrition.lowest(p) -> State.TOO_LITTLE
        abs(r.kgPerWeek) > MAX_KG_A_WEEK -> State.TOO_FAST
        else -> State.READY
    }

    /** A coming weight as it's said: it stops at the goal, where the eating would change. */
    fun toGoal(p: Profile, currentKg: Float, kg: Float): Float = when {
        p.goal == Goal.LOSE && p.goalWeightKg < currentKg -> maxOf(kg, p.goalWeightKg)
        p.goal == Goal.GAIN && p.goalWeightKg > currentKg -> minOf(kg, p.goalWeightKg)
        else -> kg
    }

    /**
     * What the forecast is based on: average kcal eaten, over how many [days], and how many low ones were left out.
     * [full]: the finished days with real food, which a date needs [MIN_DAYS] of.
     */
    data class Basis(val intake: Float, val days: Int, val full: Int, val skipped: Int = 0)

    /**
     * A day under half of resting energy is almost always half-logged (one banana, one drink),
     * not a day of eating that little: it would make the forecast promise far too fast a loss.
     */
    fun halfLoggedBelow(p: Profile, kg: Float): Float = Nutrition.bmr(p.sex, kg, p.heightCm, p.age) * 0.5f

    /**
     * The average of the finished days logged in the last [window] days (today isn't counted until it's over). Days
     * under [minKcal] are left out unless the person said that was all, and so are days they chose to skip. A whole
     * day filled in with an estimate is in the average, but isn't one of the days a date waits for.
     */
    fun basis(history: List<DaySummary>, today: Long, minKcal: Float = 0f, window: Int = WINDOW_DAYS): Basis {
        val pool = history.filter { it.day in (today - window) until today && it.kcal > 0f }
        val used = pool.filter { (it.logged || it.estimated) && !it.little(minKcal) && it.answer != DayAnswers.Answer.SKIPPED }
        return Basis(
            intake = if (used.isEmpty()) 0f else used.map { it.kcal }.average().toFloat(),
            days = used.size, full = used.count { !it.estimated }, skipped = pool.size - used.size,
        )
    }

    /** The days to ask "Was that all you ate?" about, newest first, and the ones already answered. */
    fun toAsk(history: List<DaySummary>, today: Long, minKcal: Float, window: Int = WINDOW_DAYS): Pair<List<DaySummary>, List<DaySummary>> {
        val days = history.filter { it.day in (today - window) until today && it.kcal > 0f }.sortedByDescending { it.day }
        return days.filter { it.answer == DayAnswers.Answer.AGAIN || it.answer == null && it.logged && it.kcal < minKcal } to
            days.filter { it.answer != null && it.answer != DayAnswers.Answer.AGAIN }
    }

    /** Everyday movement without exercise: resting energy × 1.2. Workouts are added on top from the log. */
    const val DAILY_LIFE = 1.2f
    fun dailyLife(p: Profile, kg: Float): Float = Nutrition.bmr(p.sex, kg, p.heightCm, p.age) * DAILY_LIFE

    /**
     * "If every day were like today": today's real intake against resting × 1.2 plus today's
     * logged workouts. No activity-level guess.
     */
    fun today(p: Profile, currentKg: Float, eaten: Float, workoutKcal: Float, today: Long): Result =
        run(p, currentKg, eaten, today) { w -> dailyLife(p, w) + workoutKcal }
            .copy(settlesKg = settlingKgDaily(p, eaten, workoutKcal))

    /**
     * Premium regular day ([WeekBurn]): each day burns resting × the level [levelFor] gives for it
     * (by epoch day; an irregular day doesn't move the forecast). Logged
     * workouts are NOT added: the level already holds the person's usual activity.
     */
    fun week(p: Profile, currentKg: Float, eaten: Float, today: Long, levelFor: (Long) -> Float): Result {
        val avg = (0L until 7L).map { levelFor(today + it) }.average().toFloat()
        return runDays(p, currentKg, eaten, today, avg) { w, d -> Nutrition.bmr(p.sex, w, p.heightCm, p.age) * levelFor(d) }
            .copy(settlesKg = settlingKgAt(p, eaten, avg))
    }

    /** Where weight levels off when resting × [level] = intake. */
    fun settlingKgAt(p: Profile, intake: Float, level: Float): Float {
        val s = if (p.sex == Sex.MALE) 5f else -161f
        return (intake / level - 6.25f * p.heightCm + 5f * p.age - s) / 10f
    }

    /** [run] with a burn that can change by day. */
    private fun runDays(p: Profile, currentKg: Float, intake: Float, today: Long, /** The week's average, so the daily and weekly lines agree with the curve. */ levelNow: Float, burnOf: (Float, Long) -> Float): Result {
        val burnNow = Nutrition.bmr(p.sex, currentKg, p.heightCm, p.age) * levelNow
        var w = currentKg
        val curve = mutableListOf(w)
        var goalDay: Long? = null
        val losing = p.goalWeightKg < currentKg
        for (d in 1..MAX_DAYS) {
            w += (intake - burnOf(w, today + d)) / KCAL_PER_KG
            if (goalDay == null && p.goal != Goal.MAINTAIN && abs(p.goalWeightKg - currentKg) >= 0.1f &&
                (if (losing) w <= p.goalWeightKg else w >= p.goalWeightKg)
            ) goalDay = today + d
            if (d % 7 == 0 && d / 7 <= 12) curve += w
            if (d >= 84 && goalDay != null) break
        }
        val weekKgPerWeek = (curve[1] - currentKg)
        return Result(
            currentKg = currentKg, intake = intake, burn = burnNow, balance = intake - burnNow,
            kgPerWeek = weekKgPerWeek,
            in4Weeks = curve[4], in12Weeks = curve[12], goalDay = goalDay,
            settlesKg = settlingKg(p, intake), curve = curve,
        )
    }

    /** Where weight levels off with the same burn as the forecast: resting × 1.2 + workouts = intake. */
    fun settlingKgDaily(p: Profile, intake: Float, workoutKcal: Float): Float {
        val s = if (p.sex == Sex.MALE) 5f else -161f
        return ((intake - workoutKcal) / DAILY_LIFE - 6.25f * p.heightCm + 5f * p.age - s) / 10f
    }

    /** The scale and the log disagree by more than this (kg a week): some food is probably missing from the log. */
    const val SCALE_GAP = 0.3f

    fun run(p: Profile, currentKg: Float, intake: Float, today: Long, burnOf: (Float) -> Float = { burn(p, it) }): Result {
        val burnNow = burnOf(currentKg)
        val balance = intake - burnNow
        var w = currentKg
        val curve = mutableListOf(w)
        var goalDay: Long? = null
        val losing = p.goalWeightKg < currentKg
        for (d in 1..MAX_DAYS) {
            w += (intake - burnOf(w)) / KCAL_PER_KG
            if (goalDay == null && p.goal != Goal.MAINTAIN && abs(p.goalWeightKg - currentKg) >= 0.1f &&
                (if (losing) w <= p.goalWeightKg else w >= p.goalWeightKg)
            ) goalDay = today + d
            if (d % 7 == 0 && d / 7 <= 12) curve += w
            if (d >= 84 && goalDay != null) break
        }
        return Result(
            currentKg = currentKg, intake = intake, burn = burnNow, balance = balance,
            kgPerWeek = balance * 7f / KCAL_PER_KG,
            in4Weeks = curve[4], in12Weeks = curve[12], goalDay = goalDay,
            settlesKg = settlingKg(p, intake), curve = curve,
        )
    }

    /**
     * What the scale says: kg per week from a straight-line fit through weigh-ins of the
     * last [days] days. Needs at least two weigh-ins at least a week apart.
     */
    fun scaleTrend(weights: List<WeightEntry>, today: Long, days: Int = 42): Float? {
        val recent = weights.filter { it.day > today - days }
        if (recent.size < 2 || recent.maxOf { it.day } - recent.minOf { it.day } < 7) return null
        val xs = recent.map { it.day.toDouble() }
        val ys = recent.map { it.kg.toDouble() }
        val mx = xs.average()
        val my = ys.average()
        val num = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) }
        val den = xs.sumOf { (it - mx) * (it - mx) }
        if (den == 0.0) return null
        return (num / den * 7).toFloat()
    }
}
