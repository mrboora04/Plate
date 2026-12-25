package com.mrboora.plate.data

import android.content.Context
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * "Burn from your real week" (premium, Dec 16). A week has two kinds of day, workdays ("Weekday") and
 * days off ("Day off"; Saturday and Sunday unless the person swaps a day), and each kind has its own activity
 * level. Day burn = Mifflin-St Jeor × that day's level, so a desk week and an active day off each
 * get their own target.
 *
 * Steps from Health Connect (only with permission) are used for one thing: picking the level for
 * each kind of day from its 28-day average. Steps never add kcal of their own. A single unusual
 * day moves the burn by 10% at most. With no permission or no steps, the person's answers stand.
 *
 * Nothing changes until the person answers: both levels start at their current single level.
 * "Your log vs your scale" ([BodyCheck]) still corrects on top, and still asks first.
 */
object WeekBurn {
    enum class Level(val label: String, val detail: String, val factor: Float) {
        SITTING("Mostly sitting", "Desk, car, sofa", 1.2f),
        ON_FEET("On my feet", "Walking, standing, chores", 1.4f),
        ACTIVE("Active work", "Lots of walking or a workout", 1.6f),
        VERY("Very active", "Physical work or hard training", 1.8f);

        companion object {
            /** 28-day average steps → level: under 5k, 5–7.5k, 7.5–10k, over 10k. */
            fun fromSteps(avg: Int): Level = when {
                avg < 5_000 -> SITTING
                avg < 7_500 -> ON_FEET
                avg < 10_000 -> ACTIVE
                else -> VERY
            }
        }
    }

    const val STEP_DAYS = 28
    /** Fewer days with steps than this for a kind of day and its average isn't used. */
    const val MIN_STEP_DAYS = 4
    /** One unusual day moves burn by this much at most. */
    const val DAY_CAP = 0.10f
    const val ASK_EVERY_DAYS = 14L

    /**
     * What the person set. [workdayFactor]/[dayOffFactor] null = not answered (their single
     * level from the profile). [daysOff] = the days that count as days off.
     */
    data class Setup(
        val daysOff: Set<DayOfWeek> = DEFAULT_DAYS_OFF,
        val workdayFactor: Float? = null,
        val dayOffFactor: Float? = null,
        val stepsOn: Boolean = false,
        /** The one day (epoch day) that counts as the other kind: a day off taken on a Tuesday, a Saturday shift. */
        val swapped: Long? = null,
    ) {
        fun isDayOff(d: DayOfWeek) = d in daysOff
        fun isDayOff(date: LocalDate) = isDayOff(date.dayOfWeek) != (date.toEpochDay() == swapped)
        /** Something was set, so the week's levels are used instead of the profile's single one. */
        val answered: Boolean get() = workdayFactor != null || dayOffFactor != null || stepsOn
    }

    val DEFAULT_DAYS_OFF = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

    /** Average steps per kind of day over the last 28 days, when there are enough days. */
    data class StepAverages(val workday: Int?, val dayOff: Int?)

    fun averages(stepsByDay: Map<LocalDate, Long>, today: LocalDate, s: Setup): StepAverages {
        val from = today.minusDays(STEP_DAYS.toLong())
        val days = stepsByDay.filter { (d, n) -> d >= from && d < today && n > 0 }
        fun avg(dayOff: Boolean): Int? {
            val v = days.filter { s.isDayOff(it.key) == dayOff }.values
            return if (v.size < MIN_STEP_DAYS) null else v.average().roundToInt()
        }
        return StepAverages(avg(false), avg(true))
    }

    /**
     * The level factor for [date]: from steps when they're on and there's enough of them, else the
     * person's answer for that kind of day, else their single profile level.
     */
    fun factorFor(date: LocalDate, s: Setup, profileFactor: Float, steps: StepAverages? = null): Float {
        val dayOff = s.isDayOff(date)
        val fromSteps = if (s.stepsOn && steps != null) (if (dayOff) steps.dayOff else steps.workday) else null
        fromSteps?.let { return Level.fromSteps(it).factor }
        return (if (dayOff) s.dayOffFactor else s.workdayFactor) ?: profileFactor
    }

    /**
     * Today's factor, letting today's own steps nudge it by at most ±10% from the usual level for
     * this kind of day. Today's steps so far only count upwards (the day isn't over).
     */
    fun factorToday(date: LocalDate, s: Setup, profileFactor: Float, steps: StepAverages?, stepsToday: Long?): Float {
        val base = factorFor(date, s, profileFactor, steps)
        if (!s.stepsOn || stepsToday == null || steps == null) return base
        val usual = (if (s.isDayOff(date)) steps.dayOff else steps.workday) ?: return base
        val todayLevel = Level.fromSteps(stepsToday.toInt()).factor
        if (stepsToday < usual) return base
        return todayLevel.coerceIn(base, base * (1f + DAY_CAP))
    }

    /** The average level over a week (workdays + days off), for the forecast. */
    fun weekFactor(s: Setup, profileFactor: Float, steps: StepAverages? = null): Float {
        val monday = LocalDate.of(2024, 1, 1) // any Monday
        return (0L until 7L).map { factorFor(monday.plusDays(it), s, profileFactor, steps) }.average().toFloat()
    }

    // --- Asking ---------------------------------------------------------------------------------

    data class AskState(val lastAskDay: Long = 0L, val never: Boolean = false, val askedOnce: Boolean = false)

    /**
     * Whether to ask about steps now. First time: right after premium is turned on. After that:
     * only when a premium feature needs it, and at most once every 14 days. "Don't ask again" is
     * for good. Never when steps are already on.
     */
    fun shouldAsk(a: AskState, s: Setup, today: Long, premiumJustOn: Boolean, featureNeedsIt: Boolean): Boolean {
        if (a.never || s.stepsOn) return false
        if (!a.askedOnce) return premiumJustOn || featureNeedsIt
        return featureNeedsIt && today - a.lastAskDay >= ASK_EVERY_DAYS
    }

    // --- Saved on the phone ---------------------------------------------------------------------

    private fun prefs(c: Context) = c.getSharedPreferences("plate_week_burn", Context.MODE_PRIVATE)

    fun load(c: Context): Setup {
        val p = prefs(c)
        val daysOff = p.getString("daysOff", null)?.split(',')?.filter { it.isNotBlank() }
            ?.mapNotNull { runCatching { DayOfWeek.valueOf(it) }.getOrNull() }?.toSet() ?: DEFAULT_DAYS_OFF
        fun f(k: String) = if (p.contains(k)) p.getFloat(k, 1.2f).coerceIn(1.2f, 1.8f) else null
        return Setup(daysOff, f("workday"), f("dayOff"), p.getBoolean("steps", false), p.getLong("swapped", -1L).takeIf { it >= 0 })
    }

    fun save(c: Context, s: Setup) {
        prefs(c).edit().apply {
            putString("daysOff", s.daysOff.joinToString(",") { it.name })
            if (s.workdayFactor != null) putFloat("workday", s.workdayFactor) else remove("workday")
            if (s.dayOffFactor != null) putFloat("dayOff", s.dayOffFactor) else remove("dayOff")
            putBoolean("steps", s.stepsOn)
            if (s.swapped != null) putLong("swapped", s.swapped) else remove("swapped")
        }.apply()
    }

    fun loadAsk(c: Context): AskState = prefs(c).let {
        AskState(it.getLong("askDay", 0L), it.getBoolean("askNever", false), it.getBoolean("asked", false))
    }

    fun asked(c: Context, today: Long, never: Boolean = false) {
        prefs(c).edit().putLong("askDay", today).putBoolean("asked", true)
            .apply { if (never) putBoolean("askNever", true) }.apply()
    }
}
