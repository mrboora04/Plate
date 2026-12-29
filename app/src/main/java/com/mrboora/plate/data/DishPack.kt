package com.mrboora.plate.data

import android.content.Context
import kotlin.math.roundToInt

/**
 * Home dishes from Boora's reel collection (nutrition thread, pack 1, Dec 15). Premium.
 * Logged by portion of the pot, never per 100 g: the recipe weight leaves out water and cooking
 * loss. Servings are a guess in every recipe, so numbers carry ≈ ("Plate's estimate").
 * The ingredient lines are kept (not just totals) for "Reverse Chef" later.
 */
class DishPack(private val context: Context) {
    @Volatile private var dishes: List<Dish>? = null

    fun all(): List<Dish> = dishes ?: synchronized(this) {
        dishes ?: run {
            fun read(f: String) = context.assets.open("dishes/$f").bufferedReader().readLines().drop(1)
            parse(read(DISHES), read(LINES))
        }.also { dishes = it }
    }

    data class Line(val ingredient: String, val amount: Float, val unit: String, val grams: Float, val plateFood: String, val kcal: Float) {
        /** "Green lentils", from the recipe's own word for it ("green_lentils"). */
        val what: String get() = ingredient.replace('_', ' ').trim().replaceFirstChar { it.uppercase() }

        /** "⅓ cup", "4", "500 g": as the recipe says it, for "What you need". */
        val howMuch: String get() = howMuch(1f)

        /**
         * The same for a [share] of the pot, in kitchen words: a quarter of 2 tbsp is "1½ tsp", a
         * quarter of 15 cashews is "4". Weights go to the nearest 5 g (25 g from 100 g up).
         */
        fun howMuch(share: Float): String {
            val whole = share >= 0.999f
            val x = amount * share
            val u = unit.lowercase()
            fun spoons(tsp: Float): String = when {
                tsp < 0.2f -> if (whole) "a little" else "a pinch"
                tsp >= 3f -> "${qty(tsp / 3f)} tbsp"
                else -> "${qty(tsp)} tsp"
            }
            fun weight(v: Float, name: String): String {
                val step = if (v >= 100f) 25 else 5
                return "${((v / step).roundToInt() * step).coerceAtLeast(step)} $name"
            }
            if (whole || share <= 0f) {
                val n = qty(amount)
                if (n == "0") return "a little"
                return when (u) {
                    "each", "" -> n
                    "clove" -> if (amount > 1f) "$n cloves" else "$n clove"
                    "cup" -> if (amount > 1f) "$n cups" else "$n cup"
                    else -> "$n $unit"
                }
            }
            return when (u) {
                "tsp" -> spoons(x)
                "tbsp" -> spoons(x * 3f)
                "cup" -> if (x < 0.23f) spoons(x * 48f) else "${qty(x)} ${if (x > 1.1f) "cups" else "cup"}"
                "g" -> weight(x, "g")
                "kg" -> weight(x * 1000f, "g")
                "ml" -> weight(x, "ml")
                // Nuts and whole spices are counted; an onion or a chilli can be halved.
                "each", "", "clove" -> {
                    val small = amount > 0f && grams / amount < 4f
                    val n = if (small) "${x.roundToInt().coerceAtLeast(1)}" else qty(x.coerceAtLeast(0.25f))
                    if (u == "clove") "$n ${if (x > 1.1f) "cloves" else "clove"}" else n
                }
                else -> "${qty(x.coerceAtLeast(0.25f))} $unit"
            }
        }
    }

    data class Dish(
        val id: Int,
        val name: String,
        val region: String,
        val servings: Int,
        val servingsGuess: Boolean,
        val potKcal: Float,
        val potProtein: Float,
        val potCarbs: Float,
        val potFat: Float,
        val rawGrams: Float,
        val lines: List<Line>,
        /** In the recipe but not in the numbers ("garam masala"): too small, or no food to count it by. */
        val notCounted: List<String> = emptyList(),
    ) {
        /**
         * Vitamins and minerals of the whole pot, from each ingredient's Health Canada food ([food] finds
         * it by the line's plate_food name). Same rule as [Mix.micros]: a nutrient counts only when the
         * lines that list it hold at least [Mix.KNOWN_SHARE] of the pot's calories (2.16.8 test: home
         * recipes showed "no info"). Vitamin C and folate are what's left after cooking ([CookingLoss]).
         */
        fun potMicros(food: (String) -> FoodItem?): Map<String, Float> {
            val known = lines.mapNotNull { l -> food(l.plateFood)?.takeIf { it.micros.isNotEmpty() && l.grams > 0f }?.let { l to it } }
            val total = lines.sumOf { it.kcal.toDouble() }.toFloat().takeIf { it > 0f } ?: potKcal
            if (total <= 0f) return emptyMap()
            return known.flatMap { it.second.micros.keys }.toSet().mapNotNull { k ->
                val with = known.filter { k in it.second.micros }
                if (with.sumOf { it.first.kcal.toDouble() }.toFloat() < Mix.KNOWN_SHARE * total) return@mapNotNull null
                k to with.sumOf { (l, f) -> (CookingLoss.cooked(Mix.Part(f, l.grams), way(this)).food.micros.getValue(k) * l.grams / 100f).toDouble() }.toFloat()
            }.toMap()
        }

        /** One portion of a pot made for [forPeople] (default: the recipe's own count). */
        fun portion(forPeople: Int = servings, potMicros: Map<String, Float> = emptyMap()): FoodItem {
            val n = forPeople.coerceAtLeast(1)
            return FoodItem(
                name = name,
                brand = region,
                kcal100 = potKcal / n, protein100 = potProtein / n, carbs100 = potCarbs / n, fat100 = potFat / n,
                servingG = (rawGrams / n).coerceAtLeast(1f),
                servingLabel = "1 of $n portions",
                source = FoodItem.Source.BUILT_IN,
                perItem = true,
                estimated = "kpcf",
                origin = Sources.PLATE,
                micros = potMicros.mapValues { it.value / n },
            )
        }
    }

    companion object {
        /**
         * Nutrition's check (Dec 28). In search: whole recipes the India pack doesn't already have.
         * Never an idea: something big is missing from the recipe (meat, batter, oil or ghee).
         */
        private val SEARCHED = setOf(91, 103, 99, 10, 22, 15, 9, 23)
        private val INCOMPLETE = setOf(45, 70, 32, 100, 75)
        /** Tandoori chicken, aloo paratha, dosa and upma; the rest cook in their own gravy. */
        private val DRY = setOf(103, 100, 75, 73)
        private fun way(d: Dish) = if (d.id in DRY) CookingLoss.Way.DRY else CookingLoss.Way.GRAVY
        fun searched(d: Dish) = d.id in SEARCHED
        fun complete(d: Dish) = d.id !in INCOMPLETE

        /** The home dishes [query] names, without one [already] listed under the same name. */
        fun search(query: String, dishes: List<FoodItem>, already: List<FoodItem>): List<FoodItem> {
            val names = already.map { Packs.plain(it.name) }.toSet()
            return dishes.filter { Packs.plain(it.name) !in names && (Spelling.foundAll(query, listOf(it.name)) || Spelling.sounds(it.name, query)) }
        }

        /** 0.333 → "⅓", 1.5 → "1½", 250 → "250": the nearest quarter or third. */
        fun qty(x: Float): String {
            val whole = x.toInt()
            val rest = x - whole
            val parts = listOf(0f to "", 0.25f to "¼", 1f / 3 to "⅓", 0.5f to "½", 2f / 3 to "⅔", 0.75f to "¾", 1f to "")
            val (f, sign) = parts.minBy { kotlin.math.abs(it.first - rest) }
            val w = if (f == 1f) whole + 1 else whole
            return when {
                sign.isEmpty() -> "$w"
                w == 0 -> sign
                else -> "$w$sign"
            }
        }

        const val DISHES = "dishes_pack1.csv"
        const val LINES = "dish_lines_pack1.csv"

        fun parse(dishRows: List<String>, lineRows: List<String>): List<Dish> {
            val lines = lineRows.mapNotNull { l ->
                val c = splitCsv(l)
                if (c.size < 7) return@mapNotNull null
                val id = c[0].toIntOrNull() ?: return@mapNotNull null
                id to Line(c[1], c[2].toFloatOrNull() ?: 0f, c[3], c[4].toFloatOrNull() ?: 0f, c[5], c[6].toFloatOrNull() ?: 0f)
            }.groupBy({ it.first }, { it.second })
            return dishRows.mapNotNull { l ->
                val c = splitCsv(l)
                if (c.size < 10) return@mapNotNull null
                val id = c[0].toIntOrNull() ?: return@mapNotNull null
                Dish(
                    id, c[1].trim(), c[2].trim(), c[3].toIntOrNull() ?: 4, c[4].trim().equals("yes", true),
                    c[5].toFloatOrNull() ?: return@mapNotNull null, c[6].toFloatOrNull() ?: 0f, c[7].toFloatOrNull() ?: 0f,
                    c[8].toFloatOrNull() ?: 0f, c[9].toFloatOrNull() ?: 0f, lines[id].orEmpty(),
                    c.getOrNull(11).orEmpty().trim().split(' ').filter { it.isNotBlank() }.map { it.replace('_', ' ') },
                )
            }
        }
    }
}
