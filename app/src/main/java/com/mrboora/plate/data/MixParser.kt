package com.mrboora.plate.data

import kotlin.math.roundToInt

/**
 * Reads a homemade mix written in plain English, offline, with simple rules:
 *
 *   "1 banana with around 30g 4 berries-blend with a regular spoon of peanut butter
 *    over with 3.25% milk around 400ml"
 *
 * → banana 1 medium (118 g) · mixed berries 30 g · peanut butter 1 tbsp (16 g) · milk 3.25% 400 ml.
 *
 * Rules:
 * - The text is split into pieces at "with", "and", "over", "plus", commas and "+".
 * - In each piece, a number with a unit is the amount. **g / kg** is weight; **ml / l / cup /
 *   glass / spoon / scoop / handful** is volume, turned into grams with that food's own density.
 *   A bare number ("1 banana", "2 dates") counts the food's natural unit (1 medium banana = 118 g).
 * - Spoons: teaspoon / small spoon 5 ml, spoon / regular spoon / tablespoon 15 ml. A plain "spoon" of
 *   ghee, oil, butter, sugar, honey or jaggery is a teaspoon ([Portions.teaspoonFood]).
 *   Scoops differ, so: protein powder scoop 30 g, other scoops 2 tbsp (30 ml); "small" × 0.75,
 *   "big / heaped" × 1.5. Every conversion is written out so it can be checked and changed.
 * - A number followed by % is a fat level ("3.25% milk"), not an amount.
 * - The rest of the piece names the food, matched to the builder's ingredients, else searched.
 */
object MixParser {

    data class Item(
        /** Builder label, e.g. "Banana" or "Milk 3.25%". */
        val label: String,
        val food: FoodItem,
        val grams: Float,
        /** For a base: the ml it was given in. */
        val ml: Float?,
        val isBase: Boolean,
        /** The reasoning, in English: "1 regular spoon = 15 ml × 1.08 g/ml = 16 g". */
        val how: String,
        /** The word it was read from ("milk"), so a correction can be remembered for it. */
        val said: String = "",
        /** True when the user's own remembered reading was used. */
        val usual: Boolean = false,
        /** The app worked out this amount (a share of the dish); the user didn't give it. */
        val reasoned: Boolean = false,
    )

    /** A dish such as a pizza: its size, and how many slices it's cut into. */
    data class Dish(val size: Mix.Size, val crust: Mix.Crust = Mix.CRUSTS.first(), val ate: Int = 1)

    data class Draft(
        val items: List<Item>,
        val unknown: List<String>,
        val dish: Dish? = null,
        /** A chai, roti meal, sandwich, eggs or rice bowl template, when the text asked for one. */
        val template: Templates.Template? = null,
        /** The template size that was typed ("Big" for "large coffee"), if any. */
        val sizeLabel: String? = null,
        /** The dish word as typed ("sabzi", "stew"), for its name. */
        val word: String? = null,
    ) {
        /** The base is the liquid there's most of; any other milk, yogurt or drink is an ingredient. */
        val base: Item? get() = items.filter { it.isBase }.maxByOrNull { it.ml ?: 0f }
        val parts: List<Item> get() = items.filter { it !== base }
    }

    // ---- Vocabulary ------------------------------------------------------------------------

    /** Phrase → builder label. Longer phrases are tried first ("oat milk" before "oat"). */
    private val ALIASES: List<Pair<String, String>> = listOf(
        "banana" to "Banana", "bananas" to "Banana",
        "mixed berries" to "Mixed berries", "berry blend" to "Mixed berries", "berries blend" to "Mixed berries",
        "berry mix" to "Mixed berries", "berries" to "Mixed berries", "berry" to "Mixed berries",
        "strawberries" to "Strawberries", "strawberry" to "Strawberries",
        "blueberries" to "Blueberries", "blueberry" to "Blueberries",
        "raspberries" to "Raspberries", "raspberry" to "Raspberries",
        "mangoes" to "Mango", "mango" to "Mango", "pineapple" to "Pineapple", "peaches" to "Peach", "peach" to "Peach",
        "apples" to "Apple", "apple" to "Apple", "kiwis" to "Kiwi", "kiwi" to "Kiwi", "papaya" to "Papaya",
        "chikoo" to "Chikoo", "chiku" to "Chikoo", "sapota" to "Chikoo", "guavas" to "Guava", "guava" to "Guava", "amrood" to "Guava",
        "buffalo milk" to "Buffalo milk", "chaach" to "Chaach", "chaas" to "Chaach",
        "avocado" to "Avocado", "dates" to "Dates", "date" to "Dates", "spinach" to "Spinach",
        "peanut butter" to "Peanut butter", "pb" to "Peanut butter",
        "chia seeds" to "Chia seeds", "chia" to "Chia seeds",
        "oat milk" to "Oat drink", "oat drink" to "Oat drink", "oat beverage" to "Oat drink",
        "soy milk" to "Soy drink", "soya milk" to "Soy drink", "soy drink" to "Soy drink",
        "almond milk" to "Almond drink", "almond drink" to "Almond drink",
        "oatmeal" to "Oats", "oats" to "Oats", "oat" to "Oats",
        "greek yogurt" to "Greek yogurt", "greek yoghurt" to "Greek yogurt",
        "yogurt" to "Yogurt", "yoghurt" to "Yogurt", "yogourt" to "Yogurt", "curd" to "Yogurt", "dahi" to "Yogurt",
        "whole milk" to "Milk 3.25%", "homo milk" to "Milk 3.25%", "milk" to "Milk",
        "water" to "Water",
        "jaggery" to "Jaggery", "gur" to "Jaggery", "shakkar" to "Jaggery", "sugar" to "Sugar", "cheeni" to "Sugar", "honey" to "Honey", "shahad" to "Honey",
        "whey protein" to "Whey protein", "whey powder" to "Whey protein", "whey" to "Whey protein", "protein powder" to "Whey protein",
        "soy protein" to "Soy protein", "soya protein" to "Soy protein", "vegan protein" to "Soy protein", "plant protein" to "Soy protein",
        "orange juice" to "Orange juice",
        "sourdough bread" to "Sourdough bread", "sourdough" to "Sourdough bread", "sour dough" to "Sourdough bread",
        // Toppings.
        "paneer" to "Paneer", "cottage cheese" to "Paneer",
        "onions" to "Onion", "onion" to "Onion",
        "green peppers" to "Green pepper", "green pepper" to "Green pepper", "bell pepper" to "Green pepper",
        "capsicum" to "Green pepper", "peppers" to "Green pepper",
        "mushrooms" to "Mushrooms", "mushroom" to "Mushrooms",
        "tomatoes" to "Tomato", "tomato" to "Tomato", "corn" to "Corn",
        "chicken" to "Chicken", "extra cheese" to "Extra cheese", "mozzarella" to "Extra cheese",
    ).sortedByDescending { it.first.length }

    /** Common slips, fixed before matching. */
    private val TYPOS = mapOf(
        "barries" to "berries", "berrys" to "berries", "beries" to "berries", "berris" to "berries",
        "bananna" to "banana", "banan" to "banana", "bannana" to "banana", "bananaa" to "banana",
        "penut" to "peanut", "peanutbutter" to "peanut butter", "pnut" to "peanut",
        "yougurt" to "yogurt", "yogart" to "yogurt", "mlk" to "milk", "millk" to "milk",
        "strawbery" to "strawberry", "bluebery" to "blueberry", "mangos" to "mangoes",
    )

    /** What the drink is called, never something in it: "shake" was searched and found Shake and Bake (Dec 29). */
    private val DRINK_WORDS = setOf("shake", "shakes", "milkshake", "milkshakes", "smoothie", "smoothies", "smoothy", "lassi", "lassis")
    /** How the drink is, or its ice: alone, "sweet" was searched and found a sweet potato (nutrition, Dec 30). */
    private val DESCRIBE = setOf("sweet", "sweetened", "meethi", "meetha", "salted", "salty", "namkeen", "thick", "thin", "chilled", "iced", "ice", "cube", "cubes", "special")
    /** Bread by itself, typed any way: the everyday loaf, never a bread stick (nutrition, Dec 31). */
    private val BREAD = Regex("""^(?:toasted )?(?:(?:(brown|white|whole ?wheat|sour ?dough) )?(?:toasts?|breads?)|(sour ?dough)(?: loaf)?)$""")
    /** "Peanut butter" isn't butter. */
    private val NUT_BUTTER = Regex("""\b(?:peanut|almond|cashew|nut|seed|sunflower|badam) butter\b""")
    private const val NUT_BUTTER_G = 16f
    private val CANE = Regex("""\b(?:sugar ?cane|cane|ganna|ganne)\b""")
    private val ALMOND = Regex("""^(?:(?:whole|raw|soaked|roasted|chopped|sliced) )*(?:almonds?|badams?)$""")
    /** Berries typed without an amount: about a cup, never one berry. */
    private val BERRIES = setOf("Strawberries", "Blueberries", "Raspberries", "Mixed berries")
    private const val BERRIES_G = 150f
    private const val LASSI_YOGURT_G = 150f
    private const val SCOOP_G = 30f

    private val NUMBER_WORDS = mapOf(
        "a" to 1f, "an" to 1f, "one" to 1f, "two" to 2f, "three" to 3f, "four" to 4f, "five" to 5f,
        "six" to 6f, "seven" to 7f, "eight" to 8f, "nine" to 9f, "ten" to 10f, "half" to 0.5f,
        "½" to 0.5f, "¼" to 0.25f, "¾" to 0.75f,
    )

    /** "on two sourdough" is a second food; "on the side", "on top" and "corn on the cob" aren't. */
    private val SPLIT = Regex("""\s*(?:,|\+|&|;|\bon\b(?! (?:the )?(?:side|top|cob)\b)|\bwith\b|\band\b|\baur\b|\bor\b|\bover\b|\bplus\b|\bthen\b|\btopped\b)\s*""")
    private const val NUM = """(\d+(?:[.,]\d+)?|½|¼|¾|half|an|a|one|two|three|four|five|six|seven|eight|nine|ten)"""
    private const val SIZE = """(?:(small|little|regular|normal|medium|big|large|heaped|heaping|level|full)\s+)?"""
    private const val UNIT =
        """(kg|kgs|g|gm|gms|grams?|ml|mls|millilit(?:re|er)s?|l|lit(?:re|er)s?|cups?|glass(?:es)?|tbsp|tablespoons?|tsp|teaspoons?|spoons?|scoops?|handfuls?)"""
    private val WITH_UNIT = Regex("""(?<![\w.])$NUM\s*$SIZE$UNIT\b""")
    private val BARE = Regex("""(?<![\w.%])$NUM\b(?!\s*%)""")
    private val FAT = Regex("""(\d+(?:[.,]\d+)?)\s*%|\b3\s25\b""")
    /** "6 inch sub", "12 inch pizza": a size. */
    private val NOT_A_COUNT = Regex("""\b\d+ ?(?:inch(?:es)?\b|")""")
    private val SLICES = Regex("""$NUM\s+slices?\b""")
    private val PIZZA = Regex("""\bpizzas?\b""")
    private val INCH = Regex("""(\d{1,2})\s*(?:"|inch(?:es)?\b|in\b)""")

    /** Pizza in the text, and its size: a size word, inches, or medium if none is given. */
    fun pizzaSize(text: String): Mix.Size? {
        val t = clean(text)
        if (!PIZZA.containsMatchIn(t)) return null
        INCH.find(t)?.groupValues?.get(1)?.toIntOrNull()?.let { inches ->
            return Mix.PIZZA_SIZES.filter { it.label != "Party" }.minBy { s ->
                kotlin.math.abs((s.words.firstNotNullOfOrNull { w -> Regex("""(\d+) inch""").find(w)?.groupValues?.get(1)?.toInt() } ?: 0) - inches)
            }
        }
        // Longest words first, so "extra large" isn't read as "large".
        val byWord = Mix.PIZZA_SIZES.flatMap { s -> s.words.map { it to s } }.sortedByDescending { it.first.length }
        return byWord.firstOrNull { (w, _) -> Regex("""\b$w\b""").containsMatchIn(t) }?.second ?: Mix.PIZZA_DEFAULT
    }

    /** Thin, thick or regular crust; regular if not said. */
    fun pizzaCrust(text: String): Mix.Crust {
        val t = clean(text)
        val byWord = Mix.CRUSTS.flatMap { c -> c.words.map { it to c } }.sortedByDescending { it.first.length }
        return byWord.firstOrNull { (w, _) -> Regex("""\b${Regex.escape(w)}\b""").containsMatchIn(t) }?.second ?: Mix.CRUSTS.first()
    }

    private val STOP = setOf(
        "topping", "toppings", "size", "slices", "slice", "topped",
        "around", "about", "approx", "approximately", "roughly", "some", "of", "the", "blend", "blended", "mix",
        "fresh", "frozen", "cold", "in", "on", "it", "my", "regular", "normal", "little", "bit", "plain", "fat",
        // Filler words: "zqxv bhindi thing" must not read "thing" as Wheat Thins crackers (2.15.29 test).
        "thing", "things", "stuff", "something", "whatever", "dish", "homemade",
    )

    /** The food words of a search, without the amount: "peanut butter two spoon" → "peanut butter". */
    fun foodWords(text: String): String {
        var t = clean(text)
        t = WITH_UNIT.replace(t, " ")
        t = BARE.replace(t, " ")
        return t.split(' ').filter { it.isNotBlank() && it !in STOP && it.toFloatOrNull() == null && it !in setOf("of", "x", "×") }
            .joinToString(" ")
    }

    /** True when a search also says how much ("two spoon", "4 eggs", "100 g"). */
    fun hasAmount(text: String): Boolean {
        val t = NOT_A_COUNT.replace(clean(text), " ")
        return WITH_UNIT.containsMatchIn(t) || Regex("""(?<![\w.%])(\d+(?:[.,]\d+)?|half|one|two|three|four|five|six|seven|eight|nine|ten)\b(?!\s*%)""").containsMatchIn(t)
    }

    /**
     * How much of [food] a search asks for, in grams (or a count for per-item foods), with the
     * reasoning: "2 spoons = 30 ml × 1.09 g/ml = 33 g", "4 × large (50 g each) = 200 g".
     */
    fun amountFor(text: String, food: FoodItem): Pair<Float, String>? {
        val t = NOT_A_COUNT.replace(clean(text), " ")
        val m = WITH_UNIT.find(t)
        if (m != null) {
            val qty = number(m.groupValues[1]) ?: return null
            val size = m.groupValues[2]
            val unit = m.groupValues[3]
            if (food.perItem) return null
            val d = Mix.mlToGrams(food, 1f)
            fun ml(v: Float, said: String) = (v * d) to "$said = ${fmt(v)} ml × ${"%.2f".format(d)} g/ml = ${fmt((v * d).roundToInt().toFloat())} g"
            val big = size in setOf("big", "large", "heaped", "heaping", "full")
            val small = size in setOf("small", "little")
            val n = fmt(qty)
            return when {
                unit.startsWith("k") -> (qty * 1000f) to "$n kg = ${fmt(qty * 1000f)} g"
                unit == "g" || unit.startsWith("gm") || unit.startsWith("gram") -> qty to "$n g"
                unit.startsWith("ml") || unit.startsWith("milli") -> ml(qty, "$n ml")
                unit == "l" || unit.startsWith("lit") -> ml(qty * 1000f, "$n L")
                unit.startsWith("cup") -> ml(qty * 250f, "$n cup (250 ml)")
                unit.startsWith("glass") -> ml(qty * 250f, "$n glass (250 ml)")
                unit == "tsp" || unit.startsWith("teaspoon") || (unit.startsWith("spoon") && (small || (!big && Portions.teaspoonFood(food)))) -> ml(qty * 5f, "$n teaspoon (5 ml)")
                unit == "tbsp" || unit.startsWith("tablespoon") || unit.startsWith("spoon") ->
                    ml(qty * 15f * (if (big) 1.5f else 1f), "$n ${if (big) "heaped " else ""}spoon${if (qty != 1f) "s" else ""} (tablespoon, 15 ml)")
                unit.startsWith("scoop") -> ml(qty * 30f * (if (big) 1.5f else if (small) .75f else 1f), "$n scoop (≈ 2 tbsp; scoops vary)")
                unit.startsWith("handful") -> Portions.handful(food)?.let { g -> (qty * g) to "$n handful${if (qty > 1f) "s" else ""} (${fmt(g)} g each) = ${fmt(qty * g)} g" }
                    ?: ml(qty * 125f, "$n handful (≈ ½ cup)")
                else -> null
            }
        }
        val b = Regex("""(?<![\w.%])(\d+(?:[.,]\d+)?|½|¼|¾|half|one|two|three|four|five|six|seven|eight|nine|ten)\b(?!\s*%)""").find(t) ?: return null
        val count = number(b.groupValues[1]) ?: return null
        if (food.perItem) return count to "${fmt(count)} ×"
        if (Portions.isSpirit(food)) {
            val peg = Regex("""\bpegs?\b""").containsMatchIn(t)
            val g = count * Portions.shot(food) * if (peg) 30f / 45f else 1f
            return g to "${fmt(count)} × ${if (peg) "peg (30 ml)" else "shot (45 ml)"} = ${fmt(g.roundToInt().toFloat())} g"
        }
        if (food.servingG <= 0f) return null
        val unit = Portions.countUnit(food) ?: food.servingLabel.removePrefix("1 ").ifBlank { "serving" }
        val g = count * food.servingG
        return g to "${fmt(count)} × $unit (${fmt(food.servingG.roundToInt().toFloat())} g each) = ${fmt(g.roundToInt().toFloat())} g"
    }

    /** True when the text reads like something made from ingredients, not one food's name. */
    fun looksLikeMix(text: String): Boolean {
        val t = clean(text)
        // "aloo and gajar", "rice with chicken and aloo": a home dish, with no amounts typed.
        if (namesDish(t) && t.split(SPLIT).count { it.isNotBlank() } >= 2) return true
        if (t.split(' ').size < 4) return false
        val pieces = t.split(SPLIT).filter { it.isNotBlank() }
        if (PIZZA.containsMatchIn(t)) return pieces.size >= 2
        return pieces.size >= 2 && (WITH_UNIT.containsMatchIn(t) || BARE.containsMatchIn(t))
    }

    /**
     * One cup: the tadka (onion + tomato, a tenth) and oil go in first, unless named with an
     * amount; the vegetables named without one share what's left (100 · 50/50 · 40/30/30, paneer
     * about 30%). Nothing named but the dish word: potato, the everyday one.
     */
    private fun reasonVeg(items: MutableList<Item>, guessed: List<Item>, labels: Map<String, String>, foods: Map<String, FoodItem>, tpl: Templates.Template) {
        fun food(l: String) = labels[l]?.let { foods[it] }
        fun isGuess(i: Item) = guessed.any { it === i }
        if (items.none { it.label !in HomeDish.BASE }) food("Potato")?.let { items.add(0, Item("Potato", it, 0f, null, false, "")) }
        // Meat, fish or egg curries cook in more gravy: a bigger onion-tomato base.
        val gravy = items.any { tpl.leads[it.label]?.gravy == true }
        val baseEach = HomeDish.base(items.map { it.label }, tpl.leads).getValue("Onion")
        for (l in listOf("Onion", "Tomato")) {
            val i = items.indexOfFirst { it.label == l }
            val how = "the ${if (gravy) "gravy" else "base"}, ${if (gravy) "a quarter" else "a tenth"} of the cup shared with ${if (l == "Onion") "tomato" else "onion"} ≈ ${fmt(baseEach)} g"
            if (i < 0) food(l)?.let { items += Item(l, it, baseEach, null, false, how) }
            else if (isGuess(items[i])) items[i] = items[i].copy(grams = baseEach, how = how)
        }
        val fat = items.indexOfFirst { it.label == "Oil" || it.label == "Ghee" }
        val oilHow = "2 tsp a cup (1 tsp ≈ 4.5 g) = ${fmt(HomeDish.OIL_G)} g; change it if you used more or less"
        if (fat < 0) food("Oil")?.let { items += Item("Oil", it, HomeDish.OIL_G, null, false, oilHow) }
        else if (isGuess(items[fat])) items[fat] = items[fat].copy(grams = HomeDish.OIL_G, how = oilHow)
        // What's left of the cup goes to the main ingredients named without an amount.
        val open = items.filter { it.label !in HomeDish.BASE && (isGuess(it) || it.grams == 0f) }
        val fixed = items.filter { it !in open }.sumOf { it.grams.toDouble() }.toFloat()
        val room = (HomeDish.CUP_G - fixed).coerceAtLeast(HomeDish.CUP_G * 0.3f)
        val split = HomeDish.split(open.map { it.label }, room, tpl.leads)
        for (o in open) {
            val g = split[o.label] ?: continue
            val idx = items.indexOf(o)
            items[idx] = o.copy(grams = g, reasoned = true, how = "${(g / room * 100).roundToInt()}% of the ${fmt(room.roundToInt().toFloat())} g left in a cup ≈ ${fmt(g.roundToInt().toFloat())} g")
        }
    }

    /**
     * What a lassi or a fruit shake is made with when nothing to pour was typed (nutrition, Dec 29): 150 g of
     * yogurt and the rest of the glass water, or a glass of the person's milk. A smoothie may have neither.
     */
    private fun pour(items: MutableList<Item>, text: String, lassi: Boolean, labels: Map<String, String>, foods: Map<String, FoodItem>, usual: Map<String, String>) {
        fun food(label: String) = labels[label]?.let { foods[it] }
        if (lassi) {
            val typed = items.filter { it.isBase }
            if (typed.isEmpty()) food("Yogurt")?.let { y ->
                items += Item("Yogurt", y, LASSI_YOGURT_G, LASSI_YOGURT_G / Mix.mlToGrams(y, 1f), true, "a usual lassi has ${fmt(LASSI_YOGURT_G)} g; change it if yours had more")
            }
            val yogurt = items.singleOrNull { it.isBase }?.takeIf { it.label == "Yogurt" || it.label == "Greek yogurt" } ?: return
            if (typed.isNotEmpty() && !yogurt.how.contains("a usual lassi")) return
            food("Water")?.let { items += Item("Water", it, 100f, 100f, true, "the rest of the glass") }
            return
        }
        if (!Regex("""\b(?:milk)?shakes?\b""").containsMatchIn(text) || Regex("""\bsmooth(?:ies?|y)\b""").containsMatchIn(text)) return
        val fruits = Mix.ALL_FRUITS.map { it.first }
        if (items.none { it.label in fruits || it.food.name.endsWith(", raw") } || items.any { it.isBase || Portions.isDrink(it.food) }) return
        val mine = usual["milk"]?.takeIf { food(it) != null }
        val label = mine ?: "Milk 2%"
        food(label)?.let { m -> items += Item(label, m, Mix.mlToGrams(m, 250f), 250f, true, "no milk typed, so 1 glass = 250 ml", "milk", mine != null) }
    }

    /** Words that make it a shake or a breakfast, not a cooked dish. Spinach goes in both, so it doesn't count. */
    private val NOT_A_DISH: Set<String> by lazy {
        (Mix.ALL_FRUITS + Mix.ALL_BASES + Mix.EXTRAS).map { it.first }.toSet() - "Spinach" - "Yogurt"
    }

    /**
     * True when the text names two or more things that are cooked together ("rice with chicken and
     * aloo"), even without "sabji" or "stew": it's a home-cooked dish, never a shake (2.16.9 test).
     */
    fun namesDish(text: String): Boolean {
        val t = clean(text)
        if (Mix.isShake(t) || PIZZA.containsMatchIn(t)) return false
        fun has(word: String) = Regex("""\b${Regex.escape(word)}\b""").containsMatchIn(t)
        if (ALIASES.any { (a, l) -> (l in NOT_A_DISH || l == "Milk") && has(a) }) return false
        // Longest names first, each taken out once read: "green beans" isn't also "beans".
        var rest = t
        val found = mutableSetOf<String>()
        for ((a, l) in Templates.MEAL.aliases.sortedByDescending { it.first.length }) {
            val word = Regex("""\b${Regex.escape(a)}\b""")
            if (word.containsMatchIn(rest)) { if (l !in HomeDish.BASE) found += l; rest = word.replace(rest, "|") }
        }
        return found.size >= 2
    }

    /** Words on a menu that aren't a food: "Garden side" was read as cress and emu (Dec 28). */
    private val MENU_WORDS = setOf(
        "garden", "side", "sides", "house", "special", "combo", "regular", "classic", "fresh", "style", "meal", "plate",
        "platter", "kids", "family", "deluxe", "value", "small", "medium", "large", "original", "signature", "famous",
    )

    /**
     * A food found by searching counts only if it really has the word: a one-letter-off guess
     * read "aloo" as "also" and added an English muffin (2.16.9 test).
     */
    private fun really(food: FoodItem, name: String): Boolean {
        if (Spelling.words(name).all { it in MENU_WORDS }) return false
        val hay = food.name.lowercase()
        return Spelling.words(name).all { w -> (if (w.length >= 5) Spelling.containsTerm(hay, w.removeSuffix("s")) else Spelling.startsWord(hay, w.removeSuffix("s"))) || (w.length >= 6 && Spelling.words(hay).any { Spelling.close(w, it) }) }
    }

    /**
     * Foods typed side by side ("peanut butter on two sourdough with one banana and 500 ml milk"), not one thing
     * made of them: no dish, pizza or shake was named. They're added one by one (design, Jan 2).
     */
    fun separateFoods(text: String, d: Draft): Boolean =
        d.template == null && d.dish == null && !Mix.isShake(text) && d.items.size + d.unknown.size >= 2

    /** ... and some of them could still be blended: something to pour, and no bread. */
    fun couldBlend(d: Draft): Boolean = d.items.any { it.isBase } && d.items.none { "bread" in it.label.lowercase() }

    /** No amount was typed for it. */
    fun guessed(i: Item): Boolean = i.how.removePrefix("your usual · ").startsWith("no amount given")

    /** True for a word the shake and pizza builders use: a fruit, milk, a topping. */
    fun isIngredient(text: String): Boolean {
        val name = foodWords(text)
        return ALIASES.any { (a, _) -> Regex("""\b$a\b""").containsMatchIn(name) }
    }

    /** True when [text] is exactly a food this reader has a name for ("banana", not "banana chips"). */
    fun knows(text: String): Boolean = foodWords(text).let { name -> name == "protein" || ALIASES.any { it.first == name } }

    /** What was left out on purpose ("chai without sugar", "no milk", "bina cheeni ki chai"), and the text without those words. */
    private fun leftOut(text: String, aliases: List<Pair<String, String>>): Pair<Set<String>, String> {
        val names = (aliases + LEFT_OUT).sortedByDescending { it.first.length }
        val any = names.joinToString("|") { Regex.escape(it.first) }
        val re = Regex("""\b(?:without|no|bina)\s+(?:any\s+|added\s+)?((?:$any)(?:\s+(?:or|and|aur)\s+(?:$any))*)\b(?:\s+(?:ki|ke|ka)\b)?|\b($any)\s+(?:free|nahin?|nhi)\b""")
        val out = HashSet<String>()
        val rest = re.replace(clean(text)) { m ->
            (m.groupValues[1] + m.groupValues[2]).split(Regex("""\s+(?:or|and|aur)\s+""")).forEach { w -> names.firstOrNull { it.first == w }?.let { out += it.second } }
            " "
        }
        return out to rest.replace(Regex("""\s+"""), " ").trim()
    }

    /** "Chai without sugar", "no sugar coffee". */
    fun unsweetened(text: String): Boolean = "Sugar" in leftOut(text, Templates.CHAI.aliases).first
    private val LEFT_OUT = listOf("milk" to "Milk", "doodh" to "Milk", "dudh" to "Milk", "dairy" to "Milk", "sugar" to "Sugar", "cheeni" to "Sugar", "chini" to "Sugar", "shakkar" to "Sugar", "oil" to "Oil")

    /** True when [text] is, or names, the pizza or shake itself. */
    fun namesPizzaOrShake(text: String): Boolean = Mix.isShake(text) || PIZZA.containsMatchIn(clean(text))

    private fun clean(text: String): String {
        var t = text.lowercase().replace('-', ' ').replace(Regex("""\s+"""), " ").trim()
        TYPOS.forEach { (k, v) -> t = t.replace(Regex("""\b$k\b"""), v) }
        // "30g" → "30 g"
        return t.replace(Regex("""(\d)([a-z])""")) { "${it.groupValues[1]} ${it.groupValues[2]}" }.replace(Regex("""(?<= )w/? (?=\p{L})"""), "with ")
    }

    private fun number(s: String): Float? = NUMBER_WORDS[s] ?: s.replace(',', '.').toFloatOrNull()

    private fun fmt(v: Float) = if (v == v.roundToInt().toFloat()) "${v.roundToInt()}" else "%.1f".format(v)

    /**
     * Reads [text]. [foods] maps builder ingredient keys (as in [Mix]) to foods; [search] looks up
     * anything else in Health Canada's file.
     */
    fun parse(
        typed: String,
        foods: Map<String, FoodItem>,
        search: (String) -> FoodItem?,
        /** The user's own readings (UserAliases): word → ingredient. */
        usual: Map<String, String> = emptyMap(),
    ): Draft {
        // "٢ roti" or "२ roti" (a Hindi or Arabic keyboard's digits) reads as "2 roti".
        val whole = Numbers.ascii(typed)
        val pizza = pizzaSize(whole)
        // A template (chai, roti meal, sandwich, eggs, rice bowl) brings its own words and amounts.
        val tpl = if (pizza == null && !Mix.isShake(whole)) Templates.forText(whole) ?: Templates.MEAL.takeIf { namesDish(whole) } else null
        // "Chai without sugar" is a usual chai, less its sugar.
        val (without, text) = if (tpl == null) emptySet<String>() to whole else leftOut(whole, tpl.aliases)
        val labels = (Mix.ALL_FRUITS + Mix.EXTRAS + Mix.ALL_BASES + Mix.TOPPINGS + Mix.TYPED).toMap() + (tpl?.chips?.toMap() ?: emptyMap())
        val tplAliases = tpl?.aliases.orEmpty().sortedByDescending { it.first.length }
        val crust = pizzaCrust(text)
        val eaten = SLICES.find(clean(text))?.let { number(it.groupValues[1]) }?.toInt()?.takeIf { pizza != null && it in 1..16 }
        val toppingLabels = Mix.TOPPINGS.map { it.first }.toSet()
        val baseLabels = Mix.ALL_BASES.map { it.first }.toSet()
        val items = mutableListOf<Item>()
        val guessed = mutableListOf<Item>()
        val drink = tpl == null && pizza == null
        val low = clean(text)
        val lassi = drink && Regex("""\blassis?\b""").containsMatchIn(low)
        // "2 glasses mango lassi": that many of the drink, not of the mango.
        var glasses = 1f
        var cups = 1f
        val unknown = mutableListOf<String>()

        // "aloo gajar ki sabji", "carrot potato stew": the vegetables are separate items; the dish word is just the dish.
        val source = if (tpl?.nameFromParts == true) HomeDish.separate(clean(text), tpl.aliases.map { it.first } + tpl.triggers) else clean(text)
        for (raw in source.split(SPLIT)) {
            var piece = raw.trim()
            // "without sugar", "no ice": nothing to add.
            if (drink) piece = piece.replace(Regex("""\b(?:no|without)\b.*$|\bsugar ?free\b"""), "").trim()
            if (piece.isBlank()) continue

            // Fat level: "3.25% milk", "2% milk", "3 25 milk".
            val fat = FAT.find(piece)?.let { m -> if (m.value.startsWith("3 25")) 3.25f else number(m.groupValues[1]) }
            piece = FAT.replace(piece, " ")

            // Amount: a number with a unit wins; else a bare count.
            val unitMatch = WITH_UNIT.find(piece)
            var qty = unitMatch?.groupValues?.get(1)?.let(::number)
            val size = unitMatch?.groupValues?.get(2).orEmpty()
            var unit = unitMatch?.groupValues?.get(3).orEmpty()
            if (drink && qty != null && (unit.startsWith("glass") || unit.startsWith("cup")) && piece.split(' ').any { it in DRINK_WORDS }) {
                glasses = qty
                qty = null; unit = ""
            }
            if (unitMatch != null) piece = piece.removeRange(unitMatch.range)
            var count: Float? = null
            if (unitMatch == null) {
                BARE.find(piece)?.let { m -> count = number(m.groupValues[1]); piece = piece.removeRange(m.range) }
            }

            // The pizza itself: its whole weight from its size.
            if (pizza != null && PIZZA.containsMatchIn(piece)) {
                val food = foods[crust.food] ?: foods[Mix.PIZZA]
                if (food == null) { unknown += raw.trim(); continue }
                // "2 slices of pizza" are two slices of one pizza.
                val n = if (eaten != null) 1f else (count ?: qty)?.takeIf { it in 1f..10f } ?: 1f
                val grams = pizza.grams * crust.weight
                items += Item(
                    "Pizza", food, grams * n, null, false,
                    "${pizza.label.lowercase()} ${crust.label.lowercase()} crust, ${pizza.note}" +
                        (if (crust.weight != 1f) " × ${"%.2f".format(crust.weight)} thin" else "") +
                        " = ${fmt(grams.roundToInt().toFloat())} g, crust, sauce and cheese together" +
                        if (n != 1f) " × ${fmt(n)} pizzas" else "",
                )
                continue
            }

            val words = piece.split(' ').filter { it.isNotBlank() && it !in STOP && it.toFloatOrNull() == null && !(drink && it in DRINK_WORDS) }
            val name = words.joinToString(" ").let { if (drink && it == "protein") "whey protein" else if (drink && it == "juice") "" else it }
            if (name.isBlank() || (drink && words.all { it in DESCRIBE })) continue
            // "1 slice toast", "3 toast", "2 slices of white bread": that many slices. "Toast" alone is the dish's own word.
            val bread = if (pizza != null || Mix.isShake(text)) null else BREAD.find(name)?.takeIf { count != null || !(tpl === Templates.SANDWICH && name.startsWith("toast")) }
            if (bread != null && qty == null && tplAliases.none { (a, l) -> a == name && l !in Templates.SANDWICH.main }) {
                val white = bread.groupValues[1] == "white"
                val sour = bread.groupValues[1].startsWith("sour") || bread.groupValues[2].isNotEmpty()
                val food = if (sour) foods[Mix.SOURDOUGH]?.let(Mix::sourdough) else foods[if (white) "Bread, white" else "Bread, whole wheat"]
                if (food != null) {
                    val n = (count ?: 2f)
                    items += Item(
                        if (sour) "Sourdough bread" else if (white) "White bread" else "Brown bread", food, n * food.servingG, null, false,
                        if (count != null) "${fmt(n)} × slice (${fmt(food.servingG)} g each) = ${fmt(n * food.servingG)} g" else "no amount given, so 2 slices = ${fmt(n * food.servingG)} g", "bread",
                    )
                    continue
                }
            }
            // Just the dish's own word ("sabji", "chai" when it isn't an ingredient): nothing to add.
            if (tpl != null && (tpl.triggers.any { name == it || name == it + "s" } || words.all { w -> tpl.triggers.any { w == it || w == it + "s" } }) &&
                // "3 egg omelette": three eggs, one omelette.
                !(tpl === Templates.EGGS && count != null && words.first() == "egg") &&
                tplAliases.none { (a, _) -> a == name }) continue

            // Which food.
            val nut = NUT_BUTTER.find(name)?.value
            val matched = tplAliases.firstOrNull { (alias, l) -> !(nut != null && l == "Butter") && Regex("""\b${Regex.escape(alias)}\b""").containsMatchIn(name) }
                ?: ALIASES.firstOrNull { (alias, _) -> Regex("""\b$alias\b""").containsMatchIn(name) }
            // "2 chai": two cups of the usual one, milk and sugar too.
            if (tpl?.hasBase == true && count != null && count!! in 2f..10f && matched?.second in tpl.main && "glass" !in piece) { cups = count!!; count = null }
            var label = when {
                // Egg whites are their own food, not whole eggs.
                tpl === Templates.EGGS && Regex("""\bwhites?\b""").containsMatchIn(name) -> null
                // Whatever its flavour, a scoop of protein is protein powder.
                matched?.second == "Soy protein" -> "Soy protein"
                Regex("""\bprotein\b""").containsMatchIn(name) && (unit.startsWith("scoop") || (drink && name.endsWith("protein"))) -> "Whey protein"
                matched?.second == "Sugar" && CANE.containsMatchIn(name) -> null
                matched == null && ALMOND.matches(name) -> "Almonds"
                else -> matched?.second
            }
            val said = matched?.first ?: name
            // Milk in an omelette is a splash, not a glass beside it, unless a glass was typed.
            val splash = label == "Milk" && tpl != null && !tpl.hasBase && "Milk" in tpl.usual && count == null &&
                !(qty != null && (unit.startsWith("cup") || unit.startsWith("glass") || unit.startsWith("m") || unit.startsWith("l")))
            if (label == "Milk") label = when {
                splash && fat == null -> "Milk"
                fat == null -> "Milk 2%"
                fat >= 3f -> "Milk 3.25%"
                else -> "Milk 2%"
            }
            // The user's usual wins, unless they typed something more specific ("2% milk").
            val mine = usual[said] ?: usual[name]
            val isUsual = mine != null && labels[mine] != null && !(label?.startsWith("Milk") == true && fat != null)
            if (isUsual) label = mine
            // "roti with aloo": a plain Indian name any builder should know, before searching for it.
            val known = if (label == null) Templates.MEAL.aliases.firstOrNull { it.first == name }?.second else null
            val knownFood = known?.let { k -> Templates.MEAL.chips.firstOrNull { it.first == k } }?.let { foods[it.second] }
            if (knownFood != null) label = known
            val food = knownFood ?: label?.let { labels[it] }?.let { foods[it] } ?: search(name)?.takeIf { really(it, Spelling.listedAs(name) ?: name) && !CANE.containsMatchIn(name) }?.also { label = nut?.replaceFirstChar { c -> c.uppercase() } ?: it.name.substringBefore(',').trim() }
            if (food == null || label == null) {
                unknown += raw.trim()
                continue
            }
            val isBase = label in baseLabels && !splash
            val powder = label == "Whey protein" || label == "Soy protein"
            val juice = drink && !isBase && Portions.isDrink(food) && !Portions.isSpirit(food)

            // Amount → grams, with the reasoning written out.
            val density = if (label == "Water") 1f else Mix.mlToGrams(food, 1f)
            fun fromMl(ml: Float, said: String): Pair<Float, String> {
                val gr = ml * density
                return gr to (if (said.isEmpty()) "" else "$said = ") + "${fmt(ml)} ml × ${"%.2f".format(density)} g/ml = ${Mix.shownAmount(label!!, gr)}"
            }
            val sizeFactor = when (size) {
                "small", "little" -> 0.75f
                "big", "large", "heaped", "heaping", "full" -> 1.5f
                else -> 1f
            }
            val (grams, how) = when {
                qty != null && unit.startsWith("k") -> (qty * 1000f) to "${fmt(qty)} kg = ${fmt(qty * 1000f)} g"
                qty != null && (unit == "g" || unit.startsWith("gm") || unit.startsWith("gram")) -> qty to "${fmt(qty)} g, weighed"
                qty != null && (unit.startsWith("ml") || unit.startsWith("milli")) -> fromMl(qty, "")
                qty != null && (unit == "l" || unit.startsWith("lit")) -> fromMl(qty * 1000f, "${fmt(qty)} L")
                qty != null && unit.startsWith("cup") -> fromMl(qty * 250f, "${fmt(qty)} cup (250 ml each)")
                qty != null && unit.startsWith("glass") -> fromMl(qty * 250f, "${fmt(qty)} glass (250 ml each)")
                qty != null && (unit == "tsp" || unit.startsWith("teaspoon") ||
                    (unit.startsWith("spoon") && (size in setOf("small", "little") || ((tpl?.spoonIsTeaspoon == true || Portions.teaspoonFood(food)) && size !in setOf("big", "large", "heaped", "heaping", "full"))))) ->
                    fromMl(qty * 5f, "${fmt(qty)} teaspoon (5 ml)")
                qty != null && (unit == "tbsp" || unit.startsWith("tablespoon") || unit.startsWith("spoon")) ->
                    fromMl(qty * 15f * (if (size in setOf("big", "large", "heaped", "heaping", "full")) 1.5f else 1f),
                        "${fmt(qty)} ${size.ifEmpty { "regular" }} spoon (tablespoon, 15 ml${if (sizeFactor > 1f) " × 1.5 heaped" else ""})")
                qty != null && unit.startsWith("scoop") && (powder || Regex("""protein|whey""").containsMatchIn(name)) ->
                    (qty * 30f * sizeFactor) to "${fmt(qty)} ${size.ifEmpty { "regular" }} scoop of protein ≈ ${fmt(qty * 30f * sizeFactor)} g (most scoops are 30 g; check yours)"
                qty != null && unit.startsWith("scoop") ->
                    fromMl(qty * 30f * sizeFactor, "${fmt(qty)} ${size.ifEmpty { "regular" }} scoop (≈ 2 tbsp${if (sizeFactor != 1f) " × ${fmt(sizeFactor)}" else ""}; scoops vary)")
                qty != null && unit.startsWith("handful") && Portions.handful(food) != null -> Portions.handful(food)!!.let { g ->
                    (qty * g) to "${fmt(qty)} handful${if (qty > 1f) "s" else ""} (${fmt(g)} g each) = ${fmt(qty * g)} g"
                }
                qty != null && unit.startsWith("handful") -> fromMl(qty * 125f, "${fmt(qty)} handful (cupped hand ≈ ½ cup)")
                label == "Almonds" && count != null && tpl?.quick?.containsKey("Almonds") != true -> (count!! * food.servingG) to "${fmt(count!!)} × almond (1.2 g each) = ${fmt(count!! * food.servingG)} g"
                label == "Almonds" && qty == null && tpl?.usual?.containsKey("Almonds") != true -> (Portions.handful(food) ?: 28f).let { it to "no amount given, so 1 handful = ${fmt(it)} g" }
                count != null && powder -> (count!! * SCOOP_G) to "${fmt(count!!)} × scoop (${fmt(SCOOP_G)} g each; check yours) = ${fmt(count!! * SCOOP_G)} g"
                nut != null && tpl != null && qty == null -> ((count ?: 1f) * NUT_BUTTER_G) to (if (count != null) "${fmt(count!!)} × " else "no amount given, so ") + "1 tablespoon = ${fmt((count ?: 1f) * NUT_BUTTER_G)} g"
                powder -> SCOOP_G to "no amount given, so 1 scoop = ${fmt(SCOOP_G)} g (check yours)"
                count != null && (isBase || juice) -> fromMl(count!! * 250f, "${fmt(count!!)} glass (250 ml each)")
                count != null -> {
                    val each = Mix.quickAmounts(food).first()
                    val unitName = each.first.removePrefix("1 ").removePrefix("30 g").ifBlank { "serving" }
                    (count!! * each.second) to "${fmt(count!!)} × $unitName (${fmt(each.second.roundToInt().toFloat())} g each) = ${fmt((count!! * each.second).roundToInt().toFloat())} g"
                }
                isBase && tpl?.hasBase == true -> fromMl(tpl.baseMl.toFloat(), "no amount given: a usual ${tpl.unit} has ${tpl.baseMl} ml")
                lassi && (label == "Yogurt" || label == "Greek yogurt") -> LASSI_YOGURT_G to "no amount given: a usual lassi has ${fmt(LASSI_YOGURT_G)} g"
                drink && label in BERRIES -> BERRIES_G to "no amount given, so about 1 cup = ${fmt(BERRIES_G)} g"
                isBase || juice -> fromMl(250f, "no amount given, so 1 glass")
                tpl != null && tpl.usual[if (splash) "Milk" else label] != null -> {
                    val gr = tpl.usual.getValue(if (splash) "Milk" else label!!)
                    val said1 = tpl.quick[label]?.getOrNull(1)?.takeIf { tpl === Templates.MEAL }?.first
                    gr to if (said1 != null) "no amount given, so $said1 ≈ ${fmt(gr)} g" else "no amount given: a usual amount in a ${tpl.unit} ≈ ${Mix.shownAmount(label!!, gr)} (change it if yours had more)"
                }
                pizza != null -> {
                    val gr = Mix.toppingGrams(if (label in toppingLabels) label!! else "", pizza)
                    gr to "no amount given: a usual topping on a ${pizza.label.lowercase()} pizza ≈ ${fmt(gr)} g (change it if yours had more)"
                }
                else -> {
                    val each = Mix.quickAmounts(food).first()
                    each.second to "no amount given, so ${each.first} = ${fmt(each.second.roundToInt().toFloat())} g"
                }
            }
            val ml = if (isBase) grams / density else null
            items += Item(label!!, food, grams, ml, isBase, if (isUsual) "your usual · $how" else how, said, isUsual)
                .also { if (how.startsWith("no amount given")) guessed += it }
        }
        // "omelette with 3 eggs": the dish word and "3 eggs" both mean eggs; keep the one with the amount.
        items.removeAll { a -> guessed.any { it === a } && items.any { b -> b !== a && b.label == a.label && guessed.none { it === b } } }
        // A cooked home meal: a usual 2 tsp of oil, listed like the rest so it can be taken off.
        if (tpl === Templates.MEAL && items.none { it.label == "Oil" || it.label == "Ghee" } && items.any { it.label !in Templates.NO_OIL }) {
            labels["Oil"]?.let { foods[it] }?.let { items += Item("Oil", it, HomeDish.OIL_G, null, false, "a usual 2 tsp for cooking = ${fmt(HomeDish.OIL_G)} g; change it if you used more or less") }
        }
        if (drink && items.isNotEmpty()) {
            val typedAmounts = items.filter { i -> guessed.none { it === i } }
            pour(items, low, lassi, labels, foods, usual)
            if (glasses > 0f && glasses != 1f) items.replaceAll { i ->
                if (typedAmounts.any { it === i }) i else i.copy(grams = i.grams * glasses, ml = i.ml?.times(glasses), how = "${i.how} × ${fmt(glasses)} glasses")
            }
        }
        // A vegetable dish: the app reasons the amounts for one cup, like a home cook would.
        if (tpl?.reasoned == true) reasonVeg(items, guessed, labels, foods, tpl)
        // A bare "chai" or "omelette": start from the template's usual recipe.
        if (tpl != null) {
            // Nothing but a base named: the whole usual recipe. Otherwise only the main thing if it's
            // missing (an "egg sandwich" still has bread), so nothing else is added that wasn't asked for.
            // Just the word ("omelette", "2 chai") counts as bare too.
            val onlyWord = tpl.triggers.any { Regex("""^(\S+\s+)?${Regex.escape(it)}s?$""").matches(clean(text)) }
            // So does "1 slice toast": bread and its butter.
            val bare = items.all { it.isBase } || onlyWord || (tpl === Templates.SANDWICH && items.all { it.said == "bread" } && Regex("""\btoasts?$""").containsMatchIn(clean(text)))
            tpl.starts.forEachIndexed { i, (lbl, gr) ->
                if (items.any { it.label == lbl }) return@forEachIndexed
                // "Coffee" is already the main thing: don't add tea to it.
                if (lbl in tpl.main && items.any { it.label in tpl.main }) return@forEachIndexed
                val needed = bare || (i == 0 && items.none { it.label in tpl.main })
                val food = labels[lbl]?.let { foods[it] } ?: return@forEachIndexed
                if (needed) items.add(if (bare) items.size else 0, Item(lbl, food, gr, null, false, "${Mix.shownAmount(lbl, gr)}, a usual ${tpl.unit}"))
            }
            if (tpl.hasBase && items.none { it.isBase }) {
                val key = labels[tpl.baseLabel]
                val baseFood = key?.let { foods[it] }
                if (baseFood != null) {
                    val gr = Mix.mlToGrams(baseFood, tpl.baseMl.toFloat())
                    items += Item(tpl.baseLabel, baseFood, gr, tpl.baseMl.toFloat(), true, "${tpl.baseMl} ml, a usual ${tpl.unit}")
                }
            }
        }
        // A cup size ("large coffee", "small chai") scales the whole cup, milk included.
        val sizeLabel = tpl?.let { t ->
            t.sizeWords.entries.sortedByDescending { it.key.length }
                .firstOrNull { (w, _) -> Regex("""\b${Regex.escape(w)}\b""").containsMatchIn(clean(text)) }?.value
        }
        val factor = tpl?.sizes?.firstOrNull { it.first == sizeLabel }?.second ?: 1f
        // Only the cup itself (tea or coffee, and the milk) grows, and only where no amount was typed:
        // "2 spoons sugar" stays 2 spoons in a big cup.
        fun typed(it: Item) = !(it.how.startsWith("no amount given") || it.how.contains("a usual"))
        var sized = if (factor == 1f) items else items.map {
            if (typed(it) || !(it.isBase || it.label in tpl!!.main)) it
            else it.copy(grams = it.grams * factor, ml = it.ml?.times(factor), how = it.how + " × ${fmt(factor)} for a ${sizeLabel!!.lowercase()} ${tpl.unit}")
        }
        // Sugar and cream follow the cup, like at Tim Hortons: 1, 2 or 3 for small, regular, big.
        if (tpl != null && tpl.perSize.isNotEmpty()) {
            val sz = sizeLabel ?: "Regular"
            sized = sized.map {
                val g = tpl.perSize[it.label]?.get(sz)
                if (g == null || typed(it)) it
                else it.copy(grams = g, how = "a usual ${sz.lowercase()} ${tpl.unit} takes ${tpl.quick[it.label]?.firstOrNull { q -> q.second == g }?.first ?: "${fmt(g)} g"}")
            }
            // Tim Hortons words: "double double" = 2 cream + 2 sugar, "triple triple", "black".
            val t = clean(text)
            val dd = Regex("""\b(double|triple|quad)[\s-]+(double|triple|quad)\b""").find(t)
            val n = mapOf("double" to 2, "triple" to 3, "quad" to 4)
            if (dd != null) {
                val creams = n.getValue(dd.groupValues[1])
                val sugars = n.getValue(dd.groupValues[2])
                val creamFood = labels["Cream"]?.let { foods[it] }
                val sugarFood = labels["Sugar"]?.let { foods[it] }
                // One "cream" or "sugar" is sized to the cup: a regular cup's unit is 1 creamer / 1 tsp.
                val unit = tpl.sizes.firstOrNull { it.first == sz }?.second ?: 1f
                sized = sized.filter { it.label != "Cream" && it.label != "Sugar" && !it.isBase }
                if (creamFood != null) sized = sized + Item("Cream", creamFood, creams * 11f * unit, null, false, "${dd.value}: $creams creams (1 creamer each) × ${fmt(unit)} for a ${sz.lowercase()} cup")
                if (sugarFood != null) sized = sized + Item("Sugar", sugarFood, sugars * 4.2f * unit, null, false, "${dd.value}: $sugars sugars (1 tsp each) × ${fmt(unit)} for a ${sz.lowercase()} cup")
            }
            if (Regex("""\bblack\b""").containsMatchIn(t)) {
                sized = sized.filter { !it.isBase && (it.label != "Sugar" || typed(it)) }
            }
        }
        if (cups != 1f) sized = sized.map { if (typed(it)) it else it.copy(grams = it.grams * cups, ml = it.ml?.times(cups), how = it.how + " × ${fmt(cups)} cups") }
        if (without.isNotEmpty()) sized = sized.filter { it.label !in without && !("Milk" in without && it.label.startsWith("Milk")) }
        return Draft(sized, unknown, pizza?.let { Dish(it, crust, eaten ?: 1) }, tpl, sizeLabel, tpl?.let { Templates.wordIn(text, it) })
    }
}
