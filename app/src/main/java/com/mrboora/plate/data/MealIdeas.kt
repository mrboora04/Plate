package com.mrboora.plate.data

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * "Not sure what to make?" (premium, approved Dec 15; plan from the nutrition thread). Two or
 * three ideas for this meal from what the person already eats: leftovers first, then their usual
 * plates (foods they log together), then Plate's home dishes. Sized to what's left of the day,
 * never judged: an idea that doesn't fit keeps its usual amount and simply has no "fits" mark.
 * Everything is worked out on the phone from the diary; nothing leaves it.
 */
object MealIdeas {
    const val HISTORY_DAYS = 28
    /** A food eaten in the last day loses points (leftovers excepted). */
    const val RECENT_MS = 24L * 60 * 60 * 1000
    /** Scaled amounts within this much of the meal's budget count as "fits". */
    const val FIT_SLACK = 0.10f
    const val MIN_FACTOR = 0.5f
    const val MAX_FACTOR = 1.5f
    /** The carb side may stretch further when another part hits its limit. */
    const val CARB_MAX_FACTOR = 2f
    /** g protein per kcal that counts as protein-rich (≈ 15% of kcal). */
    const val PROTEIN_RICH = 0.0375f

    enum class Kind { LEFTOVER, USUAL, DISH, START }

    /** One food on the plate, in diary units: grams, ml, or pieces for counted foods. */
    data class Part(val food: FoodItem, val amount: Float) {
        val grams: Float get() = Portions.weight(food, amount)
        val kcal: Float get() = food.kcalFor(grams)
        val protein: Float get() = food.proteinFor(grams)
        val carbs: Float get() = food.carbsFor(grams)
    }

    data class Idea(
        val name: String,
        val kind: Kind,
        /** The person's usual amounts. */
        val usual: List<Part>,
        /** Sized to the day; equal to [usual] when there's no budget or it can't fit. */
        val sized: List<Part>,
        val fits: Boolean,
        /** "left from last night", "your usual", "A starting idea". */
        val reason: String,
        val score: Float = 0f,
    ) {
        val main: String get() = usual.first().food.name
        fun kcal(parts: List<Part> = sized) = parts.sumOf { it.kcal.toDouble() }.toFloat()
    }

    /** A pot cooked earlier: portions still left ([Leftovers]). */
    data class Pot(val food: FoodItem, val left: Float, val madeAt: Long)

    // ---- Steps -------------------------------------------------------------------------------

    private val halfPieces = listOf("roti", "chapati", "paratha", "naan", "phulka", "tortilla", "pita")

    /** Pieces go in whole numbers, except flatbreads, which can be halved. */
    fun pieceStep(food: FoodItem): Float =
        if (halfPieces.any { food.name.lowercase().contains(it) }) 0.5f else 1f

    /** What one tap of − or + changes: a piece (or ½ roti), else ¼ of the person's own portion, 10 g at least. */
    fun step(food: FoodItem, usualAmount: Float): Float = when {
        food.perItem -> pieceStep(food)
        else -> ((usualAmount / 4f / 10f).roundToInt() * 10f).coerceAtLeast(10f)
    }

    /** [amount] rounded to the food's step: whole/½ pieces, or ¼ portions to the nearest 10 g. */
    fun round(food: FoodItem, usualAmount: Float, amount: Float): Float {
        val s = if (food.perItem) pieceStep(food) else 0f
        return if (food.perItem) ((amount / s).roundToInt() * s).coerceAtLeast(s)
        else {
            val quarters = (amount / usualAmount * 4f).roundToInt().coerceAtLeast(1) / 4f
            ((usualAmount * quarters / 10f).roundToInt() * 10f).coerceAtLeast(10f)
        }
    }

    // ---- Sizing ------------------------------------------------------------------------------

    /**
     * Scales every part by one factor to land on [budget] kcal, keeping the person's own ratio.
     * Each part stays within 0.5–1.5× its usual amount; when one hits that limit, the carb side
     * (rice, roti) makes up the difference. Null budget, or no way to fit: the usual amounts.
     */
    fun size(usual: List<Part>, budget: Float?): Pair<List<Part>, Boolean> {
        val total = usual.sumOf { it.kcal.toDouble() }.toFloat()
        if (budget == null || budget <= 0f || total <= 0f) return usual to false
        val f = budget / total
        val carb = usual.maxByOrNull { if (it.kcal > 0f) it.carbs * 4f / it.kcal else 0f }?.takeIf { usual.size > 1 }
        var parts = usual.map { p ->
            val clamped = f.coerceIn(MIN_FACTOR, MAX_FACTOR)
            p to clamped
        }
        if (carb != null && (f < MIN_FACTOR || f > MAX_FACTOR)) {
            val othersKcal = parts.filter { it.first !== carb }.sumOf { (it.first.kcal * it.second).toDouble() }.toFloat()
            val carbF = ((budget - othersKcal) / carb.kcal.coerceAtLeast(1f)).coerceIn(MIN_FACTOR, CARB_MAX_FACTOR)
            parts = parts.map { if (it.first === carb) it.first to carbF else it }
        }
        val sized = parts.map { (p, k) -> p.copy(amount = round(p.food, p.amount, p.amount * k)) }
        val kcal = sized.sumOf { it.kcal.toDouble() }.toFloat()
        val fits = abs(kcal - budget) <= budget * FIT_SLACK
        return if (fits) sized to true else usual to false
    }

    /** This meal's share of what's left: left × share ÷ the shares still to come. Null under [HomemadeAmount.MIN_LEFT]. */
    fun budget(targetKcal: Int?, loggedToday: Float, meal: Meal, shares: Map<Meal, Float>): Float? {
        if (targetKcal == null || targetKcal <= 0) return null
        val left = targetKcal - loggedToday
        if (left < HomemadeAmount.MIN_LEFT) return null
        val share = shares[meal] ?: return null
        val toCome = Meal.entries.filter { it.ordinal >= meal.ordinal }.sumOf { (shares[it] ?: 0f).toDouble() }.toFloat()
        return if (toCome <= 0f) null else left * share / toCome
    }

    // ---- Learning from the diary -------------------------------------------------------------

    /** Diary days with an estimated entry are never history. */
    fun realHistory(entries: List<FoodEntry>): List<FoodEntry> {
        val estimateDays = entries.filter { it.unit == MissedDays.UNIT }.map { it.day }.toSet()
        return entries.filter { it.day !in estimateDays && it.grams > 0f }
    }

    /** One sitting: the foods logged at the same meal on the same day. */
    private fun sittings(entries: List<FoodEntry>, meal: Meal) =
        entries.filter { it.meal == meal }.groupBy { it.day }.values

    private fun key(e: FoodEntry) = e.name.lowercase().trim() + "|" + e.brand.lowercase().trim()

    /** How often two foods share a sitting, from the last [HISTORY_DAYS] (any meal). */
    fun pairings(entries: List<FoodEntry>): Map<Pair<String, String>, Int> {
        val out = HashMap<Pair<String, String>, Int>()
        for (s in entries.groupBy { it.day to it.meal }.values) {
            val keys = s.map(::key).distinct().sorted()
            for (i in keys.indices) for (j in i + 1 until keys.size) {
                val k = keys[i] to keys[j]
                out[k] = (out[k] ?: 0) + 1
            }
        }
        return out
    }

    private fun median(xs: List<Float>) = xs.sorted().let { s -> if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2f }

    private val COOKED = setOf(AddHabit.HOME, AddHabit.POT)
    /** Above these, one logged amount is a batch, not a sitting: not offered as "your usual". */
    const val MAX_PLATE_KCAL = 1500f
    const val MAX_PLATE_G = 1200f

    /**
     * A row logged by the piece ("1 ×") for a food that is weighed now, in grams. Indian dishes used to
     * be counted; without this, an old "1 ×" of dal would be offered again as 1 g.
     */
    fun weighed(e: FoodEntry, food: FoodItem?): FoodEntry =
        if (e.unit == "item" && food != null && !food.perItem && food.servingG > 0f) e.copy(grams = e.grams * food.servingG, unit = "g") else e

    /** Last night's dinner is offered again only if it was a meal: two bananas aren't (2.16.5 test). */
    const val MIN_DINNER_KCAL = 300f
    fun isDinner(parts: List<Part>): Boolean =
        parts.sumOf { it.kcal.toDouble() } >= MIN_DINNER_KCAL || parts.any { it.food.brand.isNotBlank() || Portions.bowl(it.food) != null }

    /**
     * Usual plates for [meal]: each main (the biggest food of a sitting) with its most frequent
     * partner, at the person's median amounts. [food] finds the food for a diary row. [cookedOnly]
     * is for ideas of what to make; favourites keep restaurant orders, drinks and packaged foods.
     */
    fun usualPlates(
        rawEntries: List<FoodEntry>, meal: Meal, cookedOnly: Boolean = false, food: (FoodEntry) -> FoodItem?,
    ): List<Pair<List<Part>, Int>> {
        val entries = rawEntries.map { weighed(it, food(it)) }
        val pairs = pairings(entries)
        val sit = sittings(entries, meal)
        val mains = sit.mapNotNull { s -> s.maxByOrNull { it.kcal } }.groupBy(::key)
        return mains.mapNotNull { (k, rows) ->
            val main = rows.first()
            val mainFood = food(main) ?: return@mapNotNull null
            // "Ideas from dishes you already cook": restaurant orders and packaged foods aren't cooked here
            // (2.16.5 test: a Tim Hortons sandwich and double double showed as "your usual").
            if (cookedOnly && main.kind.ifEmpty { AddHabit.kindOf(mainFood) } !in COOKED) return@mapNotNull null
            val mainAmt = median(rows.map { it.grams })
            // A whole tray or pot logged once isn't a portion (2.16.5 test: "Dessert · 2000 g · your usual").
            if (mainFood.kcalFor(mainAmt) > MAX_PLATE_KCAL || (!mainFood.perItem && mainAmt > MAX_PLATE_G)) return@mapNotNull null
            val partner = pairs.filter { (p, n) -> n >= 2 && (p.first == k || p.second == k) }
                .maxByOrNull { it.value }?.key?.let { if (it.first == k) it.second else it.first }
            val partnerRows = partner?.let { pk -> sit.flatten().filter { key(it) == pk } }.orEmpty()
            val parts = buildList {
                add(Part(mainFood, mainAmt))
                partnerRows.firstOrNull()?.let { food(it) }?.let { add(Part(it, median(partnerRows.map { r -> r.grams }))) }
            }
            // A banana or an apple on its own isn't something to make (2.16.8 test: "Banana · your
            // usual" under "Not sure what to make?"). It stays in favourites.
            if (cookedOnly && parts.size == 1 && readyToEat(mainFood)) return@mapNotNull null
            parts to rows.size
        }
    }

    private val FRUIT = setOf(
        "banana", "bananas", "apple", "apples", "orange", "oranges", "pear", "pears", "grapes", "mango", "kiwi",
        "peach", "plum", "clementine", "clementines", "mandarin", "cherries", "strawberries", "blueberries",
        "raspberries", "watermelon", "melon", "cantaloupe", "pineapple", "papaya", "guava", "dates", "berries",
    )

    /** A food eaten as it comes, with no cooking: a fruit, or what Health Canada names "…, raw". */
    fun readyToEat(food: FoodItem): Boolean {
        if (Regex(""",\s*raw\b""", RegexOption.IGNORE_CASE).containsMatchIn(food.name)) return true
        val words = food.name.lowercase().split(Regex("""[^a-z]+""")).filter { it.isNotEmpty() }
        return words.size <= 2 && words.firstOrNull() in FRUIT
    }

    // ---- Choosing ----------------------------------------------------------------------------

    /** "Rice, white, cooked" → "rice"; "Milk, 2%" → "2% milk" (as the source line says it). */
    fun shortName(name: String): String {
        val commas = name.count { it == ',' }
        val s = if (commas >= 2) name.substringBefore(',').lowercase() else Sources.plainName(name)
        return s.replace(Regex("""\s+"""), " ").trim()
    }

    /** "Dal and roti", "Rajma, rice and salad". */
    fun nameOf(parts: List<Part>): String {
        val n = parts.map { shortName(it.food.name) }
        val first = n.first().replaceFirstChar { it.uppercase() }
        return when (n.size) {
            1 -> first
            2 -> "$first and ${n[1]}"
            else -> first + ", " + n.drop(1).dropLast(1).joinToString(", ") + " and " + n.last()
        }
    }

    /**
     * Ranked ideas for [meal]. Familiar counts most, then ready (leftovers), fit to the budget,
     * a small bonus for protein-rich ideas when the day is low on protein, and a penalty for a
     * main eaten in the last day. Same inputs, same order, so the list holds still while open.
     */
    fun rank(
        meal: Meal,
        history: List<FoodEntry>,
        pots: List<Pot>,
        dishes: List<FoodItem>,
        food: (FoodEntry) -> FoodItem?,
        budget: Float?,
        proteinLow: Boolean,
        now: Long,
        /** "Foods I don't eat": an idea with one of these is left out before same-dish ideas are merged. */
        hidden: (FoodItem) -> Boolean = { false },
    ): List<Idea> {
        val real = realHistory(history)
        val plates = usualPlates(real, meal, cookedOnly = true, food = food)
        val maxSeen = plates.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
        val recent = real.filter { now - it.createdAt < RECENT_MS }.map { it.name.lowercase().trim() }.toSet()

        fun score(parts: List<Part>, familiar: Float, ready: Boolean, kind: Kind): Idea {
            val (sized, fits) = size(parts, budget)
            val kcal = sized.sumOf { it.kcal.toDouble() }.toFloat()
            var s = 3f * familiar + (if (ready) 2f else 0f)
            if (budget != null && budget > 0f) s += 1.5f * (1f - abs(kcal - budget) / budget).coerceIn(0f, 1f)
            val protein = sized.sumOf { it.protein.toDouble() }.toFloat()
            if (proteinLow && kcal > 0f && protein / kcal >= PROTEIN_RICH) s += 0.5f
            if (!ready && parts.first().food.name.lowercase().trim() in recent) s -= 2f
            val reason = when (kind) {
                Kind.LEFTOVER -> "left from your pot"
                Kind.USUAL -> "your usual"
                Kind.DISH -> "a home recipe"
                Kind.START -> "A starting idea"
            }
            return Idea(nameOf(parts), kind, parts, sized, fits, reason, s)
        }

        val ideas = buildList<Idea> {
            pots.filter { it.left > 0f }.forEach { p ->
                add(score(listOf(Part(p.food, minOf(1f, p.left))), 1f, ready = true, Kind.LEFTOVER))
            }
            plates.forEach { (parts, n) -> add(score(parts, n.toFloat() / maxSeen, ready = false, Kind.USUAL)) }
            val start = plates.isEmpty() && pots.isEmpty()
            dishes.forEach { d -> add(score(listOf(Part(d, 1f)), 0f, ready = false, if (start) Kind.START else Kind.DISH)) }
        }.filter { i -> i.usual.none { hidden(it.food) } }
        // Best first; ties keep a fixed order (by name) so the list doesn't shuffle.
        val sorted = ideas.sortedWith(compareByDescending<Idea> { it.score }.thenBy { it.name })
        val out = ArrayList<Idea>()
        val mains = HashSet<String>()
        var leftovers = 0
        for (i in sorted) {
            if (i.kind == Kind.LEFTOVER && leftovers >= 1 && out.size < 3) continue
            if (!mains.add(i.main.lowercase())) continue
            if (i.kind == Kind.LEFTOVER) leftovers++
            out += i
        }
        return out
    }

    /** 1.5 → "1½", 0.75 → "¾". */
    fun frac(x: Float): String {
        val q = (x * 4f).roundToInt()
        val whole = q / 4
        val part = when (q % 4) { 1 -> "¼"; 2 -> "½"; 3 -> "¾"; else -> "" }
        return if (whole == 0) part.ifEmpty { "0" } else "$whole$part"
    }

    private val UNITS = setOf("cup", "bowl", "glass", "plate", "can", "bottle", "piece", "slice", "katori", "serving", "portion", "spoon")

    private val SIZES = setOf("small", "medium", "large", "big", "extra-large")

    /**
     * "2 cup" → "2 cups", "2½ medium banana" → "2½ medium bananas". Only plain measure words, or a
     * "small/medium/large <thing>" label, so "2 roti" and "1 sandwich, 1 Medium" stay as said.
     */
    fun plural(word: String, n: Float): String {
        if (n <= 1.01f) return word
        val w = word.trim().split(" ")
        val last = w.last()
        val sized = w.size == 2 && w[0].lowercase() in SIZES && last.all { it.isLetter() }
        if (!sized && word.lowercase() !in UNITS) return word
        val l = last.lowercase()
        val many = when {
            l.endsWith("s") || l.endsWith("sh") || l.endsWith("ch") || l.endsWith("x") -> "${last}es"
            l.endsWith("o") && sized -> "${last}es"
            l.endsWith("y") && l.length > 1 && l[l.length - 2] !in "aeiou" -> last.dropLast(1) + "ies"
            else -> "${last}s"
        }
        return (w.dropLast(1) + many).joinToString(" ")
    }

    /** The amount said aloud: "2 roti", "¾ bowl · 150 g", "160 g". */
    fun amount(p: Part): String {
        val f = p.food
        if (f.perItem) {
            val word = f.servingLabel.trim().removePrefix("1 ").takeIf { it.isNotBlank() && !it.first().isDigit() }
            return "${frac(p.amount)} ${word?.let { plural(it, p.amount) } ?: shortName(f.name)}"
        }
        val label = Portions.sayAmount(f)?.takeIf { it.startsWith("1 ") }?.removePrefix("1 ")
        val g = p.amount.roundToInt()
        val n = if (f.servingG > 0f) p.amount / f.servingG else 0f
        val quarters = (n * 4f).roundToInt()
        return if (label != null && quarters > 0 && abs(quarters / 4f - n) < 0.05f) "${frac(n)} ${plural(label, n)} · $g g" else "$g g"
    }

    /** One line for the idea card: "¾ bowl rajma, 1 cup rice". */
    fun line(parts: List<Part>): String = parts.joinToString(", ") { p ->
        val a = amount(p).substringBefore(" · ")
        val name = shortName(p.food.name)
        if (p.food.perItem || a.endsWith(name)) a else "$a $name"
    }

    /** Page [page] of three: "Show other ideas" moves to the next three. */
    fun page(ranked: List<Idea>, page: Int): List<Idea> =
        if (ranked.isEmpty()) emptyList() else ranked.chunked(3).let { it[page.mod(it.size)] }
}
