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

    /**
     * A saved food from before vitamins were kept gets them from Plate's everyday list or Health
     * Canada by name, scaled to its own calories (2.16.15 test: a saved Banana had no vitamin cards
     * and no "explain food" question). Its own numbers stay; branded and per-item foods are left alone.
     */
    fun saved(item: FoodItem, byName: (String) -> FoodItem? = { null }): FoodItem {
        if (item.micros.isNotEmpty() || item.perItem || item.brand.isNotBlank() || item.kcal100 <= 1f) return item
        val twin = FoodCatalog.foods.firstOrNull { it.name == item.name && it.micros.isNotEmpty() } ?: byName(item.name)
        if (twin == null || twin.perItem || twin.kcal100 <= 1f || twin.micros.isEmpty()) return item
        return item.copy(micros = twin.micros.mapValues { it.value * item.kcal100 / twin.kcal100 })
    }

    /**
     * A dish built before one of its ingredients had vitamins (2.16.17 test: a paneer pizza said "No info
     * yet" for all 11) gets them from its own recipe, scaled to its own calories. Null when there's nothing to add.
     */
    fun fromRecipe(s: SavedFood, foods: (String) -> FoodItem?): SavedFood? {
        if (!s.custom || s.micros.isNotBlank() || s.kcal100 <= 1f) return null
        val recipe = Recipe.decode(s.recipe) ?: return null
        val parts = recipe.parts.map { Mix.Part(foods(it.name) ?: return null, it.amount) }
        val cooked = CookingLoss.ways(Templates.forText(s.name), parts.map { "" to it }, s.name)
        val kcal = Mix.totals(cooked).kcal
        if (kcal <= 1f) return null
        val micros = Mix.micros(cooked).mapValues { it.value * s.kcal100 / kcal }
        return if (micros.isEmpty()) null else s.copy(micros = Micro.encode(micros))
    }

    private fun from(e: FoodEntry, f: FoodItem): FoodEntry? {
        if (f.micros.isEmpty()) return null
        val m = if (f.kcal100 > 1f && e.kcal > 0f) f.micros.mapValues { it.value * e.kcal / f.kcal100 }
        else Micro.forAmount(f, if (e.unit == "item" && !f.perItem) e.grams * (if (e.portion > 0f) e.portion else f.servingG) else e.grams)
        return if (m.isEmpty()) null else e.copy(micros = Micro.encode(m))
    }

    fun key(e: FoodEntry) = "${e.name.trim().lowercase()}|${e.brand.trim().lowercase()}"
}
