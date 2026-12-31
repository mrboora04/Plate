package com.mrboora.plate

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.PlateDatabase
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.data.Water
import com.mrboora.plate.data.WaterContainers
import com.mrboora.plate.widget.loadState
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/** The widgets show the same numbers as the app: water, kcal left, and the user's own buttons. */
@RunWith(RobolectricTestRunner::class)
class WidgetStateTest {
    @org.junit.Before fun freshDatabase() = PlateDatabase.resetForTests()

    @Test
    fun widgetReadsTodaysNumbers() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dao = PlateDatabase.get(ctx).dao()
        val p = Profile(name = "V", sex = Sex.MALE, age = 22, heightCm = 180f, weightKg = 110f, goalWeightKg = 85f,
            activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 0.75f, waterGoalMl = 3000)
        dao.saveProfile(p)
        val day = LocalDate.now().toEpochDay()
        dao.saveWater(Water(day, 1250))
        dao.addEntry(FoodEntry(day = day, meal = Meal.LUNCH, name = "Poha", brand = "", grams = 200f, kcal = 260f, protein = 5f, carbs = 46f, fat = 6f))
        WaterContainers.save(ctx, listOf(WaterContainers.Container("Bottle", 500)))
        com.mrboora.plate.data.Units.save(ctx, com.mrboora.plate.data.Units.Prefs())

        val s = loadState(ctx)
        assertEquals(1250, s.waterMl)
        assertEquals(3000, s.waterGoal)
        assertEquals(Nutrition.targets(p).kcal - 260, s.kcalLeft)
        // The widget shows the first of the app's own buttons, from the same list.
        assertEquals(WaterContainers.buttons(ctx).take(2), s.buttons)
        assertEquals(listOf("+ Bottle 500 ml" to 500, "½ Bottle" to 250), s.buttons.map { it.label to it.ml })
    }

    @Test
    fun tappingAWidgetButtonAddsWater() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dao = PlateDatabase.get(ctx).dao()
        val day = LocalDate.now().toEpochDay()
        dao.saveWater(Water(day, 1250))
        val id = object : androidx.glance.GlanceId {}
        // "+ Bottle 500 ml", then "½ Bottle": the same action the buttons run.
        com.mrboora.plate.widget.AddWaterAction().onAction(ctx, id, androidx.glance.action.actionParametersOf(com.mrboora.plate.widget.MlKey to 500))
        assertEquals(1750, dao.waterNow(day)?.ml)
        com.mrboora.plate.widget.AddWaterAction().onAction(ctx, id, androidx.glance.action.actionParametersOf(com.mrboora.plate.widget.MlKey to 250))
        assertEquals(2000, dao.waterNow(day)?.ml)
    }

    @Test
    fun widgetNumbersFollowEveryChangeLive() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dao = PlateDatabase.get(ctx).dao()
        val day = LocalDate.now().toEpochDay()
        dao.saveWater(Water(day, 1000))
        val seen = mutableListOf<Int>()
        // What the widget draws from: it must change on its own, without the app open.
        val job = launch(kotlinx.coroutines.Dispatchers.IO) { com.mrboora.plate.widget.stateFlow(ctx).collect { seen += it.waterMl } }
        kotlinx.coroutines.withTimeout(5000) { while (seen.isEmpty()) kotlinx.coroutines.delay(20) }
        com.mrboora.plate.widget.AddWaterAction().onAction(ctx, object : androidx.glance.GlanceId {}, androidx.glance.action.actionParametersOf(com.mrboora.plate.widget.MlKey to 500))
        kotlinx.coroutines.withTimeout(5000) { while (1500 !in seen) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); kotlinx.coroutines.delay(20) } }
        job.cancel()
        assertEquals(listOf(1000, 1500), seen.distinct())
    }

    @Test
    fun rememberedReadingsSaveAndForget() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        com.mrboora.plate.data.UserAliases.remember(ctx, "Milk", "Milk 3.25%")
        com.mrboora.plate.data.UserAliases.remember(ctx, "scoop\tthing", "Oats")
        assertEquals("Milk 3.25%", com.mrboora.plate.data.UserAliases.load(ctx)["milk"])
        assertEquals(2, com.mrboora.plate.data.UserAliases.load(ctx).size)
        com.mrboora.plate.data.UserAliases.forget(ctx, "milk")
        assertEquals(null, com.mrboora.plate.data.UserAliases.load(ctx)["milk"])
    }

    @Test
    fun requestsSaveDetailsAndOnlyNamedOnesAreWatched() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val R = com.mrboora.plate.data.Requests
        R.add(ctx, "Tim Hortons", "Iced capp", "large, with milk")
        R.add(ctx, "", "", "my mom's poha recipe")
        val all = R.all(ctx)
        assertEquals("large, with milk", all.first { it.restaurant == "Tim Hortons" }.details)
        // Only the named one is checked for every hour; the other goes by email only.
        assertEquals(listOf("Tim Hortons"), R.pending(ctx).map { it.restaurant })
        R.markDone(ctx, R.pending(ctx).map { it.id }.toSet())
        assertTrue(R.pending(ctx).isEmpty())
    }

    @Test
    fun aFoodAlreadyOnThePhoneStillCompletesARequest() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        // The phone already has a menu file with the food in it (downloaded before the request).
        val header = "brand,name,kcal,protein,carbs,fat,grams,label,url"
        val filler = (1..1100).joinToString("\n") { "Chain $it,Item $it,100,1,10,1,100,1 item,https://x" }
        com.mrboora.plate.data.MenuUpdates.localFile(ctx).writeText("$header\n$filler\nTim Hortons,Iced Capp,250,4,40,9,300,1 medium,https://x")
        com.mrboora.plate.data.Requests.add(ctx, "Tim Hortons", "iced capp")
        // No network in tests: the download fails, which is the same as "not modified".
        val found = com.mrboora.plate.data.MenuUpdates.refresh(ctx)
        assertEquals(listOf("Tim Hortons – iced capp"), found.map { it.label })
        assertTrue(com.mrboora.plate.data.Requests.pending(ctx).isEmpty())
        assertTrue(com.mrboora.plate.data.MenuUpdates.lastChecked(ctx) > 0)
    }

    @Test
    fun aRequestRemembersTheFoodItBecameAndWhenItWasLogged() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val R = com.mrboora.plate.data.Requests
        val r = R.add(ctx, "", "banana skin")
        val row = com.mrboora.plate.data.FoodItem("Banana Skin", brand = "Ingredients", kcal100 = 70f, protein100 = 1f, carbs100 = 19f, fat100 = 0.3f)
        assertEquals(row, com.mrboora.plate.data.MenuUpdates.matchRow(r, listOf(row)))
        R.markAdded(ctx, mapOf(r.id to "Ingredients\tBanana Skin"))
        R.markLogged(ctx, r.id)
        val back = R.all(ctx).first { it.id == r.id }
        assertTrue(back.done && back.logged)
        assertEquals("Ingredients\tBanana Skin", back.addedAs)
    }

    @Test
    fun notNowIsRememberedPerSpot() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val N = com.mrboora.plate.data.NotifyAsk
        N.decline(ctx, "requests")
        assertTrue(N.declined(ctx, "requests"))
        assertTrue(!N.declined(ctx, "selfie"))
    }

    /** Under 18: foods are counted, and there's no kcal left to show. */
    @Test
    fun underEighteenCountsFoods() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dao = PlateDatabase.get(ctx).dao()
        dao.saveProfile(Profile(name = "V", sex = Sex.MALE, age = 16, heightCm = 180f, weightKg = 70f, goalWeightKg = 70f,
            activity = Activity.LIGHT, goal = Goal.MAINTAIN, paceKgPerWeek = 0f))
        val day = LocalDate.now().toEpochDay()
        listOf("Poha", "Dal", "Dal").forEach { dao.addEntry(FoodEntry(day = day, meal = Meal.LUNCH, name = it, brand = "", grams = 200f, kcal = 260f, protein = 5f, carbs = 46f, fat = 6f)) }
        val s = loadState(ctx)
        assertEquals(2, s.foods); assertEquals(null, s.kcalLeft); assertEquals(null, s.kcalTarget)
    }
}
