package com.mrboora.plate

import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.CookingLoss
import com.mrboora.plate.data.DishPack
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.FoodsIDontEat
import com.mrboora.plate.data.Recipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.16.9 test: "Not sure what to make?" and tips ignored "Foods I don't eat" for dishes. */
class AllergyIdeasTest {
    private val all = FoodsIDontEat.parse(java.io.File("src/main/assets/foods_i_dont_eat.csv").readLines().asSequence())
    private val dishes = DishPack.parse(
        java.io.File("src/main/assets/dishes/dishes_pack1.csv").readLines().drop(1),
        java.io.File("src/main/assets/dishes/dish_lines_pack1.csv").readLines().drop(1),
    )

    private val groups = java.io.File("src/main/assets/cnf_foods.csv").readLines().mapNotNull { CanadianFoods.parseEntry(it) }
        .associate { it.first.name to it.second }
    private fun lines(d: DishPack.Dish) = FoodsIDontEat.linesOf(d) { groups[it] }

    @Test fun eggsAreNotMilk() {
        val milk = FoodsIDontEat.expand(setOf("allergy_milk"), all)
        val egg = DishPack.Line("boiled_eggs", 4f, "each", 200f, "Egg, chicken, whole, cooked, boiled in shell, hard-cooked", 282f)
        val d = dishes.first().copy(name = "Egg curry", lines = listOf(egg))
        assertFalse(FoodsIDontEat.hidesFood(d.name, lines(d), null, milk))
        assertTrue(FoodsIDontEat.hidesFood(d.name, lines(d), null, FoodsIDontEat.expand(setOf("allergy_egg"), all)))
    }

    @Test fun ideasLeaveOutWhatYouDontEat() {
        val milk = FoodsIDontEat.expand(setOf("allergy_milk"), all)
        val byName = dishes.associateBy { it.name }
        fun hidden(f: com.mrboora.plate.data.FoodItem) =
            FoodsIDontEat.hidesFood(f.name, byName[f.name]?.let(::lines).orEmpty(), groups[f.name], milk)
        fun ideas(h: (com.mrboora.plate.data.FoodItem) -> Boolean) = com.mrboora.plate.data.MealIdeas.rank(
            com.mrboora.plate.data.Meal.DINNER, emptyList(), emptyList(), dishes.map { it.portion() }, { null }, null, false, 0L, hidden = h,
        ).map { it.usual.first().food.name }
        val shown = ideas(::hidden)
        assertTrue(shown.isNotEmpty())
        assertTrue(shown.size < ideas { false }.size)
        assertTrue(shown.none { n -> byName.getValue(n).lines.any { it.plateFood.startsWith("Yogourt") || it.plateFood.startsWith("Butter") } })
    }

    @Test fun milkAllergyHidesAPaneerIdea() {
        val milk = FoodsIDontEat.expand(setOf("allergy_milk"), all)
        assertTrue(FoodsIDontEat.hidesFood("Paneer curry", emptyList(), null, milk))
        assertTrue(FoodsIDontEat.hidesFood("Palak", listOf("paneer" to null), null, milk))
    }

    @Test fun milkAllergyHidesADishWithAYogurtLine() {
        val milk = FoodsIDontEat.expand(setOf("allergy_milk"), all)
        val yogurtDish = dishes.first { d -> d.lines.any { it.plateFood.startsWith("Yogourt") } }
        assertTrue(FoodsIDontEat.hidesFood(yogurtDish.name, lines(yogurtDish), null, milk))
    }

    @Test fun sesameAllergyStillAllowsLentilCurry() {
        val sesame = FoodsIDontEat.expand(setOf("allergy_sesame"), all)
        assertFalse(FoodsIDontEat.hidesFood("Dal (lentil curry)", emptyList(), null, sesame))
        assertTrue(FoodsIDontEat.hidesFood("Tahini dip", emptyList(), null, sesame))
    }

    // ---- Nutrition's audit of what Plate suggests (Dec 28) ----

    private val india = listOf("haryana" to "Haryana", "all" to "India").flatMap { (dir, place) ->
        fun read(f: String) = listOf("packs", "../packs").map { java.io.File("$it/india/$dir/$f.csv") }.first { it.exists() }.readText()
        com.mrboora.plate.data.Packs.parse(place, read("foods"), read("names"))
    }
    private fun filter(tag: String, foods: List<com.mrboora.plate.data.PackFood> = india, saved: (String) -> Recipe? = { null }) =
        FoodsIDontEat.Filter(FoodsIDontEat.expand(setOf(tag), all), { groups[it] }, { n -> dishes.firstOrNull { it.name == n } }, { foods }, saved)
    private fun made(name: String, vararg of: String) =
        FoodItem(name, "Homemade", 150f, 4f, 20f, 6f, 200f, perItem = true, recipe = Recipe(of.map { Recipe.Ingredient(it, 50f) }, 2))
    private fun pack(id: String) = india.first { it.id == id }.food

    @Test fun aDishYouMadeIsCheckedByWhatIsInIt() {
        val sabji = made("Aloo gajar sabji", "Potato, flesh and skin, raw", "Carrot, raw", "Butter, Clarified butter (ghee)")
        assertTrue(filter("allergy_milk").hides(sabji))
        assertFalse(filter("allergy_egg").hides(sabji))
        // By its food group too, with no telling word in the name.
        val vegetarian = FoodsIDontEat.expand(setOf("vegetarian"), all)
        val meat = groups.entries.first { (n, g) -> FoodsIDontEat.hides(listOf(n), g, vegetarian) && !FoodsIDontEat.hides(listOf(n), null, vegetarian) }.key
        assertTrue(filter("vegetarian").hides(made("Stew", meat)))
        // A pack food, or another dish you made, inside it.
        assertTrue(filter("allergy_milk").hides(made("Plate", pack("dahi_plain").name)))
        assertFalse(filter("allergy_wheat").hides(made("Plate", pack("bajra_roti").name)))
        assertTrue(filter("allergy_milk") { if (it == sabji.key) sabji.recipe else null }.hides(made("Lunch", sabji.name)))
        // A diary row has only the name: the saved dish says what's in it.
        assertTrue(filter("allergy_milk") { if (it == sabji.key) sabji.recipe else null }.hides(sabji.copy(recipe = null)))
    }

    @Test fun aPotKeepsWhatIsInIt() {
        val L = com.mrboora.plate.data.Leftovers
        val pot = L.cooked(emptyList(), made("Aloo gajar sabji", "Carrot, raw", "Butter, Clarified butter (ghee)"), 4f, 1f, 1_000L)
        val back = L.decode(L.encode(pot))
        assertEquals(pot.single().food.recipe, back.single().food.recipe)
        assertTrue(filter("allergy_milk").hides(back.single().food))
        // One saved before this has ten columns, and still reads.
        assertEquals(null, L.decode(L.encode(pot).substringBeforeLast("\t")).single().food.recipe)
    }

    @Test fun onlyTheIndianFoodsThatHaveItAreHidden() {
        val veg = filter("vegetarian")
        listOf("arhar_dal", "gehu_roti", "dahi_plain").forEach { assertFalse(it, veg.hides(pack(it))) }
        assertTrue(veg.hides(india.first { it.food.name.contains("murgh", true) || it.english.contains("chicken", true) }.food))
        assertTrue(filter("allergy_milk").hides(pack("dahi_plain")))
        assertTrue(filter("allergy_wheat").hides(pack("gehu_roti")))
        // Its marks say what's in it, not its name: this roti has no wheat.
        assertFalse(filter("allergy_wheat").hides(pack("bajra_roti")))
        assertTrue(india.count { !veg.hides(it.food) } > 800)
        // Two foods in one row are both checked.
        val ghee = pack("gehu_roti").copy(name = "${pack("bajra_roti").name} with ${pack("ghee").name.lowercase()}")
        assertTrue(filter("allergy_milk").hides(ghee)); assertFalse(filter("allergy_egg").hides(ghee))
    }

    @Test fun anUnmarkedIndianFoodStaysHidden() {
        val dal = india.first { it.id == "arhar_dal" }
        assertTrue(filter("vegetarian", listOf(dal.copy(has = null))).hides(dal.food))
        assertTrue(filter("vegetarian", emptyList()).hides(dal.food))
        assertFalse(filter("vegetarian", listOf(dal.copy(has = emptySet()))).hides(dal.food))
        assertFalse(FoodsIDontEat.Filter(emptyList(), { null }).hides(dal.food))
        // Often made with fish, though Plate's recipe isn't.
        assertTrue(filter("allergy_fish").hides(pack("eromba")))
        assertEquals(emptySet<String>(), india.first { it.id == "kela" }.has)
    }

    @Test fun homeRecipesLoseVitaminsInCooking() {
        val foods = java.io.File("src/main/assets/cnf_foods.csv").readLines().mapNotNull { CanadianFoods.parseLine(it) }.associateBy { it.name }
        fun kept(n: String) = CookingLoss.kept(foods.getValue(n), CookingLoss.Way.GRAVY)
        assertEquals(CookingLoss.Kept(0.70f, 0.65f), kept("Lentils, mature seeds, dry"))
        assertEquals(CookingLoss.Kept(0.70f, 0.50f), kept("Chickpeas (garbanzo beans, bengal gram), mature seeds, dry"))
        assertEquals(CookingLoss.Kept(0.85f, 0.85f), kept("Grains, rice, white, long-grain, regular, dry"))
        assertEquals(CookingLoss.Kept(1f, 1f), kept("Chickpeas (garbanzo beans, bengal gram), mature seeds, boiled"))
        val d = dishes.first { it.name == "Moroccan harira" }
        val pot = d.potMicros { foods[it] }
        fun raw(k: String) = d.lines.sumOf { l -> ((foods[l.plateFood]?.micros?.get(k) ?: 0f) * l.grams / 100f).toDouble() }.toFloat()
        assertTrue(pot.getValue("folate") < raw("folate") * 0.9f)
        assertEquals(raw("iron"), pot.getValue("iron"), raw("iron") * 0.01f)
    }

    @Test fun noAllergyHidesNothing() {
        assertFalse(FoodsIDontEat.hidesFood("Paneer curry", emptyList(), null, emptyList()))
        assertEquals(0, FoodsIDontEat.expand(emptySet(), all).size)
    }

    @Test fun proteinFollowsTheProfileActivity() {
        val p = com.mrboora.plate.data.Profile(name = "P", sex = com.mrboora.plate.data.Sex.MALE, age = 30, heightCm = 180f,
            weightKg = 80f, goalWeightKg = 80f, activity = com.mrboora.plate.data.Activity.SEDENTARY, goal = com.mrboora.plate.data.Goal.MAINTAIN, paceKgPerWeek = 0f)
        val N = com.mrboora.plate.data.Nutrition
        assertEquals(80, N.targets(p).proteinG)                                                     // sedentary 1.0 g/kg
        assertEquals(112, N.targets(p.copy(activity = com.mrboora.plate.data.Activity.MODERATE)).proteinG) // 1.4 g/kg
        assertEquals(96, N.targets(p.copy(goal = com.mrboora.plate.data.Goal.LOSE)).proteinG)     // 1.0 + 0.2 when losing
        // A week level (premium) changes the kcal, not the protein.
        assertEquals(80, N.targets(p, activityFactor = 1.9f).proteinG)
        // Capped at 2.2 g/kg of goal weight.
        assertEquals(110, N.targets(p.copy(activity = com.mrboora.plate.data.Activity.MODERATE, goalWeightKg = 50f)).proteinG)
    }
}
