package com.mrboora.plate.data

import android.content.Context

/**
 * Pots of food cooked for more than one sitting (premium, Dec 15): how many portions are left
 * for "Not sure what to make?". A pot lasts [KEEP_MS] (48 h) and the person can clear it.
 * Kept on the phone in preferences, one line per pot; never uploaded.
 */
object Leftovers {
    const val KEEP_MS = 48L * 60 * 60 * 1000
    private const val PREFS = "plate_leftovers"
    private const val KEY = "pots"

    /** [food] is one portion (per item). */
    data class Pot(val food: FoodItem, val portions: Float, val left: Float, val madeAt: Long) {
        val key: String get() = food.key
    }

    fun encode(pots: List<Pot>): String = pots.joinToString("\n") { p ->
        listOf(
            p.food.name, p.food.brand, p.food.kcal100, p.food.protein100, p.food.carbs100, p.food.fat100,
            p.food.servingG, p.portions, p.left, p.madeAt,
            // What went into it, for "Foods I don't eat". Older pots don't have it.
            p.food.recipe?.encode().orEmpty(),
        ).joinToString("\t") { it.toString().replace("\t", " ").replace("\n", " ") }
    }

    fun decode(text: String): List<Pot> = text.lines().mapNotNull { l ->
        val c = l.split('\t')
        if (c.size < 10) return@mapNotNull null
        val food = FoodItem(
            name = c[0], brand = c[1], kcal100 = c[2].toFloatOrNull() ?: return@mapNotNull null,
            protein100 = c[3].toFloatOrNull() ?: 0f, carbs100 = c[4].toFloatOrNull() ?: 0f, fat100 = c[5].toFloatOrNull() ?: 0f,
            servingG = c[6].toFloatOrNull() ?: 0f, servingLabel = "1 portion", source = FoodItem.Source.CUSTOM, perItem = true, estimated = "k",
            recipe = Recipe.decode(c.getOrElse(10) { "" }),
        )
        Pot(food, c[7].toFloatOrNull() ?: 1f, c[8].toFloatOrNull() ?: 0f, c[9].toLongOrNull() ?: 0L)
    }

    /** Pots still good at [now] with something left. */
    fun active(pots: List<Pot>, now: Long): List<Pot> = pots.filter { it.left > 0f && now - it.madeAt in 0 until KEEP_MS }

    /** A new pot of [portions], of which [eatenNow] were just logged. Replaces an older pot of the same food. */
    fun cooked(pots: List<Pot>, portion: FoodItem, portions: Float, eatenNow: Float, now: Long): List<Pot> =
        pots.filter { it.key != portion.key } + Pot(portion.copy(perItem = true), portions, (portions - eatenNow).coerceAtLeast(0f), now)

    /**
     * [portions] of a pot's food were logged: fewer left. Below nothing is kept as it is, so taking the
     * same row out again ([back]) ends where it began. Other foods are untouched.
     */
    fun used(pots: List<Pot>, food: FoodItem, portions: Float): List<Pot> = pots.map { if (it.key == food.key) it.copy(left = it.left - portions) else it }

    /** [entry] left the diary, or [portions] of it did (less than none: it grew). Only rows from this pot's days count. */
    fun back(pots: List<Pot>, entry: FoodEntry, portions: Float, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): List<Pot> =
        if (entry.unit != "item") pots
        else pots.map {
            val made = java.time.Instant.ofEpochMilli(it.madeAt).atZone(zone).toLocalDate().toEpochDay()
            if (it.food.name == entry.name && it.food.brand == entry.brand && entry.day >= made) it.copy(left = (it.left + portions).coerceAtMost(it.portions)) else it
        }

    fun clear(pots: List<Pot>, food: FoodItem): List<Pot> = pots.filter { it.key != food.key }

    fun asIdeaPots(pots: List<Pot>): List<MealIdeas.Pot> = pots.map { MealIdeas.Pot(it.food, it.left, it.madeAt) }

    // ---- Phone storage -----------------------------------------------------------------------

    fun load(c: Context): List<Pot> = decode(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty())

    fun save(c: Context, pots: List<Pot>, now: Long = System.currentTimeMillis()) {
        // Old pots are dropped as they're saved, so nothing piles up. An empty one stays its 48 h: a portion can come back.
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, encode(pots.filter { now - it.madeAt in 0 until KEEP_MS })).apply()
    }
}
