package com.mrboora.plate

import com.mrboora.plate.data.Spelling
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundSearchTest {
    @Test fun joinedSplitAndBySound() {
        assertTrue(Spelling.sounds("Gulab Jamun", "gulabjamun"))
        assertTrue(Spelling.sounds("Gulabjamun", "gulab jamun"))
        assertTrue(Spelling.sounds("Medu Vada", "wada"))
        assertTrue(Spelling.sounds("Paneer tikka", "panir tika"))
        assertTrue(Spelling.sounds("Dhokla", "dokla"))
        assertTrue(Spelling.sounds("Kheer", "khir"))
        assertTrue(Spelling.sounds("Paneer", "paaner"))
    }

    @Test fun aWholeNameDropsNearMisses() {
        fun food(n: String) = com.mrboora.plate.data.FoodItem(name = n, kcal100 = 1f, protein100 = 0f, carbs100 = 0f, fat100 = 0f)
        val found = listOf(food("Shake and bake, dry"), food("Alcohol, rice (sake)"), food("Potato, flesh and skin, baked"))
        org.junit.Assert.assertEquals(listOf(found[0]), Spelling.fullNameOnly(found, "shake and bake"))
        org.junit.Assert.assertEquals(found, Spelling.fullNameOnly(found, "shake"))
    }

    @Test fun otherFoodsStayOut() {
        assertFalse(Spelling.sounds("Gulab Jamun", "jalebi"))
        assertFalse(Spelling.sounds("Banana", "ban a b"))
        assertFalse(Spelling.sounds("Rice", "ric x"))
    }
}

class FruitsHadTest {
    @org.junit.Test fun fromShakesAndTheFruitItself() {
        val had = com.mrboora.plate.data.Mix.fruitsHad(listOf("Banana & mango shake", "Apple Fritter", "Pineapple, raw"))
        org.junit.Assert.assertEquals(setOf("Banana", "Mango", "Pineapple"), had)
    }
}
