package com.mrboora.plate.data

import kotlin.math.abs

/**
 * Vitamin B12 in seven everyday milks was 3 to 4 times too high before 2.16.10 (a cup of 2% read
 * 158% of a day). Foods and diary rows saved with the old number are corrected when the app opens. Homemade
 * mixes made with milk keep theirs: their ingredients weren't stored.
 */
object MilkB12 {
    private const val KEY = "vitB12"

    /** Per 100 g: calories, the old B12, and the right one (null: nobody has measured it). */
    private class Fix(val kcal: Float, val old: Float, val new: Float?)
    private val FIXES = mapOf(
        "Milk, 2%" to Fix(47f, 1.468f, 0.53f),
        "Milk, fluid, partly skimmed, 2% M.F." to Fix(47f, 1.468f, 0.53f),
        "Milk, fluid, partly skimmed, 1% M.F." to Fix(40f, 1.859f, 0.47f),
        "Milk, fluid, whole, pasteurized, homogenized, 3.25% M.F." to Fix(59f, 1.61f, 0.45f),
        "Milk, fluid, skim, 0.1% M.F." to Fix(33f, 1.873f, 0.5f),
        "Milk, fluid, flavours not chocolate or strawberry, 1% M.G." to Fix(61f, 1.464f, null),
        "Milk, fluid, strawberry, 1% M.F." to Fix(58f, 1.27f, null),
    )

    /** The corrected micros, or null when nothing needs changing (another food, or already right). */
    private fun fixed(name: String, brand: String, kcal: Float, micros: String): String? {
        val f = FIXES[name]?.takeIf { brand.isBlank() && kcal > 0f } ?: return null
        val m = Micro.decode(micros)
        val b12 = m[KEY] ?: return null
        // The old number for this much milk, judged by its calories, so a right one is never touched.
        val old = f.old * kcal / f.kcal
        if (abs(b12 - old) > old * 0.1f) return null
        return Micro.encode(if (f.new == null) m - KEY else m + (KEY to b12 * f.new / f.old))
    }

    fun fix(e: FoodEntry): FoodEntry? = fixed(e.name, e.brand, e.kcal, e.micros)?.let { e.copy(micros = it) }
    fun fix(s: SavedFood): SavedFood? = if (s.custom) null else fixed(s.name, s.brand, s.kcal100, s.micros)?.let { s.copy(micros = it) }

    suspend fun correct(dao: PlateDao) {
        dao.allSaved().mapNotNull(::fix).forEach { dao.saveFood(it) }
        dao.entriesIn(0, Long.MAX_VALUE).mapNotNull(::fix).forEach { dao.updateEntry(it) }
    }
}
