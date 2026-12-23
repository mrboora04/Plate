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
    }

    @Test fun otherFoodsStayOut() {
        assertFalse(Spelling.sounds("Gulab Jamun", "jalebi"))
        assertFalse(Spelling.sounds("Banana", "ban a b"))
        assertFalse(Spelling.sounds("Rice", "ric x"))
    }
}
