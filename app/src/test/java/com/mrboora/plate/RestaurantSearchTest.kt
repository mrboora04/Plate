package com.mrboora.plate

import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.RestaurantFoods
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** On-phone restaurant search. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RestaurantSearchTest {
    private val foods = RestaurantFoods(ApplicationProvider.getApplicationContext())

    /** 2.15.26 test (Boora, Dec 8): "popeyes burger" found nothing; Popeyes calls them chicken sandwiches. */
    @Test fun burgerFindsAChainsSandwiches() {
        val found = foods.search("popeyes burger")
        assertTrue(found.isNotEmpty())
        assertTrue(found.all { it.brand == "Popeyes" })
        assertTrue(found.any { it.name.contains("Sandwich") })
    }

    /** Boora, Dec 29: "Lava Cake Flight" said Added, but the open app still had the old menu. */
    @Test fun aNewMenuIsReadWithoutARestart() {
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        fun row(name: String) = "Test Diner,$name,350,4,47,17,,1 cake,https://example.com"
        val old = (1..1000).map { row("Dish $it") }
        val file = com.mrboora.plate.data.MenuUpdates.localFile(app)
        try {
            assertTrue(foods.menu("Test Diner").isEmpty())
            file.writeText(old.joinToString("\n"))
            assertTrue(foods.menu("Test Diner").size == 1000)
            org.junit.Assert.assertNull(foods.menu("Test Diner").firstOrNull { it.name == "Lava Cake" })
            file.writeText((old + row("Lava Cake")).joinToString("\n"))
            val cake = foods.menu("Test Diner").first { it.name == "Lava Cake" }
            org.junit.Assert.assertEquals(cake, foods.find(cake.key))
        } finally { file.delete() }
        assertTrue(foods.menu("Test Diner").isEmpty())
    }

    /** A chain that does sell burgers still shows them before its sandwiches. */
    @Test fun realBurgersStillComeFirst() {
        val found = foods.search("mcdonalds burger")
        assertTrue(found.isNotEmpty())
        assertTrue(found.first().name.contains("burger", ignoreCase = true))
    }
}
