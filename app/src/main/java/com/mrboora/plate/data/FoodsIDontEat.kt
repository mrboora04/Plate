package com.mrboora.plate.data

import android.content.Context

/**
 * "Foods I don't eat" (Nutrients card, premium): tips never suggest these. Tags and words from
 * assets/foods_i_dont_eat.csv (nutrition thread, Dec 16). A food is hidden when its name has one
 * of the words (whole word where possible) or its Health Canada food group is listed. For a dish,
 * any line matching hides it. Plate never calls a food "safe".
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

    private fun prefs(c: Context) = c.getSharedPreferences("plate_nutrients", Context.MODE_PRIVATE)
    fun chosen(c: Context): Set<String> = prefs(c).getStringSet("avoid", emptySet()).orEmpty()
    fun save(c: Context, tags: Set<String>) = prefs(c).edit().putStringSet("avoid", tags).apply()
}
