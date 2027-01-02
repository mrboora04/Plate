package com.mrboora.plate.data

import kotlin.math.roundToInt

/**
 * Turns household measures (spoons, cups, glasses) and the hand guide (fist, palm, cupped hand,
 * thumb) into grams for a particular food.
 *
 * Volume needs the food's density. Health Canada lists about 2,500 foods by millilitres
 * ("250 ml", "125 ml chopped"), so for those the density is exact: serving grams ÷ serving ml.
 * Everything else uses a typical density for its kind of food and is shown as an estimate.
 * Cups are Canada's metric cup, 250 ml.
 */
object Portions {

    data class Portion(
        /** Short name, e.g. "1 tbsp" or "Fist". */
        val name: String,
        /** What it stands for, e.g. "1 cup", shown under hand measures; blank otherwise. */
        val means: String,
        val grams: Float,
        /** False when the grams come from a typical density, not this food's own listing. */
        val exact: Boolean,
        /** "g", or "ml" for drinks (drinks are measured in ml; [gramsPerMl] turns that into weight for calories). */
        val unit: String = "g",
    )

    private val mlRegex = Regex("""(\d+(?:\.\d+)?)\s*ml\b""", RegexOption.IGNORE_CASE)
    private val prepWords = listOf("chopped", "diced", "slice", "cube", "piece", "shredded", "halves", "grated", "mashed", "sections")

    /** Grams per millilitre, and whether it came from the food's own listing. */
    fun density(food: FoodItem): Pair<Float, Boolean> {
        if (!food.perItem && food.servingG > 0f) {
            mlRegex.find(food.servingLabel)?.groupValues?.get(1)?.toFloatOrNull()?.takeIf { it > 0f }?.let { ml ->
                val d = food.servingG / ml
                if (d in 0.03f..2.5f) return d to true
            }
            // Fluid ounces: "1 oz whiskey", "2.5oz cocktail" (29.6 ml each).
            Regex("""(\d+(?:\.\d+)?)\s*(?:fl\.?\s*)?oz\b""").find(food.servingLabel.lowercase())?.groupValues?.get(1)?.toFloatOrNull()?.let { oz ->
                val d = food.servingG / (oz * 29.57f)
                if (d in 0.5f..1.5f) return d to true
            }
            // Kitchen labels count too: "2 tbsp" = 30 ml, "1 tsp" = 5 ml, "1 cup" = 250 ml.
            kitchenRegex.find(food.servingLabel.lowercase())?.let { m ->
                val n = m.groupValues[1].replace(',', '.').toFloatOrNull() ?: return@let
                val per = when {
                    m.groupValues[2].startsWith("tbsp") || m.groupValues[2].startsWith("tablespoon") -> 15f
                    m.groupValues[2].startsWith("tsp") || m.groupValues[2].startsWith("teaspoon") -> 5f
                    else -> 250f
                }
                val d = food.servingG / (n * per)
                if (d in 0.03f..2.5f) return d to true
            }
        }
        return typical(food.name.lowercase()) to false
    }

    private val kitchenRegex = Regex("""(\d+(?:[.,]\d+)?)\s*(tbsp|tablespoons?|tsp|teaspoons?|cups?)\b""")

    private fun has(name: String, vararg words: String) =
        words.any { Regex("""\b${Regex.escape(it)}(e?s)?\b""").containsMatchIn(name) }

    /** A spice by itself ("whole jeera", "Spices, cumin seed"), never a dish with one in its name. */
    private val SPICE = Regex(
        """^spices, .*|^(?:(?:whole|ground|dry|roasted) )?(?:jeera|zeera|cumin|coriander seeds?|mustard seeds?|fennel seeds?|saunf|ajwain|fenugreek seeds?|turmeric|haldi|(?:red )?chill?i powder|garam masala|black pepper|cinnamon|cardamom|elaichi|cloves?|hing)(?: (?:seeds?|powder|whole|ground))*$""",
    )

    fun isSpice(name: String) = SPICE.matches(name.trim().lowercase())

    /** What the label form starts "1 teaspoon / 1 cup weighs about" at, in whole grams. */
    fun spoonGuess(name: String): Int = (typical(name.lowercase()) * 5f).roundToInt().coerceAtLeast(1)
    fun cupGuess(name: String): Int = ((typical(name.lowercase()) * 50f).roundToInt() * 5).coerceAtLeast(5)

    /** The person's own answer to "How do you measure it?" was Spoon. */
    private fun ownSpoon(food: FoodItem) = food.servingLabel == "1 teaspoon" &&
        (food.source == FoodItem.Source.CUSTOM || food.source == FoodItem.Source.SAVED)

    private fun typical(n: String): Float = when {
        // 2.1 g to a teaspoon (Health Canada's cumin seed).
        isSpice(n) -> 0.42f
        has(n, "oil", "ghee") -> 0.92f
        // Nut butters are dense pastes, not loose nuts: about 1.08 g/ml.
        has(n, "peanut butter", "almond butter", "cashew butter", "nut butter", "tahini") -> 1.08f
        has(n, "butter", "margarine", "shortening") && !has(n, "peanut butter", "nut butter") -> 0.95f
        // "Honey granola" is granola, not honey.
        has(n, "cereal", "flakes", "puffed", "granola", "oats", "muesli") -> 0.35f
        has(n, "honey", "syrup", "molasses", "jam", "jelly", "marmalade") -> 1.4f
        has(n, "sugar") -> 0.85f
        has(n, "flour", "besan", "atta", "cornstarch") -> 0.55f
        has(n, "salt") -> 1.2f
        has(n, "almond", "cashew", "peanut", "pistachio", "walnut", "pecan", "nut", "seed") -> 0.6f
        has(n, "lettuce", "spinach", "greens", "kale", "arugula", "salad") -> 0.25f
        has(n, "rice", "quinoa", "pasta", "noodle", "spaghetti", "macaroni", "couscous", "poha", "upma") -> 0.75f
        isDrinkName(n) -> 1.03f
        has(n, "dal", "lentil", "curry", "soup", "stew", "chili", "yogurt", "yoghurt", "sauce", "gravy", "raita", "dahi") -> 1.0f
        else -> 0.8f
    }

    private fun isDrinkName(n: String) = has(
        n, "beverage", "drink", "juice", "tea", "coffee", "latte", "cappuccino", "espresso", "water", "soda", "cola", "pop",
        "lemonade", "smoothie", "kefir", "lassi", "shake", "beer", "wine", "whisky", "whiskey", "vodka", "rum", "gin",
        "tequila", "brandy", "liqueur", "spirits", "cider", "chai", "milkshake",
    ) || (has(n, "milk") && !has(n, "milk chocolate", "powder", "condensed"))

    /**
     * What a food *is*, not every word in its name. Health Canada names put it first
     * ("Cake, coffee cake" is a cake); restaurant and everyday names put it last ("Root Beer" is a
     * beer, "Butter Chicken" is chicken). Sizes in brackets are left out.
     */
    fun head(name: String): String {
        val n = name.lowercase().replace(Regex("""\([^)]*\)"""), " ").replace(Regex("""\s+"""), " ").trim()
        return if (',' in n) n.substringBefore(',').trim() else n
    }

    /** Candy words: mints, gum and sweets are never drinks, whatever flavour they are named after. */
    val CANDY = Regex("""\b(?:mints|breath mints?|candy|candies|chewing gum|gum|lozenges?|gumm(?:y|ies)|lollipops?|pastilles?|tic tac|jelly beans?)\b""")

    /** True for things you pour into a glass. */
    fun isDrink(food: FoodItem): Boolean {
        // Cola-flavoured mints or gum are candy, never a glass (2.15.28 test: Tic Tac
        // "Coca-Cola" mints showed "1 glass (250 ml)" because "coca-cola" ends in "cola").
        if (CANDY.containsMatchIn("${food.name} ${food.brand}".lowercase())) return false
        val n = food.name.lowercase()
        // Powders, dry mixes and tuna "canned in water" are food, whatever drink word is in the name
        // (2.16.0 sweep: "Drink, fruit punch flavour, powder", "Cake mix, coffee, dry").
        if (NOT_POURED.containsMatchIn(n) || "scoop" in food.servingLabel.lowercase()) return false
        // Dry milk is a powder even when the name doesn't say so ("Milk, dry whole"); dry wine stays a drink.
        if (has(n, "milk") && Regex("""\bdry\b""").containsMatchIn(n)) return false
        // Too rich to pour: no milk, juice or shake is above ~200 kcal per 100 ml, so a "drink" past that is a
        // snack named after a drink (2.16.5 test: Chef Kim "Milk Classic" rice puffs showed 1,494 kcal for 250 ml).
        // Spirits and liqueurs are the exception.
        if (food.kcal100 > MAX_DRINK_KCAL100 && !has("$n ${food.brand.lowercase()}", *STRONG_DRINKS)) return false
        if (food.drink) return true
        if (food.perItem) return false
        // The drink word must be what the food is: its main word, in the first or second part of a
        // Health Canada name ("Milk, 2%", "Acerola, juice, raw") or the last word of an everyday one
        // ("Iced coffee"). Not "Cake, coffee cake" or "Cookie, tea biscuit".
        val parts = n.replace(Regex("""\([^)]*\)"""), " ").split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(2)
        // "Chai with milk & sugar" is chai: the word before "with" counts too.
        val drinkish = parts.any { p ->
            isDrinkName(p.substringAfterLast(' ').substringAfterLast('-')) || isDrinkName(p.substringBefore(" with ").substringAfterLast(' ')) ||
                has(p, "alcohol", "beverage", "soft drink", "drink")
        } || (has(n, "whitener", "creamer") && has(n, "liquid"))
        if (!drinkish || !(isDrinkName(n) || has(n, "alcohol", "beverage"))) return false
        // Counted in something that isn't a container ("1 cracker", "1 chop"): food, not a drink.
        countUnit(food)?.let { u -> if (CONTAINERS.none { has(u, it) }) return false }
        return prepWords.none { it in food.servingLabel.lowercase() }
    }

    /** What a drink is counted in. */
    private val CONTAINERS = listOf("box", "bottle", "can", "carton", "container", "glass", "cup", "cocktail", "pouch", "pack", "shot", "mug", "drink", "small", "medium", "large")

    const val MAX_DRINK_KCAL100 = 200f
    private val STRONG_DRINKS = arrayOf(
        "whisky", "whiskey", "vodka", "rum", "gin", "tequila", "brandy", "liqueur", "spirits", "cognac", "schnapps",
        "baileys", "amaretto", "sake", "port", "sherry", "vermouth", "alcohol",
    )
    private val NOT_POURED = Regex("""\b(?:powder|powdered|dry mix|unprepared|canned in water)\b""")

    private fun spirit(n: String) = has(n, "whisky", "whiskey", "vodka", "rum", "gin", "tequila", "brandy", "liqueur", "spirits")

    private fun grams(ml: Float, d: Float): Float {
        val g = ml * d
        return if (g < 10f) (g * 10f).roundToInt() / 10f else g.roundToInt().toFloat()
    }

    /**
     * The drink's own pack from its serving ("1 can (355 ml)" → can, 355), so it can be poured
     * whole, ¾ or ½. Null when the serving isn't a single pack.
     */
    fun pack(food: FoodItem): Pair<String, Float>? {
        val m = PACK.find(food.servingLabel.lowercase()) ?: return null
        val ml = m.groupValues[2].toFloatOrNull()?.takeIf { it in 100f..2000f } ?: return null
        return m.groupValues[1] to ml
    }

    private val PACK = Regex("""^1 (can|bottle|carton|box|pouch|cup)\b.*?\((\d+(?:\.\d+)?)\s*ml\)""")

    /**
     * Spoons and cups, or glasses and cans for drinks. Empty for foods counted by the item.
     * For a drink, [mine] are the person's own cups and bottles (the ones set up for water),
     * offered first after the drink's own pack, so a measured mug is one tap and exact.
     */
    fun kitchen(food: FoodItem, mine: List<WaterContainers.Container> = emptyList()): List<Portion> {
        if (food.perItem) return emptyList()
        val (d, exact) = density(food)
        val n = food.name.lowercase()
        if (isDrink(food)) {
            val out = ArrayList<Portion>()
            pack(food)?.let { (what, ml) ->
                out += Portion("1 $what", "", ml, true, "ml")
                out += Portion("¾ $what", "", (ml * 0.75f).roundToInt().toFloat(), true, "ml")
                out += Portion("½ $what", "", (ml * 0.5f).roundToInt().toFloat(), true, "ml")
            }
            mine.filter { it.ml > 0 && !it.bowl }.forEach { cup -> out += Portion("My ${cup.name.lowercase()}", "", cup.ml.toFloat(), true, "ml") }
            genericDrinks(n).forEach { (name, ml) -> if (out.none { it.grams == ml }) out += Portion(name, "", ml, true, "ml") }
            return out.distinctBy { it.name to it.grams }
        }
        val list = listOf("1 tsp" to 5f, "1 tbsp" to 15f, "¼ cup" to 62.5f, "½ cup" to 125f, "1 cup" to 250f)
        return list.map { (name, ml) -> Portion(name, "", grams(ml, d), exact) }
    }

    /**
     * A serving said the way you'd say it out loud ("Better words for amounts", approved Dec 10):
     * ½ ¼ ¾ instead of "1/2", "chicken" instead of "bird", no weights or sizes in brackets, solid
     * food in cups instead of ml ("about ½ cup, shredded"), a drink's "250 ml" is "1 cup", and
     * "1 medium" names the food ("1 medium banana"). Null when the label says nothing useful
     * ("1 serving", "100 g"): then only the weight shows.
     */
    fun sayAmount(food: FoodItem): String? {
        var t = food.servingLabel.trim().lowercase()
        if (t.isBlank()) return null
        t = t.replace(Regex("""\s*=\s*[\d.]+\s*(g|ml)\b.*$"""), "")          // "5 ml = 2.1 g"
        t = t.replace(Regex("""\([^)]*\)"""), " ").replace(Regex("""\s+"""), " ").trim()   // "(18cm to 20cm long)", "(355 ml)"
        // A Food Guide serving is a real size ("1 serving · 75 g"); a bare "1 serving" says nothing.
        val guide = "food guide" in t
        t = t.replace("food guide serving", "serving").replace(Regex("""\bbirds?\b"""), "chicken")
        for ((a, b) in FRACTIONS) t = t.replace(Regex("""(^|\s)$a(?=\s|$)"""), "$1$b")
        t = t.replace(Regex("""^1 ([½¼¾⅓⅔])"""), "$1")                     // "1 ½ chicken" was a typo of "½ chicken"
        if (t.isBlank() || (!guide && Regex("""^1 serving\b.*""").matches(t)) || Regex("""^[\d.]+\s*(g|kg)$""").matches(t)) return null
        // Measured in ml: a drink's ml is its cup; solid food goes to the nearest ¼ cup.
        Regex("""^([\d.]+)\s*ml\b,?\s*(.*)$""").find(t)?.let { m ->
            val ml = m.groupValues[1].toFloatOrNull() ?: return@let
            val rest = m.groupValues[2].trim().let { if (it.isBlank()) "" else ", $it" }
            if (isDrink(food)) return if (ml == 250f) "1 cup$rest" else null
            val quarters = (ml / 62.5f).roundToInt()
            if (quarters == 0) return null
            val cups = cupWords(quarters)
            val exact = kotlin.math.abs(quarters * 62.5f - ml) < 1f
            return "${if (exact) "" else "about "}$cups$rest"
        }
        // "1 medium" says which medium thing.
        if (Regex("""^\d+ (small|medium|large|regular)$""").matches(t)) t += " " + head(food.name)
        return t
    }

    private val FRACTIONS = listOf("1/2" to "½", "1/4" to "¼", "3/4" to "¾", "1/3" to "⅓", "2/3" to "⅔")

    private fun cupWords(quarters: Int): String {
        val whole = quarters / 4
        val part = when (quarters % 4) { 1 -> "¼"; 2 -> "½"; 3 -> "¾"; else -> "" }
        return when {
            whole == 0 -> "$part cup"
            part.isEmpty() -> "$whole cup${if (whole > 1) "s" else ""}"
            else -> "$whole$part cups"
        }
    }

    /** The serving chip: what it is, then its weight after a dot ("1 cup · 250 ml"), or just the weight. */
    fun servingChip(food: FoodItem): String {
        val u = if (isDrink(food)) "ml" else "g"
        val amount = "%.2f".format(java.util.Locale.US, servingAmount(food)).trimEnd('0').trimEnd('.')
        return sayAmount(food)?.let { "$it · $amount $u" } ?: "$amount $u"
    }

    /** A size on "What did you drink from?": the name on the button and its ml. */
    data class DrinkSize(val name: String, val ml: Float, val mine: Boolean = false)

    /**
     * The sizes for a drink (2.16.0 design): its own can or bottle, ½ cup, 1 cup, 1 glass, plus the
     * person's own cups and bottles only where they make sense: a mug or glass for any drink, a
     * water bottle not for milk, coffee or spirits. A can only when the drink comes in one.
     */
    fun drinkSizes(food: FoodItem, mine: List<WaterContainers.Container> = emptyList()): List<DrinkSize> {
        val n = food.name.lowercase()
        val out = ArrayList<DrinkSize>()
        pack(food)?.let { (what, ml) -> if (what != "cup") out += DrinkSize("1 $what", ml) }
        when {
            spirit(n) -> out += DrinkSize("1 shot", 43f)
            has(n, "wine") -> out += DrinkSize("1 wine glass", 150f)
            // "1 glass" was the same 250 ml as "1 cup" (2.16.5 test); the person's own glass still shows.
            else -> { out += DrinkSize("½ cup", 125f); out += DrinkSize("1 cup", 250f) }
        }
        if (has(n, "beer", "cider") && out.none { it.name == "1 can" || it.name == "1 bottle" }) {
            out += DrinkSize("1 bottle", 341f); out += DrinkSize("1 can", 355f); out += DrinkSize("1 tall can", 473f)
        }
        val bottleOk = !has(n, "milk", "kefir", "lassi", "coffee", "latte", "cappuccino", "espresso", "chai", "wine",
            "beer", "cider", "lager", "ale", "stout") && !spirit(n)
        mine.filter { it.ml > 0 && !it.bowl }.forEach { c ->
            val cn = c.name.lowercase()
            val bottle = has(cn, "bottle", "flask", "jug", "thermos")
            if (bottle && !bottleOk) return@forEach
            out += DrinkSize("My $cn", c.ml.toFloat(), mine = true)
        }
        return out.distinctBy { it.name }
    }

    /** Dal, sabji, rice and curry come in a bowl (250 ml), shown in grams for this food. Null for other foods. */
    fun bowl(food: FoodItem): Float? {
        if (food.perItem || isDrink(food)) return null
        val n = food.name.lowercase()
        if (!has(n, "dal", "daal", "dhal", "sabji", "sabzi", "subzi", "rice", "curry", "rajma", "chana", "chole", "khichdi", "biryani", "pulao", "curd", "dahi", "raita")) return null
        return grams(250f, density(food).first)
    }

    /** The person's own bowls ("Katori · 175 g") for a bowl food, in grams of this food. Empty for other foods. */
    fun myBowls(food: FoodItem, mine: List<WaterContainers.Container>): List<Portion> {
        if (bowl(food) == null) return emptyList()
        val d = density(food).first
        return mine.filter { it.bowl }.map { Portion(it.name, "", grams(it.ml.toFloat(), d), true) }
    }

    /** "1 cup", 2 → "2 cups"; "½ cup", 2 → "2 × ½ cup". */
    fun drinkAmount(size: String, count: Int): String = when {
        count == 1 -> size
        size.startsWith("1 ") -> "$count ${size.removePrefix("1 ")}${if (size.endsWith("s")) "" else "s"}"
        else -> "$count × $size"
    }

    /** What the drink is called on the Add button: "milk" for "Milk, 2%", the name itself otherwise. */
    fun drinkName(food: FoodItem): String =
        if (',' in food.name || '(' in food.name) head(food.name) else food.name.trim()

    private fun genericDrinks(n: String) = buildList {
        if (spirit(n)) add("1 shot" to 43f)
        if (has(n, "wine")) add("1 wine glass" to 150f)
        if (has(n, "beer", "cider")) add("1 bottle" to 341f)
        add("1 glass" to 250f)
        add("1 can" to 355f)
        if (!spirit(n)) add("½ L bottle" to 500f)
    }

    private val MEASURES = setOf(
        "ml", "l", "cup", "cups", "tbsp", "tsp", "tablespoon", "teaspoon", "g", "kg", "oz", "bowl", "katori",
        "glass", "serving", "portion", "handful", "scoop", "can", "bottle", "container", "small container",
        "packet", "pack", "package", "pouch", "food guide serving", "order", "plate",
    )

    /**
     * The unit a food is counted in, from its own serving ("1 large" → "large", "1 roti" → "roti"),
     * or null when it's measured (cups, ml, grams, a bowl). Counted foods get "How many?" instead of
     * cups and the hand guide: 4 eggs are 4 eggs.
     */
    fun countUnit(food: FoodItem): String? {
        if (food.perItem || food.servingG <= 0f) return null
        val l = food.servingLabel.trim().lowercase()
        val m = Regex("""^(1|one|a)\s+(.+)$""").find(l) ?: return null
        val unit = m.groupValues[2].substringBefore('(').substringBefore('=').substringBefore(',').trim()
        if (unit.isBlank() || unit in MEASURES || MEASURES.any { unit.startsWith("$it ") } ||
            Regex("""\b(ml|cups?|tbsp|tsp|g|oz|bowl|serving)\b""").containsMatchIn(unit)
        ) return null
        return unit
    }

    /**
     * Foods people take by the spoon: spreads, oils, ghee, honey, jam, sugar, sauces. They get a
     * simple spoon picker (size + how many) instead of cups and the hand guide.
     */
    fun spoonFood(food: FoodItem): Boolean {
        if (food.perItem || countUnit(food) != null || isDrink(food)) return false
        // A spice by name, unless the person said otherwise on the label form (cups, or plain grams).
        val own = food.source == FoodItem.Source.CUSTOM || food.source == FoodItem.Source.SAVED
        if (isSpice(food.name)) return !(own && (food.servingLabel == "1 cup" || PLAIN_GRAMS.matches(food.servingLabel)))
        if (Regex("""\b(tbsp|tsp|tablespoons?|teaspoons?)\b""").containsMatchIn(food.servingLabel.lowercase())) return true
        // Only when the food *is* a spread or a topping: "Butter, salted", "Olive oil", "Maple syrup",
        // never "Butter chicken" or "Apple, stewed, added sugar".
        if (food.name.lowercase().startsWith("cheese, cream cheese")) return true
        val h = head(food.name)
        return SPOON_WORDS.any { w -> h == w || h.endsWith(" $w") || h.endsWith(" ${w}s") || h == "${w}s" }
    }

    /** Taken by the teaspoon when only "spoon" is said (nutrition, Dec 29): fats and sugars, never peanut butter. */
    fun teaspoonFood(food: FoodItem): Boolean {
        if (food.perItem) return false
        val n = food.name.lowercase()
        if (n.startsWith("sweets, sugar") || n.startsWith("sweets, honey")) return true
        val h = head(food.name)
        if (h.endsWith("butter") && Regex("""\b(peanut|almond|cashew|nut|seed|sunflower|apple)\b""").containsMatchIn(h)) return false
        return TEASPOON_WORDS.any { w -> h == w || h.endsWith(" $w") || h == "${w}s" || h.endsWith(" ${w}s") }
    }

    private val TEASPOON_WORDS = listOf("ghee", "oil", "butter", "makhan", "sugar", "honey", "jaggery", "gur", "shakkar")

    /** The food's own handful in grams ("1 handful", 28 g of almonds), when it has one. */
    fun handful(food: FoodItem): Float? {
        if (food.perItem) return null
        fun own(f: FoodItem) = f.servingG.takeIf { it > 0f && f.servingLabel.lowercase().startsWith("1 handful") }
        // Health Canada's almonds are Plate's almonds.
        return own(food) ?: food.name.lowercase().takeIf { it.startsWith("nuts, ") }?.let { n -> FoodCatalog.foods.firstOrNull { own(it) != null && n.startsWith("nuts, ${it.name.lowercase()},") }?.let(::own) }
    }

    private val PLAIN_GRAMS = Regex("""\d+ g""")

    private val SPOON_WORDS = listOf(
        "peanut butter", "almond butter", "nut butter", "tahini", "nutella", "butter", "ghee", "oil", "honey", "jam", "jelly",
        "marmalade", "syrup", "sugar", "mayonnaise", "mayo", "ketchup", "chutney", "pickle", "cream cheese", "hummus", "dressing",
        "margarine", "shortening", "lard", "spread",
    )

    /** Grams in [count] spoons of [spoonMl] of [food], from its own density. */
    fun spoonGrams(food: FoodItem, spoonMl: Float, count: Int): Float = count * spoonMl * density(food).first

    /** A size choice: "Small", what it means ("teaspoon", "38 g"), and grams for one. */
    data class Pick(val label: String, val hint: String, val each: Float)

    /**
     * The simple picker for foods you count or spoon: Small · Regular · Large, then how many.
     * Counted foods size around their own serving (an egg: 38 / 44 / 50 g); spoon foods are a
     * teaspoon, a tablespoon or a heaped tablespoon. Null for foods you measure (rice, milk…).
     */
    fun picks(food: FoodItem): List<Pick>? {
        // Their own spoon food: ½ teaspoon, 1 teaspoon, 1 tablespoon, at the weight they gave.
        if (ownSpoon(food)) return listOf(Pick("Small", "½ teaspoon", food.servingG / 2f), Pick("Regular", "teaspoon", food.servingG), Pick("Large", "tablespoon", food.servingG * 3f))
        if (spoonFood(food)) return SPOONS.map { (l, h, ml) -> Pick(l, h, ml * density(food).first) }
        val unit = countUnit(food) ?: return null
        // "1 serving" isn't something you count (2.16.0 sweep). Tiny crackers still are: 40 of them is a real snack.
        if (food.servingLabel.trim().lowercase().startsWith("1 serving")) return null
        // A whole cake or a head of cabbage isn't eaten by the piece: measure it instead.
        if (food.servingG > WHOLE_MAX_G) return null
        // The food's own listed size is one of the three; the others are a step either side.
        val listed = when { has(unit, "small") -> 0; has(unit, "large") -> 2; else -> 1 }
        return SIZES.mapIndexed { i, l ->
            val each = food.servingG * (1f + SIZE_STEP * (i - listed))
            Pick(l, "${each.roundToInt()} g", each)
        }
    }

    /** Most pieces you'd count: crackers are about a gram each. */
    const val MAX_COUNT = 99

    /** Above this a counted "1 …" is a whole thing (a cake, a cabbage), not a piece you eat several of. */
    const val WHOLE_MAX_G = 400f

    /** The user's words: Small · Regular · Large (a "medium egg" is Regular). */
    val SIZES = listOf("Small", "Regular", "Large")
    private val SIZE_WORDS = setOf("small", "medium", "regular", "large", "whole")

    /** True when [grams] is close (within 15%) to a whole number of one of the sizes. */
    fun wholePieces(picks: List<Pick>, grams: Float?): Boolean {
        if (grams == null) return true
        val (i, n) = nearest(picks, grams)
        return kotlin.math.abs(picks[i].each * n - grams) <= grams * 0.15f
    }
    /** How much a size step changes the weight: eggs are about 38 / 44 / 50 g, about 15% apart. */
    private const val SIZE_STEP = 0.15f
    /** Small · Medium · Large for spoon foods: teaspoon 5 ml, tablespoon 15 ml, heaped ≈ 22.5 ml. */
    private val SPOONS = listOf(Triple("Small", "teaspoon", 5f), Triple("Regular", "tablespoon", 15f), Triple("Large", "heaped", 22.5f))

    /** What you count it in, without the size: "medium egg" → "egg". */
    fun noun(food: FoodItem): String? = countUnit(food)?.split(' ')?.filterNot { it in SIZE_WORDS }?.joinToString(" ")?.ifBlank { null }

    /** For "How many …?": "eggs", "slices", or "spoons" for spoon foods. */
    fun things(food: FoodItem): String? =
        if (spoonFood(food)) "spoons" else noun(food)?.let { if (it.endsWith("s")) it else "${it}s" }

    /** The size and count that best match [grams]: 200 g of 50 g eggs → Large × 4. */
    fun nearest(picks: List<Pick>, grams: Float): Pair<Int, Int> {
        var best = 1 to 1
        var err = Float.MAX_VALUE
        // Regular first, so a tie keeps the everyday size.
        (listOf(1) + picks.indices.filter { it != 1 }).forEach { i ->
            val n = (grams / picks[i].each).roundToInt().coerceIn(1, MAX_COUNT)
            val e = kotlin.math.abs(n * picks[i].each - grams)
            if (e < err - 0.5f) { err = e; best = i to n }
        }
        return best
    }

    /**
     * Kinds worth choosing between, read from the food file itself: for "Egg, chicken, whole, …"
     * the file also lists "Egg, chicken, white, …", so the choice is Whole or White. [family]
     * returns foods whose names start with the given text.
     */
    fun types(food: FoodItem, family: (String) -> List<FoodItem>): List<Pair<String, FoodItem>>? {
        val m = Regex("""^(.+?), whole, (.+)$""").find(food.name) ?: return null
        val (prefix, rest) = m.destructured
        val words = rest.split(", ", " ").toSet()
        val other = family(prefix)
            .filter { it.name.startsWith("$prefix, white, ") && countUnit(it) != null }
            .maxByOrNull { f -> f.name.substringAfter("white, ").split(", ", " ").count { it in words } }
            ?: return null
        return listOf("Whole" to food, "White" to other)
    }

    /**
     * The amount people usually have, for showing calories on a food's row: one item, one
     * tablespoon of a spread, one regular piece, a glass of a drink, the food's own serving, or
     * 100 g when there's nothing better. Never a whole cake or a cup of peanut butter.
     */
    /**
     * Drinks are measured in ml, but most food lists give nutrition per 100 **g**: 250 ml of milk
     * weighs 258 g, a cola 260 g, a liqueur more. This is grams per ml for a drink whose values are
     * per 100 g (from its own listing when it has one: Health Canada's "250 ml = 258 g"), and 1
     * for everything else (foods are already in grams; online drinks are per 100 ml).
     */
    fun gramsPerMl(food: FoodItem): Float =
        if (food.perItem || food.drink || !isDrink(food)) 1f else density(food).first

    /** The weight the nutrition values apply to, for an amount in the food's own unit (ml for drinks). */
    fun weight(food: FoodItem, amount: Float): Float = amount * gramsPerMl(food)

    /** One serving in the food's own unit: ml for a drink ("1 cup" is 250 ml, not its 258 g). */
    fun servingAmount(food: FoodItem): Float {
        val d = gramsPerMl(food)
        return if (d == 1f) food.servingG else (food.servingG / d).roundToInt().toFloat()
    }

    private fun amountText(g: Float) = "%.1f".format(java.util.Locale.US, g).removeSuffix(".0")

    fun usual(food: FoodItem): Pair<String, Float> {
        if (food.perItem) return food.servingLabel.ifBlank { "1 item" } to 1f
        // A pack's own serving, in its own words ("1 bowl", "1 pinni").
        if (food.origin == Sources.PACK && food.servingLabel.isNotBlank()) return food.servingLabel to food.servingG
        // A whisky is a shot, never 250 ml.
        if (isSpirit(food)) return "1 shot · 45 ml" to SHOT_ML
        if (ownSpoon(food)) return "1 teaspoon · ${amountText(food.servingG)} g" to food.servingG
        // A spice is used a teaspoon at a time, not a tablespoon or 100 g.
        if (isSpice(food.name) && spoonFood(food)) picks(food)?.let { return "1 teaspoon · ${amountText(it[0].each)} g" to it[0].each }
        if (spoonFood(food)) picks(food)?.let { return "1 tablespoon · ${it[1].each.roundToInt()} g" to it[1].each }
        val u = if (isDrink(food)) "ml" else "g"
        val serving = servingAmount(food)
        if (isDrink(food) && serving !in 100f..600f) return "1 cup · 250 ml" to 250f
        if (serving in 1f..WHOLE_MAX_G) sayAmount(food)?.let { return "$it · ${serving.roundToInt()} $u" to serving }
        if (isDrink(food) && serving in 100f..600f) return "${serving.roundToInt()} ml" to serving
        return "100 $u" to 100f
    }

    private const val SHOT_ML = 45f
    private val SPIRIT = Regex("""^alcohol, (?:whisky|rum|vodka|gin|brandy|tequila|spirits?)\b""", RegexOption.IGNORE_CASE)
    fun isSpirit(food: FoodItem): Boolean = SPIRIT.containsMatchIn(food.name)
    /** One shot, in grams. */
    fun shot(food: FoodItem): Float = SHOT_ML * density(food).first

    /** Hand guide: no scales or cups needed. Empty for drinks and per-item foods. */
    fun hand(food: FoodItem): List<Portion> {
        if (food.perItem || isDrink(food)) return emptyList()
        val (d, exact) = density(food)
        return listOf(
            Portion("Thumb", "1 tbsp", grams(15f, d), exact),
            Portion("Cupped hand", "½ cup", grams(125f, d), exact),
            Portion("Fist", "1 cup", grams(250f, d), exact),
            // A palm-sized piece (size and thickness of your palm) of meat, fish, paneer or tofu.
            Portion("Palm", "a piece", 100f, false),
        )
    }
}
