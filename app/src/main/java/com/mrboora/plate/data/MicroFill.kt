package com.mrboora.plate.data

/**
 * Vitamins and minerals for diary rows logged without them (2.16.8 test: a month of logging showed
 * "Counted from 0 of 6 foods"). Rows from before micros were saved, everyday foods and old saved
 * foods had none. The food is looked up again and its values are scaled to the row's own calories,
 * so the amount and unit it was logged in don't matter. Rows still with nothing stay "no info".
 */
object MicroFill {
    fun fill(e: FoodEntry, byName: (String) -> FoodItem? = { null }, food: (FoodEntry) -> FoodItem?): FoodEntry {
        if (e.unit == MissedDays.UNIT || e.grams <= 0f) return e
        val own = if (e.micros.isNotBlank()) e else food(e)?.let { from(e, it) } ?: e
        // A carton's label lists few vitamins (2.16.12 test: milk read "No info" for calcium), so
        // plain milk takes the rest from Health Canada's milk of the same fat. The label's own stay.
        val twin = MilkKinds.twin(e.name, e.brand)?.let(byName)?.let { from(e, it) } ?: return own
        val merged = Micro.decode(twin.micros) + Micro.decode(own.micros)
        return own.copy(micros = Micro.encode(merged))
    }

    private fun from(e: FoodEntry, f: FoodItem): FoodEntry? {
        if (f.micros.isEmpty()) return null
        val m = if (f.kcal100 > 1f && e.kcal > 0f) f.micros.mapValues { it.value * e.kcal / f.kcal100 }
        else Micro.forAmount(f, if (e.unit == "item" && !f.perItem) e.grams * (if (e.portion > 0f) e.portion else f.servingG) else e.grams)
        return if (m.isEmpty()) null else e.copy(micros = Micro.encode(m))
    }

    fun key(e: FoodEntry) = "${e.name.trim().lowercase()}|${e.brand.trim().lowercase()}"
}
