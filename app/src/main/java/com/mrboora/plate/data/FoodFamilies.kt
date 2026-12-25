package com.mrboora.plate.data

import android.content.Context

/**
 * Foods that are the same thing in different kinds (curd by its fat, white or brown rice): the
 * amount sheet offers the choice whenever two or more of a family are on the phone (board AddOne).
 * The families are nutrition's, in assets/families.csv: family, id, label, order.
 */
class FoodFamilies(private val rows: List<Row>) {
    data class Row(val family: String, val id: String, val label: String, val order: Int)

    /** The kinds of [food], itself first; null when it has no family here or is the only one of it. */
    fun of(food: FoodItem, byName: (String) -> FoodItem?): List<Pair<String, FoodItem>>? {
        fun find(id: String): FoodItem? =
            if (id.startsWith("IN:") || id.startsWith("IN-")) Packs.state.value.foods.firstOrNull { it.id == id.substringAfter(':') }?.food else byName(id)
        val mine = rows.firstOrNull { r ->
            if (r.id.startsWith("IN")) Packs.find(food.key)?.id == r.id.substringAfter(':') else r.id.equals(food.name, ignoreCase = true) && (food.brand.isBlank() || Sources.platesOwn(food))
        } ?: return null
        val kinds = rows.filter { it.family == mine.family && it != mine }.sortedBy { it.order }.mapNotNull { r -> find(r.id)?.let { r.label to it } }
        return if (kinds.isEmpty()) null else listOf(mine.label to food) + kinds
    }

    companion object {
        fun parse(lines: List<String>) = FoodFamilies(
            lines.drop(1).mapNotNull { l ->
                val c = splitCsv(l)
                if (c.size < 4 || c.take(3).any(String::isBlank)) null else Row(c[0].trim(), c[1].trim(), c[2].trim(), c[3].trim().toIntOrNull() ?: 99)
            },
        )
        fun load(context: Context) = parse(context.assets.open("families.csv").bufferedReader().use { it.readLines() })
    }
}
