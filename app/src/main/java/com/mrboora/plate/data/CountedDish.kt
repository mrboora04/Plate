package com.mrboora.plate.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Saved dishes that are counted, never weighed (board CountSlices): a pizza in slices, a sandwich, a
 * wrap, an omelette or a shake by the piece or the glass, in halves. The diary already counts them, as
 * one serving is one slice. What it doesn't have is how many slices an older pizza was cut into, and
 * whether a dish was ordered: those are remembered here, by the food's name.
 */
object CountedDish {
    /** [one] and [many]: "slice", "slices". [step]: what − and + move by. */
    data class Kind(val one: String, val many: String, val pizza: Boolean = false) {
        val step get() = if (pizza) 1f else 0.5f
    }

    private val SLICE = Kind("slice", "slices", pizza = true)
    private val SANDWICH = Kind("sandwich", "sandwiches")
    private val WRAP = Kind("wrap", "wraps")
    private val OMELETTE = Kind("omelette", "omelettes")
    private val GLASS = Kind("glass", "glasses")
    private val CUP = Kind("cup", "cups")

    private fun byName(name: String): Kind? {
        val n = name.lowercase()
        fun has(words: String) = Regex("""\b(?:$words)\b""").containsMatchIn(n)
        return when {
            has("pizzas?") -> SLICE
            HomemadeAmount.fromABowl(name) -> null
            has("sandwich(?:es)?") -> SANDWICH
            has("wraps?") -> WRAP
            has("omelett?e?s?") -> OMELETTE
            has("shakes?|milkshakes?|smoothies?") -> GLASS
            else -> null
        }
    }

    /** How [food] is counted, or null for one that's weighed. */
    fun of(food: FoodItem): Kind? {
        if (!HomemadeAmount.isHomemade(food)) return null
        val kind = byName(food.name) ?: return null
        val label = food.servingLabel.trim().lowercase()
        return when {
            // A pizza saved as anything but slices ("1 plate") can't be counted in them.
            kind.pizza -> kind.takeIf { label.isEmpty() || label == "1 slice" }
            kind == GLASS && label == "1 cup" -> CUP
            else -> kind
        }
    }

    /** "8 slices", "1½ sandwiches"; an amount that isn't a half or a quarter keeps its digits ("1.35 sandwiches"). */
    fun say(kind: Kind, n: Float): String {
        val quarters = n * 4f
        val number = if (quarters >= 1f && kotlin.math.abs(quarters - quarters.roundToInt()) < 0.01f) MealIdeas.frac(n) else "%.2f".format(java.util.Locale.US, n).trimEnd('0').trimEnd('.')
        return "$number ${if (n > 1f) kind.many else kind.one}"
    }

    /** A diary row's amount in words, or null when it isn't one of these. */
    fun rowText(e: FoodEntry): String? = if (e.unit == "item" && e.brand == "Homemade") byName(e.name)?.let { say(it, e.grams) } else null

    /**
     * "Same as last time" from a logged weight: 775 g of 97 g slices is 8, not 7.99. A weight was rounded
     * to 5 g, so within that of a quarter it is the quarter.
     */
    fun countOf(grams: Float, serving: Float): Float {
        val q = (grams / serving * 4f).roundToInt() / 4f
        return if (q > 0f && kotlin.math.abs(q * serving - grams) <= 3f) q else grams / serving
    }

    // ---- The whole pizza

    /** Over this many slices in one pizza, or this many of anything else at once, Plate asks to check the number. */
    const val MANY_SLICES = 30
    const val MANY = 5f
    const val MOST_SLICES = 999
    val USUAL_SLICES = listOf(8, 10, 12, 16, 24)

    /**
     * How many slices an older pizza was cut into, worked out from the size, crust and toppings in its
     * name and the weight of one slice. Null when the name has no size or it doesn't come out as a pizza.
     */
    fun guess(food: FoodItem): Int? {
        val n = " " + food.name.lowercase().replace('-', ' ') + " "
        fun has(w: String) = Regex("""\b${Regex.escape(w.lowercase().replace('-', ' '))}\b""").containsMatchIn(n)
        // "extra large" before "large".
        val size = Mix.PIZZA_SIZES.flatMap { s -> (s.words + s.label).map { it to s } }.filter { has(it.first) }.maxByOrNull { it.first.length }?.second ?: return null
        val crust = Mix.CRUSTS.firstOrNull { k -> k.words.any(::has) } ?: Mix.CRUSTS.first()
        val grams = size.grams * crust.weight + Mix.TOPPINGS.filter { has(it.first) }.sumOf { Mix.toppingGrams(it.first, size).toDouble() }.toFloat()
        return (grams / food.servingG).roundToInt().takeIf { it in 4..48 }
    }

    /** Slices in the whole pizza: what the person said, else what it was built with. Null: ask. */
    fun whole(food: FoodItem): Int? = state.value[food.key]?.whole ?: food.recipe?.makes?.takeIf { it > 1 }

    /**
     * [food] with a slice as big as they say: the same pizza cut into 16 instead of 24 has bigger slices, so
     * one has more of everything (2.16.16 test: it kept a 24th of the pizza). A newer one knows its count
     * from its recipe. An older one was saved by the slice: the count it was saved at is the one worked out
     * from its name ([Said.cut]); with no size in the name, its slice stays.
     */
    fun sized(food: FoodItem): FoodItem {
        if (of(food)?.pizza != true) return food
        val said = state.value[food.key] ?: return food
        val n = said.whole ?: return food
        val r = food.recipe?.takeIf { it.makes > 1 }
        val f = if (r != null) r.makes.toFloat() / n
        else if (said.cut != null && said.slice != null && food.servingG > 0f) said.slice * said.cut / n / food.servingG
        else 1f
        if (kotlin.math.abs(f - 1f) < 0.001f) return food
        return food.copy(
            kcal100 = food.kcal100 * f, protein100 = food.protein100 * f, carbs100 = food.carbs100 * f, fat100 = food.fat100 * f,
            servingG = food.servingG * f, micros = food.micros.mapValues { it.value * f }, recipe = r?.copy(makes = n),
        )
    }

    /** [food] for changing [e]: a slice logged before the pizza was cut another way is no longer "of" the whole one. */
    fun asLogged(food: FoodItem, e: FoodEntry): FoodItem {
        if (of(food)?.pizza != true || e.grams <= 0f) return food
        val same = kotlin.math.abs(e.kcal / e.grams - food.kcal100) <= food.kcal100 * 0.02f
        if (same) return food
        // A count of 1 stands for "not known", also on an older pizza that was since cut another way.
        val r = food.recipe ?: if (state.value[food.key]?.cut != null) Recipe(emptyList(), 1) else return food
        return food.copy(recipe = r.copy(makes = 1))
    }

    /** Slices in the whole pizza a logged slice is from, or null when that's no longer known. */
    fun wholeLogged(food: FoodItem): Int? = if (food.recipe != null) food.recipe.makes.takeIf { it > 1 } else state.value[food.key]?.whole

    // ---- Ordered or made at home

    /** A pizza is ordered unless they say otherwise; the rest are made at home. The numbers are the same. */
    fun ordered(name: String, brand: String): Boolean {
        if (brand != "Homemade") return false
        return state.value[FoodItem(name, brand, 0f, 0f, 0f, 0f).key]?.ordered ?: (byName(name)?.pizza == true)
    }

    /** "Homemade" or "Ordered" beside a food; other brands as they are. */
    fun brand(name: String, brand: String): String = if (ordered(name, brand)) "Ordered" else brand

    // ---- What's remembered

    /** [cut] and [slice]: the count and slice weight an older pizza was saved at. */
    data class Said(val whole: Int? = null, val ordered: Boolean? = null, val cut: Int? = null, val slice: Float? = null)

    /** Read by screens; changes redraw them. */
    val state = mutableStateOf<Map<String, Said>>(emptyMap())

    private const val PREFS = "plate_counted"
    private const val KEY = "said"

    fun load(c: Context) { state.value = decode(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()) }

    fun setWhole(c: Context, food: FoodItem, n: Int) {
        // Worked out before the first answer, while the slice is still the saved one.
        val cut = if (food.recipe == null && of(food)?.pizza == true && state.value[food.key]?.cut == null) guess(food) else null
        put(c, food) { it.copy(whole = n.coerceIn(1, MOST_SLICES), cut = it.cut ?: cut, slice = it.slice ?: food.servingG.takeIf { cut != null }) }
    }
    fun setOrdered(c: Context, food: FoodItem, ordered: Boolean) = put(c, food) { it.copy(ordered = ordered) }

    private fun put(c: Context, food: FoodItem, change: (Said) -> Said) {
        state.value = state.value + (food.key to change(state.value[food.key] ?: Said()))
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, encode(state.value)).apply()
    }

    internal fun encode(m: Map<String, Said>): String = JSONObject().apply {
        m.forEach { (k, v) -> put(k, JSONObject().apply { v.whole?.let { put("n", it) }; v.ordered?.let { put("o", it) }; v.cut?.let { put("c", it) }; v.slice?.let { put("s", it.toDouble()) } }) }
    }.toString()

    /** Blank or damaged reads as nothing said. */
    internal fun decode(s: String): Map<String, Said> = if (s.isBlank()) emptyMap() else runCatching {
        val o = JSONObject(s)
        o.keys().asSequence().associateWith { k ->
            val v = o.getJSONObject(k)
            Said(
                v.optInt("n").takeIf { it in 1..MOST_SLICES }, if (v.has("o")) v.optBoolean("o") else null,
                v.optInt("c").takeIf { it in 1..MOST_SLICES }, v.optDouble("s", 0.0).toFloat().takeIf { it > 0f },
            )
        }
    }.getOrDefault(emptyMap())

    // ---- The four choices

    /**
     * Same as last time, one, what fits the day, and the whole pizza (or half a sandwich). [each] of a
     * tile is a count here. "Fits your day" is left out when not even one slice fits.
     */
    fun choices(kind: Kind, help: HomemadeHelp, whole: Int?): AmountTiles.Choices {
        fun upTo(n: Float) = if (whole != null) minOf(n, whole.toFloat()) else n
        val t = buildList {
            help.lastCount?.takeIf { it > 0f }?.let(::upTo)?.let { add(AmountTiles.Tile("last", "Same as last time", listOf(say(kind, it), help.lastWhen).filter(String::isNotBlank).joinToString(" · "), it)) }
            add(AmountTiles.Tile("one", "1 ${kind.one}", if (!kind.pizza) "whole" else whole?.let { "of $it" }.orEmpty(), 1f))
            help.kcalLeft?.let { fits(kind, it, help.kcalEach) }?.let(::upTo)?.let { add(AmountTiles.Tile("fits", "✓ Fits your day", "${say(kind, it)} · leaves room", it, day = true)) }
            if (!kind.pizza) add(AmountTiles.Tile("half", "½ ${kind.one}", "half of it", 0.5f))
            else if (whole != null && whole > 1) add(AmountTiles.Tile("whole", "Whole pizza", say(kind, whole.toFloat()), whole.toFloat()))
        }
        return AmountTiles.Choices(AmountTiles.Way.COUNT, t, emptyList(), t.first().key)
    }

    /** Whole slices, or halves of the rest, that [kcal] has room for; at most two of the rest. Null when there's room for none. */
    fun fits(kind: Kind, kcal: Float, each: Float): Float? {
        if (each <= 0f) return null
        val n = floor(kcal / each / kind.step + 0.001f) * kind.step
        return (if (kind.pizza) n else minOf(n, 2f)).takeIf { it >= kind.step }
    }

    /** Behind "Other amounts". */
    fun others(kind: Kind, whole: Int?): List<Pair<String, Float>> = buildList {
        if (kind.pizza && whole != null && whole / 2 > 3) add("Half the pizza" to (whole / 2).toFloat())
        listOf(2f, 3f).filter { !kind.pizza || whole == null || it <= whole }.forEach { add(say(kind, it) to it) }
    }

    /** One step up or down, landing on whole steps: 1.35 goes to 1.5, then 2. */
    fun step(kind: Kind, now: Float, by: Int, most: Float): Float {
        val s = kind.step
        val at = now / s
        val next = if (by > 0) floor(at + 0.001f) + 1f else kotlin.math.ceil(at - 0.001f) - 1f
        return (next * s).coerceIn(s, most)
    }
}
