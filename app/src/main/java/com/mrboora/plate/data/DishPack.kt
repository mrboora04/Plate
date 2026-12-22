package com.mrboora.plate.data

import android.content.Context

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
        val howMuch: String get() {
            val n = qty(amount)
            if (n == "0") return "a little"
            return when (unit.lowercase()) {
                "each", "" -> n
                "clove" -> if (amount > 1f) "$n cloves" else "$n clove"
                "cup" -> if (amount > 1f) "$n cups" else "$n cup"
                else -> "$n $unit"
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
    ) {
        /**
         * Vitamins and minerals of the whole pot, from each ingredient's Health Canada food ([food] finds
         * it by the line's plate_food name). Same rule as [Mix.micros]: a nutrient counts only when the
         * lines that list it hold at least [Mix.KNOWN_SHARE] of the pot's calories (2.16.8 test: home
         * recipes showed "no info").
         */
        fun potMicros(food: (String) -> FoodItem?): Map<String, Float> {
            val known = lines.mapNotNull { l -> food(l.plateFood)?.takeIf { it.micros.isNotEmpty() && l.grams > 0f }?.let { l to it } }
            val total = lines.sumOf { it.kcal.toDouble() }.toFloat().takeIf { it > 0f } ?: potKcal
            if (total <= 0f) return emptyMap()
            return known.flatMap { it.second.micros.keys }.toSet().mapNotNull { k ->
                val with = known.filter { k in it.second.micros }
                if (with.sumOf { it.first.kcal.toDouble() }.toFloat() < Mix.KNOWN_SHARE * total) return@mapNotNull null
                k to with.sumOf { (l, f) -> (f.micros.getValue(k) * l.grams / 100f).toDouble() }.toFloat()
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
                )
            }
        }
    }
}
