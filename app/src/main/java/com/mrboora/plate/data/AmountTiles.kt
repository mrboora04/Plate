package com.mrboora.plate.data

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The few big choices on the one amount sheet every food opens (board AddOne): one is lit at a
 * time, a counter for more of it, and "Exact amount" as a tile like the others.
 */
object AmountTiles {
    /**
     * One choice. [each]: its ml or g, null for "Exact amount". [word] and [count]: how it's said
     * and counted ("cup", ½ for "½ cup"), so three ½ cups read "1½ cups"; no word: the weight.
     * [by]: what the counter counts when it isn't the weight ("2 × large"). [day]: fits the day.
     */
    data class Tile(
        val key: String, val name: String, val sub: String, val each: Float?, val word: String? = null, val count: Float = 1f,
        val by: String? = null, val day: Boolean = false,
    )

    /** How a food is measured, which decides its choices. */
    enum class Way { BEER, HOMEMADE, PACK, DRINK, COUNTED, BOWL, ITEM, WEIGHED, COUNT }

    /** Everything the sheet offers for one food: four choices, the folded ones by row, and the one it opens on. */
    data class Choices(val way: Way, val tiles: List<Tile>, val others: List<Pair<String, List<Tile>>>, val start: String) {
        val all = tiles + others.flatMap { it.second }
        val unit get() = when (way) { Way.BEER, Way.DRINK -> "ml"; Way.ITEM, Way.COUNT -> ""; else -> "g" }
    }

    const val EXACT = "exact"
    const val BOWLS = "Your bowls"
    /** − and + on an exact amount: 25 g or ml, less for the small ones, half an item for food counted whole. */
    fun step(way: Way, now: Float, by: Int): Float {
        if (way == Way.ITEM) return (now + by * 0.5f).coerceIn(0.5f, 50f)
        val next = if (by < 0) now - 0.1f else now
        val size = if (next < 10f) 1f else if (next < 50f) 5f else if (next < 100f) 10f else 25f
        return (now + by * size).coerceIn(1f, 5000f)
    }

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
            Tile("cup", "1 cup", "250 ml", 250f, "cup"),
            Tile("half", "½ cup", "125 ml", 125f, "cup", 0.5f),
            glass?.let { g -> g.name.trim().lowercase().removePrefix("my ").let { Tile("glass", "My $it", "${g.ml} ml · yours", g.ml.toFloat(), it) } },
            ml(),
        )
    }
    private fun ml() = Tile(EXACT, "Exact amount", "in ml", null)
    private fun grams() = Tile(EXACT, "Exact amount", "in grams", null)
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
        out += grams()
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
    fun match(tiles: List<Tile>, amount: Float, most: Int = 12): Pair<String, Int>? =
        // Fewest first: 500 ml is 2 × 1 cup, not 4 × ½ cup.
        (1..most).firstNotNullOfOrNull { n -> tiles.firstOrNull { it.each != null && abs(it.each * n - amount) < 0.5f }?.let { it.key to n } }

    // ---- Every food's choices (board AddOne)

    /**
     * The choices for [food]. [pack] when it comes from a food pack, [beer] when its can sizes are
     * known, [home] for a dish you made (then everything is in grams, though it's logged in servings).
     */
    fun choices(
        food: FoodItem, mine: List<WaterContainers.Container>, last: Float? = null, pack: PackFood? = null, beer: Boolean = false, home: HomemadeHelp? = null,
    ): Choices = when {
        beer -> beer(food)
        home != null -> homemade(food, home, mine)
        MilkKinds.isMilk(food) && Portions.isDrink(food) -> milk(mine).let { t -> Choices(Way.DRINK, t, rows("Other sizes" to sizes(food, mine).fresh(t)), "cup") }
        pack != null -> pack(food, pack, last, mine)
        food.perItem -> items(food)
        Portions.picks(food) != null -> counted(food)
        Portions.isDrink(food) -> sizes(food, mine).let { all ->
            // A can or bottle it's sold in first, else 1 cup.
            val sorted = if (all.firstOrNull()?.key == "½ cup") all.sortedByDescending { it.key == "1 cup" } else all
            val t = sorted.take(3) + ml()
            Choices(Way.DRINK, t, rows("Other sizes" to sorted.drop(3)), t.first().key)
        }
        Portions.bowl(food) != null -> bowl(food, last, mine).let { t ->
            val (bowls, kitchen, hand) = others(food, t, mine)
            Choices(Way.BOWL, t, rows("Spoons and cups" to kitchen, "Your hand" to hand, BOWLS to bowls), t.first().key)
        }
        else -> weighed(food, last)
    }

    private fun rows(vararg r: Pair<String, List<Tile>>) = r.filter { it.second.isNotEmpty() }
    private fun List<Tile>.fresh(than: List<Tile>) = filter { t -> than.none { same(it.each, t.each) } }

    private fun sizes(food: FoodItem, mine: List<WaterContainers.Container>) = Portions.drinkSizes(food, mine).map { s ->
        tile(s.name, s.name, "${n(s.ml)} ml" + if (s.mine) " · yours" else "", s.ml)
    }.let { all -> all.filterIndexed { i, t -> all.take(i).none { same(it.each, t.each) } } } // A glass of their own that holds a cup is the cup.

    private fun beer(food: FoodItem): Choices {
        val (two, rest) = BeerList.choices(food) ?: (listOf(food.servingG.roundToInt()) to emptyList())
        val all = (two + rest).map { ml -> BeerList.sizeName(ml).let { Tile("s$ml", it.replaceFirstChar(Char::uppercase), "$ml ml", ml.toFloat(), it, by = it) } }
        val start = BeerList.startMl(food)?.takeIf { it in two } ?: two.last()
        return Choices(Way.BEER, all.take(3) + Tile(EXACT, "Other size", "in ml", null), rows("Other sizes" to all.drop(3)), "s$start")
    }

    private fun homemade(food: FoodItem, help: HomemadeHelp, mine: List<WaterContainers.Container>): Choices {
        val d = Portions.density(food).first
        val bowls = (if (HomemadeAmount.fromABowl(food.name)) WaterContainers.bowls(mine) else emptyList()).map { b -> ((b.ml * d / 5f).roundToInt() * 5f).let { g -> Tile("b:${b.name}", b.name, "${n(g)} g · yours", g) } }
        val all = ArrayList<Tile>()
        fun add(t: Tile) { if (all.none { !it.day && same(it.each, t.each) }) all += t }
        help.lastGrams?.let { add(Tile("last", "Same as last time", listOf("${n(it)} g", help.lastWhen).filter(String::isNotBlank).joinToString(" · "), it)) }
        bowls.firstOrNull()?.let(::add)
        // Said even when it's the same weight as another choice: it's an answer, not a size.
        help.fitsGrams?.let { all += Tile("fits", "✓ Fits your day", "${n(it)} g · leaves room", it, day = true) }
        add(Tile("serving", "1 serving", "${n(food.servingG)} g", food.servingG))
        bowls.drop(1).forEach(::add)
        val t = all.take(3)
        val start = t.firstOrNull { it.key == "last" } ?: all.firstOrNull { it.key == "serving" } ?: t.first { !it.day }
        return Choices(Way.HOMEMADE, t + grams(), rows("Other amounts" to all.drop(3)), start.key)
    }

    /** A pack food in its own serving ("1 bowl", "2 rotis"); your bowls too when it's eaten from one. */
    private fun pack(food: FoodItem, pack: PackFood, last: Float?, mine: List<WaterContainers.Container>): Choices {
        val unit = if (pack.drink) "ml" else "g"
        // A pack's serving is in grams; a drink is asked about in ml.
        val each = pack.servingG / Portions.gramsPerMl(food)
        val all = ArrayList<Tile>()
        fun add(t: Tile) { if (all.none { same(it.each, t.each) }) all += t }
        if (last != null && last > 0f) add(Tile("last", "Same as last time", "${n(last)} $unit", last))
        fun serving(key: String, x: Float) = pack.amountText(x).replaceFirstChar(Char::uppercase).let { Tile(key, it, "${n((each * x * 10).roundToInt() / 10f)} $unit", each * x) }
        // Your own bowl goes before half of ours once last time takes a place.
        fun half() = add(serving("half", 0.5f))
        add(serving("serving", 1f))
        if (last == null) half()
        if (!pack.drink) mine.filter { it.bowl }.forEach { b -> bowlGrams(food, pack, b.ml)?.let { g -> add(Tile("b:${b.name}", "My ${b.name.trim().lowercase().removePrefix("my ")}", "${n(g)} g · yours", g)) } }
        else sizes(food, mine).forEach(::add)
        half()
        val t = all.take(3)
        val left = all.drop(3)
        return Choices(
            Way.PACK, t + if (pack.drink) ml() else grams(),
            rows(BOWLS to left.filter { it.key.startsWith("b:") }, "Other sizes" to left.filterNot { it.key.startsWith("b:") }), t.first().key,
        )
    }

    /** What a bowl of [ml] holds of this food, in grams; null for food that isn't eaten from one. */
    fun bowlGrams(food: FoodItem, pack: PackFood?, ml: Int): Float? = when {
        pack != null -> if (Regex("""\b(bowl|katori)\b""").containsMatchIn(pack.serving) && !pack.drink) (pack.servingG * ml / 250f).roundToInt().toFloat() else null
        else -> Portions.myBowls(food, listOf(WaterContainers.Container("x", ml, true))).firstOrNull()?.grams
    }

    /** Food you count or spoon: three sizes. */
    private fun counted(food: FoodItem): Choices {
        val spoon = Portions.spoonFood(food)
        val t = Portions.picks(food)!!.mapIndexed { i, p ->
            if (spoon) Tile("p$i", if (p.hint.startsWith("½")) p.hint else "1 ${p.hint}".replace("1 heaped", "1 heaped tablespoon"), "${n(p.each)} g", p.each, by = p.hint)
            else Tile("p$i", p.label, p.hint, p.each, by = p.label.lowercase())
        }
        val usual = Portions.usual(food).second
        return Choices(Way.COUNTED, t + grams(), emptyList(), (t.firstOrNull { abs(it.each!! - usual) < 0.5f } ?: t[1]).key)
    }

    /** A menu's item: whole, or half of it; the counter and "Exact amount" do the rest. */
    private fun items(food: FoodItem) = Choices(
        Way.ITEM,
        listOf(
            Tile("one", food.servingLabel.ifBlank { "1 serving" }.replaceFirstChar(Char::uppercase), "the whole thing", 1f, by = ""),
            Tile("half", "Half of it", "½", 0.5f, by = "half"),
            Tile("oneAndHalf", "One and a half", "1½", 1.5f, by = "1½"),
            Tile(EXACT, "Exact amount", "how many", null),
        ),
        emptyList(), "one",
    )

    private fun weighed(food: FoodItem, last: Float?): Choices {
        val all = ArrayList<Tile>()
        fun add(t: Tile) { if (all.none { same(it.each, t.each) }) all += t }
        fun plain(g: Float) = Tile("g:${n(g)}", "${n(g)} g", "", g)
        val serving = Portions.servingAmount(food)
        if (last != null && last > 0f) add(Tile("last", "Same as last time", "${n(last)} g", last))
        val said = Portions.sayAmount(food)
        add(if (said == null) plain(serving) else tile("serving", said.replaceFirstChar(Char::uppercase), "${n(serving)} g", serving))
        val kitchen = Portions.kitchen(food).map { tile("k:${it.name}", it.name, (if (it.exact) "" else "≈") + "${n(it.grams)} g", it.grams) }
        // A food listed by the cup is often had by the half.
        if (said != null && "cup" in said) kitchen.firstOrNull { it.name == "½ cup" }?.let(::add)
        add(plain(100f)); add(plain(50f)); add(plain(200f))
        val t = all.take(3)
        val hand = Portions.hand(food).map { Tile("h:${it.name}", it.name, "${it.means} · ${if (it.exact) "" else "≈"}${n(it.grams)} g", it.grams, by = it.name.lowercase()) }
        return Choices(
            Way.WEIGHED, t + grams(),
            rows("Grams" to listOf(50f, 100f, 200f).map(::plain).fresh(t), "Spoons and cups" to kitchen.fresh(t), "Your hand" to hand),
            if (last != null && last > 0f) "last" else t.first().key,
        )
    }

    /** What the counter says: "2 × 250 g", "2 × large", "3". */
    fun counter(t: Tile, times: Int, unit: String): String = when {
        t.by == null -> "$times × ${n(t.each ?: 0f)} $unit"
        t.by.isEmpty() -> "$times"
        else -> "$times × ${t.by}"
    }
}
