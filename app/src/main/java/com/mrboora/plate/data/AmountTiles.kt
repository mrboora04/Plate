package com.mrboora.plate.data

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The few big choices on the milk and dal amount screens (boards MilkFix, DalFix): one is lit at a
 * time, a counter for more of it, and "Exact amount" as a tile like the others.
 */
object AmountTiles {
    /**
     * One choice. [each]: its ml or g, null for "Exact amount". [word] and [count]: how it's said
     * and counted ("cup", ½ for "½ cup"), so three ½ cups read "1½ cups"; no word: the weight.
     */
    data class Tile(val key: String, val name: String, val sub: String, val each: Float?, val word: String? = null, val count: Float = 1f)

    const val EXACT = "exact"
    /** − and + on an exact amount. */
    const val STEP = 25f

    private fun n(v: Float) = "%.1f".format(java.util.Locale.US, v).removeSuffix(".0")
    private fun many(word: String, x: Float) = when {
        x <= 1.01f || word == "tbsp" || word == "tsp" -> word
        word.endsWith("s") || word.endsWith("sh") || word.endsWith("ch") -> "${word}es"
        else -> "${word}s"
    }

    /** "1½ cups", "2 glasses", "2 × palm", "330 ml". */
    fun say(t: Tile, times: Int, exact: Float?, unit: String): String = when {
        t.each == null -> "${n(exact ?: 0f)} $unit"
        t.word != null -> (t.count * times).let { "${MealIdeas.frac(it)} ${many(t.word, it)}" }
        t.key == "last" -> "${n(t.each * times)} $unit"
        times == 1 -> t.name
        else -> "$times × ${t.name}"
    }

    /** What the counter counts: "cups", "half cups", "glasses". */
    fun unitWord(t: Tile): String = (if (t.count == 0.5f) "half " else "") + many(t.word ?: t.name.lowercase(), 2f)

    /** "½ cup" → cup and ½, "1 tbsp" → tbsp and 1; null for names that aren't an amount. */
    private fun counted(name: String): Pair<String, Float>? {
        val n = when (name.substringBefore(' ')) { "¼" -> 0.25f; "½" -> 0.5f; "¾" -> 0.75f; "1" -> 1f; else -> return null }
        return name.substringAfter(' ').lowercase().takeIf { w -> w.all { it.isLetter() } }?.let { it to n }
    }
    private fun tile(key: String, name: String, sub: String, each: Float): Tile =
        counted(name).let { Tile(key, name, sub, each, it?.first, it?.second ?: 1f) }

    /** ½ cup, 1 cup, your own glass or mug (from Water on Today), exact ml. */
    fun milk(mine: List<WaterContainers.Container>): List<Tile> {
        // Only once it's their own size: a 125 or 250 ml glass would just repeat ½ cup or 1 cup.
        val glass = WaterContainers.drinks(mine).firstOrNull { c -> c.ml > 0 && c.ml != 125 && c.ml != 250 && NOT_A_GLASS.none { it in c.name.lowercase() } }
        return listOfNotNull(
            Tile("half", "½ cup", "125 ml", 125f, "cup", 0.5f),
            Tile("cup", "1 cup", "250 ml", 250f, "cup"),
            glass?.let { g -> g.name.trim().lowercase().removePrefix("my ").let { Tile("glass", "My $it", "${g.ml} ml · yours", g.ml.toFloat(), it) } },
            Tile(EXACT, "Exact amount", "type or tap ml", null),
        )
    }
    private val NOT_A_GLASS = listOf("bottle", "flask", "jug", "thermos", "can", "½")

    /**
     * Dal, sabji, rice: same as [last] time, your bowl (a plain 250 ml one until you save yours),
     * half of it, exact grams. Two choices never have the same weight.
     */
    fun bowl(food: FoodItem, last: Float?, mine: List<WaterContainers.Container>): List<Tile> {
        val plain = Portions.bowl(food) ?: return emptyList()
        val own = Portions.myBowls(food, mine).firstOrNull()
        val g = own?.grams ?: plain
        val word = own?.name?.trim()?.lowercase()?.removePrefix("my ") ?: "bowl"
        val out = ArrayList<Tile>()
        fun add(t: Tile) { if (out.none { same(it.each, t.each) }) out += t }
        if (last != null && last > 0f) {
            val quarters = (last / g * 4f).roundToInt()
            val bowls = quarters / 4f
            val whole = quarters > 0 && abs(bowls * g - last) < 1f
            add(Tile("last", "Same as last time", (if (whole) "${MealIdeas.frac(bowls)} ${many(word, bowls)} · " else "") + "${n(last)} g", last, if (whole) word else null, bowls))
        }
        add(Tile("bowl", if (own != null) "My $word" else "1 bowl", "${n(g)} g" + if (own != null) " · yours" else "", g, word))
        add(Tile("half", "½ $word", "${(g / 2f).roundToInt()} g", g / 2f, word, 0.5f))
        // The food's own serving ("1 cup") when last time and your bowl were the same choice.
        val serving = Portions.servingAmount(food)
        if (out.size < 3) Portions.sayAmount(food)?.let { add(tile("serving", it.replaceFirstChar { c -> c.uppercase() }, "${n(serving)} g", serving)) }
        out += Tile(EXACT, "Exact amount", "grams", null)
        return out
    }

    /** Folded under "Other ways to measure": other bowls, spoons and cups, then your hand. Nothing a tile already offers. */
    fun others(food: FoodItem, tiles: List<Tile>, mine: List<WaterContainers.Container>): Triple<List<Tile>, List<Tile>, List<Tile>> {
        fun fresh(w: Float) = tiles.none { same(it.each, w) }
        fun sub(p: Portions.Portion) = "${if (p.exact) "" else "≈"}${n(p.grams)} ${p.unit}"
        val bowls = Portions.myBowls(food, mine).drop(1).filter { fresh(it.grams) }.map { Tile("b:${it.name}", it.name, sub(it), it.grams, it.name.lowercase()) }
        val kitchen = Portions.kitchen(food).filter { it.name != "1 tsp" && fresh(it.grams) }.map { tile("k:${it.name}", it.name, sub(it), it.grams) }
        // Nobody measures dal by "a piece".
        val dal = Regex("""\b(dal|daal|dhal)\b""").containsMatchIn(food.name.lowercase())
        val hand = Portions.hand(food).filter { fresh(it.grams) && !(dal && it.name == "Palm") }.map { Tile("h:${it.name}", it.name, "${it.means} · ${sub(it)}", it.grams, it.name.lowercase()) }
        return Triple(bowls, kitchen, hand)
    }

    private fun same(a: Float?, b: Float?) = a != null && b != null && abs(a - b) < 1f

    /** The tile and count that make [amount], for a food already logged. Null: show it as an exact amount. */
    fun match(tiles: List<Tile>, amount: Float): Pair<String, Int>? =
        // Fewest first: 500 ml is 2 × 1 cup, not 4 × ½ cup.
        (1..4).firstNotNullOfOrNull { n -> tiles.firstOrNull { it.each != null && abs(it.each * n - amount) < 0.5f }?.let { it.key to n } }
}
