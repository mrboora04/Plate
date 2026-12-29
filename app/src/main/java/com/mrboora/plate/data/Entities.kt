package com.mrboora.plate.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.math.roundToInt

enum class Sex(val label: String) { FEMALE("Female"), MALE("Male") }

enum class Activity(val label: String, val detail: String, val factor: Float) {
    SEDENTARY("Sedentary", "Desk job, little exercise", 1.2f),
    LIGHT("Lightly active", "Exercise 1–3 days a week", 1.375f),
    MODERATE("Moderately active", "Exercise 3–5 days a week", 1.55f),
    VERY("Very active", "Hard exercise 6–7 days a week", 1.725f),
    EXTRA("Extra active", "Physical job plus training", 1.9f),
}

enum class Goal(val label: String) { LOSE("Lose"), MAINTAIN("Maintain"), GAIN("Gain") }

enum class Meal(val label: String) {
    BREAKFAST("Breakfast"), LUNCH("Lunch"), DINNER("Dinner"), SNACK("Snacks");

    companion object {
        /** The diary shows one list per day; entries are still tagged by time of day for later use. */
        fun forNow(hour: Int = java.time.LocalTime.now().hour): Meal = when (hour) {
            in 4..10 -> BREAKFAST
            in 11..15 -> LUNCH
            in 17..21 -> DINNER
            else -> SNACK
        }
    }
}

@Entity(tableName = "profile")
data class Profile(
    @PrimaryKey val id: Int = 0,
    val name: String,
    val sex: Sex,
    val age: Int,
    val heightCm: Float,
    val weightKg: Float,
    val goalWeightKg: Float,
    val activity: Activity,
    val goal: Goal,
    val paceKgPerWeek: Float,
    val waterGoalMl: Int = 2000,
)

@Entity(tableName = "food_entry")
data class FoodEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val meal: Meal,
    val name: String,
    val brand: String,
    /** Amount eaten: grams when [unit] is "g", number of items when it is "item". */
    val grams: Float,
    val kcal: Float,
    val protein: Float,
    val carbs: Float,
    val fat: Float,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "g") val unit: String = "g",
    /** The amount first logged: one tap on + adds this much again. 0 for entries made before 2.0.2. */
    @ColumnInfo(defaultValue = "0") val portion: Float = 0f,
    /**
     * Vitamins, minerals, fibre, sugars and sodium in this entry (not per 100), as
     * [Micro.encode] writes them. Blank when the food had none, so totals can say how much of a
     * day had data rather than count missing values as zero.
     */
    @ColumnInfo(defaultValue = "") val micros: String = "",
    /** What kind of add this was ([AddHabit]: home, out, drink, pot, packaged); blank before 2.16.5. */
    @ColumnInfo(defaultValue = "") val kind: String = "",
    /** Same as [FoodItem.unknown]: stored as 0, shown as "–". Blank before 2.16.19. */
    @ColumnInfo(defaultValue = "") val unknown: String = "",
) {
    /** The row's protein, carbs and fat: "P 7 · C – · F 2". */
    val macrosText: String get() {
        fun g(v: Float, key: Char) = if (key in unknown) "–" else v.roundToInt().toString()
        return if ("pcf".all { it in unknown } || protein == 0f && carbs == 0f && fat == 0f && kcal > 20f) "calories only"
        else "P\u00A0${g(protein, 'p')} · C\u00A0${g(carbs, 'c')} · F\u00A0${g(fat, 'f')}"
    }

    val microsMap: Map<String, Float> get() = Micro.decode(micros)

    /** How much one tap on + adds. */
    val step: Float get() = if (portion > 0f) portion else if (unit == "item") 1f else grams

    val amountText: String get() {
        CountedDish.rowText(this)?.let { return it }
        if (unit == "item") return "${trimNum(grams)} ×"
        if (unit == MissedDays.UNIT) return "≈"
        val u = if (unit == "ml") "ml" else "g"
        val times = if (portion > 0f) grams / portion else 1f
        return if (portion > 0f && times > 1.01f && kotlin.math.abs(times - kotlin.math.round(times)) < 0.01f)
            "${kotlin.math.round(times).toInt()} × ${portion.toInt()} $u" else "${grams.toInt()} $u"
    }

    /** The same food at another amount, with calories and macros scaled to match. */
    fun withAmount(amount: Float): FoodEntry {
        val f = if (grams > 0f) amount / grams else 1f
        return copy(
            grams = amount, kcal = kcal * f, protein = protein * f, carbs = carbs * f, fat = fat * f,
            micros = if (micros.isBlank()) "" else Micro.encode(microsMap.mapValues { it.value * f }),
        )
    }
}

private fun trimNum(v: Float) = "%.2f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')

/** A food the user has created or used before. Values are per 100 g, or per item when [perItem]. */
@Entity(tableName = "saved_food")
data class SavedFood(
    @PrimaryKey val key: String,
    val name: String,
    val brand: String,
    val kcal100: Float,
    val protein100: Float,
    val carbs100: Float,
    val fat100: Float,
    val servingG: Float,
    val custom: Boolean,
    val lastUsed: Long,
    @ColumnInfo(defaultValue = "0") val perItem: Boolean = false,
    /** Same as [FoodItem.estimated]: "k" for homemade mixes, shown with ≈. */
    @ColumnInfo(defaultValue = "") val estimated: String = "",
    /** The food's own serving ("1 large", "1 roti"), so counted foods stay counted. */
    @ColumnInfo(defaultValue = "") val servingLabel: String = "",
    /** Same as [FoodItem.drink]. */
    @ColumnInfo(defaultValue = "0") val drink: Boolean = false,
    /** Same as [FoodItem.micros] (per 100 g/ml or per item), as [Micro.encode] writes them. */
    @ColumnInfo(defaultValue = "") val micros: String = "",
    /** Same as [FoodItem.recipe], as [Recipe.encode] writes it. */
    @ColumnInfo(defaultValue = "") val recipe: String = "",
    /** Same as [FoodItem.unknown]. */
    @ColumnInfo(defaultValue = "") val unknown: String = "",
    /** Same as [FoodItem.quality]. */
    @ColumnInfo(defaultValue = "-1") val quality: Int = -1,
)

@Entity(tableName = "weight")
data class WeightEntry(@PrimaryKey val day: Long, val kg: Float)

/** A workout on [day]: what, how long, and the extra kcal it burned (on top of resting). */
@Entity(tableName = "workout")
data class Workout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val kind: String,
    val minutes: Int,
    val kcal: Int,
)

@Entity(tableName = "water")
data class Water(@PrimaryKey val day: Long, val ml: Int)

data class DayTotal(val day: Long, val kcal: Float)

/** A food key ("brand|name") and a count, for [PlateDao.timesLogged]. */
data class NameCount(val name: String, val n: Int)

/**
 * Any food shown in search results, from any source.
 * Values are per 100 g, or per single item (a burger, a coffee) when [perItem] is true.
 */
data class FoodItem(
    val name: String,
    val brand: String = "",
    val kcal100: Float,
    val protein100: Float,
    val carbs100: Float,
    val fat100: Float,
    val servingG: Float = 100f,
    val servingLabel: String = "",
    val source: Source = Source.BUILT_IN,
    val perItem: Boolean = false,
    /** Macros the source doesn't publish: any of 'p', 'c', 'f'. Shown as "–" rather than 0. */
    val unknown: String = "",
    /** Values worked out rather than published: any of 'p', 'c', 'f', or 'k' for the whole item. Shown with "≈". */
    val estimated: String = "",
    /** A drink (its source says so, e.g. "per 100 ml"): measured in ml, poured, never by the spoon or hand. */
    val drink: Boolean = false,
    /** Vitamins, minerals, fibre, sugars, sodium per 100 g/ml (or per item), by [Micro.key]. Empty when the source gives none. */
    val micros: Map<String, Float> = emptyMap(),
    /** For online listings: how much the numbers can be trusted, 0–100 ([NutritionCheck]); -1 when not checked. */
    val quality: Int = -1,
    /** Where an online listing came from ("Open Food Facts", "USDA"). */
    val origin: String = "",
    /** Countries it's sold in ("CA", "US"): a restaurant menu's country, or a product's. Empty when unknown. */
    val countries: Set<String> = emptySet(),
    /** What a dish made in Plate went into it, for sharing it; null for everything else. */
    val recipe: Recipe? = null,
) {
    /** True when the whole item is an estimate (calories included), not the restaurant's published numbers. */
    val isEstimate: Boolean get() = 'k' in estimated

    enum class Source { BUILT_IN, SAVED, CUSTOM, ONLINE }

    val key: String get() = "${name.trim().lowercase()}|${brand.trim().lowercase()}"

    /** [amount] is grams, or a count of items for per-item foods. */
    private fun factor(amount: Float) = if (perItem) amount else amount / 100f
    fun kcalFor(amount: Float) = kcal100 * factor(amount)
    fun proteinFor(amount: Float) = protein100 * factor(amount)
    fun carbsFor(amount: Float) = carbs100 * factor(amount)
    fun fatFor(amount: Float) = fat100 * factor(amount)
}

fun SavedFood.toItem() = FoodItem(
    name, brand, kcal100, protein100, carbs100, fat100, servingG,
    source = if (custom) FoodItem.Source.CUSTOM else FoodItem.Source.SAVED,
    perItem = perItem,
    estimated = estimated,
    drink = drink,
    micros = Micro.decode(micros),
    recipe = Recipe.decode(recipe),
    unknown = unknown,
    quality = quality,
    // Older saved foods have no serving name: borrow it from Plate's list when the name matches.
    servingLabel = servingLabel.ifBlank { FoodCatalog.foods.firstOrNull { it.name == name }?.servingLabel.orEmpty() },
)
