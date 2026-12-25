package com.mrboora.plate.data

/** "Tap the milk name to switch which milk" (board MilkFix): the kinds of milk, yours first. */
object MilkKinds {
    /** Other things called milk: plant drinks, other animals, tins and powder, and drinks made with milk. */
    private val NOT = Regex(
        """\b(almond|oat|soy|soya|coconut|rice|cashew|pea|hemp|goat|sheep|buffalo|camel|human|breast|buttermilk|shake|milkshake|""" +
            """condensed|evaporated|dry|powder|powdered|strawberry|flavours|with|tea|chai|coffee|latte|badam|haldi|turmeric)\b""",
    )
    private val MILK = Regex("""\bmilk\b""")
    private val PERCENT = Regex("""(\d+(?:\.\d+)?)\s*%""")

    /** Health Canada's everyday milks, in the board's order. */
    private val STANDARD = listOf(
        "Milk, fluid, whole, pasteurized, homogenized, 3.25% M.F.", "Milk, fluid, skim, 0.1% M.F.",
        "Milk, fluid, partly skimmed, 1% M.F.", "Milk, fluid, partly skimmed, 2% M.F.",
        "Milk, fluid, chocolate, partly skimmed, 1% M.F.",
    )
    /** The kinds sold in India, in the India food pack: toned first (nutrition's pick, Dec 25). */
    internal val INDIA = listOf(
        "doodh_toned", "doodh_full_cream", "gai_ka_doodh", "bhains_ka_doodh", "doodh_standardised", "doodh_double_toned", "doodh_skimmed",
    )
    private fun indian(food: FoodItem) = food.origin == Sources.PACK && Packs.find(food.key)?.id.let { it in INDIA || it == "doodh_plain" }

    const val USUAL = ", your usual"

    fun isMilk(food: FoodItem): Boolean {
        if (indian(food)) return true
        val n = "${food.name} ${food.brand}".lowercase()
        return !food.perItem && MILK.containsMatchIn(food.name.lowercase()) && !NOT.containsMatchIn(n) && Portions.isDrink(food)
    }

    /**
     * The Health Canada milk that matches a brand's plain milk ("Milk 3.25%" by Gay Lea), for the
     * vitamins a carton's label leaves out. Null for anything else.
     */
    fun twin(name: String, brand: String): String? {
        val n = name.lowercase()
        if (brand.isBlank() || !MILK.containsMatchIn(n) || NOT.containsMatchIn("$n ${brand.lowercase()}")) return null
        val fat = PERCENT.find(n)?.groupValues?.get(1)
        return when {
            "chocolate" in n -> STANDARD[4].takeIf { fat == "1" }
            "skim" in n && "partly" !in n -> STANDARD[1]
            fat == "3.25" || (fat == null && ("whole" in n || "homo" in n)) -> STANDARD[0]
            fat == "2" -> STANDARD[3]
            fat == "1" -> STANDARD[2]
            else -> null
        }
    }

    /** "Milk · 3.25%" in a list of foods; anything that isn't plain milk keeps its own name. */
    fun shortName(food: FoodItem): String =
        if (!isMilk(food) || indian(food)) food.name else kind(food).let { if (it == food.name) it else "Milk · $it" }

    /** A logged row's name: Health Canada's long milk names read "Milk · 3.25%", as in the lists. */
    fun rowName(name: String, brand: String): String {
        if (brand.isNotBlank() || !name.startsWith("Milk, fluid") || NOT.containsMatchIn(name.lowercase())) return name
        val k = kind(FoodItem(name, kcal100 = 0f, protein100 = 0f, carbs100 = 0f, fat100 = 0f, servingG = 0f, servingLabel = ""))
        return if (k == name) name else "Milk · $k"
    }

    /** "3.25% · Gay Lea", "Skim", "Chocolate 1%". */
    fun label(food: FoodItem): String =
        if (indian(food)) food.name else if (food.brand.isBlank() || Sources.platesOwn(food)) kind(food) else "${kind(food)} · ${food.brand}"

    private fun kind(food: FoodItem): String {
        val n = food.name.lowercase()
        val fat = PERCENT.find(n)?.groupValues?.get(1)
        val kind = when {
            "skim" in n && "partly" !in n -> "skim"
            fat != null -> "$fat%"
            "whole" in n -> "whole"
            else -> null
        }
        val words = listOfNotNull("lactose-free".takeIf { "lactose" in n }, "chocolate".takeIf { "chocolate" in n }, kind)
        return if (words.isEmpty()) food.name else words.joinToString(" ").replaceFirstChar { it.uppercase() }
    }

    /**
     * The menu for [food], which stays first in the result (it's the one picked). [mine]: milks the
     * person logged before, most used first. Null when it isn't milk.
     */
    fun of(food: FoodItem, mine: List<FoodItem>, byName: (String) -> FoodItem?, india: Boolean = false): List<Pair<String, FoodItem>>? {
        if (!isMilk(food)) return null
        val yours = mine.filter(::isMilk)
        val sold = if (india || indian(food)) INDIA.mapNotNull { id -> Packs.state.value.foods.firstOrNull { it.id == id }?.food } else emptyList()
        val all = (listOf(food) + yours.take(3) + sold.ifEmpty { STANDARD.mapNotNull(byName) }).distinctBy { label(it) }
        val usual = yours.firstOrNull()?.let(::label)
        return all.map { (label(it) + if (label(it) == usual) USUAL else "") to it }
    }
}
