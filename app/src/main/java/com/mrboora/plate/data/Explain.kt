package com.mrboora.plate.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import kotlin.math.roundToInt

/**
 * How Plate talks about the vitamins and minerals in a food (board Explain, premium): what they do,
 * their names with a share of the day, or the full numbers. Asked once; changed on any food or in Profile.
 */
object Explain {
    enum class Level(val label: String, val title: String, val detail: String) {
        SIMPLE("Simple", "Keep it simple", "Tell me what a food does for me."),
        BASICS("Basics", "I know the basics", "Vitamins by name, and how much of a day."),
        NUMBERS("Numbers", "Show me the numbers", "For coaches, trainers and keen trackers."),
    }

    private fun prefs(c: Context) = c.getSharedPreferences("plate_explain", Context.MODE_PRIVATE)

    /** Null until it's been answered. */
    val level = mutableStateOf<Level?>(null)

    fun load(c: Context) { level.value = prefs(c).getString("level", null)?.let { n -> Level.entries.firstOrNull { it.name == n } } }
    fun set(c: Context, l: Level) { prefs(c).edit().putString("level", l.name).apply(); level.value = l }

    /** From this share of a day it's "a good amount" (Health Canada's label rule: 15% or more is a lot). */
    const val GOOD = 15
    /** Under this it isn't worth a line. */
    const val LEAST = 5
    private const val MOST_ITEMS = 3

    /** One nutrient this much of a food gives: [pct] of the person's own day. */
    data class Item(val micro: Micro, val amount: Float, val pct: Int, val target: Float) {
        val much: String get() = if (pct >= GOOD) "A good amount" else "Some"
        /** "0.44 of 1.7 mg a day". */
        val numbers: String get() = "${tidy(amount)} of ${tidy(target)} ${micro.unit} a day"
    }

    /** The nutrients [amount] of [food] gives most of. A value the food doesn't list is unknown, so it's left out. */
    fun top(food: FoodItem, amount: Float, goals: NutrientGoals): List<Item> = food.micros.mapNotNull { (k, v) ->
        val m = Micro.byKey(k)?.takeIf { !it.limit } ?: return@mapNotNull null
        val got = v * (if (food.perItem) amount else amount / 100f)
        val target = goals.target(m).takeIf { it > 0f } ?: return@mapNotNull null
        Item(m, got, (got / target * 100f).roundToInt(), target)
    }.filter { it.pct >= LEAST }.sortedByDescending { it.amount / it.target }.take(MOST_ITEMS)

    /** Up to three nutrients a day's foods gave most of, by name. Only from [GOOD]% of a day; may be empty. */
    fun goodIn(entries: List<FoodEntry>, goals: NutrientGoals): List<Micro> {
        val got = mutableMapOf<Micro, Float>()
        entries.forEach { e -> e.microsMap.forEach { (k, v) -> Micro.byKey(k)?.takeIf { !it.limit }?.let { got[it] = (got[it] ?: 0f) + v } } }
        return got.mapNotNull { (m, v) -> goals.target(m).takeIf { it > 0f }?.let { m to v / it * 100f } }
            .filter { it.second >= GOOD }.sortedByDescending { it.second }.take(MOST_ITEMS).map { it.first }
    }

    /** What it does, in plain words (nutrition thread, Dec 25). */
    fun does(m: Micro): String? = when (m) {
        Micro.FIBRE -> "Helps digestion stay regular"
        Micro.POTASSIUM -> "Helps keep you in good health"
        Micro.CALCIUM -> "Helps keep bones and teeth strong"
        Micro.IRON -> "Helps carry oxygen in your blood"
        Micro.MAGNESIUM -> "Helps muscles and nerves work"
        Micro.ZINC -> "Helps healing and fighting germs"
        Micro.VIT_A -> "Helps you see in dim light"
        Micro.VIT_C -> "Helps build teeth and gums"
        Micro.VIT_D -> "Helps your body use calcium"
        Micro.VIT_E -> "Helps protect your cells"
        Micro.VIT_K -> "Helps blood clot"
        Micro.VIT_B6 -> "Helps your body get energy from food and build tissue"
        Micro.VIT_B12 -> "Helps keep blood and nerves healthy"
        Micro.FOLATE -> "Helps make new cells"
        Micro.SUGARS, Micro.SAT_FAT, Micro.SODIUM -> null
    }

    private fun tidy(v: Float): String = when {
        v >= 10f -> "%,d".format(java.util.Locale.US, v.roundToInt())
        v >= 1f -> "%.1f".format(java.util.Locale.US, v).removeSuffix(".0")
        else -> "%.2f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')
    }
}
