package com.mrboora.plate.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Foods typed on Add food that Plate couldn't find (board WordsMissed, Boora's OK Jan 2). Only the missed words,
 * only on this phone; nothing is sent unless the person writes the email.
 */
object MissedWords {
    const val PREFS = "plate_missed_words"
    private const val KEY = "words"
    private const val MOST = 50
    private const val LONGEST = 40
    /** Coming straight back to the same search isn't a second miss. */
    private const val SAME_VISIT_MS = 10 * 60_000L

    /** [none]: Plate offered foods and "None of these" was tapped. */
    data class Word(val typed: String, val times: Int, val none: Boolean, val at: Long)

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Newest first. */
    fun load(c: Context): List<Word> = runCatching {
        val a = JSONArray(prefs(c).getString(KEY, null) ?: "[]")
        (0 until a.length()).map { i -> a.getJSONObject(i).let { Word(it.getString("typed"), it.optInt("times", 1), it.optBoolean("none"), it.optLong("at")) } }
    }.getOrDefault(emptyList())

    fun save(c: Context, words: List<Word>) {
        val a = JSONArray()
        words.forEach { a.put(JSONObject().put("typed", it.typed).put("times", it.times).put("none", it.none).put("at", it.at)) }
        prefs(c).edit().putString(KEY, a.toString()).apply()
    }

    /** What may be kept: a few letters, no address, no long text. */
    private fun fit(typed: String): String? = typed.trim().replace(Regex("""\s+"""), " ")
        .takeIf { t -> t.length in 3..LONGEST && t.any(Char::isLetter) && '@' !in t && "://" !in t }

    /** [typed] added to [words]; one missed before counts up and moves to the top. */
    fun with(words: List<Word>, typed: List<String>, none: Boolean, now: Long): List<Word> = typed.mapNotNull(::fit).distinctBy(Packs::plain).fold(words) { all, t ->
        val was = all.firstOrNull { Packs.plain(it.typed) == Packs.plain(t) }
        val word = when {
            was == null -> Word(t, 1, none, now)
            now - was.at < SAME_VISIT_MS -> was.copy(none = was.none || none)
            else -> was.copy(times = was.times + 1, none = none, at = now)
        }
        listOf(word) + all.filter { it !== was }
    }.take(MOST)

    /** True when [found] has a food with all of these words. */
    fun isFound(typed: String, found: List<FoodItem>): Boolean = found.any { Spelling.foundAll(typed, listOf("${it.brand} ${it.name}")) }

    /** The email: the words and nothing else about the person. */
    fun email(words: List<Word>): String = "Plate couldn't find these:\n\n" + words.joinToString("\n") { it.typed }
}
