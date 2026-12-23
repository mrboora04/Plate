package com.mrboora.plate.data

/**
 * The person's own foods (saved and homemade) found by any word, in any order, with small typos:
 * "gajar aloo" and "aloo gajr" both find "Aloo gajar sabji". Search used to need the saved name
 * typed as one piece, so a dish made at home was missed and a request sent instead.
 */
object MyFoods {
    /** How well [query] matches a food named [name] by [brand]: matched words, or 0 for no match. */
    fun score(query: String, name: String, brand: String = ""): Int {
        val terms = terms(query)
        if (terms.isEmpty()) return 0
        val words = Spelling.words("$brand $name").ifEmpty { return 0 }
        val hits = terms.count { t -> words.any { w -> MenuUpdates.closeName(t, w) } }
        return if (Spelling.enough(hits, terms.size)) hits else 0
    }

    /** Words of the query worth matching; a 2-letter word ("dal" is 3) is too short to tell foods apart. */
    private fun terms(query: String): List<String> = Spelling.words(Numbers.ascii(query))

    /**
     * Whether your own food [name] is what was typed, so it goes above everything: the name starts
     * with the first word ("chicken" → "Chicken rice sabji"), or two or more words all match. A word
     * that is only an ingredient ("milk" → "Coffee with sugar, milk 3.25%") puts it after the main
     * matches instead (2.16.8 test: your dishes came before the milk you searched for).
     */
    fun leads(query: String, name: String): Boolean {
        val t = terms(query).ifEmpty { return false }
        val w = Spelling.words(name).ifEmpty { return false }
        if (MenuUpdates.closeName(t[0], w[0])) return true
        return t.size >= 2 && t.all { q -> w.any { MenuUpdates.closeName(q, it) } }
    }

    /**
     * Saved foods matching [query]: more matched words first, then foods the person made, then the
     * most recently used. [saved] is every saved food (a few hundred at most).
     */
    fun search(query: String, saved: List<SavedFood>, limit: Int = 8): List<SavedFood> =
        saved.asSequence()
            .map { it to score(query, it.name, it.brand) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<SavedFood, Int>> { it.second }.thenByDescending { it.first.custom }.thenByDescending { it.first.lastUsed })
            .map { it.first }
            .take(limit)
            .toList()

    /**
     * Meals you made before from the same foods, however they're worded now: "rice with chicken
     * breast and aloo and gajar" is yesterday's "Rice, chicken, carrot & potato" (2.16.12 test).
     */
    fun sameMeal(query: String, saved: List<SavedFood>, parse: (String) -> MixParser.Draft): List<SavedFood> {
        fun foods(text: String): Set<String>? {
            val d = parse(text)
            if (d.template?.nameFromParts != true || d.unknown.isNotEmpty()) return null
            return d.items.map { it.label }.filter { it !in HomeDish.BASE }.toSet().takeIf { it.size >= 2 }
        }
        val typed = foods(query) ?: return emptyList()
        return saved.filter { foods(it.name) == typed }.sortedByDescending { it.lastUsed }
    }

    /**
     * Before a request goes out: a food of the person's own that is the same thing, so they can log
     * theirs instead of waiting. The restaurant box can hold the dish too ("homemade", "mom's"), so
     * both boxes are read; every word of the item has to match.
     */
    fun alreadyHave(restaurant: String, item: String, saved: List<SavedFood>): SavedFood? {
        val itemTerms = terms(item)
        if (itemTerms.isEmpty()) return null
        return saved.asSequence()
            .filter { s ->
                val words = Spelling.words("${s.brand} ${s.name}")
                itemTerms.all { t -> words.any { w -> MenuUpdates.closeName(t, w) } }
            }
            // A restaurant's own item is not "yours" unless the place matches too.
            .filter { s -> s.custom || s.brand.isBlank() || terms(restaurant).any { t -> Spelling.words(s.brand).any { w -> MenuUpdates.closeName(t, w) } } }
            .sortedWith(compareByDescending<SavedFood> { it.custom }.thenByDescending { it.lastUsed })
            .firstOrNull()
    }

    /** Dishes the person made (homemade mixes and foods they typed in), most logged first. */
    fun dishes(saved: List<SavedFood>, timesLogged: Map<String, Int>, limit: Int = 6): List<SavedFood> =
        saved.filter { it.custom }
            .sortedWith(compareByDescending<SavedFood> { timesLogged[countKey(it.name, it.brand)] ?: 0 }.thenByDescending { it.lastUsed })
            .take(limit)

    /**
     * One word typed ("beer"): foods that *are* that thing come first, then the ones where it's only
     * part of another name ("root beer", "Barq's Root Beer"). A food is that thing when the word
     * starts its name or the part after its group ("Beer 6%", "Alcohol, beer, regular"). The food
     * that is just that word comes before all of them ("Banana" before "Banana Skin"), also when
     * it was typed one letter off and no name has the word as typed. Order is otherwise kept.
     * Longer searches are left as they are.
     */
    fun namedFirst(query: String, foods: List<FoodItem>): List<FoodItem> {
        val t = terms(query).singleOrNull() ?: return foods
        fun same(w: String?) = w != null && (w == t || w == t + "s" || t == w + "s")
        // The name's first word, or the first word after a group ("Alcohol, beer, regular").
        // Not "Shake and bake": that's a coating mix, not a shake.
        fun isIt(name: String) = name.lowercase().split(',').take(2).any { part ->
            Spelling.words(part).let { w -> same(w.firstOrNull()) && w.getOrNull(1) != "and" }
        }
        val typo = t.length >= 4 && foods.none { t in it.name.lowercase() }
        fun isJustIt(name: String) = name.trim().lowercase().let { n -> same(n) || (typo && Spelling.distance(t, n) <= 1) }
        val (just, others) = foods.partition { f -> isJustIt(f.name) }
        val (it, rest) = others.partition { f -> isIt(f.name) }
        return just + it + rest
    }

    fun countKey(name: String, brand: String) = "${brand.trim().lowercase()}|${name.trim().lowercase()}"
}
