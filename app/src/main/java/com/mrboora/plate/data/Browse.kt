package com.mrboora.plate.data

import android.content.Context

/** A browsable shelf: restaurant menus, or a group of foods from the Canadian Nutrient File. */
data class Shelf(val title: String, val cnfGroups: Set<String> = emptySet(), val restaurants: Boolean = false)

object Shelves {
    val all = listOf(
        Shelf("Restaurants", restaurants = true),
        Shelf("Drinks", setOf("14")),
        Shelf("Fast food", setOf("21")),
        Shelf("Snacks", setOf("25")),
        Shelf("Meals & dishes", setOf("22")),
        Shelf("Baked goods", setOf("18")),
        Shelf("Sweets", setOf("19")),
        Shelf("Fruit", setOf("9")),
        Shelf("Vegetables", setOf("11")),
        Shelf("Dairy & eggs", setOf("1")),
        Shelf("Meat & poultry", setOf("5", "7", "10", "13", "17")),
        Shelf("Fish & seafood", setOf("15")),
        Shelf("Beans & lentils", setOf("16")),
        Shelf("Nuts & seeds", setOf("12")),
        Shelf("Cereals", setOf("8")),
        Shelf("Grains & pasta", setOf("20")),
        Shelf("Soups & sauces", setOf("6")),
    )

    fun byTitle(title: String) = all.firstOrNull { it.title == title }
}

/**
 * One restaurant chain in Browse. [canadian] is true for Canadian menus; [estimated] when its
 * numbers are estimates (the restaurant publishes none), not official nutrition info.
 */
data class Chain(val name: String, val items: Int, val canadian: Boolean, val estimated: Boolean = false)

/**
 * Restaurant menus from two sources:
 * - canada_restaurants.csv: official Canadian nutrition info from each chain, values per item.
 * - restaurants.csv: USDA FoodData Central SR Legacy (public domain), US recipes, values per 100 g.
 * A chain with a Canadian menu uses only that; USDA items fill in chains without one.
 */
class RestaurantFoods(private val context: Context) {
    @Volatile private var foods: List<Pair<FoodItem, Boolean>>? = null

    /** The person's country ([Country]): its menus come first. Blank or other keeps Plate's old order. */
    @Volatile var country: String = ""
        set(value) { if (field != value) { field = value; foods = null; byKey = null } }

    /** Canada isn't one of the person's countries: leave its menus out altogether. */
    @Volatile var noCanada: Boolean = false
        set(value) { if (field != value) { field = value; foods = null; byKey = null } }

    private fun read(name: String, parse: (String) -> FoodItem?): List<FoodItem> =
        context.assets.open(name).bufferedReader().useLines { lines -> lines.mapNotNull(parse).toList() }

    /** The downloaded menu that was read; a newer one is read without a restart (Boora's Lava Cake Flight, Dec 29). */
    @Volatile var stamp: Long = 0L
        private set

    private fun checkFile() {
        val now = MenuUpdates.localFile(context).let { if (it.exists()) it.lastModified() xor it.length() else 0L }
        if (now != stamp) synchronized(this) { if (now != stamp) { foods = null; byKey = null; stamp = now } }
    }

    private fun load(): List<Pair<FoodItem, Boolean>> = checkFile().let { foods } ?: synchronized(this) {
        foods ?: run {
            val downloaded = MenuUpdates.localFile(context)
            val canada = (if (downloaded.exists()) runCatching {
                downloaded.bufferedReader().useLines { l -> l.mapNotNull(::parseCanadianLine).toList() }
            }.getOrNull()?.takeIf { it.size >= 1000 } else null) ?: read("canada_restaurants.csv", ::parseCanadianLine)
            val us = read("restaurants.csv", ::parseLine)
            pick(canada, us, country).filter { !noCanada || Country.CA !in it.first.countries }
        }.also { foods = it }
    }

    /** Chains with menus from the person's country first (Canadian when unknown), then by number of items. */
    fun chains(): List<Chain> = load().groupBy { it.first.brand }
        .map { (name, items) -> Chain(name, items.size, items.first().second, items.all { it.first.isEstimate }) }
        .sortedWith(compareBy({ if (country == Country.US) it.canadian else !it.canadian }, { it.estimated }, { -it.items }, { it.name }))

    fun names(): List<String> = load().map { "${it.first.brand} ${it.first.name}" }

    @Volatile private var byKey: Map<String, FoodItem>? = null

    /** The current menu entry for a saved food's key, so recents pick up corrected numbers. */
    fun find(key: String): FoodItem? = checkFile().let { byKey }.let { known ->
        (known ?: load().associate { it.first.key to it.first }.also { byKey = it })[key]
    }

    /** Menu items whose names sound like [query] ("mcflury", "doubledouble"). */
    fun soundsLike(query: String, limit: Int = 8): List<FoodItem> =
        load().asSequence().map { it.first }.filter { Spelling.sounds("${it.brand} ${it.name}", query) }.take(limit).toList()

    fun menu(chain: String): List<FoodItem> = load().map { it.first }.filter { it.brand == chain }
        .sortedBy { if (country in Country.WITH_MENUS && country !in it.countries) 1 else 0 }

    fun search(query: String, limit: Int = 30): List<FoodItem> {
        val terms = query.lowercase().replace("'", "").split(' ', ',').filter { it.length > 1 }
        if (terms.isEmpty()) return emptyList()
        // A chain's "sandwich" is what people call a burger (2.15.26 test: "popeyes burger" found
        // nothing, as Popeyes lists Chicken Sandwiches). The word itself still ranks first.
        val alt = terms.map { SAME[it] ?: it }
        // Every word first; close matches (all but one word) after them.
        return load().asSequence().map { it.first }
            .map { f ->
                val hay = "${f.brand} ${f.name}".lowercase().replace("'", "")
                val exact = Spelling.matched(hay, terms)
                val loose = terms.indices.count { i -> Spelling.matched(hay, listOf(terms[i])) == 1 || (alt[i] != terms[i] && Spelling.matched(hay, listOf(alt[i])) == 1) }
                Triple(f, exact, loose)
            }
            .filter { (_, _, loose) -> Spelling.enough(loose, terms.size) }
            // The person's own country's menu first (a Canadian Big Mac for someone in Canada).
            .sortedWith(
                compareBy<Triple<FoodItem, Int, Int>> { if (country in Country.WITH_MENUS && country !in it.first.countries) 1 else 0 }
                    .thenByDescending { it.second }.thenByDescending { it.third }
            )
            .take(limit).map { it.first }.toList()
    }

    companion object {
        /**
         * Which rows to use, tagged with their country, and whether each is a Canadian menu.
         * For CA or US: every row from that country, plus another country's row only when the
         * person's country has no row for the same chain and item (marked by its country, so the
         * list can say "US version"). For anything else, Plate's old rule: a chain with a Canadian
         * menu uses only that, USDA rows fill in the chains without one.
         */
        fun pick(canada: List<FoodItem>, us: List<FoodItem>, country: String): List<Pair<FoodItem, Boolean>> {
            val ca = canada.map { it.copy(countries = setOf(Country.CA)) }
            val usa = us.map { it.copy(countries = setOf(Country.US)) }
            fun same(f: FoodItem) = f.brand.lowercase().replace(Regex("[^a-z0-9]"), "") + "|" + f.name.lowercase().replace(Regex("[^a-z0-9]"), "")
            return when (country) {
                Country.CA -> { val have = ca.map(::same).toSet(); ca.map { it to true } + usa.filter { same(it) !in have }.map { it to false } }
                Country.US -> { val have = usa.map(::same).toSet(); usa.map { it to false } + ca.filter { same(it) !in have }.map { it to true } }
                else -> { val chains = ca.map { it.brand }.toSet(); ca.map { it to true } + usa.filter { it.brand !in chains }.map { it to false } }
            }
        }

        /** Words a menu may use for the same thing. */
        private val SAME = mapOf("burger" to "sandwich", "burgers" to "sandwich", "sandwich" to "burger", "sandwiches" to "burger")

        /** USDA row: chain,item,kcal100,p100,c100,f100,serving_g,serving_label */
        fun parseLine(line: String): FoodItem? {
            val cols = splitCsv(line)
            if (cols.size < 8) return null
            return FoodItem(
                name = cols[1],
                brand = cols[0],
                kcal100 = cols[2].toFloatOrNull() ?: return null,
                protein100 = cols[3].toFloatOrNull() ?: 0f,
                carbs100 = cols[4].toFloatOrNull() ?: 0f,
                fat100 = cols[5].toFloatOrNull() ?: 0f,
                servingG = cols[6].toFloatOrNull() ?: 100f,
                servingLabel = cols[7],
                source = FoodItem.Source.BUILT_IN,
                origin = "USDA",
            )
        }

        /**
         * Canadian row: chain,item,kcal,protein_g,carbs_g,fat_g,serving_g,serving_label,source_url[,basis]
         * (per item). basis "estimate" marks numbers estimated from the dish and serving, not published.
         */
        /** The list's own name for everyday home-style dishes; not a restaurant. */
        const val BOWL_DISHES = "Indian Dishes"
        const val CUP_G = 250f

        fun parseCanadianLine(line: String): FoodItem? {
            val cols = splitCsv(line)
            if (cols.size < 8) return null
            val grams = cols[6].toFloatOrNull()
            val label = cols[7].ifBlank { "1 item" }
            val kcal = cols[2].toFloatOrNull() ?: return null
            val p = cols[3].toFloatOrNull()
            val f = cols[5].toFloatOrNull()
            // A&W publishes calories, protein and fat but not carbs. Energy is about 4 kcal/g protein,
            // 4 kcal/g carbs and 9 kcal/g fat, so the carbs can be worked out from the rest.
            val carbs = cols[4].toFloatOrNull()
                ?: if (p != null && f != null) maxOf(0f, (kcal - 4f * p - 9f * f) / 4f) else null
            val est = cols.getOrNull(9)?.trim()?.equals("estimate", ignoreCase = true) == true
            // Home-style dishes (dal, sabji, curry) are eaten from a bowl, not counted like a burger: weigh them
            // so the bowl, cup and "+ My bowl" choices work (2.16.5 test: Moong Dal only had 0.5×/1×/2×/3×).
            // The row's numbers are for one cup (250 ml). A cup of dal or curry weighs about 250 g, the same as
            // Health Canada's "Dal (lentil curry)", so both say one weight (2.16.5 test: 200 g here, 250 g there).
            if (cols[0] == BOWL_DISHES && label.trim().lowercase().startsWith("1 cup")) {
                val per = 100f / CUP_G
                return FoodItem(
                    name = cols[1], brand = cols[0],
                    kcal100 = kcal * per, protein100 = (p ?: 0f) * per, carbs100 = (carbs ?: 0f) * per, fat100 = (f ?: 0f) * per,
                    servingG = CUP_G, servingLabel = "1 cup (250 ml)", source = FoodItem.Source.BUILT_IN, origin = Sources.PLATE,
                    unknown = buildString { if (p == null) append('p'); if (carbs == null) append('c'); if (f == null) append('f') },
                    estimated = if (est) "kpcf" else "",
                )
            }
            return FoodItem(
                name = cols[1],
                brand = cols[0],
                kcal100 = kcal,
                protein100 = p ?: 0f,
                carbs100 = carbs ?: 0f,
                fat100 = f ?: 0f,
                servingG = 1f,
                servingLabel = if (grams != null) "$label, ${grams.toInt()} g" else label,
                source = FoodItem.Source.BUILT_IN,
                origin = Sources.MENU,
                perItem = true,
                unknown = buildString {
                    if (p == null) append('p')
                    if (carbs == null) append('c')
                    if (f == null) append('f')
                },
                estimated = when {
                    cols.getOrNull(9)?.trim()?.equals("estimate", ignoreCase = true) == true -> "kpcf"
                    cols[4].isBlank() && carbs != null -> "c"
                    else -> ""
                },
            )
        }
    }
}

/** Splits one CSV line, honouring double-quoted fields. */
fun splitCsv(line: String): List<String> {
    val cols = ArrayList<String>(8)
    val sb = StringBuilder()
    var quoted = false
    for (ch in line) {
        when {
            ch == '"' -> quoted = !quoted
            ch == ',' && !quoted -> { cols += sb.toString(); sb.clear() }
            else -> sb.append(ch)
        }
    }
    cols += sb.toString()
    return cols
}
