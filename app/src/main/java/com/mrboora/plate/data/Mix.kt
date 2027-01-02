package com.mrboora.plate.data

import kotlin.math.roundToInt

/**
 * Make-it-yourself: a homemade drink or dish is just ingredients and amounts. Nothing is stored
 * per recipe; every number is arithmetic on per-100 g values Plate already has (Health Canada's
 * Canadian Nutrient File):
 *
 *     ingredient grams ÷ 100 × per-100 g value = that ingredient's share
 *     sum of shares = the whole batch;  batch ÷ glasses = one glass
 *
 * The result is saved as one of "your foods", counted per glass and marked ≈ (homemade,
 * no official label). The shake builder is the first template; the same engine works for any
 * homemade mix.
 */
object Mix {

    data class Part(val food: FoodItem, val grams: Float) {
        val kcal get() = food.kcalFor(grams)
        val protein get() = food.proteinFor(grams)
        val carbs get() = food.carbsFor(grams)
        val fat get() = food.fatFor(grams)
    }

    /** [unknown]: which of protein, carbs and fat the batch can't tell, as in [FoodItem.unknown]. */
    data class Totals(val grams: Float, val kcal: Float, val protein: Float, val carbs: Float, val fat: Float, val unknown: String = "")

    /** Ingredients without a number for protein, carbs or fat may hold this share of the calories before the dish says "–". */
    const val MISSING_SHARE = 0.05f

    /** The missing ones of p, c and f: a pinch of spice never blanks a dish, a main ingredient does (nutrition, Dec 29). */
    private fun unknown(parts: List<Part>): String {
        val kcal = parts.sumOf { it.kcal.toDouble() }
        return "pcf".filter { m -> parts.filter { m in it.food.unknown }.sumOf { it.kcal.toDouble() } > MISSING_SHARE * kcal }
    }

    fun totals(parts: List<Part>): Totals = Totals(
        parts.sumOf { it.grams.toDouble() }.toFloat(),
        parts.sumOf { it.kcal.toDouble() }.toFloat(),
        parts.sumOf { it.protein.toDouble() }.toFloat(),
        parts.sumOf { it.carbs.toDouble() }.toFloat(),
        parts.sumOf { it.fat.toDouble() }.toFloat(),
        unknown(parts),
    )

    /** One glass (or serving) of the batch, as a food you can log again later. */
    fun build(name: String, parts: List<Part>, servings: Int, unit: String = "glass"): FoodItem {
        val t = totals(parts)
        val n = servings.coerceAtLeast(1)
        return FoodItem(
            name = name.trim(),
            brand = "Homemade",
            kcal100 = t.kcal / n, protein100 = t.protein / n, carbs100 = t.carbs / n, fat100 = t.fat / n,
            servingG = (t.grams / n).roundToInt().toFloat(),
            servingLabel = "1 $unit",
            source = FoodItem.Source.CUSTOM,
            perItem = true,
            estimated = "k",
            micros = micros(parts).mapValues { it.value / n },
            unknown = t.unknown,
            recipe = Recipe(parts.filter { it.grams > 0f }.map { Recipe.Ingredient(it.food.name, it.grams, if (it.food.perItem) "" else "g") }, n).takeIf { it.parts.isNotEmpty() },
        )
    }

    /**
     * The batch's vitamins and minerals, from its ingredients (2.16.8 test: every homemade dish showed
     * "no info"). A nutrient counts only when the ingredients that list it hold at least [KNOWN_SHARE] of
     * the batch's calories, so a missing ingredient can't quietly make it look low.
     */
    fun micros(parts: List<Part>): Map<String, Float> {
        val kcal = parts.sumOf { it.kcal.toDouble() }.toFloat()
        if (kcal <= 0f) return emptyMap()
        val keys = parts.flatMap { it.food.micros.keys }.toSet()
        return keys.mapNotNull { k ->
            val known = parts.filter { k in it.food.micros }
            if (known.sumOf { it.kcal.toDouble() }.toFloat() < KNOWN_SHARE * kcal) return@mapNotNull null
            k to known.sumOf { p -> (p.food.micros.getValue(k) * if (p.food.perItem) p.grams else p.grams / 100f).toDouble() }.toFloat()
        }.toMap()
    }

    const val KNOWN_SHARE = 0.9f

    /** "Banana & mixed berry shake". */
    fun shakeName(fruits: List<String>): String {
        fun singular(w: String) = when {
            w.endsWith("ies") -> w.dropLast(3) + "y"     // berries → berry
            w.endsWith("oes") -> w.dropLast(2)           // mangoes → mango
            w.endsWith("s") && !w.endsWith("ss") -> w.dropLast(1)
            else -> w
        }
        val short = fruits.map { singular(it.lowercase()) }.distinct()
        if (short.isEmpty()) return "Homemade shake"
        val joined = if (short.size <= 2) short.joinToString(" & ") else short.dropLast(1).joinToString(", ") + " & " + short.last()
        return joined.replaceFirstChar { it.uppercase() } + " shake"
    }

    /**
     * Fruit chips the person has had before (a gold edge, board ShakeGlow): the fruit itself among
     * their foods, or named in a shake or smoothie of theirs.
     */
    fun fruitsHad(names: List<String>): Set<String> = ALL_FRUITS.mapNotNull { (label, key) ->
        val one = label.lowercase().let { w -> if (w.endsWith("ies")) w.dropLast(3) + "y" else if (w.endsWith("oes")) w.dropLast(2) else w.removeSuffix("s") }
        val word = Regex("""\b(?:${Regex.escape(one)}|${Regex.escape(label.lowercase())})\b""")
        label.takeIf {
            names.any { raw ->
                val n = raw.lowercase()
                n == key.lowercase() || n == label.lowercase() || n == one || n.startsWith(label.lowercase() + ",") ||
                    (("shake" in n || "smoothie" in n) && word.containsMatchIn(n))
            }
        }
    }.toSet()

    /** A home-cooked dish's first chips before there's anything to go by (board MakeBar). */
    private val DISH_FIRST = listOf("Potato", "Onion", "Cauliflower", "Paneer", "Okra", "Tomato", "Carrot", "Oil")

    /**
     * A builder's chips, the ones used most first: [use] counts each food the person has had, by name.
     * Ties keep the usual order, so nothing moves until there's a reason.
     */
    fun mostUsed(chips: List<Pair<String, String>>, use: Map<String, Int>, had: Set<String> = emptySet(), dish: Boolean = false): List<Pair<String, String>> {
        val usual = if (!dish) chips else chips.sortedBy { (label, _) -> DISH_FIRST.indexOf(label).let { if (it < 0) DISH_FIRST.size else it } }
        return usual.sortedWith(compareByDescending<Pair<String, String>> { use[it.second] ?: 0 }.thenByDescending { it.first in had })
    }

    /** How often each food is in what the person saved: itself, and as an ingredient of their dishes. */
    fun uses(saved: List<Pair<String, String>>): Map<String, Int> =
        saved.flatMap { (name, recipe) -> (Recipe.decode(recipe)?.parts?.map { it.name }.orEmpty() + name).distinct() }.groupingBy { it }.eachCount()

    /** Grams in [ml] of a liquid base, from that food's own Health Canada density (milk: 257.8 g per 250 ml). */
    fun mlToGrams(food: FoodItem, ml: Float): Float = ml * Portions.density(food).first

    // ---- Dish template: pizza ----------------------------------------------------------------

    /** A size of a dish: its whole weight and how many slices it's usually cut into. */
    data class Size(val label: String, val words: List<String>, val grams: Float, val slices: Int, val note: String)

    /** Health Canada: cheese pizza, regular crust, 261 kcal / 100 g; 1 pizza (14") = 853 g. */
    const val PIZZA = "Pizza, cheese, regular crust, frozen, cooked"

    /**
     * Pizza weight grows with its area: grams = 853 × (area ÷ area of a 14" pizza).
     * Party size is the rectangular kind Canadian chains sell, about 21 × 15 in.
     */
    val PIZZA_SIZES = listOf(
        Size("Small", listOf("small", "10 inch", "10 in"), 435f, 6, "10\" round: 853 g × 10² ÷ 14²"),
        Size("Medium", listOf("medium", "12 inch", "12 in"), 627f, 8, "12\" round: 853 g × 12² ÷ 14²"),
        Size("Large", listOf("large", "14 inch", "14 in"), 853f, 10, "14\" round: Health Canada's 1 pizza = 853 g"),
        Size("X-Large", listOf("x large", "xl", "extra large", "16 inch", "16 in"), 1114f, 12, "16\" round: 853 g × 16² ÷ 14²"),
        Size("Party", listOf("party", "party size"), 1745f, 24, "about 21 × 15 in rectangle: 853 g × 315 ÷ 154 in²"),
    )
    val PIZZA_DEFAULT = PIZZA_SIZES[1]

    /**
     * The crust: Health Canada's numbers are for the whole pizza (crust, sauce and cheese together).
     * A thin crust pizza is lighter: 556 g for 14" instead of 853 g.
     */
    data class Crust(val label: String, val words: List<String>, val food: String, val weight: Float)
    val CRUSTS = listOf(
        Crust("Regular", listOf("regular", "hand tossed", "hand-tossed", "classic"), PIZZA, 1f),
        Crust("Thin", listOf("thin", "thin crust", "crispy"), "Pizza, cheese, thin crust, frozen, cooked", 556f / 853f),
        Crust("Thick", listOf("thick", "rising", "deep dish", "pan", "stuffed"), "Pizza, cheese, rising crust, frozen, cooked", 1f),
    )
    val CRUST_FOODS: Set<String> get() = CRUSTS.map { it.food }.toSet()

    /** Toppings: label → food name (Health Canada, or Plate's own list for paneer). */
    val TOPPINGS = listOf(
        "Paneer" to "Paneer",
        "Onion" to "Onion, raw",
        "Green pepper" to "Pepper, sweet, green, raw",
        "Mushrooms" to "Mushroom, white, raw",
        "Tomato" to "Tomato, red, ripe, raw, year round average",
        "Spinach" to "Spinach, raw",
        "Corn" to "Corn, sweet, yellow, raw",
        "Chicken" to "Chicken, broiler, breast, meat, roasted",
        "Extra cheese" to "Cheese, mozzarella/pizza mozzarella (25% M.F.)",
    )
    private val HEAVY = setOf("Paneer", "Chicken", "Extra cheese")

    /** A usual amount of a topping: on a medium pizza, 70 g for paneer, chicken or cheese, 40 g for vegetables; scaled by size. */
    fun toppingGrams(label: String, size: Size): Float =
        ((if (label in HEAVY) 70f else 40f) * size.grams / PIZZA_DEFAULT.grams).let { (it / 5f).roundToInt() * 5f }

    // ---- Shake template ---------------------------------------------------------------------

    /** Fruit chips: label → exact Health Canada name. */
    val FRUITS = listOf(
        "Banana" to "Banana, raw",
        "Mixed berries" to MIXED_BERRIES,
        "Strawberries" to "Strawberry, raw",
        "Blueberries" to "Blueberry, raw",
        "Raspberries" to "Raspberry, raw",
        "Mango" to "Mango, raw",
        "Pineapple" to "Pineapple, raw",
        "Peach" to "Peach, raw",
        "Apple" to "Apple, raw, with skin",
        "Kiwi" to "Kiwi fruit, raw",
        "Papaya" to "Papaya, raw",
        "Avocado" to "Avocado, raw, all commercial varieties",
        "Dates" to "Date, medjool",
        "Spinach" to "Spinach, raw",
    )

    /** Extras people often blend in. */
    val EXTRAS = listOf(
        "Peanut butter" to "Peanut butter, smooth type, fat and sugar added",
        "Oats" to "Cereal, hot, oats (oatmeal), instant: regular, dry",
        "Chia seeds" to "Seeds, chia seeds, dried",
    )

    /** Typed into a shake or lassi, with no chip of their own. Health Canada has no jaggery: brown sugar is the nearest. */
    val TYPED = listOf(
        "Sugar" to "Sweets, sugars, granulated (white)",
        "Jaggery" to "Sweets, sugars, brown",
        "Honey" to "Sweets, honey, strained or extracted",
        "Almonds" to "Nuts, almonds, dried, unblanched, unroasted",
        "Whey protein" to "Beverage, protein powder, whey based, powder",
        "Soy protein" to "Plant-based beverage, protein powder, soy based, powder",
        "Orange juice" to "Orange juice, chilled, includes from concentrate",
        "Sourdough bread" to SOURDOUGH,
    )

    /** Health Canada's row for sourdough, untoasted also for toast (nutrition, Jan 2). */
    const val SOURDOUGH = "Bread, French or Vienna (also sourdough)"
    /** A usual slice of a loaf (nutrition's estimate); the row's own 32 g is a small baguette-style slice. */
    private const val SOURDOUGH_SLICE_G = 50f
    fun sourdough(row: FoodItem): FoodItem = row.copy(servingG = SOURDOUGH_SLICE_G, servingLabel = "1 slice")
    private val SAYS_SOURDOUGH = Regex("""\bsour ?dough\b""", RegexOption.IGNORE_CASE)
    private val MUFFIN = Regex("""\bmuffins?\b""", RegexOption.IGNORE_CASE)

    /** A search for sourdough finds the bread by its usual slice, never an English muffin unless that was typed. */
    fun sourdoughFirst(query: String, found: List<FoodItem>, row: () -> FoodItem?): List<FoodItem> {
        if (!SAYS_SOURDOUGH.containsMatchIn(query) || MUFFIN.containsMatchIn(query)) return found
        val bread = row() ?: return found
        fun same(f: FoodItem) = f.brand.isBlank() && "sourdough" in f.name && (f.name.startsWith("Bread, French") || f.name.startsWith("English muffin"))
        val at = found.indexOfFirst(::same).coerceAtLeast(0)
        return found.filterNot(::same).toMutableList().apply { add(at.coerceAtMost(size), sourdough(bread)) }
    }

    /** Base chips: label → exact Health Canada name (water is built in: zero everything). */
    val BASES = listOf(
        "Milk 3.25%" to "Milk, fluid, whole, pasteurized, homogenized, 3.25% M.F.",
        "Milk 2%" to "Milk, fluid, partly skimmed, 2% M.F.",
        "Yogurt" to "Yogourt (yogurt), 2-3.9% M.F., plain",
        "Greek yogurt" to "Yogourt (yogurt), Greek style, fat free, 0-0.5% M.F., plain",
        "Oat drink" to "Plant-based beverage, oat and quinoa beverage, unsweetened, fortified, shelf-stable",
        "Soy drink" to "Plant-based beverage, soy beverage, plain, unsweetened, fortified, refrigerated and/or shelf-stable",
        "Almond drink" to "Plant-based beverage, almond beverage, plain, unsweetened, calcium-fortified, shelf-stable",
        "Water" to WATER,
    )

    /** Fruit shakes are made with in India, on top of the list above (board IndiaShake). */
    private val INDIA_FRUITS = listOf("Chikoo" to "Sapodilla, raw", "Guava" to "Guava, common, raw")

    /** India's own bases; the numbers are the ones its food pack uses (USDA 171280, and curd with water). */
    val buffaloMilk = FoodItem(
        "Buffalo milk", kcal100 = 97f, protein100 = 3.8f, carbs100 = 5.2f, fat100 = 6.9f, servingG = 258f, servingLabel = "250 ml",
        micros = Micro.decode("calcium=169;iron=0.12;potassium=178;satfat=4.6;sodium=52;vitC=2.3"),
    )
    val chaach = FoodItem(
        "Chaach", kcal100 = 17f, protein100 = 0.7f, carbs100 = 1.1f, fat100 = 1.1f, servingG = 250f, servingLabel = "250 ml",
        micros = Micro.decode("calcium=25.51;fibre=0;folate=1.2;iron=0.01532;magnesium=2.403;potassium=35.3;satfat=0.7356;sodium=117.2;sugars=0.768;vitB12=0.0516;zinc=0.1011"),
    )
    private val INDIA_BASES = listOf("Buffalo milk" to buffaloMilk.name, "Chaach" to chaach.name)

    /** Every fruit and base there is, for reading what's typed and loading the foods. */
    val ALL_FRUITS = FRUITS + INDIA_FRUITS
    val ALL_BASES = BASES + INDIA_BASES

    private fun pick(from: List<Pair<String, String>>, vararg labels: String) = labels.mapNotNull { l -> from.firstOrNull { it.first == l } }

    /** The fruit chips for the person's places ([Country], food packs). Only India: what's in shakes there. */
    fun fruits(places: Set<String>): List<Pair<String, String>> = when {
        places == setOf("IN") -> pick(ALL_FRUITS, "Banana", "Mango", "Chikoo", "Papaya", "Guava", "Dates", "Apple") + pick(EXTRAS, "Peanut butter", "Oats")
        "IN" in places -> ALL_FRUITS + EXTRAS
        else -> FRUITS + EXTRAS
    }

    /** The base chips for the person's places. */
    fun bases(places: Set<String>): List<Pair<String, String>> = when {
        places == setOf("IN") -> pick(ALL_BASES, "Buffalo milk", "Milk 3.25%", "Milk 2%", "Yogurt", "Chaach", "Water")
        "IN" in places -> BASES.dropLast(1) + INDIA_BASES + BASES.last()
        else -> BASES
    }

    const val MIXED_BERRIES = "Mixed berries"
    const val WATER = "Water"
    val BERRY_PARTS = listOf("Blueberry, raw", "Raspberry, raw", "Strawberry, raw")

    val water = FoodItem(WATER, kcal100 = 0f, protein100 = 0f, carbs100 = 0f, fat100 = 0f, servingG = 250f, servingLabel = "250 ml")

    /** Mixed berries: equal parts blueberry, raspberry and strawberry, so the average of the three. */
    fun mixedBerries(berries: List<FoodItem>): FoodItem? {
        if (berries.isEmpty()) return null
        fun avg(f: (FoodItem) -> Float) = berries.map(f).average().toFloat()
        return FoodItem(
            MIXED_BERRIES, kcal100 = avg { it.kcal100 }, protein100 = avg { it.protein100 },
            carbs100 = avg { it.carbs100 }, fat100 = avg { it.fat100 }, servingG = 150f, servingLabel = "250 ml",
            // Only what all three list, so none of them counts as 0.
            micros = berries.map { it.micros.keys }.reduce { a, b -> a intersect b }.associateWith { k -> avg { it.micros.getValue(k) } },
        )
    }

    /** Tea and coffee are poured, so they read in ml (1 ml weighs 1 g); everything else in g. */
    fun unitFor(label: String): String = if (label == "Tea" || label == "Coffee") "ml" else "g"

    /** "8.5 g", "120 ml", "1,250 g": small amounts keep their half gram, the same as in the builder's boxes. */
    fun shownAmount(label: String, grams: Float): String =
        (if (grams < 10f) "%.1f".format(java.util.Locale.ROOT, grams).removeSuffix(".0") else "%,d".format(grams.roundToInt())) + " " + unitFor(label)

    /** Quick amounts for a fruit: its own natural unit (1 medium banana = 118 g) or cups. */
    fun quickAmounts(food: FoodItem): List<Pair<String, Float>> {
        if (Portions.isSpirit(food)) Portions.shot(food).let { g -> return (1..3).map { n -> (if (n == 1) "1 shot" else "$n shots") to g * n } }
        val label = food.servingLabel
        val byMl = Regex("""\bml\b""", RegexOption.IGNORE_CASE).containsMatchIn(label)
        // Rich foods (peanut butter, oats, seeds, honey) go in by the spoon, not the cup.
        // A counted food (1 roti, 1 slice) stays counted, however rich.
        if (food.kcal100 >= 300f && !food.perItem && Portions.countUnit(food) == null) {
            val d = Portions.density(food).first
            return listOf("1 tsp" to 5f * d, "1 tbsp" to 15f * d, "2 tbsp" to 30f * d)
        }
        return if (!byMl && label.isNotBlank() && food.servingG > 0f) {
            val unit = label.substringBefore('(').trim().removePrefix("1 ").ifBlank { "piece" }
            // "5 cubes" already has a number: say "2 × 5 cubes", not "2 5 cubes".
            (1..3).map { n -> (if (unit.first().isDigit()) "$n × $unit" else "$n ${MealIdeas.plural(unit, n.toFloat())}") to food.servingG * n }
        } else {
            val cup = if (Portions.isDrink(food)) mlToGrams(food, 250f) else Portions.kitchen(food).firstOrNull { it.name == "1 cup" }?.grams ?: 150f
            listOf("30 g" to 30f, "½ cup" to cup / 2f, "1 cup" to cup)
        }
    }

    /** What a different recipe under a name already taken is called: "Aloo sabji 2". The very same recipe keeps its name. */
    fun keepName(food: FoodItem, saved: List<SavedFood>): FoodItem {
        val mine = saved.associateBy { it.key }
        fun same(s: SavedFood): Boolean {
            val old = Recipe.decode(s.recipe)
            val new = food.recipe?.let { Recipe.decode(it.encode()) }
            return if (old != null || new != null) old == new
            else listOf(s.kcal100 to food.kcal100, s.protein100 to food.protein100, s.carbs100 to food.carbs100, s.fat100 to food.fat100).all { (a, b) -> kotlin.math.abs(a - b) < 0.5f }
        }
        return (sequenceOf(food) + (2..99).asSequence().map { food.copy(name = "${food.name} $it") })
            .firstOrNull { f -> mine[f.key].let { it == null || !it.custom || same(it) } } ?: DishShare.freeName(food, mine.keys)
    }

    /** True when a request is for a homemade shake or smoothie, which the builder makes. */
    fun isShake(text: String): Boolean = Regex("""\b(shake|smoothie|smoothy|milkshake|lassi|juice)s?\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
}
