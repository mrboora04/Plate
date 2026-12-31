package com.mrboora.plate.data

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * "Change any dish your way" (Boora, Dec 9): a burger in a lettuce wrap with no mayo, a burrito
 * with extra cheese. Each dish's parts and what a change does live in assets/dish_parts.txt, so a
 * new dish or a better number is a line of data, not code. Every number is an estimate (≈).
 */
object YourWay {

    /** Calories and macros for a serving, or a change to one. */
    data class Nut(val kcal: Float, val protein: Float, val carbs: Float, val fat: Float, /** Calories of what has no protein, carbs or fat number. */ val missing: Map<Char, Float> = emptyMap()) {
        operator fun plus(o: Nut) = Nut(kcal + o.kcal, protein + o.protein, carbs + o.carbs, fat + o.fat, (missing.keys + o.missing.keys).associateWith { (missing[it] ?: 0f) + (o.missing[it] ?: 0f) })
        operator fun times(k: Float) = Nut(kcal * k, protein * k, carbs * k, fat * k, missing.mapValues { it.value * k })
        /** As [Mix.Totals.unknown]. */
        val unknown: String get() = "pcf".filter { (missing[it] ?: 0f) > Mix.MISSING_SHARE * kcal }
        /** Never below nothing: taking the bun off a small sandwich can't make it negative. */
        fun atLeastZero() = Nut(max(0f, kcal), max(0f, protein), max(0f, carbs), max(0f, fat), missing)

        companion object {
            val ZERO = Nut(0f, 0f, 0f, 0f)
            fun parse(s: String): Nut {
                val v = s.split(',').map { it.trim().toFloatOrNull() ?: 0f } + List(4) { 0f }
                return Nut(v[0], v[1], v[2], v[3])
            }
            fun of(food: FoodItem, amount: Float): Nut {
                val w = Portions.weight(food, amount)
                return Nut(food.kcalFor(w), food.proteinFor(w), food.carbsFor(w), food.fatFor(w), food.unknown.associateWith { food.kcalFor(w) })
            }
        }
    }

    data class Option(val label: String, val change: Nut, val words: List<String>, val short: String?)

    /**
     * One line of the Change it screen: Bun (Bun / Lettuce), Mayo (Yes / No), or for a
     * build-your-own dish a filling (off, on, extra).
     */
    data class Part(val name: String, val words: List<String>, val options: List<Option>, val usual: Int, val fill: Boolean = false, val group: String = "")

    data class Dish(
        val id: String,
        val title: String,
        val words: List<String>,
        val unit: String,
        /** The whole dish as usually served: for build-your-own, the base plus the usual fillings. */
        val usual: Nut,
        val parts: List<Part>,
        val sizes: List<Pair<String, Float>> = emptyList(),
        val usualSize: Int = 0,
        /** Menu items' own names ("big mac", "mcdouble"): typing one means that chain's row, not a generic dish. */
        val names: List<String> = emptyList(),
    ) {
        /** Burrito, bowl, salad, sub: a pile of fillings, shown as chips. */
        val build: Boolean get() = parts.any { it.fill }
    }

    /** What's picked: an option per part, a size, and anything added. */
    data class Choice(val picks: Map<String, Int>, val size: Int, val added: List<Pair<String, Nut>> = emptyList())

    fun usualChoice(d: Dish) = Choice(d.parts.associate { it.name to it.usual }, d.usualSize)

    /** The dish's numbers with [choice], starting from [base] (a restaurant's own numbers) or the usual estimate. */
    fun total(d: Dish?, choice: Choice, base: Nut? = null): Nut {
        val start = base ?: d?.usual ?: Nut.ZERO
        var n = start
        d?.parts?.forEach { p -> p.options.getOrNull(choice.picks[p.name] ?: p.usual)?.let { n += it.change } }
        val size = d?.sizes?.getOrNull(choice.size)?.second ?: 1f
        val usualSize = d?.sizes?.getOrNull(d.usualSize)?.second ?: 1f
        n = n.atLeastZero() * (size / usualSize)
        return choice.added.fold(n) { acc, a -> acc + a.second }
    }

    /** Plain words for each change from the usual: "Lettuce instead of bun", "No mayo", "Extra cheese". */
    fun changes(d: Dish, choice: Choice): List<String> = buildList {
        d.sizes.getOrNull(choice.size)?.takeIf { choice.size != d.usualSize }?.let { add(it.first) }
        d.parts.forEach { p ->
            val i = choice.picks[p.name] ?: p.usual
            if (i == p.usual) return@forEach
            val o = p.options[i]
            add(
                when {
                    p.fill -> when (o.label) { "Off" -> "No ${p.name.lowercase()}"; "Extra" -> "Extra ${p.name.lowercase()}"; else -> "+ ${p.name}" }
                    o.label in setOf("No", "Yes", "Extra", "Less", "More") -> when (o.label) {
                        "Yes" -> "+ ${p.name}"
                        else -> "${o.label} ${p.name.lowercase()}"
                    }
                    o.label.first().isDigit() -> o.short?.replaceFirstChar { it.uppercase() } ?: "${o.label} × ${p.name.lowercase()}"
                    else -> "${o.label} instead of ${p.options[p.usual].label.lowercase()}"
                }
            )
        }
        choice.added.forEach { add("+ ${it.first}") }
    }

    /**
     * A short name in the person's words, never a list of ingredients: "My burger, lettuce wrap".
     * One change at most; the person can call it anything.
     */
    fun suggestName(d: Dish?, baseName: String, choice: Choice): String {
        val what = d?.title?.lowercase() ?: baseName.lowercase()
        // A build-your-own dish is named by what's in it ("with beef"), not by what was taken out.
        val order = d?.parts?.sortedBy { p -> if (d.build && (choice.picks[p.name] ?: p.usual) == 0) 1 else 0 }
        val first = order?.firstNotNullOfOrNull { p ->
            val i = choice.picks[p.name] ?: p.usual
            if (i == p.usual) null else p.options[i].short
                ?: changes(d, Choice(mapOf(p.name to i), d.usualSize)).firstOrNull()?.lowercase()?.replace(Regex("^\\+ "), "with ")
        }
        return "My $what" + if (first != null) ", $first" else ""
    }

    // ---- reading what was typed ----

    /**
     * [leftover]: the words that are neither the dish nor a change ("popeyes"). [rest]: what was
     * typed without the changes ("popeyes chicken sandwich"), for finding the menu row itself.
     */
    data class Reading(val dish: Dish, val choice: Choice, val changes: List<String>, val leftover: String, val rest: String = "", val named: String? = null)

    private val GENERIC = Regex("""\b(?:no|without|hold the|hold|skip the|skip|extra|less|add)\s+[a-z]+""")

    /**
     * The search words without the changes: "mcdouble no cheese" searches "mcdouble", "big mac no
     * pickles" searches "big mac" (2.15.28 test: the change words found Domino's cheese pizza, or
     * nothing). Dishes Plate knows lose exactly the phrases read as changes; others lose "no X",
     * "extra X" and the like.
     */
    fun withoutChanges(text: String, dishes: List<Dish>): String {
        read(text, dishes)?.let { r -> if (r.changes.isNotEmpty()) return r.rest }
        val t = norm(text).trim()
        return GENERIC.replace(t, " ").replace(Regex(" +"), " ").trim().ifEmpty { t }
    }

    private val NO = listOf("no", "without", "hold the", "hold", "skip the", "skip", "minus", "remove")
    private val EXTRA = listOf("extra", "double", "more", "lots of", "add extra")
    private val LESS = listOf("less", "light", "a little", "half")
    private val WITH = listOf("with", "add", "plus")

    private fun norm(s: String) = " " + Numbers.ascii(s).lowercase().replace(Regex("[^a-z0-9%]+"), " ").trim() + " "

    /** The dish named in [text], if any: the one whose word isn't just part of another dish's change ("lettuce wrap"). */
    fun dishFor(text: String, dishes: List<Dish>): Dish? {
        val t = norm(text)
        val found = dishes.mapNotNull { d -> d.words.filter { t.contains(" $it ") }.maxByOrNull { it.length }?.let { d to it } }
        if (found.size <= 1) return found.firstOrNull()?.first
        val kept = found.filter { (d, w) ->
            found.none { (o, _) -> o != d && o.parts.flatMap { p -> p.options.flatMap { it.words } }.any { it.contains(w) && t.contains(" $it ") } }
        }
        return (kept.ifEmpty { found }).maxByOrNull { it.second.length }?.first
    }

    /** Reads "burger lettuce wrap no mayo": the dish and every change typed. Null when no dish is named. */
    fun read(text: String, dishes: List<Dish>): Reading? {
        val d = dishFor(text, dishes) ?: return null
        var t = norm(text)
        val picks = usualChoice(d).picks.toMutableMap()
        var size = d.usualSize
        val named = mutableSetOf<String>()
        fun take(phrase: String) { t = t.replaceFirst(" $phrase ", " ") }

        d.sizes.forEachIndexed { i, (label, _) ->
            val w = label.lowercase().removeSuffix("*")
            if (t.contains(" $w ")) { size = i; take(w) }
        }
        // Whole phrases a choice is known by first ("lettuce wrap", "double patty", "grilled").
        d.parts.forEach { p ->
            p.options.forEachIndexed { i, o -> o.words.sortedByDescending { it.length }.firstOrNull { t.contains(" $it ") }?.let { picks[p.name] = i; take(it) } }
        }
        // Then "no mayo", "extra cheese", "less sauce", "with guac".
        d.parts.forEach { p ->
            for (w in p.words.sortedByDescending { it.length }) {
                fun after(verbs: List<String>) = verbs.sortedByDescending { it.length }.firstOrNull { v -> t.contains(" $v $w ") }
                val i = when {
                    after(NO) != null -> { take("${after(NO)} $w"); p.options.indexOfFirst { it.label == "No" || it.label == "Off" } }
                    after(EXTRA) != null -> { take("${after(EXTRA)} $w"); p.options.indexOfFirst { it.label == "Extra" || it.label == "More" || it.label == "2" } }
                    after(LESS) != null -> { take("${after(LESS)} $w"); p.options.indexOfFirst { it.label == "Less" } }
                    after(WITH) != null -> { take("${after(WITH)} $w"); p.options.indexOfFirst { it.label == "On" || it.label == "Yes" } }
                    // A filling named on its own ("burrito chicken guac") is in it.
                    p.fill && t.contains(" $w ") -> { take(w); p.options.indexOfFirst { it.label == "On" } }
                    else -> -1
                }
                if (i >= 0) {
                    // "with guac" on a filling that's already in it stays as usual, not extra.
                    if (!(p.fill && p.options[i].label == "On" && p.options[p.usual].label == "On")) picks[p.name] = i
                    // "Beef burrito": beef takes the usual chicken's place.
                    if (p.fill && p.group.isNotEmpty() && p.options[i].label != "Off") named += p.name
                    break
                }
            }
        }
        // "with no pickle" must not leave "with" behind: "big mac with" found "without Big Mac Sauce".
        val rest = t.trim().replace(Regex(" +"), " ").replace(Regex("( (with|and|but))+$"), "")
        d.parts.filter { it.fill && it.group.isNotEmpty() && it.name !in named && named.any { n -> d.parts.first { p -> p.name == n }.group == it.group } }
            .forEach { picks[it.name] = 0 }
        val choice = Choice(picks, size)
        var left = t
        d.words.sortedByDescending { it.length }.forEach { left = left.replace(" $it ", " ") }
        d.words.flatMap { it.split(' ') }.distinct().forEach { left = left.replace(" $it ", " ") }
        listOf("instead of", "your way", "my way", "and", "with", "in", "a", "an", "the", "of").forEach { left = left.replace(" $it ", " ") }
        val menuName = d.names.filter { norm(text).contains(" $it ") }.maxByOrNull { it.length }
        return Reading(d, choice, changes(d, choice), left.trim().replace(Regex(" +"), " "), rest, menuName)
    }

    /**
     * The menu row a reading is about: "popeyes chicken sandwich no mayo" → Popeyes' row, "big mac
     * no pickles" → the Big Mac. A bare "burger lettuce wrap" stays Plate's usual burger.
     */
    fun rowFor(r: Reading, rows: List<FoodItem>, dishes: List<Dish>): FoodItem? {
        val restWords = Spelling.words(r.rest)
        return rows.firstOrNull { f ->
            dishOf(f, dishes) == r.dish && (
                (r.named != null && norm(f.name).contains(" ${r.named} ")) ||
                    (r.leftover.isNotBlank() && restWords.isNotEmpty() && MyFoods.score(r.rest, f.name, f.brand) >= restWords.size)
                )
        }
    }

    /** The dish a food is, from its name: "Chicken sandwich" at Popeyes, "Chicken burrito bowl". */
    fun dishOf(food: FoodItem, dishes: List<Dish>): Dish? = dishFor(food.name, dishes)

    /** The food to log: one item, per-item numbers, marked as an estimate. */
    fun food(name: String, brand: String, unit: String, n: Nut): FoodItem = FoodItem(
        name = name.trim(), brand = brand,
        kcal100 = n.kcal.roundToInt().toFloat(), protein100 = n.protein, carbs100 = n.carbs, fat100 = n.fat,
        servingG = 0f, servingLabel = "1 $unit", source = FoodItem.Source.CUSTOM, perItem = true, estimated = "k", unknown = n.unknown,
    )

    /**
     * The brand line for a kept version: the dish word when the person's name doesn't have it, so
     * search still finds "Nani's special" by "burger".
     */
    fun brandFor(name: String, d: Dish?): String {
        if (d == null) return "Your way"
        val words = Spelling.words(name).toSet()
        return if (d.words.any { w -> Spelling.words(w).all { it in words } }) "Your way" else d.title
    }

    // ---- the data file ----

    fun parse(text: String): List<Dish> {
        data class Draft(
            val id: String, val title: String, val words: List<String>, val unit: String, var usual: Nut?,
            val parts: MutableList<Part> = mutableListOf(), var sizes: List<Pair<String, Float>> = emptyList(),
            var usualSize: Int = 0, var base: Nut = Nut.ZERO, val names: List<String> = emptyList(),
        )
        val drafts = linkedMapOf<String, Draft>()
        fun list(s: String) = s.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val f = line.split('|')
            when (f[0]) {
                "dish" -> drafts[f[1]] = Draft(f[1], f[2], list(f[3]).map { norm(it.removePrefix("=")).trim() }, f[4], f.getOrNull(5)?.takeIf { it.isNotBlank() }?.let(Nut::parse),
                    names = list(f[3]).filter { it.startsWith("=") }.map { norm(it.removePrefix("=")).trim() })
                "base" -> drafts[f[1]]?.base = Nut.parse(f[2])
                "size" -> drafts[f[1]]?.let { d ->
                    val all = f[2].split(';').map { it.trim() }
                    d.sizes = all.map { s -> s.substringBefore('=').removeSuffix("*").trim() to (s.substringAfter('=').toFloatOrNull() ?: 1f) }
                    d.usualSize = all.indexOfFirst { it.substringBefore('=').trim().endsWith("*") }.coerceAtLeast(0)
                }
                "part" -> drafts[f[1]]?.let { d ->
                    var usual = 0
                    val options = f[4].split(';').mapIndexed { i, o ->
                        val labelPart = o.substringBefore('=').trim()
                        if (labelPart.endsWith("*")) usual = i
                        val rest = o.substringAfter('=', "0")
                        val short = rest.substringAfter('#', "").trim().ifEmpty { null }
                        val words = list(rest.substringBefore('#').substringAfter('@', ""))
                        Option(labelPart.removeSuffix("*").trim(), Nut.parse(rest.substringBefore('#').substringBefore('@')), words, short)
                    }
                    d.parts += Part(f[2], list(f[3]), options, usual)
                }
                "fill" -> drafts[f[1]]?.let { d ->
                    val n = Nut.parse(f[4])
                    val on = f.getOrNull(5)?.trim() == "on"
                    val options = if (on) listOf(Option("Off", n * -1f, emptyList(), null), Option("On", Nut.ZERO, emptyList(), null), Option("Extra", n, emptyList(), null))
                    else listOf(Option("Off", Nut.ZERO, emptyList(), null), Option("On", n, emptyList(), null), Option("Extra", n * 2f, emptyList(), null))
                    d.parts += Part(f[2], list(f[3]), options, if (on) 1 else 0, fill = true, group = f.getOrNull(6)?.trim().orEmpty())
                }
            }
        }
        return drafts.values.map { d ->
            // Build-your-own: the usual dish is the base plus the fillings that are in it by default.
            val usual = d.usual ?: d.parts.filter { it.fill && it.usual == 1 }.fold(d.base) { acc, p -> acc + (p.options[2].change) }
            Dish(d.id, d.title, d.words, d.unit, usual, d.parts, d.sizes, d.usualSize, d.names)
        }
    }

    @Volatile private var cached: List<Dish>? = null

    fun load(context: android.content.Context): List<Dish> = cached ?: synchronized(this) {
        cached ?: runCatching { parse(context.assets.open("dish_parts.txt").bufferedReader().readText()) }.getOrDefault(emptyList()).also { cached = it }
    }
}
