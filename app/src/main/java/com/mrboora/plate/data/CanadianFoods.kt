package com.mrboora.plate.data

import android.content.Context

/**
 * Health Canada's Canadian Nutrient File (2026), bundled as a compact CSV in assets.
 * Contains information licensed under the Open Government Licence – Canada.
 * Values are per 100 g; the serving is the food's first household measure.
 */
class CanadianFoods(private val context: Context) {
    @Volatile private var entries: List<Pair<FoodItem, String>>? = null

    private fun load(): List<Pair<FoodItem, String>> = entries ?: synchronized(this) {
        entries ?: context.assets.open("cnf_foods.csv").bufferedReader().useLines { lines ->
            lines.mapNotNull(::parseEntry).toList()
        }.also { entries = it }
    }

    fun names(): List<String> = load().map { it.first.name }

    fun search(query: String, limit: Int = 40): List<FoodItem> = rank(load().map { it.first }, query, limit)

    /** Foods whose names sound like [query], the shortest names first. */
    fun soundsLike(query: String, limit: Int = 8): List<FoodItem> =
        load().map { it.first }.filter { Spelling.sounds(it.name, query) }.sortedBy { it.name.length }.take(limit)

    /** The food with exactly this Health Canada name. */
    fun byName(name: String): FoodItem? = load().firstOrNull { it.first.name == name }?.first

    /** Foods whose names start with [prefix], e.g. every "Egg, chicken" entry. */
    fun startingWith(prefix: String): List<FoodItem> = load().map { it.first }.filter { it.name.startsWith(prefix) }

    /** The Health Canada food group of the food with exactly this name, or null. */
    fun groupOf(name: String): String? = groups[name]
    private val groups: Map<String, String> by lazy { load().associate { it.first.name to it.second } }

    /** All foods in the given food groups, alphabetically. */
    fun inGroups(groups: Set<String>): List<FoodItem> =
        load().filter { it.second in groups }.map { it.first }.sortedBy { it.name }

    companion object {
        fun parseEntry(line: String): Pair<FoodItem, String>? {
            val cols = splitCsv(line)
            if (cols.size < 7) return null
            val item = FoodItem(
                name = cols[0],
                kcal100 = cols[1].toFloatOrNull() ?: return null,
                protein100 = cols[2].toFloatOrNull() ?: 0f,
                carbs100 = cols[3].toFloatOrNull() ?: 0f,
                fat100 = cols[4].toFloatOrNull() ?: 0f,
                servingG = cols[5].toFloatOrNull() ?: 100f,
                servingLabel = cols[6],
                source = FoodItem.Source.BUILT_IN,
                origin = Sources.HEALTH_CANADA,
                countries = setOf(Country.CA),
                // Optional 9th column: vitamins and minerals per 100 g ("fibre=2.5;vitC=12").
                micros = Micro.decode(cols.getOrElse(8) { "" }),
            )
            return item to cols.getOrElse(7) { "" }
        }

        fun parseLine(line: String): FoodItem? = parseEntry(line)?.first

        private val COOKED = Regex("""\b(boiled|cooked|baked|steamed|roasted|broiled|toasted|braised)\b""")

        /** For a builder: cooked forms before raw ones. Fruit (food group 9) is eaten raw, so it keeps its order. */
        fun cookedFirst(foods: List<FoodItem>, query: String, groupOf: (String) -> String?): List<FoodItem> {
            val first = query.lowercase().split(' ', ',').firstOrNull { it.isNotBlank() } ?: return foods
            return foods.sortedBy { f ->
                val n = f.name.lowercase()
                (if (n.startsWith(first)) 0 else 2) + (if (groupOf(f.name) == "9" || COOKED.containsMatchIn(n)) 0 else 1)
            }
        }

        /**
         * Every query word, or all but one for 3+ words (full matches first). Foods whose name starts with the first word rank first,
         * then raw/plain foods, then shorter (more general) names.
         */
        /** Words that make a food a less usual pick when the search didn't name them. */
        private val UNUSUAL = setOf("sheep", "goat", "human", "breast", "buffalo", "camel", "dry", "powder", "powdered",
            "condensed", "evaporated", "imitation", "unfortified", "infant", "formula")

        fun unusual(name: String): Boolean = Spelling.words(name).any { it in UNUSUAL }

        /** For a plain "milk" search: plain milk before chocolate, strawberry or buttermilk. */
        private val FLAVOURED = setOf("chocolate", "strawberry", "flavours", "flavoured", "flavored", "buttermilk", "vanilla", "eggnog")
        fun flavoured(name: String, terms: List<String>): Boolean =
            terms.none { it in FLAVOURED } && Spelling.words(name).any { it in FLAVOURED }

        fun rank(foods: List<FoodItem>, query: String, limit: Int): List<FoodItem> {
            val terms = query.lowercase().split(' ', ',').filter { it.length > 1 }
            if (terms.isEmpty()) return emptyList()
            return foods.asSequence()
                .map { it to it.name.lowercase() }
                .map { (f, n) -> Triple(f, n, Spelling.matched(n, terms)) }
                .filter { (_, _, score) -> Spelling.enough(score, terms.size) }
                .map { (f, n, score) -> (f to n) to score }
                .sortedWith(
                    compareByDescending<Pair<Pair<FoodItem, String>, Int>> { it.second }
                        // "Almond beverage" before "almond and coconut beverage".
                        .thenBy { if (terms.last() != "beverage" || terms.joinToString(" ") in it.first.second) 0 else 1 }
                        // "Milk, fluid…" before "Milkshake…": the first word itself, then a name that starts with it.
                        .thenBy { val n = it.first.second; if (Spelling.words(n).firstOrNull() == terms[0]) 0 else if (n.startsWith(terms[0])) 1 else 2 }
                        // Everyday versions before sheep, goat, breast milk or powders (2.16.5 test: "milk").
                        .thenBy { if (unusual(it.first.second)) 2 else if (flavoured(it.first.second, terms)) 1 else 0 }
                        // Whole words only: "strawberry" isn't raw.
                        .thenBy { if (Spelling.words(it.first.second).any { w -> w == "raw" || w == "plain" }) 0 else 1 }
                        .thenBy { it.first.second.length }
                )
                .take(limit)
                .map { it.first.first }
                .toList()
        }
    }
}
