package com.mrboora.plate.data

import android.content.Context
import kotlin.math.roundToInt

/**
 * "I ate out" in India (board EatOut, Boora's OK Dec 25): there are no menus to look up, so a dish is
 * Plate's usual recipe for it, shown with a likely range. Nothing is added for "restaurant style";
 * extra butter only counts when the person says it was there.
 */
object EatOut {
    /** The range around an estimate. Our own assumption, not measured: nutrition, Dec 25. */
    private const val LOW = 0.85f
    private const val HIGH = 1.3f
    /** "Extra butter or ghee": a teaspoon on each serving. */
    private const val EXTRA_G = 5f
    private val BUTTER = FoodItem(
        "Butter", kcal100 = 717f, protein100 = 0.85f, carbs100 = 0.06f, fat100 = 81.1f, origin = Sources.HEALTH_CANADA,
        // "Butter, regular". Without these a teaspoon hid every vitamin of the dish under it ([Mix.KNOWN_SHARE]).
        micros = Micro.decode("calcium=24;fibre=0;folate=3;iron=0.02;magnesium=2;potassium=24;satfat=51.37;sodium=643;sugars=0.06;vitA=684;vitB12=0.17;vitB6=0.003;vitC=0;vitD=0.593;vitE=2.32;vitK=7;zinc=0.09"),
    )
    const val BRAND = "Ate out"

    /** One dish as it's counted: a naan, a bowl, a plate of 6. [grams] is one of them. */
    class Dish(val pack: PackFood, val name: String, val word: String, val grams: Float, val pieces: Boolean, private val butter: Float = 0f) {
        val key: String get() = if (butter > 0f) "butter_${pack.id}" else pack.id
        /** Extra butter makes sense on dal, sabji, bread and rice; not on lassi or jalebi. */
        val savoury: Boolean get() = pack.category in SAVOURY
        fun parts(n: Float, extra: Boolean): List<Mix.Part> {
            val fat = (butter + if (extra && savoury) EXTRA_G else 0f) * n
            return listOfNotNull(Mix.Part(pack.food, grams * n), if (fat > 0f) Mix.Part(BUTTER, fat) else null)
        }
        fun kcal(n: Float, extra: Boolean = false): Float = Mix.totals(parts(n, extra)).kcal
        val extraKcal: Float get() = BUTTER.kcalFor(EXTRA_G)
        /** "2 naan", "1½ bowls", "½ plate of 6"; the weight too, except for bread. */
        fun amount(n: Float): String = "${count(n)} ${plural(word, n)}" + if (Breads.any { it in word }) "" else ", ${((grams + butter) * n).roundToInt()} ${if (pack.drink) "ml" else "g"}"
        /** Where one of these numbers comes from, for "Why?". */
        val source: String get() = when (pack.from) { "label" -> "a product label"; "health_canada" -> "Health Canada"; else -> "our usual recipe" }
    }

    /** One thing that was eaten. [menu] is the calories the menu showed for one; [dish] is null when only that is known. */
    data class Pick(val name: String, val dish: Dish?, val n: Float = 1f, val menu: Int? = null, val like: Boolean = false) {
        fun kcal(extra: Boolean): Float = menu?.let { it * n } ?: dish?.kcal(n, extra) ?: 0f
        val step: Float get() = if (dish?.pieces == true) 1f else 0.5f
    }

    /** [more]: offered in place of the usual ones someone doesn't eat. */
    enum class Place(val label: String, val hint: String, internal val ids: List<String>, internal val more: List<String>) {
        RESTAURANT("Restaurant", "Butter naan, dal makhani, lassi…", listOf("butter_naan", "naan", "dal_makhani", "butter_chicken", "shahi_paneer", "jeera_chawal", "lassi"),
            listOf("gehu_roti", "chana_masala", "rajma_masala", "bhindi_masala", "ubla_chawal", "veg_fried_rice", "nimbu_pani", "aloo_gobhi")),
        DHABA("Dhaba", "Roti, dal, sabji, chaach…", listOf("gehu_roti", "aloo_paratha", "mix_dal", "aloo_gobhi", "kadhi", "sarson_saag", "chaach"),
            listOf("rajma", "chole", "bhindi_masala", "baingan_bharta", "ubla_chawal", "nimbu_pani")),
        STREET("Street food", "Samosa, golgappe, chole…", listOf("samosa_aloo", "chole_bhature", "golgappa", "dahi_vada", "lassi"),
            listOf("vada_pav", "aloo_tikki", "chole_kulche", "veg_momos", "nimbu_pani", "bhel_plate")),
        SWEETS("Sweets", "Jalebi, ladoo, halwa…", listOf("gulab_jamun", "jalebi", "besan_ladoo", "gajar_halwa", "malpua", "kheer"),
            listOf("imarti", "petha", "til_ladoo", "moongfali_chikki", "anjeer_roll")),
    }

    private val SAVOURY = setOf("sabji", "dal", "bread", "rice", "Sabzi and saag", "Roti and paratha", "Khichdi, dalia and rice", "Dal and kadhi")
    private val Breads = listOf("naan", "roti", "paratha")
    /** Served by the bowl or plate: half of one is a real amount. Everything else is counted in pieces. */
    private val DISHES = setOf("bowl", "plate", "glass", "cup", "katori", "serving")
    /** Shorter names for the chips; the food list's own are kept everywhere else. */
    private val SHORT = mapOf(
        "gehu_roti" to "Roti", "jeera_chawal" to "Jeera rice", "lassi" to "Sweet lassi", "namkeen_lassi" to "Salted lassi",
        "samosa_aloo" to "Samosa", "gajar_halwa" to "Gajar halwa", "besan_ladoo" to "Besan ladoo", "aam_lassi" to "Mango lassi",
    )

    fun of(food: PackFood): Dish {
        val many = food.serving.substringBefore(' ').toFloatOrNull() ?: 1f
        val word = food.serving.substringAfter(' ', "").ifBlank { "serving" }
        val name = SHORT[food.id] ?: food.food.name
        return when {
            // "100 g" of paneer is one serving, not a hundred of something.
            word == "g" || word == "ml" -> Dish(food, name, "serving", food.servingG, false)
            // "6 pieces" of golgappe come as one plate.
            many > 1f && word == "pieces" -> Dish(food, name, "plate of ${many.toInt()}", food.servingG, false)
            many <= 1f || word in DISHES -> Dish(food, name, word, food.servingG, word !in DISHES)
            else -> Dish(food, name, word, food.servingG / many, true)
        }
    }

    /** Butter naan is a naan with a teaspoon of butter on it, not a food of its own (nutrition, Dec 25). */
    private fun butterNaan(foods: List<PackFood>): Dish? = foods.firstOrNull { it.id == "naan" }?.let { Dish(it, "Butter naan", "naan", it.servingG, true, EXTRA_G) }

    /** The usual dishes at [place], as far as the packs on this phone have them. Others stand in for the ones [out] leaves out. */
    fun usual(place: Place, foods: List<PackFood>, out: ((PackFood) -> Boolean)? = null): List<Dish> {
        fun dish(id: String) = if (id == "butter_naan") butterNaan(foods) else foods.firstOrNull { it.id == id }?.let(::of)
        val all = place.ids.mapNotNull(::dish)
        if (out == null) return all
        val left = all.filterNot { out(it.pack) }
        if (left.size == all.size) return all
        return (left + place.more.filter { it !in place.ids || left.none { d -> d.pack.id == it } }.mapNotNull(::dish).filterNot { out(it.pack) }).distinctBy { it.key }.take(all.size)
    }

    /** What the search finds. [closest]: nothing by that name, so these only share a word with it. */
    class Found(val said: String, val n: Float, val dishes: List<Dish>, val closest: Boolean)

    /** "2 butter naan" is two of them. */
    fun search(text: String, foods: List<PackFood>): Found {
        val lead = Regex("""^\s*([1-9])\s+(?=\S)""").find(text)
        val said = text.substring(lead?.range?.last?.plus(1) ?: 0).trim()
        val n = lead?.groupValues?.get(1)?.toFloat() ?: 1f
        val byKey = foods.filterNot { it.isAddOn }.associateBy { it.food.key }
        fun find(q: String) = Packs.search(q).foods.mapNotNull { byKey[it.key] }.map(::of)
        val q = Packs.plain(said)
        if (q.length < 2) return Found(said, n, emptyList(), false)
        val special = butterNaan(foods)?.takeIf { "butter naan".startsWith(q) || Spelling.sounds("butter naan", q) }
        val exact = listOfNotNull(special) + find(said)
        if (exact.isNotEmpty()) return Found(said, n, exact.distinctBy { it.key }.take(3), false)
        // The dish is usually the last word: "paneer lababdar" is a paneer, "malai kofta" a kofta.
        val near = q.split(' ').filter { it.length > 2 }.reversed().flatMap { w -> find(w).take(3) }
        return Found(said, n, near.distinctBy { it.key }.take(3), true)
    }

    /** What it all comes to. [low] and [high] are to the nearest 10; both null when every number was typed. */
    class Total(val kcal: Int, val estimate: Boolean, val low: Int?, val high: Int?, val rough: Boolean, val protein: Int, val carbs: Int, val fat: Int, val typed: Int)

    fun total(picks: List<Pick>, extra: Boolean): Total {
        val typed = picks.filter { it.menu != null }
        val fixed = typed.sumOf { it.kcal(extra).toDouble() }.toFloat()
        val m = Mix.totals(parts(picks.filter { it.menu == null }, extra))
        fun ten(v: Float) = (v / 10).roundToInt() * 10
        val guess = m.kcal > 0f
        return Total(
            (fixed + m.kcal).roundToInt(), guess, if (guess) ten(fixed + m.kcal * LOW) else null, if (guess) ten(fixed + m.kcal * HIGH) else null,
            picks.any { it.like && it.menu == null }, m.protein.roundToInt(), m.carbs.roundToInt(), m.fat.roundToInt(), typed.size,
        )
    }

    private fun parts(picks: List<Pick>, extra: Boolean): List<Mix.Part> = picks.flatMap { p ->
        // Only the menu's calories are known: protein, carbs and fat stay out of the sum.
        if (p.menu != null) listOf(Mix.Part(FoodItem(p.name, kcal100 = p.menu.toFloat(), protein100 = 0f, carbs100 = 0f, fat100 = 0f, perItem = true), p.n))
        else p.dish?.parts(p.n, extra).orEmpty()
    }

    /** The whole meal as the one row that's logged: "2 butter naan & dal makhani". */
    fun food(picks: List<Pick>, extra: Boolean): FoodItem {
        val estimated = picks.any { it.menu == null }
        return Mix.build(names(picks), parts(picks, extra), 1, unit = "meal").copy(
            brand = BRAND, source = FoodItem.Source.BUILT_IN,
            estimated = if (estimated) "k" else "", // One menu number leaves the whole meal's protein, carbs and fat unknown, not just that dish's.
            unknown = if (picks.any { it.menu != null }) "pcf" else "",
        )
    }

    internal fun names(picks: List<Pick>): String {
        val each = picks.map { p -> (if (p.n == 1f) "" else "${count(p.n)} ") + p.name.lowercase() }
        val all = if (each.size > 3) each.take(2) + "${each.size - 2} more" else each
        return (all.dropLast(1).joinToString(", ") + (if (all.size > 1) " & " else "") + all.last()).replaceFirstChar { it.uppercase() }
    }

    /** "½", "1½", "2". */
    fun count(n: Float): String = if (n % 1f == 0f) "${n.toInt()}" else "${if (n >= 1f) "${n.toInt()}" else ""}½"
    private fun plural(word: String, n: Float) = when {
        n <= 1f -> word
        word.startsWith("plate of") -> word.replaceFirst("plate", "plates")
        word == "glass" -> "glasses"
        word in DISHES || word == "piece" -> "${word}s"
        else -> word
    }

    // ---- Calories typed from a menu, kept for next time ----

    private fun prefs(context: Context) = context.getSharedPreferences("eat_out_menu", Context.MODE_PRIVATE)
    /** Name to calories, for one. */
    fun typed(context: Context): Map<String, Int> = prefs(context).all.mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }.toMap()
    /** Keeps the numbers that were typed, and forgets one that was cleared. */
    fun remember(context: Context, picks: List<Pick>) = prefs(context).edit().apply {
        picks.forEach { if (it.menu != null) putInt(it.name, it.menu) else remove(it.name) }
    }.apply()
}
