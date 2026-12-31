package com.mrboora.plate.data

import android.content.Context
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Regular day / Irregular day (premium, board IrregularDay, Boora's OK Dec 27; replaces weekday / day off).
 *
 * The regular aim is the same every day: resting energy × one activity level, which slides with the
 * middle day of the last 28 by the phone's steps; with steps off it is the profile's activity.
 *
 * "Irregular day" is a switch for today only. While it's on, steps past the usual count add an
 * estimate to the burn: half of it when losing weight, all of it otherwise, with a cap. Steps only
 * ever raise the aim. With no permission or no steps, the regular aim stands.
 *
 * "Your log vs your scale" ([BodyCheck]) still corrects on top, and still asks first.
 */
object WeekBurn {
    enum class Level(val label: String, val factor: Float) {
        SITTING("Mostly sitting", 1.2f),
        ON_FEET("On my feet", 1.4f),
        ACTIVE("Active work", 1.6f),
        VERY("Very active", 1.8f),
    }

    /**
     * The level steps give: it slides with them, so a few more steps never jump the aim (Boora's pick,
     * Dec 28; nutrition's numbers). It meets [Level] at each band's middle: 6,250 → 1.4, 8,750 → 1.6.
     */
    fun factorFor(usual: Int): Float = (1.2f + (usual - 3_750) * 0.00008f).coerceIn(Level.SITTING.factor, Level.VERY.factor)

    const val STEP_DAYS = 28
    /** Fewer days with steps than this and the average isn't used. */
    const val MIN_STEP_DAYS = 4
    /** Walking one step past the usual, per kg of body weight. */
    private const val KCAL_PER_STEP_KG = 0.0004f
    private const val CAP_LOSING = 300f
    private const val CAP = 600f
    /** Never more than this share of the regular aim. */
    private const val CAP_SHARE = 0.25f

    /** What the person set. With steps off, the activity in their profile is the level. */
    data class Setup(
        val stepsOn: Boolean = false,
        /** The one day (epoch day) that is irregular; any other day is regular. */
        val irregular: Long? = null,
    ) {
        /** Something was set, so Plate works the aim out from it. */
        val answered: Boolean get() = stepsOn
    }

    /** A day with clearly more steps than usual. */
    data class Active(val day: Long, val steps: Int)

    /** The middle day's steps of the last 28, so one long walk doesn't move it; null with too few days. */
    fun usual(stepsByDay: Map<LocalDate, Long>, today: LocalDate): Int? {
        val days = before(stepsByDay, today).values.sorted()
        return if (days.size < MIN_STEP_DAYS) null else ((days[(days.size - 1) / 2] + days[days.size / 2]) / 2.0).roundToInt()
    }

    private fun before(stepsByDay: Map<LocalDate, Long>, today: LocalDate): Map<LocalDate, Long> {
        val from = today.minusDays(STEP_DAYS.toLong())
        return stepsByDay.filter { (d, n) -> d >= from && d < today && n > 0 }
    }

    /** At least a quarter and at least 2,000 steps over the usual. */
    fun isActive(steps: Long, usual: Int): Boolean = steps >= max(usual * 1.25f, usual + 2_000f)

    /** The latest active day of the last 28, today left out; null when there was none. */
    fun lastActive(stepsByDay: Map<LocalDate, Long>, today: LocalDate): Active? {
        val usual = usual(stepsByDay, today) ?: return null
        return before(stepsByDay, today).filterValues { isActive(it, usual) }.maxByOrNull { it.key }
            ?.let { Active(it.key.toEpochDay(), it.value.toInt()) }
    }

    /** Whether the regular day's level is known from enough steps, not only the profile. */
    fun told(s: Setup, usual: Int?): Boolean = s.stepsOn && usual != null

    /** The one level for every regular day: from steps when there are enough, else the profile. */
    fun regularFactor(s: Setup, profileFactor: Float, usual: Int?): Float =
        if (s.stepsOn && usual != null) factorFor(usual) else profileFactor

    private fun share(goal: Goal) = if (goal == Goal.LOSE) 0.5f else 1f
    private fun cap(goal: Goal, regularKcal: Int) = min(if (goal == Goal.LOSE) CAP_LOSING else CAP, regularKcal * CAP_SHARE)

    /**
     * The kcal today's steps and workouts add on an irregular day. An estimate; it never lowers the aim.
     * One share and one cap for both (nutrition, Dec 29). A run is in the steps too, so of those workouts and the
     * extra steps only the larger counts; lifting or cycling isn't, so it comes on top. [usual] null: steps don't count.
     */
    fun extra(goal: Goal, weightKg: Float, steps: Long, usual: Int?, regularKcal: Int, workouts: List<Workout> = emptyList()): Int {
        val walked = if (usual == null) 0f else max(0L, steps - usual) * KCAL_PER_STEP_KG * weightKg
        val (inSteps, others) = workouts.partition { Workouts.inSteps(it.kind) }
        val moved = max(walked, inSteps.sumOf { it.kcal }.toFloat()) + others.sumOf { it.kcal }
        return min(moved * share(goal), cap(goal, regularKcal)).roundToInt()
    }

    /** [today] is [regular] unless today is irregular and past the usual steps. [wanted]: the regular aim before the lowest aim Plate gives. */
    data class Aims(val regular: Targets, val today: Targets, val extra: Int, val wanted: Float)

    /** [saved]: today's extra as last worked out, used until the steps have been read. */
    fun aims(p: Profile, burn: Float, s: Setup, read: HealthSteps.Read?, today: Long, saved: Int = 0, held: Float? = null, workouts: List<Workout> = emptyList()): Aims {
        val steps = read?.takeIf { it.day == today }
        val factor = held.takeIf { s.stepsOn && read == null } ?: regularFactor(s, p.activity.factor, read?.usual)
        val regular = Nutrition.targets(p, burn, factor)
        val extra = when {
            s.irregular != today -> 0
            s.stepsOn && steps == null -> max(saved, extra(p.goal, p.weightKg, 0, null, regular.kcal, workouts))
            else -> extra(p.goal, p.weightKg, steps?.today ?: 0L, steps?.usual.takeIf { s.stepsOn }, regular.kcal, workouts)
        }
        return Aims(regular, if (extra > 0) Nutrition.targets(p, burn, factor, extra) else regular, extra, Nutrition.wanted(p, burn, factor))
    }

    /** What the chip on Today and the two pop-ups say. */
    data class DayState(val setup: Setup, val read: HealthSteps.Read?, val aims: Aims, val profile: Profile, val today: Long,
        /** The regular aim their steps would give, shown before anything changes (board StepsGoal); null when nothing is asked. */
        val offer: Offer? = null,
        /** The regular aim before it moved by itself, for a few days after. */
        val was: Int? = null,
        /** It moved and they haven't looked yet: a small dot on the chip. */
        val dot: Boolean = false,
        /** Today's own, added in the Irregular day pop-up. */
        val workouts: List<Workout> = emptyList(),
    ) {
        val on: Boolean get() = setup.irregular == today
        /** Steps are on and the phone still allows them. */
        val allowed: Boolean get() = setup.stepsOn && read?.allowed != false
        private val now = read?.takeIf { allowed && it.day == today }
        val steps: Long get() = now?.today ?: 0L
        val usual: Int? get() = now?.usual
        private val past: Boolean get() = usual?.let { isActive(steps, it) } == true
        val none: Boolean get() = on && allowed && now != null && steps == 0L
        /** Off, but today looks irregular. */
        val nudge: Boolean get() = !on && past
        val showsCount: Boolean get() = steps > 0 && (on || past)

        val chip: String get() = when {
            nudge -> "Irregular day?"
            !on -> "Regular day"
            workouts.isEmpty() && (!allowed || none) -> "Irregular, no steps"
            else -> "Irregular day"
        }
        val sub: String get() = when {
            !on -> "Off \u00b7 today is a regular day"
            none && workouts.isEmpty() -> "On \u00b7 no steps found yet"
            else -> "On until midnight"
        }
        private val included: Boolean get() = on && aims.today.kcal > aims.regular.kcal
        /** What the goal has in it, once there's a workout. */
        private val both: String get() = when {
            usual.let { it == null || steps <= it } -> if (workouts.size > 1) "them" else "it"
            workouts.all { Workouts.inSteps(it.kind) } -> "the larger of the two"
            else -> "both"
        }
        /** Steps are on in Plate, but the phone took them away. */
        val refused: Boolean get() = setup.stepsOn && !allowed
        val line: String get() {
            val aim = num(aims.today.kcal)
            val u = usual
            return when {
                nudge -> "You are past your usual steps. Turn this on and your food aim follows."
                !on -> "Turn it on when you work or walk more than usual. Your food aim then follows today\u2019s steps, until midnight."
                included && workouts.isNotEmpty() -> "Your goal already includes $both (estimate)."
                workouts.isNotEmpty() && aims.wanted < aims.regular.kcal - 5 -> "Your aim is $aim, the lowest Plate goes. It takes more than this to raise it."
                workouts.isNotEmpty() -> "This is too little to change your goal of $aim."
                !setup.stepsOn -> "Turn on steps, or add a workout, and your goal follows until midnight."
                !allowed -> "Plate can\u2019t see today\u2019s steps, so your aim stays at $aim."
                included -> "Your goal already includes the extra steps (estimate)."
                now == null -> "Reading today\u2019s steps."
                none -> "No steps found today, so your aim stays at $aim. If you have walked, check that your phone or health app is counting."
                u == null -> "Plate needs $MIN_STEP_DAYS days of steps to know your usual, so your aim stays at $aim."
                steps > u && aims.wanted < aims.regular.kcal - 5 ->
                    "Your aim is $aim, the lowest Plate goes. " + (growsAt(u)?.let { "It starts to grow at about ${num(it)} steps." } ?: "Today\u2019s steps can\u2019t raise it.")
                else -> "Your goal goes up once you pass your usual steps."
            }
        }
        val small: String? get() = if (included && workouts.isEmpty()) "Steps don\u2019t count lifting or carrying." else null

        /** The step count where the aim leaves the lowest one; null when the cap comes first. */
        private fun growsAt(usual: Int): Int? {
            val need = aims.regular.kcal - aims.wanted
            if (need >= cap(profile.goal, aims.regular.kcal)) return null
            return ceil((usual + need / share(profile.goal) / (KCAL_PER_STEP_KG * profile.weightKg)) / 100f).toInt() * 100
        }

        val stepsLine: String get() = when {
            offer != null -> "About ${about(offer.usual)} a day, from the last $STEP_DAYS days"
            !allowed -> "Off"
            usual != null -> "On \u00b7 about ${about(usual!!)} a day, from the last $STEP_DAYS days"
            else -> "On \u00b7 needs $MIN_STEP_DAYS days of steps, so your profile\u2019s activity counts for now"
        }
        /** Under the regular day's number: what it was, and why it is what it is. */
        val why: String get() {
            val now = aims.regular.kcal
            offer?.let { return "Now ${num(now)}. ${if (it.kcal > now) "Higher" else "Lower"} because you usually walk about ${about(it.usual)} steps." }
            val reason = usual?.let { "You usually walk about ${about(it)} steps." } ?: "From \u201c${profile.activity.label}\u201d in your profile."
            return (was?.let { "Was ${num(it)}. " } ?: "") + reason
        }
        /** The level behind the regular aim, for "Daily target"; null when it's the profile's own. */
        val levelName: String? get() = "Your usual steps".takeIf { setup.stepsOn && read?.usual != null }
    }

    /** [kcal]: the regular aim with steps on; [usual]: the steps behind it. */
    data class Offer(val kcal: Int, val usual: Int)

    /** What steps would make of the aim; null when it stays the same, or there are too few days of steps. */
    fun offer(p: Profile, burn: Float, now: Aims, read: HealthSteps.Read): Offer? {
        val usual = read.usual ?: return null
        val kcal = Nutrition.targets(p, burn, factorFor(usual)).kcal
        return if (kcal == now.regular.kcal) null else Offer(kcal, usual)
    }

    /**
     * The activity level the person last saw their aim made of, so a change that comes by itself can be
     * told (board StepsGoal). [from]: the level before the last such change, on [day].
     */
    data class Seen(val level: Float, val steps: Boolean, val from: Float? = null, val day: Long = 0, val looked: Boolean = true) {
        fun fresh(today: Long): Boolean = from != null && today - day in 0 until TOLD_DAYS
    }
    /** This much, and only from the level: weight, age and goal are the person's own changes. */
    const val TOLD_KCAL = 100
    const val TOLD_DAYS = 3

    /** [level] is what counts now, [steps] whether steps gave it, [kcal] the regular aim a level gives. */
    fun follow(seen: Seen?, level: Float, steps: Boolean, today: Long, kcal: (Float) -> Int): Seen = when {
        // Another activity picked in Edit profile isn't "by itself".
        seen == null || !steps && !seen.steps -> Seen(level, steps)
        kotlin.math.abs(kcal(level) - kcal(seen.level)) >= TOLD_KCAL -> Seen(level, steps, seen.level, today, looked = false)
        else -> seen
    }

    fun num(v: Int): String = "%,d".format(v)
    /** To the nearest hundred: an average isn't more exact than that. */
    fun about(steps: Int): String = num((steps / 100f).roundToInt() * 100)

    // --- Saved on the phone ---------------------------------------------------------------------

    private fun prefs(c: Context) = c.getSharedPreferences("plate_week_burn", Context.MODE_PRIVATE)

    fun load(c: Context): Setup {
        val p = prefs(c)
        return Setup(p.getBoolean("steps", false), p.getLong("irregular", -1L).takeIf { it >= 0 })
    }

    fun save(c: Context, s: Setup) {
        prefs(c).edit().apply {
            putBoolean("steps", s.stepsOn)
            if (s.irregular != null) putLong("irregular", s.irregular) else remove("irregular")
            listOf("level", "daysOff", "workday", "dayOff", "swapped", "askDay", "askNever", "asked").forEach { remove(it) }
        }.apply()
    }

    /** The kcal added on each irregular day, so a past day is still judged by the aim it had. No steps are saved. */
    fun extras(c: Context): Map<Long, Int> = prefs(c).getString("extras", null).orEmpty().split(',')
        .mapNotNull { r -> r.split(':').takeIf { it.size == 2 }?.let { (d, k) -> (d.toLongOrNull() ?: return@mapNotNull null) to (k.toIntOrNull() ?: return@mapNotNull null) } }.toMap()

    fun saveExtras(c: Context, extras: Map<Long, Int>) =
        prefs(c).edit().putString("extras", extras.entries.sortedByDescending { it.key }.take(120).joinToString(",") { "${it.key}:${it.value}" }).apply()

    /** The aim a day ended with, and the activity level behind it, so that day is still judged by it. */
    data class DayAim(val kcal: Int, val proteinG: Int, val carbsG: Int, val fatG: Int, val level: Float, val extra: Int)

    fun dayAims(c: Context): Map<Long, DayAim> = prefs(c).getString("days", null).orEmpty().split(';').mapNotNull { r ->
        val v = r.split(':')
        if (v.size != 7) return@mapNotNull null
        runCatching { v[0].toLong() to DayAim(v[1].toInt(), v[2].toInt(), v[3].toInt(), v[4].toInt(), v[5].toFloat(), v[6].toInt()) }.getOrNull()
    }.toMap()

    fun saveDayAims(c: Context, days: Map<Long, DayAim>) = prefs(c).edit().putString(
        "days",
        days.entries.sortedByDescending { it.key }.take(200).joinToString(";") { (d, a) -> "$d:${a.kcal}:${a.proteinG}:${a.carbsG}:${a.fatG}:${a.level}:${a.extra}" },
    ).apply()

    /** The level steps last picked, for the home-screen widgets: they can't read steps themselves. */
    fun stepsLevel(c: Context): Float? = prefs(c).let { if (it.contains("stepsLevel")) it.getFloat("stepsLevel", 1.2f) else null }
    fun saveStepsLevel(c: Context, factor: Float?) =
        prefs(c).edit().apply { if (factor == null) remove("stepsLevel") else putFloat("stepsLevel", factor) }.apply()

    fun seen(c: Context): Seen? = prefs(c).getString("seen", null)?.split(':')?.takeIf { it.size == 5 }?.let { v ->
        runCatching { Seen(v[0].toFloat(), v[1].toBoolean(), v[2].toFloatOrNull(), v[3].toLong(), v[4].toBoolean()) }.getOrNull()
    }
    fun saveSeen(c: Context, s: Seen?) = prefs(c).edit().putString("seen", s?.run { "$level:$steps:${from ?: ""}:$day:$looked" }).apply()

    /** The phone stops showing its question after two refusals; from then on Health Connect itself is opened. */
    fun refused(c: Context): Int = prefs(c).getInt("refused", 0)
    fun saveRefused(c: Context, n: Int) = prefs(c).edit().putInt("refused", n).apply()
    const val MOST_ASKS = 2
}
