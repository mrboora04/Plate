package com.mrboora.plate

import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.FoodRequest
import com.mrboora.plate.data.MenuUpdates
import com.mrboora.plate.data.MyFoods
import com.mrboora.plate.data.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Boora's beer search on 2.16.1 (Dec 11): root beer first, "Ingredients" as a brand, a request stuck waiting. */
class BeerSearchTest {
    private fun row(brand: String, name: String, estimate: Boolean = false) = FoodItem(
        name, brand = brand, kcal100 = 48f, protein100 = 0.5f, carbs100 = 3.5f, fat100 = 0f,
        origin = Sources.MENU, estimated = if (estimate) "kpcf" else "",
    )

    @Test
    fun aRequestWithTheCanSizeInItsDetailsStillArrives() {
        val beer = row("Ingredients", "Beer 6%", estimate = true)
        assertTrue(MenuUpdates.matches(FoodRequest(1, "", "6% beer", 0, false, "473 ml tall can"), beer))
        assertTrue(MenuUpdates.matches(FoodRequest(2, "", "beer", 0, false, "the 6% one"), beer))
        // A strength in the details still has to be right.
        assertFalse(MenuUpdates.matches(FoodRequest(3, "", "beer", 0, false, "9.6% strong"), beer))
    }

    @Test
    fun plateListIsNotABrand() {
        val beer = row("Ingredients", "Beer 6%", estimate = true)
        assertEquals("Plate's estimate", Sources.line(beer))
        assertTrue(Sources.namesBrand(beer))
        // A real chain's estimate keeps its own words.
        assertEquals("Estimated from the dish", Sources.line(row("Amaya", "Butter Chicken", estimate = true)))
    }

    @Test
    fun beerComesBeforeRootBeer() {
        val foods = listOf(
            row("McDonald's", "Barq's Root Beer (Small)"),
            FoodItem("Carbonated drinks, root beer", kcal100 = 41f, protein100 = 0f, carbs100 = 10.6f, fat100 = 0f),
            FoodItem("Sausage, Beerwurst, beer salami, pork", kcal100 = 238f, protein100 = 14f, carbs100 = 2f, fat100 = 19f),
            FoodItem("Alcohol, beer, regular, (5% alcohol by volume)", kcal100 = 43f, protein100 = 0.5f, carbs100 = 3.5f, fat100 = 0f),
            row("Ingredients", "Beer 6%", estimate = true),
        )
        val names = MyFoods.namedFirst("beer", foods).map { it.name }
        assertEquals(listOf("Alcohol, beer, regular, (5% alcohol by volume)", "Beer 6%"), names.take(2))
        // Two words typed: the order is left alone.
        assertEquals(foods, MyFoods.namedFirst("root beer", foods))
    }

    @Test
    fun theFoodItselfComesBeforeItsSkin() {
        val foods = listOf(
            row("Ingredients", "Banana Skin", estimate = true),
            FoodItem("Banana", kcal100 = 89f, protein100 = 1.1f, carbs100 = 23f, fat100 = 0.3f),
        )
        for (typed in listOf("banana", "bananas", "banaba")) {
            assertEquals(listOf("Banana", "Banana Skin"), MyFoods.namedFirst(typed, foods).map { it.name })
        }
    }
}
