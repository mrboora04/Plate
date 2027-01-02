package com.mrboora.plate.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** When a food was eaten (board AteAt): the time kept in [FoodEntry.createdAt], in minutes from its day's midnight. */
object WhenEaten {
    const val STEP = 5
    /** The last 5-minute step of a past day. */
    const val LAST = 24 * 60 - STEP
    /** Days with that meal before Plate says "My usual", out of the last [BACK]. */
    const val DAYS = 3
    const val BACK = 28

    /** Null when it was logged on another day than it's for: that says nothing about when it was eaten. */
    fun minuteOf(e: FoodEntry, zone: ZoneId = ZoneId.systemDefault()): Int? {
        val at = Instant.ofEpochMilli(e.createdAt).atZone(zone)
        return if (at.toLocalDate().toEpochDay() == e.day) at.hour * 60 + at.minute else null
    }

    fun millis(day: Long, minute: Int, zone: ZoneId = ZoneId.systemDefault()): Long =
        LocalDate.ofEpochDay(day).atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()

    /** To the nearest 5 minutes, never past [last]; just under it is [last] itself, "Now". */
    fun snap(minute: Float, last: Int): Int =
        if (minute > last - STEP / 2f - 0.5f) last else ((minute / STEP).roundToInt() * STEP).coerceIn(0, last)

    /**
     * What "When did you eat?" opens on: the time it was logged, or for food only [justAdded], or with no known time,
     * the meal's [usual] when that is more than an hour away. Null: neither is known.
     */
    fun opensOn(logged: Int?, usual: Int?, justAdded: Boolean): Int? = when {
        logged == null -> usual
        usual == null || !justAdded || kotlin.math.abs(usual - logged) <= 60 -> logged
        else -> usual
    }

    /** The usual time of [meal]: the middle one of the first food of that meal on each day. */
    fun usual(entries: List<FoodEntry>, meal: Meal, zone: ZoneId = ZoneId.systemDefault()): Int? {
        val times = entries.filter { it.meal == meal && it.unit != MissedDays.UNIT }.groupBy { it.day }
            .mapNotNull { (_, l) -> l.mapNotNull { minuteOf(it, zone) }.minOrNull() }.sorted()
        return if (times.size < DAYS) null else (times[times.size / 2] / STEP.toFloat()).roundToInt().times(STEP).coerceAtMost(LAST)
    }

    fun text(minute: Int): String = LocalTime.of(minute / 60, minute % 60).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))

    /** "Just now", "25 min ago", "About 1½ hours ago". */
    fun ago(minutes: Int): String {
        if (minutes < 1) return "Just now"
        if (minutes < 60) return "$minutes min ago"
        val halves = (minutes / 30f).roundToInt()
        return "About ${halves / 2}${if (halves % 2 == 1) "\u00bd" else ""} hour${if (halves == 2) "" else "s"} ago"
    }
}
