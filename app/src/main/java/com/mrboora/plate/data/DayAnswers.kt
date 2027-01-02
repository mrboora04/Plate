package com.mrboora.plate.data

import android.content.Context

/**
 * "Was that all you ate?" (board ForecastWait): what the person said about a day with very little logged.
 * Only on this phone. Without an answer such a day stays out of the forecast.
 */
object DayAnswers {
    enum class Answer {
        /** "Yes, that's all": it counts. */ ALL,
        /** "No, add the rest", and something was added: it counts. */ ADDED,
        /** "Skip this day": it stays out. */ SKIPPED,
        /** "Change": asked again. */ AGAIN,
    }

    const val PREFS = "plate_day_answers"
    private const val KEEP_DAYS = 60L

    fun load(c: Context): Map<Long, Answer> = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.mapNotNull { (day, a) ->
        val d = day.toLongOrNull() ?: return@mapNotNull null
        Answer.entries.firstOrNull { it.name == a }?.let { d to it }
    }.toMap()

    fun save(c: Context, day: Long, answer: Answer, today: Long) {
        val old = load(c).keys.filter { it < today - KEEP_DAYS }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply { old.forEach { remove(it.toString()) } }.putString(day.toString(), answer.name).apply()
    }
}
