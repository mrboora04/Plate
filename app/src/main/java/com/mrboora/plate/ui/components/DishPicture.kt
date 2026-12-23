package com.mrboora.plate.ui.components

import com.mrboora.plate.R

/** Plate's small pictures (board PhotoSticker), for the dishes that have one. Other foods show none. */
object DishPicture {
    private val rules = listOf(
        Regex("""\b(shakes?|smoothies?|milkshakes?)\b""") to R.drawable.dish_shake,
        Regex("""\bchai\b""") to R.drawable.dish_chai,
        Regex("""\b(rotis?|chapatis?|chapattis?|phulkas?)\b""") to R.drawable.dish_roti,
        Regex("""\b(dal|daal|sambar)\b""") to R.drawable.dish_dal,
        Regex("""\brice\b(?!\s*(pudding|cakes?|crackers?|noodles?|milk|paper|krisp\w*|flour|bran|vinegar|drink|beverage|crisps?|cereal))""") to R.drawable.dish_rice,
        Regex("""^eggs?\b(?!\s*(rolls?|noodles?|nog|salad|mc\w*|tarts?|sandwich\w*))|\b(boiled|poached|fried) eggs?\b""") to R.drawable.dish_eggs,
    )

    fun of(name: String): Int? {
        val n = name.lowercase()
        // "Khichdi, dal and rice", "Dal with rice": a plate of two things isn't a picture of one.
        val hits = rules.filter { it.first.containsMatchIn(n) }
        return hits.singleOrNull()?.second ?: hits.firstOrNull()?.second?.takeIf { it == R.drawable.dish_shake }
    }
}
