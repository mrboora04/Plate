package com.mrboora.plate

import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MicroFill
import com.mrboora.plate.data.Mix
import com.mrboora.plate.data.toItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.16.8 test: a month of logging, and the Nutrients card said "Counted from 0 of 6 foods". */
class MicroFillTest {
    private val banana = FoodCatalog.foods.first { it.name == "Banana" }

    private fun row(f: FoodItem, amount: Float, unit: String = "g", micros: String = "") =
        FoodEntry(day = 1, meal = Meal.SNACK, name = f.name, brand = f.brand, grams = amount, kcal = f.kcalFor(if (unit == "item" && !f.perItem) amount * f.servingG else amount),
            protein = 0f, carbs = 0f, fat = 0f, unit = unit, micros = micros)

    private fun saved(f: FoodItem) = com.mrboora.plate.data.SavedFood(
        f.key, f.name, f.brand, f.kcal100, f.protein100, f.carbs100, f.fat100, f.servingG, f.source == FoodItem.Source.CUSTOM, 0L,
        f.perItem, f.estimated, f.servingLabel, f.drink, com.mrboora.plate.data.Micro.encode(f.micros), f.recipe?.encode().orEmpty(),
    )

    @Test fun everydayFoodsHaveTheirTwinsMicros() {
        assertTrue(banana.micros.isNotEmpty())
        assertEquals(358f, banana.micros.getValue("potassium"), 0.5f)
    }

    @Test fun oldRowsGetMicrosScaledToTheirCalories() {
        val filled = MicroFill.fill(row(banana, 120f)) { banana }
        assertEquals(358f * 1.2f, filled.microsMap.getValue("potassium"), 1f)
        // Logged as 1 item of a per-100 g food: same as 120 g.
        val item = MicroFill.fill(row(banana, 1f, unit = "item")) { banana }
        assertEquals(358f * 1.2f, item.microsMap.getValue("potassium"), 1f)
    }

    @Test fun rowsThatHaveMicrosOrNoMatchStayAsTheyAre() {
        val has = row(banana, 120f, micros = "fibre=9")
        assertEquals(has, MicroFill.fill(has) { banana })
        val none = row(FoodItem("Chicken wrap", "Osmow's", 250f, 10f, 20f, 12f, perItem = true), 1f, unit = "item")
        assertEquals("", MicroFill.fill(none) { null }.micros)
    }

    @Test fun homemadeDishesAddUpTheirIngredients() {
        val rice = FoodItem("Rice", "", 130f, 2.7f, 28f, 0.3f, micros = mapOf("iron" to 0.2f, "fibre" to 0.4f))
        val dal = FoodItem("Lentils", "", 116f, 9f, 20f, 0.4f, micros = mapOf("iron" to 3.3f, "fibre" to 7.9f))
        val ghee = FoodItem("Ghee", "", 900f, 0f, 0f, 100f) // no micros, 5 g = 45 kcal of 537
        val dish = Mix.build("Dal rice", listOf(Mix.Part(rice, 200f), Mix.Part(dal, 200f), Mix.Part(ghee, 5f)), servings = 2)
        assertEquals((0.4f + 6.6f) / 2, dish.micros.getValue("iron"), 0.01f)
        // Too much of the dish unknown: the nutrient is left out rather than shown low.
        val heavy = Mix.build("Ghee rice", listOf(Mix.Part(rice, 100f), Mix.Part(ghee, 30f)), servings = 1)
        assertFalse("iron" in heavy.micros)
    }

    /** 2.16.17 test: 8 slices of a paneer pizza, and all 11 nutrients said "No info yet". */
    @Test fun aPaneerPizzaKnowsItsVitamins() {
        val paneer = FoodCatalog.foods.first { it.name == "Paneer" }
        val base = FoodItem("Pizza, cheese", "", 261f, 11.9f, 33.1f, 9f, micros = mapOf("calcium" to 155f, "iron" to 1.991f, "vitB12" to 0.076f))
        val now = Mix.build("Party cheese pizza with paneer", listOf(Mix.Part(base, 1745f), Mix.Part(paneer, 195f)), servings = 16, unit = "slice")
        assertEquals((17.45f * 155f + 1.95f * 480f) / 16, now.micros.getValue("calcium"), 1f)
        // Paneer's B12 was never measured and it's over a tenth of the pizza.
        assertFalse("vitB12" in now.micros)
        // One saved before: filled from its recipe, and the licence is named on it.
        val old = saved(now.copy(micros = emptyMap()))
        val foods = listOf(base, paneer).associateBy { it.name }
        val fixed = MicroFill.fromRecipe(old, foods::get)!!
        assertEquals(now.micros.getValue("calcium"), com.mrboora.plate.data.Micro.decode(fixed.micros).getValue("calcium"), 2f)
        assertEquals(old.kcal100, fixed.kcal100)
        assertTrue(com.mrboora.plate.data.Sources.credit(fixed.toItem()) != null)
        // Nothing to add, or an ingredient nobody knows: left alone.
        assertEquals(null, MicroFill.fromRecipe(fixed, foods::get))
        assertEquals(null, MicroFill.fromRecipe(old) { null })
    }

    @Test fun everydayPaneerNamesItsLicence() {
        val S = com.mrboora.plate.data.Sources
        val paneer = FoodCatalog.foods.first { it.name == "Paneer" }
        assertTrue(S.credit(paneer) != null)
        val saved = saved(paneer).toItem()
        assertTrue(S.credit(saved) != null)
        assertEquals("@plate", S.mark(saved))
        assertEquals("Plate's estimate", S.about(saved).first)
        assertEquals(null, S.credit(banana))
    }

    @Test fun aCartonsMilkGetsTheVitaminsItsLabelLeavesOut() {
        val whole = "Milk, fluid, whole, pasteurized, homogenized, 3.25% M.F."
        val cnf = com.mrboora.plate.data.FoodItem(whole, kcal100 = 60f, protein100 = 3f, carbs100 = 5f, fat100 = 3f, servingG = 250f, servingLabel = "1 cup", micros = mapOf("calcium" to 120f, "sodium" to 40f))
        val row = com.mrboora.plate.data.FoodEntry(day = 0, meal = com.mrboora.plate.data.Meal.SNACK, name = "Milk 3.25%", brand = "Gay Lea", grams = 500f, unit = "ml", kcal = 300f, protein = 16f, carbs = 26f, fat = 18f, micros = "sodium=250")
        val m = com.mrboora.plate.data.Micro.decode(com.mrboora.plate.data.MicroFill.fill(row, { n -> cnf.takeIf { n == whole } }) { null }.micros)
        assertEquals(600f, m["calcium"]!!, 1f)
        // The label's own number stays.
        assertEquals(250f, m["sodium"]!!, 0.1f)
        assertEquals(null, com.mrboora.plate.data.MilkKinds.twin("Oat milk 3.25%", "Some"))
    }

    @Test fun aLoggedMilkReadsShort() {
        assertEquals("Milk · 3.25%", com.mrboora.plate.data.MilkKinds.rowName("Milk, fluid, whole, pasteurized, homogenized, 3.25% M.F.", ""))
        assertEquals("Milk · Skim", com.mrboora.plate.data.MilkKinds.rowName("Milk, fluid, skim, 0.1% M.F.", "").replace("skim", "Skim"))
        assertEquals("Milk 3.25%", com.mrboora.plate.data.MilkKinds.rowName("Milk 3.25%", "Gay Lea"))
    }

    @Test fun aBananaSavedWithoutVitaminsGetsThemBack() {
        val old = banana.copy(micros = emptyMap(), source = FoodItem.Source.SAVED)
        val filled = MicroFill.saved(old)
        assertEquals(358f, filled.micros.getValue("potassium"), 0.5f)
        assertEquals(old.kcal100, filled.kcal100, 0f)
        // Someone's own brand isn't the plain food.
        assertTrue(MicroFill.saved(old.copy(brand = "Dole")).micros.isEmpty())
        assertTrue(MicroFill.saved(old.copy(name = "Banana bread")).micros.isEmpty())
    }
}
