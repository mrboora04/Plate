package com.mrboora.plate

import com.mrboora.plate.data.DishPack
import com.mrboora.plate.data.FoodsIDontEat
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

    private fun lines(d: DishPack.Dish) = d.lines.flatMap { l -> listOf(l.ingredient to null, l.plateFood to null) }

    @Test fun milkAllergyHidesAPaneerIdea() {
        val milk = FoodsIDontEat.expand(setOf("allergy_milk"), all)
        assertTrue(FoodsIDontEat.hidesFood("Paneer curry", emptyList(), null, milk))
        assertTrue(FoodsIDontEat.hidesFood("Palak", listOf("paneer" to null), null, milk))
    }

    @Test fun milkAllergyHidesADishWithAYogurtLine() {
        val milk = FoodsIDontEat.expand(setOf("allergy_milk"), all)
        val yogurtDish = dishes.first { d -> d.lines.any { it.plateFood.startsWith("Yogourt") } }
        assertTrue(FoodsIDontEat.hidesFood(yogurtDish.name, lines(yogurtDish), null, milk))
        // A dish with no dairy line stays.
        val noDairy = dishes.first { d -> d.lines.none { it.plateFood.contains("Yogourt") || it.plateFood.startsWith("Butter") || it.plateFood.contains("milk", true) } }
        assertFalse(FoodsIDontEat.hidesFood(noDairy.name, lines(noDairy), null, milk))
    }

    @Test fun sesameAllergyStillAllowsLentilCurry() {
        val sesame = FoodsIDontEat.expand(setOf("allergy_sesame"), all)
        assertFalse(FoodsIDontEat.hidesFood("Dal (lentil curry)", emptyList(), null, sesame))
        assertTrue(FoodsIDontEat.hidesFood("Tahini dip", emptyList(), null, sesame))
    }

    @Test fun noAllergyHidesNothing() {
        assertFalse(FoodsIDontEat.hidesFood("Paneer curry", emptyList(), null, emptyList()))
        assertEquals(0, FoodsIDontEat.expand(emptySet(), all).size)
    }

    @Test fun proteinFollowsTheProfileActivity() {
        val p = com.mrboora.plate.data.Profile(name = "P", sex = com.mrboora.plate.data.Sex.MALE, age = 30, heightCm = 180f,
            weightKg = 80f, goalWeightKg = 80f, activity = com.mrboora.plate.data.Activity.SEDENTARY, goal = com.mrboora.plate.data.Goal.MAINTAIN)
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
