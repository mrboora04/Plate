package com.mrboora.plate.data

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What the amount pop-up offers for a food (board NextAmount, Boora's OK Dec 25): up to four usual
 * amounts, a − and + step, and how an amount is said ("1½ bowls").
 */
object AmountTiles {
    /** One choice: its [name] and what's under it, and [each] in the food's own unit (g, ml, or how many). */
    data class Tile(val key: String, val name: String, val sub: String, val each: Float)

    /**
     * [one] is the weight of one [word] ("bowl", 200), when the food has such a unit. [counted]: the box
     * holds a number of them (2 rotis), not grams. [sizes]: small, regular or large pieces to pick from.
     */
    class Choices(
        val tiles: List<Tile>, val unit: String, val step: Float, val one: Float? = null, val word: String? = null,
        val counted: Boolean = false, val sizes: List<Portions.Pick> = emptyList(),
    ) {
        /** "1½ bowls", "My katori", "1 tbsp"; null when the amount isn't any usual one. */
        fun say(amount: Float): String? = tiles.firstOrNull { it.key !in NOT_A_NAME && same(it.each, amount) }?.name ?: inUnits(amount)

        private fun inUnits(amount: Float): String? {
            if (one == null || word == null || amount <= 0f) return null
            val quarters = (amount / one * 4f).roundToInt()
            return if (quarters > 0 && same(quarters / 4f * one, amount)) "${MealIdeas.frac(quarters / 4f)} ${many(word, quarters / 4f)}" else null
        }

        /** "1 bowl · 200 g", "2 rotis", "330 g". */
        fun sayAll(amount: Float): String =
            listOfNotNull(say(amount), if (counted || unit.isEmpty()) null else "${g(amount)} $unit").joinToString(" · ").ifEmpty { "${n(amount)} ×" }
    }

    private val NOT_A_NAME = setOf("last", "fits", "grams")
    private val HALVES = listOf(0.5f, 1f, 1.5f, 2f)
    private val WHOLES = listOf(1f, 2f, 3f, 4f)
    private val NOT_A_GLASS = listOf("bottle", "flask", "jug", "thermos", "can", "½")

    private fun n(v: Float) = "%.1f".format(java.util.Locale.US, v).removeSuffix(".0")
    /** No tenths of a gram on a bowl. */
    private fun g(v: Float) = if (v >= 20f) "${v.roundToInt()}" else n(v)
    private fun same(a: Float, b: Float) = abs(a - b) < 0.5f && (a >= 5f || abs(a - b) < 0.05f)

    fun many(word: String, x: Float) = when {
        x <= 1.01f || word == "tbsp" || word == "tsp" -> word
        word.endsWith("s") || word.endsWith("sh") || word.endsWith("ch") -> "${word}es"
        word.endsWith("y") && word.dropLast(1).lastOrNull() !in listOf('a', 'e', 'i', 'o', 'u', null) -> word.dropLast(1) + "ies"
        else -> "${word}s"
    }

    /** "½ cup" → cup and ½, "6 pieces" → piece and 6; null for a serving that isn't an amount of something. */
    fun counted(serving: String): Pair<String, Float>? {
        val t = serving.trim().lowercase().removePrefix("about ").substringBefore(',').substringBefore('(').trim()
        val first = t.substringBefore(' ')
        val many = when (first) { "¼" -> 0.25f; "½" -> 0.5f; "¾" -> 0.75f; else -> first.toIntOrNull()?.toFloat() } ?: return null
        val word = t.substringAfter(' ', "").trim()
        if (many <= 0f || word.isEmpty() || word.length > 12 || !word.all { it.isLetter() || it == ' ' } || word == "g" || word == "ml") return null
        return (if (many > 1f && word.endsWith("s")) word.dropLast(1) else word) to many
    }

    /** A step that's easy to say, about a fifth of the usual amount. */
    private fun step(usual: Float): Float = listOf(1f, 5f, 10f, 25f, 50f).minBy { abs(it - usual / 5f) }

    /**
     * The choices for [food]. [size] is the piece picked for a counted food (0 small to 2 large);
     * [help] is the last amount and what fits the day, for a homemade dish.
     */
    fun of(food: FoodItem, size: Int = 1, mine: List<WaterContainers.Container> = emptyList(), help: HomemadeHelp? = null): Choices {
        fun kcal(amount: Float) = "${food.kcalFor(Portions.weight(food, amount)).roundToInt()} kcal"
        fun units(times: List<Float>, one: Float, word: String, sub: (Float) -> String) =
            times.map { Tile("x${n(it)}", "${MealIdeas.frac(it)} ${many(word, it)}", sub(one * it), one * it) }

        if (HomemadeAmount.isHomemade(food)) return homemade(food, mine, help, ::units)
        if (food.perItem) {
            val word = counted(food.servingLabel)?.takeIf { it.second == 1f && it.first.length <= 8 }?.first
            val tiles = listOf(0.5f, 1f, 2f, 3f).map { Tile("x${n(it)}", if (word != null) "${MealIdeas.frac(it)} ${many(word, it)}" else "${MealIdeas.frac(it)} ×", kcal(it), it) }
            return Choices(tiles, "", 0.5f, 1f, word)
        }
        val pack = food.origin == Sources.PACK
        if (Portions.isDrink(food)) {
            if (pack) counted(food.servingLabel)?.let { (word, times) ->
                val one = Portions.servingAmount(food) / times
                return Choices(units(HALVES, one, word) { "${g(it)} ml" }, "ml", step(one), one, word)
            }
            return drink(food, mine)
        }
        val picks = Portions.picks(food)
        if (picks != null && Portions.spoonFood(food)) return spoons(food, picks)
        if (picks != null) {
            val one = if (pack) food.servingG else picks[size].each
            val bread = Breads.of(food)
            val word = bread ?: Portions.noun(food)?.takeIf { it.length <= 10 }
                ?: Portions.head(food.name).takeIf { it.length <= 10 && it.isNotBlank() } ?: "piece"
            val times = if (bread != null || one in 8f..80f) WHOLES else if (one < 8f) listOf(5f, 10f, 15f, 20f) else HALVES
            return Choices(
                units(times, one, word) { if (bread != null) kcal(it) else "${g(it)} g" }, if (bread != null) word else "g",
                if (times == HALVES) one / 2f else one, one, word, counted = bread != null, sizes = if (pack) emptyList() else picks,
            )
        }
        // A bowl of dal, sabji or rice: your own bowl once you've saved one.
        if (!pack) Portions.bowl(food)?.let { plain ->
            val own = Portions.myBowls(food, mine).firstOrNull()
            val word = own?.name?.trim()?.lowercase()?.removePrefix("my ") ?: "bowl"
            val one = own?.grams ?: plain
            return Choices(units(HALVES, one, word) { "${g(it)} g" }, "g", step(one), one, word)
        }
        val serving = Portions.servingAmount(food)
        // "6 pieces" halves to 3 pieces; "½ cup" is counted in whole cups.
        counted(if (pack) food.servingLabel else Portions.sayAmount(food).orEmpty())?.let { (word, times) ->
            val one = serving / times
            return Choices(units(if (times > 1f) HALVES.map { it * times } else HALVES, one, word) { "${g(it)} g" }, "g", step(serving), one, word)
        }
        return Choices(listOf(50f, 100f, 150f, 200f).map { Tile("grams", "${n(it)} g", kcal(it), it) }.mapIndexed { i, t -> t.copy(key = if (i == 0) "grams" else "grams$i") }, "g", 10f)
    }

    /** A dish you made: a plate of it, last time, your own bowls and what still fits today, in grams. */
    private fun homemade(
        food: FoodItem, mine: List<WaterContainers.Container>, help: HomemadeHelp?,
        units: (List<Float>, Float, String, (Float) -> String) -> List<Tile>,
    ): Choices {
        val one = food.servingG
        val word = counted(food.servingLabel)?.takeIf { it.second == 1f }?.first ?: "serving"
        val usual = units(HALVES, one, word) { "${g(it)} g" }
        val out = arrayListOf(usual[1])
        fun add(t: Tile) { if (out.none { same(it.each, t.each) }) out += t }
        help?.lastGrams?.let { add(Tile("last", "Last time", "${g(it)} g", it)) }
        val d = Portions.density(food).first
        mine.filter { it.bowl }.forEach { b -> ((b.ml * d / 5f).roundToInt() * 5f).let { add(Tile("b:${b.name}", b.name, "${g(it)} g", it)) } }
        help?.fitsGrams?.let { add(Tile("fits", "Fits today", "${g(it)} g", it)) }
        listOf(usual[0], usual[2], usual[3]).forEach { if (out.size < 4) add(it) }
        return Choices(out, "g", step(one), one, word)
    }

    /** Its own can or bottle, cups, and your own glasses and mugs. */
    private fun drink(food: FoodItem, mine: List<WaterContainers.Container>): Choices {
        val milk = MilkKinds.isMilk(food)
        val sizes = if (!milk) Portions.drinkSizes(food, mine) else listOf(Portions.DrinkSize("½ cup", 125f), Portions.DrinkSize("1 cup", 250f)) +
            // Only once it's their own size: a 125 or 250 ml glass would just repeat a cup.
            WaterContainers.drinks(mine).filter { c -> c.ml > 0 && c.ml != 125 && c.ml != 250 && NOT_A_GLASS.none { it in c.name.lowercase() } }.take(1)
                .map { Portions.DrinkSize("My ${it.name.trim().lowercase().removePrefix("my ")}", it.ml.toFloat(), mine = true) }
        val out = sizes.map { Tile("d:${it.name}", it.name, "${n(it.ml)} ml", it.ml) }.distinctBy { it.each }.toMutableList()
        val unit = (sizes.firstOrNull { it.name.startsWith("1 ") } ?: sizes.first())
        val word = unit.name.removePrefix("1 ")
        listOf(2f, 1.5f, 3f).forEach { x ->
            if (out.size < 4 && out.none { same(it.each, unit.ml * x) }) out += Tile("x${n(x)}", "${MealIdeas.frac(x)} ${many(word, x)}", "${n(unit.ml * x)} ml", unit.ml * x)
        }
        return Choices(out.sortedBy { it.each }, "ml", 25f, unit.ml, word)
    }

    /** Ghee, peanut butter, jeera: by the spoon. */
    private fun spoons(food: FoodItem, picks: List<Portions.Pick>): Choices {
        fun short(hint: String) = hint.replace("teaspoon", "tsp").replace("tablespoon", "tbsp")
        fun tile(name: String, g: Float) = Tile("s:$name", name, "${n(g)} g", g)
        val tiles = picks.map { p ->
            val s = short(p.hint)
            tile(if (s.startsWith("½")) s else if (s == "heaped") "Heaped tbsp" else "1 $s", p.each)
        }.toMutableList()
        val spoon = picks.first { it.hint == "teaspoon" }.each
        val table = picks.first { it.hint == "tablespoon" }.each
        // A teaspoon food doubles the teaspoon, the rest double the tablespoon.
        tiles += if (picks[0].hint.startsWith("½")) tile("2 tsp", spoon * 2) else tile("2 tbsp", table * 2)
        return Choices(tiles.sortedBy { it.each }, "g", spoon.roundToInt().coerceAtLeast(1).toFloat(), table, "tbsp")
    }

    /** Folded under "Other ways to measure": your bowls, spoons and cups, then your hand. Nothing a tile already offers. */
    fun others(food: FoodItem, tiles: List<Tile>, mine: List<WaterContainers.Container>): Triple<List<Tile>, List<Tile>, List<Tile>> {
        fun fresh(w: Float) = tiles.none { same(it.each, w) }
        fun sub(p: Portions.Portion) = "${if (p.exact) "" else "≈"}${n(p.grams)} ${p.unit}"
        val bowls = Portions.myBowls(food, mine).filter { fresh(it.grams) }.map { Tile("b:${it.name}", it.name, sub(it), it.grams) }
        val kitchen = Portions.kitchen(food).filter { it.name != "1 tsp" && fresh(it.grams) }.map { Tile("k:${it.name}", it.name, sub(it), it.grams) }
        // Nobody measures dal by "a piece".
        val dal = Regex("""\b(dal|daal|dhal)\b""").containsMatchIn(food.name.lowercase())
        val hand = Portions.hand(food).filter { fresh(it.grams) && !(dal && it.name == "Palm") }.map { Tile("h:${it.name}", it.name, "${it.means} · ${sub(it)}", it.grams) }
        return Triple(bowls, kitchen, hand)
    }
}

/** Breads are counted ("2 rotis"), never weighed (Dec 24 test). */
object Breads {
    private val WORDS = listOf("roti", "chapati", "naan", "paratha", "kulcha", "puri", "bhatura")

    /** The bread a food is; null for "roti with ghee" and for other foods. */
    fun of(food: FoodItem): String? {
        val n = plainName(food).lowercase()
        if (n.contains(" with ")) return null
        return WORDS.firstOrNull { Regex("\\b$it\\b").containsMatchIn(n) }?.let { if (it == "chapati") "roti" else it }
    }

    /** "Naan, garlic" for Health Canada's "Indian, bread, naan, garlic (includes roasted onion)". */
    fun plainName(food: FoodItem): String {
        val parts = food.name.substringBefore(" (").split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val own = if (parts.any { it.equals("Indian", true) }) parts.filterNot { it.equals("Indian", true) || it.equals("bread", true) }.take(2) else parts.take(1)
        return own.joinToString(", ").ifBlank { food.name }.replaceFirstChar { it.uppercase() }
    }
}
