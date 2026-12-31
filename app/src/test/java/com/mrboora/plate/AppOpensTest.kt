package com.mrboora.plate

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The app's main state starts without crashing (2.16.6 crashed on opening: the first init block
 * read the week-burn state before it was declared). Kotlin runs init blocks and properties top to
 * bottom, so a test that only builds the ViewModel catches this kind of mistake.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppOpensTest {
    @Test fun viewModelStarts() {
        val vm = PlateViewModel(ApplicationProvider.getApplicationContext<Application>())
        assertNotNull(vm.weekBurn.value)
    }

    /** Left open over midnight, food was added to yesterday (Boora's audit comment, Dec 28). */
    @Test fun aNewDayStartsByItself() {
        val vm = PlateViewModel(ApplicationProvider.getApplicationContext<Application>())
        val today = PlateViewModel.today()
        vm.checkDay(today + 1)
        assertEquals(today + 1, vm.day.value); assertEquals(today + 1, vm.todayDay.value)
        // A past day someone is looking at stays where it is.
        vm.shiftDay(-1_000)
        val looking = vm.day.value
        vm.checkDay(today + 2)
        assertEquals(looking, vm.day.value); assertEquals(today + 2, vm.todayDay.value)
    }

    /** The premium page promised home dishes, but search never looked at them (Dec 28). */
    @Test fun homeDishesAreFound() = kotlinx.coroutines.runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PlateViewModel(app)
        com.mrboora.plate.data.Premium.on.value = true
        listOf("harira" to "Moroccan harira", "kimchi jjigae" to "Kimchi jjigae", "haleem" to "Hyderabadi mutton haleem", "mirchi ka salan" to "Mirchiyon ka salan").forEach { (typed, dish) ->
            val found = vm.searchLocal(typed)
            assertEquals("$typed: ${found.map { it.name }}", 1, found.count { it.name == dish })
        }
        // Its recipe has no oil or ghee in it, so it stays out until it's fixed.
        assertEquals(0, vm.searchLocal("lamb kadhai").count { it.name == "Lamb kadhai" })
        // Not the milk chocolate with almonds (phone test of 2.16.19).
        listOf("almond milk" to "almond beverage, plain", "soya milk" to "soy beverage, plain", "cashew milk" to "cashew beverage").forEach { (typed, name) ->
            val first = vm.searchLocal(typed).first()
            org.junit.Assert.assertTrue("$typed: ${first.name}", name in first.name); org.junit.Assert.assertTrue(first.kcal100 < 60f)
        }
        com.mrboora.plate.data.Premium.on.value = false
        assertEquals(0, vm.searchLocal("harira").count { it.name == "Moroccan harira" })
    }
}
