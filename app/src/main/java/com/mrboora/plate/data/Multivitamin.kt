package com.mrboora.plate.data

import android.content.Context
import kotlin.math.roundToInt

/**
 * "Multivitamin" with the nutrients: add it once and it counts every day from then on, until
 * Remove. What one pill gives starts as assets/multivitamin.csv, and can be changed to match the
 * person's own bottle (board OwnVitamin). Every change counts from the day it's made: older days
 * keep what they counted. It has no kcal and doesn't change coverage.
 */
object Multivitamin {
    fun parse(lines: Sequence<String>): Map<String, Float> = lines.drop(1).filter { it.isNotBlank() }.mapNotNull { l ->
        val c = splitCsv(l)
        val v = c.getOrNull(1)?.toFloatOrNull() ?: return@mapNotNull null
        if (Micro.byKey(c[0]) == null) null else c[0] to v
    }.toMap()

    /** What counted from each day on, oldest first; an empty map means it was removed that day. */
    class Log(val from: List<Pair<Long, Map<String, Float>>> = emptyList()) {
        /** What the pill gives on [day], or nothing. */
        fun on(day: Long): Map<String, Float> = from.lastOrNull { it.first <= day }?.second ?: emptyMap()
        /** From [day] on it's [amounts]; days before keep theirs. */
        fun change(day: Long, amounts: Map<String, Float>) = Log(from.filter { it.first < day } + (day to amounts))
        val isOn: Boolean get() = from.lastOrNull()?.second?.isNotEmpty() == true
    }

    fun encode(log: Log): String = log.from.joinToString("\n") { (d, m) -> "$d|" + Micro.encode(m) }
    fun decode(text: String): Log = Log(text.lines().mapNotNull { l ->
        val day = l.substringBefore('|').toLongOrNull() ?: return@mapNotNull null
        day to Micro.decode(l.substringAfter('|', ""))
    }.sortedBy { it.first })

    private fun prefs(c: Context) = c.getSharedPreferences("plate_nutrients", Context.MODE_PRIVATE)
    fun load(c: Context, standard: Map<String, Float>): Log {
        prefs(c).getString("multiLog", null)?.let { return decode(it) }
        // Added before bottles could be changed: the common one, from that day.
        val since = prefs(c).getLong("multiSince", -1L)
        return if (since >= 0) Log(listOf(since to standard)) else Log()
    }
    fun save(c: Context, log: Log) = prefs(c).edit().putString("multiLog", encode(log)).remove("multiSince").apply()

    /** The person's own bottle, kept so Remove and Add again doesn't lose it. */
    fun bottle(c: Context): Map<String, Float>? = prefs(c).getString("multiBottle", null)?.let(Micro::decode)?.ifEmpty { null }
    fun saveBottle(c: Context, m: Map<String, Float>) = prefs(c).edit().putString("multiBottle", Micro.encode(m)).apply()

    /** Labels print folic acid; folate targets are in DFE (Health Canada: folic acid × 1.7). */
    const val DFE = 1.7f
    fun printed(m: Micro, stored: Float) = if (m == Micro.FOLATE) stored / DFE else stored
    fun stored(m: Micro, printed: Float) = if (m == Micro.FOLATE) printed * DFE else printed
    fun label(m: Micro) = if (m == Micro.FOLATE) "Folic acid" else m.label

    /** Everything a bottle can list, the ones people look for first on top. */
    val FIELDS = listOf(Micro.VIT_D, Micro.IRON, Micro.VIT_B12, Micro.FOLATE, Micro.MAGNESIUM, Micro.CALCIUM, Micro.ZINC) +
        listOf(Micro.VIT_A, Micro.VIT_C, Micro.VIT_E, Micro.VIT_K, Micro.VIT_B6, Micro.POTASSIUM)

    /** How much − and + change: small enough to land on what bottles print. */
    fun step(m: Micro): Float = when (m) {
        Micro.VIT_D, Micro.VIT_B12, Micro.VIT_K -> 5f
        Micro.IRON, Micro.ZINC -> 1f
        Micro.VIT_B6 -> 0.5f
        Micro.VIT_E -> 5f
        Micro.VIT_C -> 10f
        else -> 50f
    }

    /** The most a day from pills, as printed on the bottle (nutrition thread, Dec 23). Null: no limit set. */
    fun limit(m: Micro, age: Int): Float? {
        val teen = age in 14..18
        return when (m) {
            Micro.VIT_D -> 100f
            Micro.IRON -> 45f
            Micro.MAGNESIUM -> 350f
            Micro.FOLATE -> if (teen) 800f else 1000f
            Micro.ZINC -> if (teen) 34f else 40f
            Micro.VIT_B6 -> if (teen) 80f else 100f
            Micro.VIT_C -> if (teen) 1800f else 2000f
            Micro.VIT_E -> if (teen) 800f else 1000f
            Micro.CALCIUM -> if (teen) 3000f else if (age >= 51) 2000f else 2500f
            Micro.VIT_A -> 3000f
            else -> null
        }
    }

    /** What to say when [printed] amounts go past a limit; null when none do. */
    fun warning(printed: Map<Micro, Float>, age: Int): String? {
        val over = FIELDS.filter { m -> limit(m, age)?.let { (printed[m] ?: 0f) > it } == true }
        if (over.isEmpty()) return null
        val lines = over.map { m ->
            val n = "%,d".format(limit(m, age)!!.roundToInt()) + " " + m.unit
            when (m) {
                Micro.VIT_A -> "That's above the vitamin A limit ($n) if it's retinol."
                Micro.IRON -> "That's more iron than the daily limit ($n). If a doctor gave you this dose, that's fine."
                Micro.VIT_D -> "That's more vitamin D than the daily limit ($n, 4,000 IU)."
                else -> "That's more ${label(m).replaceFirstChar { it.lowercase() }} than the daily limit ($n)."
            }
        }
        return lines.joinToString(" ") + " Check the number on your bottle. If it's right, ask a pharmacist."
    }

    const val ADD_LINE = "Take one every day? Add it once and it counts daily."
    fun onLine(own: Boolean) = if (own) "Counted every day · your bottle" else "Counted every day · added once"
}

/** Free users can hide the Nutrients teaser; Profile brings it back. */
object NutrientsShown {
    private fun prefs(c: Context) = c.getSharedPreferences("plate_nutrients", Context.MODE_PRIVATE)
    val hidden = androidx.compose.runtime.mutableStateOf(false)
    fun load(c: Context) { hidden.value = prefs(c).getBoolean("hidden", false) }
    fun set(c: Context, hide: Boolean) { prefs(c).edit().putBoolean("hidden", hide).apply(); hidden.value = hide }
}
