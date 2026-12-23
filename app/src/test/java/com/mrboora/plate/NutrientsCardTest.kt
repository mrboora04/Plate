package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.NutrientGoals
import com.mrboora.plate.data.NutrientsDay
import com.mrboora.plate.data.Sex
import com.mrboora.plate.ui.screens.NutrientHooks
import com.mrboora.plate.ui.screens.NutrientsCard
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Renders the Nutrients card closed and open to docs/screenshots/review/ for the design check. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1400dp-xxhdpi")
class NutrientsCardTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun e(name: String, micros: String) =
        FoodEntry(day = 20_000L, meal = Meal.LUNCH, name = name, brand = "", grams = 100f, kcal = 300f, protein = 0f, carbs = 0f, fat = 0f, micros = micros)

    private val entries = listOf(
        e("Dal (lentil curry)", "fibre=8;iron=4;calcium=60;vitD=0;potassium=600;magnesium=80;folate=180;vitB12=0.5;sodium=900"),
        e("Roti / chapati", "fibre=4;iron=2;calcium=20;vitD=0;potassium=100;magnesium=40;folate=40;vitB12=0;sodium=500"),
        e("Coffee with sugar, milk 3.25%", "fibre=0;iron=0.1;calcium=120;vitD=1;potassium=150;magnesium=10;folate=5;vitB12=0.4;sugars=12;satfat=3"),
        e("Chicken wrap", "").copy(kcal = 100f), e("Samosa", "").copy(kcal = 100f),
    )
    private val milk = FoodItem("Milk, 3.25%", "", 60f, 3f, 5f, 3f, 250f, drink = true, micros = mapOf("vitD" to 1.9f, "calcium" to 113f))
    private val goals = NutrientGoals.forPerson(
        File("src/main/assets/dri_targets.csv").readLines().asSequence().let { NutrientGoals.parse(it) }, Sex.MALE, 35, 2200,
    )
    private var logged by androidx.compose.runtime.mutableStateOf(entries)
    private fun hooks(hour: Int = 20, multi: Boolean = false, avoid: Set<String> = emptySet()) = NutrientHooks(
        range = { d, g -> NutrientsDay.range(entries, 20_000L, d, g) },
        tip = { m, t, left, g -> NutrientsDay.tip(m, t, listOf(milk to 250f), left, g = g) },
        onAddTip = { logged = logged + e("Milk, 3.25%", "vitD=4.8;calcium=283") }, onUndoTip = { _, _ -> logged = logged.dropLast(1) }, multiOn = multi, avoid = avoid, hour = { hour }, bottle = mapOf("vitD" to 15f, "iron" to 10f, "folate" to 1020f, "calcium" to 200f, "zinc" to 7.5f),
    )

    private fun save(name: String) {
        rule.waitForIdle()
        val bmp = captureWithPopups(rule.activity)
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(list: List<FoodEntry>, h: NutrientHooks, scale: Float = 1f, premium: Boolean = true, dark: Boolean = false) {
        logged = list
        rule.setContent {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, scale),
            ) {
                PlateTheme(dark = dark) {
                    Box(Modifier.fillMaxSize().background(Plate.colors.ground).padding(16.dp_)) {
                        if (premium) NutrientsCard(logged, isToday = true, kcalLeft = 700f, goals = goals, hooks = h)
                        else com.mrboora.plate.ui.screens.NutrientsTeaser({}, {})
                    }
                }
            }
        }
    }

    @Test fun tabThenAddThenUndo() {
        show(entries, hooks())
        save("nutrients_tab")
        rule.onNodeWithText("Calcium").performClick(); save("nutrients_tab_calcium")
        rule.onNodeWithText("Add, +283 mg").performClick(); save("nutrients_tab_added")
        rule.onNodeWithText("Added. Undo").performClick()
        rule.onNodeWithText("Add, +283 mg").assertExists()
    }
    /** The whole Today: the switch with its blue dot, and both sides of it. */
    private fun today(dark: Boolean) {
        val p = com.mrboora.plate.data.Profile(
            name = "Vishal", sex = Sex.MALE, age = 28, heightCm = 175f, weightKg = 80f, goalWeightKg = 75f,
            activity = com.mrboora.plate.data.Activity.entries[1], goal = com.mrboora.plate.data.Goal.LOSE, paceKgPerWeek = 0.5f, waterGoalMl = 2500,
        )
        val h = hooks()
        val name = if (dark) "_dark" else ""
        rule.setContent {
            PlateTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                    com.mrboora.plate.ui.screens.TodayScreen(
                        p, com.mrboora.plate.data.Nutrition.targets(p), java.time.LocalDate.now().toEpochDay(), logged, 1250,
                        androidx.compose.foundation.layout.PaddingValues(top = 24.dp_, bottom = 16.dp_), {}, {}, {}, {}, {},
                        nutrientsTab = { NutrientsCard(logged, isToday = true, kcalLeft = 700f, goals = goals, hooks = h) },
                        nutrientsLow = com.mrboora.plate.ui.screens.nutrientsLow(logged, true, goals, h), dayLine = true, pictures = true,
                    )
                }
            }
        }
        save("today_switch_meals$name")
        rule.onNodeWithText("Nutrients").performClick()
        rule.mainClock.advanceTimeBy(600)
        save("today_switch_nutrients$name")
    }
    @Test @Config(qualifiers = "w411dp-h1700dp-xxhdpi") fun todaySwitch() = today(false)
    @Test @Config(qualifiers = "w411dp-h1700dp-xxhdpi") fun todaySwitchDark() = today(true)

    @Test fun allThenBottle() {
        show(entries, hooks(multi = true))
        rule.onNodeWithText("All 11").performClick(); save("nutrients_all")
        rule.onNodeWithText("7 days").performClick(); save("nutrients_7_days")
        rule.onNodeWithText("Not your bottle?").performScrollTo().performClick(); save("nutrients_bottle")
    }

    /** Profile's Foods I don't eat, open with Nut allergy and Other allergy picked. */
    @Config(qualifiers = "w411dp-h2400dp-xxhdpi")
    @Test fun foodsIDontEat() {
        rule.setContent {
            var avoid by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(setOf<String>()) }
            PlateTheme {
                Box(Modifier.fillMaxSize().background(Plate.colors.ground).padding(16.dp_)) {
                    androidx.compose.foundation.layout.Column { com.mrboora.plate.ui.screens.FoodsIDontEatChoices(avoid, { avoid = it }) }
                }
            }
        }
        rule.onNodeWithText("Nut allergy").performClick()
        rule.onNodeWithText("Other allergy").performClick()
        rule.onNodeWithText("Sesame").performClick()
        save("nutrients_avoid")
    }

    /** Few foods with info: no single nutrient has 60%, so the short list says so. */
    @Test fun shortListEmpty() {
        // every food has info (coverage 100%), but each nutrient is known for only a third of the kcal
        show(listOf(e("Dal", "fibre=8"), e("Roti", "iron=2"), e("Paneer", "calcium=200")).map { it.copy(meal = Meal.LUNCH) }, hooks())
        save("nutrients_short_empty")
    }

    @Test fun early() {
        show(entries.take(1), hooks(hour = 9)); save("nutrients_early")
        rule.onNodeWithText("All 11").performClick(); save("nutrients_early_open")
    }
    @Test fun lowInfo() { show(entries + listOf(e("Butter chicken", ""), e("Naan", "")).map { it.copy(kcal = 900f) }, hooks()); save("nutrients_low_info") }
    @Test fun nothing() { show(emptyList(), hooks()); save("nutrients_nothing") }
    @Test fun teaser() { show(entries, hooks(), premium = false); save("nutrients_teaser") }
    @Test fun tabDark() { show(entries, hooks(), dark = true); save("nutrients_tab_dark") }
    @Test fun largeText() {
        show(entries, hooks(), scale = 1.3f); save("nutrients_text_130")
    }
    @Test fun hugeText() {
        show(entries, hooks(), scale = 2f); save("nutrients_text_200")
    }
}

private val Int.dp_ get() = androidx.compose.ui.unit.Dp(this.toFloat())
