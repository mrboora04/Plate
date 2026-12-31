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

    private const val MILK = "allergy_milk"
    private const val PLANT = "almond|oat|soya?|coconut|cashew|rice|hemp|pea|hazelnut|macadamia|flax"
    private val PLANT_ALL = Regex("\\b(dairy[- ]free|vegan|plant[- ]based)\\b")
    /** "Almond milk chocolate" is milk chocolate with almonds. */
    private val PLANT_MILK = Regex("\\b($PLANT) (milk|drink|beverage)\\b(?! chocolate)|^milk, ?(almond|oat|soya?|coconut|rice)\\b")
    private val PLANT_FAT = Regex("\\b($PLANT) (cream|yogh?o?urt|curd)\\b|\\b($PLANT|peanut|nut|pecan|walnut|pistachio|seed|sunflower|sesame|cocoa|cacao|shea|apple) butter\\b(?! cups?\\b)|^butter, ?(peanut|almond|cocoa|cashew|apple)\\b")
    private val NOT_DAIRY = Regex("\\bbutter (beans?|lettuce)\\b|\\bmilk thistle\\b|\\bcream of (tartar|wheat)\\b|\\bcream soda\\b|\\bcream[- ]style\\b|\\bbean curd\\b|\\b(no|without|w/o) (milk|cheese|butter|cream|dairy|yogh?o?urt|ghee|paneer)\\b")
    private val MADE_WITH_MILK = Regex("\\b(latte|cappuccino|macchiato|flat white|mocha|frappuccino|milkshake|shake|hot chocolate|masala chai)s?\\b")

    /** [name] in small letters without what only sounds like dairy: peanut butter, oat milk, cocoa butter, "no cheese". */
    internal fun withoutPlantMilk(name: String): String {
        val low = name.lowercase()
        if (PLANT_ALL.containsMatchIn(low)) return ""
        val rest = low.replace(PLANT_MILK, " ")
        // An oat milk latte has no other milk in it.
        return (if (rest != low) rest.replace(MADE_WITH_MILK, " ") else rest).replace(PLANT_FAT, " ").replace(NOT_DAIRY, " ")
    }

    const val HAS_DAIRY = "Has dairy"
    const val USUALLY_DAIRY = "Usually has dairy"
    const val READ_LABEL = "Plate can\u2019t check every food. Read the label."
    const val LEFT_OUT = "Dishes that usually have dairy are left out. Search still finds them."

    /** What Add food needs to know about foods someone doesn't eat (board HasDairy). Nothing is blocked. */
    class Avoids(
        /** The quiet line under a food: [HAS_DAIRY], [USUALLY_DAIRY] or nothing. */
        val line: (FoodItem) -> String?,
        /** An allergy was picked: results say to read the label. */
        val allergy: Boolean,
        private val chosen: Set<String>,
    ) {
        val dairy: Boolean get() = MILK in chosen
        /** Left out of the "Ate out" suggestions. A dish that isn't marked isn't suggested either. */
        fun leavesOut(p: PackFood): Boolean = p.has == null || p.has.any { it in chosen }
    }

    /**
     * True when an allergy was picked, not only a diet. "No dairy" on Profile and "Milk" in the first question
     * share a tag, so [milkAllergy] says which it was. No eggs for a vegetarian is a diet too.
     */
    fun allergic(avoid: Set<String>, milkAllergy: Boolean): Boolean =
        avoid.any { it.startsWith("allergy_") && it != MILK && !(it == "allergy_egg" && "vegetarian" in avoid) } || (milkAllergy && MILK in avoid)

    /**
     * True when [names] (a food's name, or every line of a dish) or [group] (its CNF food group)
     * matches any tag. The milk tag doesn't hide egg rows by group (csv note): those match by name.
     */
    fun hides(names: List<String>, group: String?, tags: List<Tag>): Boolean = tags.any { t ->
        names.any { n -> val low = if (t.tag == MILK || t.tag == "vegan") withoutPlantMilk(n) else n.lowercase(); t.words.any { hasWord(low, it) } } ||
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

        /** "Has dairy" when the food says so itself or its own recipe has it, "Usually has dairy" for a home dish. */
        fun dairyLine(f: FoodItem): String? {
            val milk = tags.filter { it.tag == MILK }.ifEmpty { return null }
            if (Packs.places.any { it.name == f.brand }) {
                val foods = packFood(f.name)?.let(::listOf) ?: f.name.split(" with ", limit = 2).mapNotNull(::packFood)
                if (foods.any { it.has != null }) return USUALLY_DAIRY.takeIf { foods.any { MILK in it.has.orEmpty() } }
            }
            dish(f.name)?.takeIf { f.brand.isBlank() || it.region == f.brand }?.let { d ->
                return USUALLY_DAIRY.takeIf { hidesFood(f.name, linesOf(d, groupOf), null, milk) }
            }
            val parts = (f.recipe ?: saved(f.key))?.parts.orEmpty()
            return HAS_DAIRY.takeIf { hides(listOf(f.name), groupOf(f.name).takeIf { f.brand.isBlank() }, milk) || parts.any { partHasMilk(it.name, 0, milk) } }
        }

        private fun partHasMilk(name: String, depth: Int, milk: List<Tag>): Boolean {
            if (groupOf(name) == null) packFood(name)?.has?.let { return MILK in it }
            if (hidesFood(name, dish(name)?.let { linesOf(it, groupOf) }.orEmpty(), groupOf(name), milk)) return true
            return depth < 3 && saved("${name.trim().lowercase()}|homemade")?.parts.orEmpty().any { partHasMilk(it.name, depth + 1, milk) }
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
    fun save(c: Context, tags: Set<String>) = prefs(c).edit().putStringSet("avoid", tags).apply { if (MILK !in tags) remove("milk_allergy") }.apply()
    /** "Milk" was picked in the first question, next to the nuts and wheat. */
    fun milkAllergy(c: Context): Boolean = prefs(c).getBoolean("milk_allergy", false)
    fun setMilkAllergy(c: Context) = prefs(c).edit().putBoolean("milk_allergy", true).apply()
}
