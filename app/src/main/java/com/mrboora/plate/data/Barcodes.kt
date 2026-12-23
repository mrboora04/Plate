package com.mrboora.plate.data

import android.content.Context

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

    /** Per-serving numbers off a label → Plate's per-100 g (or ml) food. Blank sugars = no data. */
    fun fromLabel(name: String, brand: String, serving: Float, ml: Boolean, kcal: Float, protein: Float, carbs: Float, fat: Float, sugars: Float?, measure: Pair<String, Int>? = null): FoodItem {
        val k = 100f / serving
        return FoodItem(
            name = name.trim(), brand = brand.trim(),
            kcal100 = kcal * k, protein100 = protein * k, carbs100 = carbs * k, fat100 = fat * k,
            // "How do you measure it?": the spoon, cup or piece becomes the serving; the per-100 numbers stay.
            servingG = measure?.second?.toFloat() ?: serving,
            servingLabel = measure?.first
                ?: if (!ml && Portions.isSpice(name)) "${serving.toInt()} g" else "1 serving (${serving.toInt()} ${if (ml) "ml" else "g"})",
            source = FoodItem.Source.CUSTOM, drink = ml, origin = "Label",
            micros = sugars?.let { mapOf(Micro.SUGARS.key to it * k) } ?: emptyMap(),
        )
    }
}
