package com.mrboora.plate.data

/**
 * Where each number comes from (Boora, Dec 9, board 4): one quiet line per row in plain words,
 * and a tag only when something is different from normal.
 */
object Sources {
    const val HEALTH_CANADA = "Health Canada"
    const val MENU = "menu"
    const val PLATE = "Plate"
    /** A place's food pack ([Packs]): worked out from recipes, waiting for someone from there to check. */
    const val PACK = "Food pack"

    /**
     * Answered requests that aren't from a restaurant (a 6% beer, banana skin) sit in the menu file
     * under "Ingredients". That's a filing name, not a place: never show it as a brand.
     */
    const val PLATE_LIST = "Ingredients"
    fun platesOwn(food: FoodItem): Boolean = food.brand == PLATE_LIST

    /** Who measured it: "Health Canada", "Tim Hortons menu", "Open Food Facts", "USDA". Null when unknown. */
    fun measuredBy(food: FoodItem): String? = when {
        food.source == FoodItem.Source.CUSTOM -> "You"
        platesOwn(food) -> "Plate's estimate"
        food.origin == MENU && food.isEstimate -> "Estimated from the dish"
        food.origin == MENU -> "${food.brand} menu"
        food.origin == PLATE -> "Plate's estimate"
        food.origin == PACK -> "Estimate, not checked yet"
        food.origin.isNotBlank() -> food.origin
        else -> null
    }

    /**
     * One plain line naming the real source ("Better words for amounts", Dec 10): "Health Canada
     * values for 2% milk", "From the restaurant's menu", "From the label (Open Food Facts)",
     * "Your recipe", and "Plate's estimate" only for real guesses.
     */
    fun numbersLine(food: FoodItem): String? = when {
        food.origin == "Label" -> "From the label"
        food.source == FoodItem.Source.CUSTOM -> "Your recipe"
        food.origin == PACK -> "Estimate, not checked yet"
        food.isEstimate || food.origin == PLATE -> "Plate's estimate"
        food.origin == MENU -> "From the restaurant's menu"
        food.origin == "Open Food Facts" -> "From the label (Open Food Facts)"
        food.origin == "Health Canada" -> "Health Canada values for ${plainName(food.name)}"
        food.origin.isNotBlank() -> "From ${food.origin}"
        else -> null
    }

    /** "Milk, 2%" → "2% milk", "Cheese, blue" → "blue cheese"; longer names stay as they are. */
    fun plainName(name: String): String {
        val parts = name.replace(Regex("""\([^)]*\)"""), "").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return (if (parts.size == 2) "${parts[1]} ${parts[0]}" else name).lowercase()
    }

    /** The grey line under a search row. */
    fun line(food: FoodItem): String? = when {
        food.origin == "Label" -> "From the label · added by you"
        food.source == FoodItem.Source.CUSTOM -> "Made by you"
        food.origin == "Open Food Facts" -> "From the label · Open Food Facts"
        else -> measuredBy(food)
    }

    /** The row line names the chain itself, so the brand isn't repeated beside the serving. */
    fun namesBrand(food: FoodItem): Boolean = platesOwn(food) || (food.origin == MENU && !food.isEstimate)

    enum class Check { ADDS_UP, LOOKS_OFF, NOT_CHECKED }

    /** Do its calories match its protein, carbs and fat? Only listings from the internet are judged. */
    fun check(food: FoodItem): Check = when {
        food.unknown.isNotEmpty() -> Check.NOT_CHECKED
        NutritionCheck.fit(food.kcal100, food.protein100, food.carbs100, food.fat100) == NutritionCheck.Fit.OK -> Check.ADDS_UP
        // Beer, wine and Plate's own numbers have reasons not to add up (alcohol, fibre); only
        // online listings, typed in by anyone, are called out.
        food.source == FoodItem.Source.ONLINE -> Check.LOOKS_OFF
        else -> Check.NOT_CHECKED
    }

    fun looksOff(food: FoodItem) = check(food) == Check.LOOKS_OFF

    /** Rows whose numbers look off go to the bottom; the rest keep their order. */
    fun offLast(items: List<FoodItem>): List<FoodItem> = items.sortedBy { if (looksOff(it)) 1 else 0 }

    /**
     * One line above the list when the person's country has no menu for what was found:
     * "No Canadian menu for this. Showing the US version, which can differ in size and recipe."
     */
    fun otherCountryNote(rows: List<FoodItem>, user: String): String? {
        if (user.isEmpty()) return null
        if (user !in Country.WITH_MENUS) {
            val from = rows.firstOrNull { Country.versionLabel(it, user) != null }?.countries?.sorted()?.first() ?: return null
            return "Plate has no menus for ${Country.name(user)} yet. Showing the ${adjective(from)} one, which can differ in size and recipe."
        }
        val menus = rows.filter { it.origin == MENU || (it.origin == "USDA" && it.source == FoodItem.Source.BUILT_IN) }
        val foreign = menus.filter { Country.versionLabel(it, user) != null }
        if (foreign.isEmpty()) return null
        // Only when none of the same chains has a row from here.
        val brands = foreign.map { it.brand }.toSet()
        if (menus.any { it.brand in brands && user in it.countries }) return null
        val other = foreign.first().countries.sorted().first()
        return "No ${adjective(user)} menu for this. Showing the $other version, which can differ in size and recipe."
    }

    private fun adjective(code: String) = when (code) { Country.CA -> "Canadian"; Country.US -> "US"; else -> code }
}
