package com.mrboora.plate.data

import android.content.Context
import com.mrboora.plate.ui.screens.clean

/**
 * Barcodes the person added themselves from the label ("Not found yet", Dec 15): the next scan
 * finds their own food at once, before asking Open Food Facts. Kept on the phone only.
 */
object Barcodes {
    private const val PREFS = "plate_barcodes"

    /** Digits only, as 13 (UPC-A 062067376191 and EAN 0062067376191 are the same code). */
    fun normal(code: String): String? = code.filter { it.isDigit() }.takeIf { it.length in 8..14 }?.trimStart('0')?.padStart(13, '0')

    fun keyFor(c: Context, code: String): String? = normal(code)?.let { c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(it, null) }

    fun remember(c: Context, code: String, foodKey: String) {
        val n = normal(code) ?: return
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(n, foodKey).apply()
    }

    /**
     * A label's numbers, for [per] g or ml of it, → Plate's per-100 food. [per] is null when the label gives a
     * serving no weight: then it's counted in servings. [also]: other nutrients by [Micro.key], for the same
     * amount. [one]: what it's had in next time ("1 packet", 150 g), else its serving.
     */
    fun fromLabel(
        name: String, brand: String, per: Float?, ml: Boolean, kcal: Float, protein: Float, carbs: Float, fat: Float, also: Map<String, Float> = emptyMap(), one: Pair<String, Float>? = null,
    ): FoodItem {
        val k = if (per == null) 1f else 100f / per
        return FoodItem(
            name = name.trim(), brand = brand.trim(),
            kcal100 = kcal * k, protein100 = protein * k, carbs100 = carbs * k, fat100 = fat * k,
            servingG = if (per == null) 1f else one?.second ?: per,
            servingLabel = if (per == null) "1 serving" else one?.first ?: "1 serving (${per.clean()} ${if (ml) "ml" else "g"})",
            source = FoodItem.Source.CUSTOM, perItem = per == null, drink = ml, origin = "Label",
            micros = also.mapValues { it.value * k },
        )
    }
}
