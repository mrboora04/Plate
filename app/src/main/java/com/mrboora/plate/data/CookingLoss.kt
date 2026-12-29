package com.mrboora.plate.data

/**
 * Vitamin C and folate that cooking takes away. A builder adds up raw ingredients, so a cooked dish
 * showed all of a raw vegetable's vitamins, more than the same dish in the India pack (nutrition's
 * audit, Dec 28). The shares kept are the ones that pack uses, from USDA's retention table (release 6).
 * Only a raw ingredient that gets cooked loses any: cooked, canned and ready foods already have.
 */
object CookingLoss {
    enum class Way {
        /** Eaten as it is: a shake, a sandwich, a salad. */ RAW,
        /** Fried or stir-fried: a dry sabji, an omelette. */ DRY,
        /** In a gravy, stew or soup, with its water eaten. */ GRAVY,
    }

    /** The share kept. */
    data class Kept(val vitC: Float, val folate: Float)

    private val ALL = Kept(1f, 1f)
    private val GREENS = Kept(0.70f, 0.75f)
    private val ROOTS = Kept(0.75f, 0.80f)
    private val TOMATO = Kept(0.95f, 0.70f)
    private val VEGETABLE_FRIED = Kept(0.85f, 0.80f)
    private val VEGETABLE_IN_GRAVY = Kept(0.85f, 0.85f)
    private val GRAIN = Kept(0.85f, 0.85f)
    private val QUICK_DAL = Kept(0.70f, 0.65f)
    private val LONG_DAL = Kept(0.70f, 0.50f)

    private val UNCOOKED = Regex("""\b(raw|unprepared|uncooked)\b|\bflour\b|mature seeds, dry$|^grains, .*\bdry$|^grains, semolina$|^pasta \(.*\bdry$""")
    private fun any(vararg words: String) = Regex("\\b(" + words.joinToString("|") + ")\\b")
    private val quickDal = any("lentils?", "split")
    private val longDal = any("chickpeas?", "mung", "mungo", "pigeon", "cowpeas?", "kidney", "pinto", "black")
    private val flour = any("flour", "rice", "wheat", "millet", "sorghum", "barley", "bulgur", "semolina", "pasta")
    private val greens = any("spinach", "greens", "fenugreek leaves", "amaranth leaves", "kale", "chard", "collards")
    private val roots = any("potato", "carrots?", "taro", "beets?", "radish(es)?", "turnips?", "yam", "sweet potato")
    private val tomato = any("tomato(es)?")

    fun kept(food: FoodItem, way: Way): Kept {
        val n = food.name.lowercase()
        if (way == Way.RAW || !UNCOOKED.containsMatchIn(n)) return ALL
        // Meat, fish, egg and milk keep theirs (nutrition's choice): lots of protein and hardly any carbs.
        if (food.carbs100 < 5f && food.protein100 > 10f) return ALL
        val dry = food.protein100 > 15f
        return when {
            dry && quickDal.containsMatchIn(n) -> QUICK_DAL
            dry && longDal.containsMatchIn(n) -> LONG_DAL
            food.carbs100 > 60f && flour.containsMatchIn(n) -> GRAIN
            greens.containsMatchIn(n) -> GREENS
            roots.containsMatchIn(n) -> ROOTS
            tomato.containsMatchIn(n) -> TOMATO
            way == Way.GRAVY -> VEGETABLE_IN_GRAVY
            else -> VEGETABLE_FRIED
        }
    }

    /** [part] with what's left of its vitamins once cooked [way]. */
    fun cooked(part: Mix.Part, way: Way): Mix.Part {
        val k = kept(part.food, way)
        if (k == ALL) return part
        return part.copy(food = part.food.copy(micros = part.food.micros.mapValues { (key, v) ->
            when (key) { Micro.VIT_C.key -> v * k.vitC; Micro.FOLATE.key -> v * k.folate; else -> v }
        }))
    }

    private val WET = Regex("""\b(soup|stew|curry|gravy|shorba|rasam|sambar|kadhi)\b""")

    /**
     * How each of [parts] (its builder label, and the part) of a homemade [template] is cooked. [said]:
     * what was typed or the dish's name.
     */
    fun ways(template: Templates.Template?, parts: List<Pair<String, Mix.Part>>, said: String): List<Mix.Part> {
        val wet = WET.containsMatchIn(said.lowercase()) || parts.any { (l, _) -> Templates.DISH.leads[l]?.gravy == true }
        return parts.map { (label, p) ->
            cooked(p, when (template?.id) {
                Templates.DISH.id -> if (wet) Way.GRAVY else Way.DRY
                Templates.EGGS.id -> Way.DRY
                // Toppings go on raw; corn doesn't.
                Templates.BOWL.id -> if (label == "Corn") Way.GRAVY else Way.RAW
                // Onion or tomato in a home meal is the side on the plate.
                Templates.MEAL.id -> if (label == "Onion" || label == "Tomato") Way.RAW else Way.DRY
                else -> Way.RAW
            })
        }
    }
}
