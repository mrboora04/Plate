package com.mrboora.plate.data

import android.content.Context

/**
 * "Foods I don't eat" (Nutrients card, premium): tips never suggest these. Tags and words from
 * assets/foods_i_dont_eat.csv (nutrition thread, Dec 16). A food is hidden when its name has one
 * of the words (whole word where possible) or its Health Canada food group is listed. For a dish,
 * any line matching hides it, whether it's a home recipe or a dish the person made ([Filter]). A food
 * pack says what each of its foods contains. Plate never calls a food "safe".
 */
object FoodsIDontEat {
    data class Tag(val tag: String, val label: String, val allergy: Boolean, val words: List<String>, val groups: Set<String>, val also: List<String>)

    const val ALLERGY_NOTE = "Plate hides foods it knows contain this. Always check the label."
    const val TIPS_NOTE = "Tips never suggest these."

    /** The chips on the card (board NutriLite), each standing for one or more tags. */
    data class Chip(val label: String, val tags: List<String>, val allergy: Boolean = false)
    val CHIPS = listOf(
        Chip("Vegetarian", listOf("vegetarian")),
        Chip("No beef", listOf("no_beef")),
        Chip("No pork", listOf("no_pork")),
        Chip("No dairy", listOf("allergy_milk")),
        Chip("Nut allergy", listOf("allergy_peanut", "allergy_treenut"), allergy = true),
        Chip("Other allergy", emptyList(), allergy = true),
    )
    /** The chips before the first idea. Someone vegetarian who eats no egg has eggs hidden too. */
    val FIRST = listOf(
        Chip("Vegetarian", listOf("vegetarian", "allergy_egg")), Chip("Vegetarian, eats egg", listOf("vegetarian")), Chip("No beef", listOf("no_beef")), Chip("No pork", listOf("no_pork")),
        Chip("Milk", listOf("allergy_milk")), Chip("Peanuts", listOf("allergy_peanut")), Chip("Tree nuts", listOf("allergy_treenut")), Chip("Wheat and gluten", listOf("allergy_wheat")),
    )
    /** Behind "More". */
    val FIRST_MORE = listOf("allergy_sesame", "allergy_egg", "allergy_fish", "allergy_shellfish", "allergy_soy", "allergy_mustard")

    /** One tap on a [FIRST] chip. The two kinds of vegetarian take each other's place. */
    fun first(avoid: Set<String>, chip: Chip): Set<String> = when {
        firstOn(avoid, chip) -> avoid - chip.tags.toSet()
        chip.tags == listOf("vegetarian") -> avoid + "vegetarian" - "allergy_egg"
        else -> avoid + chip.tags
    }
    fun firstOn(avoid: Set<String>, chip: Chip): Boolean = if (chip.tags == listOf("vegetarian")) "vegetarian" in avoid && "allergy_egg" !in avoid else avoid.containsAll(chip.tags)

    /** Only one of the two nuts: "Nut allergy" stands for both, so it needs a name of its own in Profile. */
    fun oneNut(avoid: Set<String>): List<String> = listOf("allergy_peanut", "allergy_treenut").filter { it in avoid }.takeIf { it.size == 1 }.orEmpty()

    /** Shown under "Other allergy". */
    val OTHER = listOf("allergy_sesame", "allergy_egg", "allergy_fish", "allergy_shellfish", "allergy_soy", "allergy_wheat", "allergy_mustard")

    fun parse(lines: Sequence<String>): List<Tag> = lines.drop(1).filter { it.isNotBlank() }.mapNotNull { l ->
        val c = splitCsv(l)
        if (c.size < 6) return@mapNotNull null
        Tag(c[0], c[1], c[2] == "allergy", c[3].split('|').map { it.lowercase() }.filter { it.isNotBlank() },
            c[4].split('|').map { it.trim() }.filter { it.isNotEmpty() }.toSet(), c[5].split('|').filter { it.isNotBlank() })
    }.toList()

    /** Tags in force, with the ones they bring along (vegan → vegetarian). */
    fun expand(chosen: Set<String>, all: List<Tag>): List<Tag> {
        val byTag = all.associateBy { it.tag }
        val out = LinkedHashMap<String, Tag>()
        fun add(t: String) { val x = byTag[t] ?: return; if (out.put(t, x) == null) x.also.forEach(::add) }
        chosen.forEach(::add)
        return out.values.toList()
    }

    /**
     * A food or a home dish: [name], plus each of a dish's lines as (name, CNF group) pairs. A dish is
     * hidden when any of its ingredients is, so "Not sure what to make?" never suggests a paneer dish
     * to someone allergic to milk.
     */
    fun hidesFood(name: String, lines: List<Pair<String, String?>>, group: String?, tags: List<Tag>): Boolean =
        hides(listOf(name), group, tags) || lines.any { (n, g) -> hides(listOf(n), g, tags) }

    /**
     * A dish's lines for [hidesFood]. The food group goes only with the Health Canada name: "boiled_eggs"
     * doesn't start with "egg", so with a group the milk tag would hide it (eggs share milk's group).
     */
    fun linesOf(dish: DishPack.Dish, groupOf: (String) -> String?): List<Pair<String, String?>> =
        dish.lines.flatMap { l -> listOf(l.ingredient.replace('_', ' ') to null, l.plateFood to groupOf(l.plateFood)) }

    private fun hasWord(name: String, w: String): Boolean {
        if (w.endsWith(' ') || w.contains(' ')) return name.contains(w)
        return Regex("(^|[^a-z])" + Regex.escape(w) + "(s|es)?([^a-z]|$)").containsMatchIn(name)
    }

    /**
     * True when [names] (a food's name, or every line of a dish) or [group] (its CNF food group)
     * matches any tag. The milk tag doesn't hide egg rows by group (csv note): those match by name.
     */
    fun hides(names: List<String>, group: String?, tags: List<Tag>): Boolean = tags.any { t ->
        names.any { n -> val low = n.lowercase(); t.words.any { hasWord(low, it) } } ||
            (group != null && group in t.groups && !(t.tag == "allergy_milk" && names.any { it.lowercase().startsWith("egg") }))
    }

    /**
     * The one check behind meal ideas, tips, quick picks, last night's dinner and usuals (nutrition's
     * audit, Dec 28). The lookups are only for finding out what a food is made of.
     */
    class Filter(
        private val tags: List<Tag>,
        /** The Health Canada food group of a name, or null. */
        private val groupOf: (String) -> String?,
        /** Plate's home recipe with this name. */
        private val dish: (String) -> DishPack.Dish? = { null },
        private val packs: () -> List<PackFood> = { emptyList() },
        /** What went into a saved food, by its [FoodItem.key]: a diary row or an older pot doesn't say. */
        private val saved: (String) -> Recipe? = { null },
    ) {
        private val chosen = tags.map { it.tag }.toSet()

        fun hides(f: FoodItem): Boolean {
            if (tags.isEmpty()) return false
            if (Packs.places.any { it.name == f.brand }) return packHides(f)
            if (named(f.name)) return true
            return (f.recipe ?: saved(f.key))?.parts.orEmpty().any { partHides(it.name, 0) }
        }

        private fun named(name: String): Boolean =
            hidesFood(name, dish(name)?.let { linesOf(it, groupOf) }.orEmpty(), groupOf(name), tags)

        private fun marked(p: PackFood): Boolean = p.has == null || p.has.any { it in chosen }
        private fun packFood(name: String): PackFood? = packs().let { all ->
            all.firstOrNull { it.food.name.equals(name.trim(), ignoreCase = true) }
        }

        /** By its marks. One that isn't marked, or isn't on the phone any more, stays hidden. */
        private fun packHides(f: FoodItem): Boolean {
            packFood(f.name)?.let { return marked(it) }
            // "Gehu ki roti with ghee": one row for two foods ([Packs.with]).
            val two = f.name.split(" with ", limit = 2)
            return two.size < 2 || two.any { n -> packFood(n)?.let(::marked) ?: true }
        }

        /** One ingredient of a saved dish. It can be a dish the person made too. */
        private fun partHides(name: String, depth: Int): Boolean {
            if (groupOf(name) == null) packFood(name)?.let { return marked(it) }
            if (named(name)) return true
            return depth < 3 && saved("${name.trim().lowercase()}|homemade")?.parts.orEmpty().any { partHides(it.name, depth + 1) }
        }
    }

    private fun prefs(c: Context) = c.getSharedPreferences("plate_nutrients", Context.MODE_PRIVATE)
    fun chosen(c: Context): Set<String> = prefs(c).getStringSet("avoid", emptySet()).orEmpty()
    /** "Anything you don't eat?" shows once, before the first idea (board FirstMeal); not to someone who has said already. */
    fun asked(c: Context): Boolean = prefs(c).getBoolean("asked", false) || chosen(c).isNotEmpty()
    fun setAsked(c: Context) = prefs(c).edit().putBoolean("asked", true).apply()
    fun save(c: Context, tags: Set<String>) = prefs(c).edit().putStringSet("avoid", tags).apply()
}
