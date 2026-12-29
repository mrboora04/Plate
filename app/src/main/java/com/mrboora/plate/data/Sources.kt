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
        food.source == FoodItem.Source.CUSTOM && CountedDish.ordered(food.name, food.brand) -> "Plate's estimate"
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

    /** The small grey mark on a search row (board WhoAdded): who added it, in a word or two. */
    fun mark(food: FoodItem): String? = when {
        food.origin == "Label" || food.source == FoodItem.Source.CUSTOM -> "@you"
        platesOwn(food) -> "@request"
        food.origin == PACK -> "@" + food.brand.lowercase().replace(" ", "").ifEmpty { "plate" }
        food.origin == MENU -> if (food.isEstimate) "estimate" else "menu"
        food.origin == PLATE -> "@plate"
        food.origin.isNotBlank() -> food.origin
        // A saved copy forgets its source; paneer's licence line has to stay one tap away.
        credit(food) != null -> "@plate"
        else -> null
    }

    /** Behind the mark: who, how the numbers were made, and how far to trust them. Never who asked for it. */
    fun about(food: FoodItem): Triple<String, String, String> = when {
        food.origin == "Label" -> Triple("Added by you", "You copied this from the label.", "Only you see it, unless you ask us to add it for everyone.")
        food.source == FoodItem.Source.CUSTOM && CountedDish.ordered(food.name, food.brand) -> Triple("Added by you", "An estimate, from the size, crust and toppings you picked.", "Only you see it.")
        food.source == FoodItem.Source.CUSTOM && food.brand == "Homemade" -> Triple("Made by you", "Plate added up what you put in it.", "Only you see it.")
        food.source == FoodItem.Source.CUSTOM -> Triple("Added by you", "You typed these numbers in.", "Only you see it, unless you ask us to add it for everyone.")
        platesOwn(food) -> Triple("Asked for by someone using Plate", "The numbers are Plate's estimate.", "We never show who asked.")
        food.origin == PACK && Packs.find(food.key)?.from == "label" -> Triple("From the ${food.brand} foods", "Copied from the brand's label. Not checked against a real packet yet.", "Labels change, so check it against yours.")
        food.origin == PACK -> Triple("From the ${food.brand} foods", "Worked out from a home recipe or a food table, so it is an estimate. Nobody from there has checked it yet.", "It changes from home to home. Change the amount to match yours.")
        food.brand == RestaurantFoods.BOWL_DISHES -> Triple("Plate's estimate", "Worked out from the usual recipe and a one-cup serving.", "It changes from home to home. Change the amount to match yours.")
        food.origin == MENU && food.isEstimate -> Triple("Estimated from the dish", "${food.brand} publishes no numbers, so Plate worked them out from the dish and its size.", "Treat it as a close guess.")
        food.origin == MENU -> Triple("${food.brand} menu", "From the restaurant's own nutrition page.", "Plate uses these numbers as they are.")
        food.origin == PLATE || (food.origin.isBlank() && credit(food) != null) -> Triple("Plate's estimate", "Worked out by Plate from similar foods.", "Treat it as a close guess.")
        food.origin == "Open Food Facts" -> Triple("Open Food Facts", "Copied from the label by people using that site.", if (looksOff(food)) "These numbers don't add up. Check the label." else "Labels change, so check it against yours.")
        food.origin == HEALTH_CANADA -> Triple("Health Canada", "From the government food list that ships with Plate.", "Plate uses these numbers as they are.")
        food.origin == "USDA" -> Triple("USDA", "From the US government's food list.", if (looksOff(food)) "These numbers don't add up. Check the label." else "Plate uses these numbers as they are.")
        else -> Triple(food.origin, "The numbers come from ${food.origin}.", "Plate uses these numbers as they are.")
    }

    /** A line some numbers must carry by their licence, and the page it links to. */
    data class Credit(val why: String, val text: String, val link: String)

    /** Paneer's iron, fibre and vitamins are from the UK's CoFID 2021, so paneer and every dish with it name the licence. */
    fun credit(food: FoodItem): Credit? = when {
        (food.origin == PACK && Packs.find(food.key)?.credit == "cofid") || withPaneer(food) -> Credit(
            "Paneer's vitamin and mineral numbers use a UK government food table.",
            "Contains public sector information licensed under the Open Government Licence v3.0.",
            "https://www.nationalarchives.gov.uk/doc/open-government-licence/version/3/",
        )
        else -> null
    }

    /** Plate's everyday paneer, or a dish built with it, showing its vitamins. */
    private fun withPaneer(food: FoodItem): Boolean = food.micros.isNotEmpty() && food.origin != PACK && when (food.source) {
        FoodItem.Source.CUSTOM -> food.recipe?.parts.orEmpty().any { it.name.contains("paneer", ignoreCase = true) }
        else -> food.name == "Paneer" && food.brand.isBlank()
    }

    /** The source in one plain line. */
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
