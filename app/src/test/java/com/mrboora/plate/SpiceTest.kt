package com.mrboora.plate

import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Portions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpiceTest {
    private fun food(name: String) = FoodItem(name = name, kcal100 = 375f, protein100 = 18f, carbs100 = 44f, fat100 = 22f, servingG = 100f, servingLabel = "100 g")

    /** A scanned pack of jeera offered "½ cup", "a piece" in your palm and 100 g. */
    @Test fun aSpiceIsTakenByTheSpoon() {
        val jeera = food("whole jeera")
        assertTrue(Portions.spoonFood(jeera))
        assertEquals(2.1f, Portions.usual(jeera).second, 0.01f)
        assertEquals("1 teaspoon · 2.1 g", Portions.usual(jeera).first)
    }

    @Test fun aDishWithASpiceInItsNameIsNot() {
        assertFalse(Portions.spoonFood(food("jeera rice")))
        assertFalse(Portions.spoonFood(food("Cinnamon bun")))
    }
}
