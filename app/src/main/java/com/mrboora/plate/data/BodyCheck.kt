package com.mrboora.plate.data

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * "Your log vs your scale" (premium): how many calories this person really burns, measured from
 * their own log and scale instead of the formula Plate uses for everyone.
 *
 * Bodies differ: digestion (whole nuts and fibre give fewer calories than their labels),
 * metabolism, everyday movement, and logging habits (portions, oil, forgotten snacks). We can't
 * measure those one by one, but together they show up in one place: the scale moves differently
 * from what the log predicts. Over 8 weeks or more:
 *
 *   real burn per day = average logged kcal − (weight change × 7,700 kcal per kg ÷ days)
 *
 * Compared with the formula's everyday burn (resting × 1.2, logged workouts taken off) that gives a personal factor:
 * 0.92 means "your body runs about 8% under what Plate assumed", so targets and the forecast can
 * use the person's real number, but only after the person says yes in a pop-up: this check never
 * changes targets by itself, it returns a [Suggestion]. The same approach is used by adaptive calorie apps (known as
 * "adaptive TDEE"); here it is offline, from data Plate already has.
 *
 * Guards against wrong answers:
 * - needs [MIN_WEEKS] weeks of logs, most days fully logged, and [MIN_WEIGH_INS] weigh-ins at least
 *   [MIN_WEIGH_IN_GAP] days apart (weekly or every 2 weeks; people don't weigh in twice a week);
 *   half-logged days (under half of resting energy) and estimated days are left out (an
 *   estimate is made from the log itself, so counting it would be circular);
 * - most days since the first log must be fully logged ([MIN_COVERAGE]), or the average misses unlogged days;
 * - weight comes from a straight-line fit through every weigh-in, not first vs last, so one
 *   salty dinner or a water swing doesn't move it much;
 * - log and scale only "differ" when the gap is over [MIN_GAP_KCAL] a day: even with good data
 *   this measurement is only good to about ±350 kcal a day (Hall & Chow 2011), so smaller gaps
 *   are [Outcome.WITHIN_ERROR], not a finding;
 * - a factor outside [MIN_FACTOR]..[MAX_FACTOR] isn't believable from biology: it nearly always
 *   means food is missing from the log, so it is reported as [Outcome.LOG_GAP], never used.
 */
object BodyCheck {
    /** How far back the check reads (12 weeks); it needs [MIN_WEEKS] of them logged. */
    const val WINDOW_DAYS = 84
    /** Weeks of logs needed before comparing (UI/UX mockup, Dec 8: "8 weeks of logs"). */
    const val MIN_WEEKS = 8
    /** Weigh-ins closer than this count once: a week apart, or two. */
    const val MIN_WEIGH_IN_GAP = 6
    const val MIN_WEIGH_INS = 4
    const val MIN_COVERAGE = 0.7f
    const val MIN_FACTOR = 0.8f
    const val MAX_FACTOR = 1.2f
    /** Smaller gaps between the formula's burn and the scale's are within the method's error. */
    const val MIN_GAP_KCAL = 300f

    enum class Outcome {
        /** Not enough data yet; [Result.needs] says what's missing. */
        NOT_YET,
        /** Log and scale agree within the method's error ([MIN_GAP_KCAL]): nothing to suggest. */
        WITHIN_ERROR,
        /** The person's real burn differs by more than [MIN_GAP_KCAL] a day; see [suggestion]. */
        DIFFERS,
        /** Log and scale disagree beyond what bodies do: some food is probably not logged. */
        LOG_GAP,
    }

    data class Result(
        val outcome: Outcome,
        /** Real burn per day, kcal (null when [Outcome.NOT_YET]). */
        val realBurn: Float? = null,
        /** What the formula says for the same days: resting × 1.2 + average logged workouts. */
        val formulaBurn: Float? = null,
        /** Real everyday burn ÷ formula everyday burn (workouts left out of both); 1 when not usable. */
        val factor: Float = 1f,
        val loggedDays: Int = 0,
        val weighIns: Int = 0,
        /** Average logged kcal on the days used. */
        val intake: Float? = null,
        /** Scale trend, kg per week. */
        val kgPerWeek: Float? = null,
        /** For [Outcome.NOT_YET]: what is still needed, e.g. "3 more weeks of logs". */
        val needs: List<String> = emptyList(),
        /** Whole weeks since the first fully logged day in the window. */
        val weeks: Int = 0,
        /** At least [MIN_COVERAGE] of the days since then are fully logged. */
        val mostDaysLogged: Boolean = false,
        val weeksNeeded: Int = 0,
        val weighInsNeeded: Int = 0,
        /** For [Outcome.NOT_YET]: the first day the check could run, if logging keeps up. */
        val earliest: Long? = null,
        /** Weight change the log predicts over the [weeks] (intake − formula burn), kg. */
        val expectedKg: Float? = null,
        /** Weight change the scale's trend shows over the same time, kg. */
        val scaleKg: Float? = null,
    ) {
        /** "8% under" / "5% over" the formula, for [Outcome.DIFFERS]. */
        val percent: Int get() = ((factor - 1f) * 100f).roundToInt()
        /** Real burn − formula burn, kcal a day (negative: burns less). */
        val gapKcal: Float? get() = if (realBurn != null && formulaBurn != null) realBurn - formulaBurn else null
        /** The factor to apply to burn: the measured one when believable and different, else 1. */
        val usable: Float get() = if (outcome == Outcome.DIFFERS) factor else 1f
    }

    /** What to offer the person. Applied only after they say yes; never automatically. */
    data class Suggestion(val factor: Float, val dailyLifeKcal: Float, val percent: Int)

    fun suggestion(p: Profile, kg: Float, r: Result): Suggestion? =
        if (r.outcome != Outcome.DIFFERS) null else Suggestion(r.factor, Forecast.dailyLife(p, kg) * r.factor, r.percent)

    /** Weigh-ins at least [MIN_WEIGH_IN_GAP] days apart, oldest first (a closer one counts once). */
    fun spaced(weights: List<WeightEntry>): List<WeightEntry> {
        val out = mutableListOf<WeightEntry>()
        weights.sortedBy { it.day }.forEach { w -> if (out.isEmpty() || w.day - out.last().day >= MIN_WEIGH_IN_GAP) out.add(w) }
        return out
    }

    fun check(
        p: Profile,
        history: List<DaySummary>,
        weights: List<WeightEntry>,
        workoutsByDay: Map<Long, Int>,
        today: Long,
        window: Int = WINDOW_DAYS,
        /**
         * The activity level behind a day's aim and what an irregular day added. The factor is then measured
         * against what the aim is made of, so it isn't counted twice on top of the level (nutrition, Dec 28).
         * Null: resting × 1.2 plus logged workouts.
         */
        aimOf: ((Long) -> Pair<Float, Float>)? = null,
    ): Result {
        val from = today - window
        val recentWeights = weights.filter { it.day in from until today + 1 }.sortedBy { it.day }
        val avgKg = recentWeights.map { it.kg }.average().toFloat().takeIf { !it.isNaN() } ?: p.weightKg
        val minKcal = Forecast.halfLoggedBelow(p, avgKg)
        // Finished days only (today isn't over), not half-logged ones, and never estimated ones.
        val logged = history.filter { it.day in from until today && it.kcal >= minKcal && !it.estimated && !it.partly }
        val first = logged.minOfOrNull { it.day }
        val spanDays = if (first == null) 0 else (today - first).toInt()
        val weeks = spanDays / 7
        val mostDays = spanDays > 0 && logged.size >= MIN_COVERAGE * spanDays
        val weighIns = spaced(recentWeights).size
        val weeksNeeded = (MIN_WEEKS - weeks).coerceAtLeast(0)
        val weighInsNeeded = (MIN_WEIGH_INS - weighIns).coerceAtLeast(0)
        val waiting = Result(
            Outcome.NOT_YET, loggedDays = logged.size, weighIns = weighIns, weeks = weeks, mostDaysLogged = mostDays,
            weeksNeeded = weeksNeeded, weighInsNeeded = weighInsNeeded,
            earliest = today + maxOf(weeksNeeded * 7, weighInsNeeded * MIN_WEIGH_IN_GAP),
        )

        val needs = buildList {
            if (weeksNeeded > 0) add("$weeksNeeded more weeks of logs")
            if (!mostDays) add("most days fully logged")
            if (weighInsNeeded > 0) add("$weighInsNeeded more weigh-ins, at least $MIN_WEIGH_IN_GAP days apart ($weighIns of $MIN_WEIGH_INS)")
        }
        if (needs.isNotEmpty()) return waiting.copy(needs = needs)

        val trend = Forecast.scaleTrend(recentWeights, today, window + 1)
            ?: return waiting.copy(needs = listOf("weigh-ins at least a week apart"))
        val intake = logged.map { it.kcal }.average().toFloat()
        val workouts = logged.sumOf { workoutsByDay[it.day] ?: 0 }.toFloat() / logged.size
        val realBurn = intake - trend * Forecast.KCAL_PER_KG / 7f
        // The aim never adds logged workouts, so with [aimOf] they aren't taken out either.
        val aims = aimOf?.let { of -> logged.map { of(it.day) } }
        val extra = aims?.map { it.second }?.average()?.toFloat() ?: workouts
        val everyday = if (aims == null) Forecast.dailyLife(p, avgKg) else Nutrition.bmr(p.sex, avgKg, p.heightCm, p.age) * aims.map { it.first }.average().toFloat()
        val formulaBurn = everyday + extra
        val factor = (realBurn - extra) / everyday
        val base = Result(
            Outcome.WITHIN_ERROR, realBurn = realBurn, formulaBurn = formulaBurn, factor = factor,
            loggedDays = logged.size, weighIns = weighIns, intake = intake, kgPerWeek = trend,
            weeks = weeks, mostDaysLogged = true,
            expectedKg = (intake - formulaBurn) * spanDays / Forecast.KCAL_PER_KG, scaleKg = trend * spanDays / 7f,
        )
        return when {
            factor < MIN_FACTOR || factor > MAX_FACTOR -> base.copy(outcome = Outcome.LOG_GAP)
            abs(realBurn - formulaBurn) <= MIN_GAP_KCAL -> base
            else -> base.copy(outcome = Outcome.DIFFERS)
        }
    }

    /** Daily burn with the person's factor applied (resting × 1.2 × factor + workouts). */
    fun dailyLife(p: Profile, kg: Float, result: Result): Float = Forecast.dailyLife(p, kg) * result.usable
}
