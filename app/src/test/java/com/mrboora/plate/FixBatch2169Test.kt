package com.mrboora.plate

import com.mrboora.plate.data.DishPack
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.MealIdeas
import com.mrboora.plate.data.MyFoods
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Findings from Boora's own 2.16.8 phone test (Dec 18). */
class FixBatch2169Test {
    @Test fun yourDishGoesFirstOnlyWhenItIsWhatYouTyped() {
        // "milk" is only an ingredient of the coffee: it waits until after the milks.
        assertFalse(MyFoods.leads("milk", "Coffee with sugar, milk 3.25%"))
        assertTrue(MyFoods.leads("chicken", "Chicken rice sabji"))
        assertTrue(MyFoods.leads("chiken rice", "Chicken rice sabji"))
        // Two words that are all in the name still mean that dish.
        assertTrue(MyFoods.leads("aloo carrot", "Rice aloo carrot sabji"))
        assertFalse(MyFoods.leads("aloo", "Rice aloo carrot sabji"))
    }

    @Test fun aBananaIsNotSomethingToMake() {
        assertTrue(MealIdeas.readyToEat(FoodItem("Banana", "", 89f, 1.1f, 23f, 0.3f, 120f)))
        assertTrue(MealIdeas.readyToEat(FoodItem("Banana, raw", "", 89f, 1.1f, 23f, 0.3f, 120f)))
        assertTrue(MealIdeas.readyToEat(FoodItem("Carrots, raw", "", 41f, 0.9f, 10f, 0.2f, 60f)))
        assertFalse(MealIdeas.readyToEat(FoodItem("Banana bread", "", 326f, 4f, 55f, 10f, 60f).copy(name = "Banana bread with walnuts and raisins")))
        assertFalse(MealIdeas.readyToEat(FoodItem("Chicken rice sabji", "Homemade", 150f, 9f, 18f, 4f, 250f)))
    }

    @Test fun recipeAmountsReadLikeARecipe() {
        assertEquals("⅓", DishPack.qty(0.333f))
        assertEquals("1½", DishPack.qty(1.5f))
        assertEquals("250", DishPack.qty(250f))
        assertEquals("¼", DishPack.qty(0.25f))
        assertEquals("1", DishPack.qty(0.95f))
        val l = DishPack.Line("green_lentils", 0.333f, "cup", 63.9f, "Lentils", 225f)
        assertEquals("Green lentils", l.what)
        assertEquals("⅓ cup", l.howMuch)
        assertEquals("2 cups", l.copy(amount = 2f).howMuch)
        assertEquals("4", l.copy(unit = "each", amount = 4f).howMuch)
        assertEquals("a little", l.copy(unit = "tsp", amount = 0.05f).howMuch)
    }

    @Test fun everyHomeRecipeSaysWhatYouNeed() {
        fun read(f: String) = File("src/main/assets/dishes/$f").readLines().drop(1)
        val dishes = DishPack.parse(read(DishPack.DISHES), read(DishPack.LINES))
        for (d in dishes) for (l in d.lines) {
            assertTrue("${d.name}: ${l.ingredient}", l.what.isNotBlank() && '_' !in l.what)
            assertTrue("${d.name}: ${l.ingredient} ${l.amount}", l.howMuch.isNotBlank() && !l.howMuch.startsWith("0 "))
        }
    }
}
