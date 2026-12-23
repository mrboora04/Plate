package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.DishPack
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MealIdeas
import com.mrboora.plate.data.Premium
import com.mrboora.plate.ui.screens.IdeaHooks
import com.mrboora.plate.ui.screens.LocalIdeas
import com.mrboora.plate.ui.screens.MealIdeasCard
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Board WhatYouNeed: a recipe idea lists what to buy and cook, for the pot or for what you'll eat. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1100dp-xxhdpi")
class WhatYouNeedTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun read(f: String) = File("src/main/assets/dishes/$f").readLines().drop(1)
    private val dishes = DishPack.parse(read(DishPack.DISHES), read(DishPack.LINES))
    private val chicken = dishes.first { it.name == "Green chicken hara masala" }
    private var added: List<MealIdeas.Part>? = null

    private fun open(dark: Boolean = false, scale: Float = 1f, eaten: Boolean = false) {
        Premium.on.value = true
        RuntimeEnvironment.setFontScale(scale)
        val part = MealIdeas.Part(chicken.portion(), 1f)
        val idea = MealIdeas.Idea(chicken.name, MealIdeas.Kind.DISH, listOf(part), listOf(part), true, "a home recipe")
        val hooks = IdeaHooks(
            ideas = { listOf(idea) }, onAdd = { _, _, p -> added = p }, onCooked = { _, _, _ -> },
            recipe = { f -> dishes.firstOrNull { it.name == f.name } }, eatenBefore = { eaten },
        )
        rule.setContent {
            PlateTheme(dark = dark) {
                CompositionLocalProvider(LocalIdeas provides hooks) {
                    Box(Modifier.fillMaxSize().background(Plate.colors.ground).padding(16.dp)) { MealIdeasCard(Meal.DINNER) { _, _ -> } }
                }
            }
        }
        waitFor(chicken.name)
        rule.onNodeWithText(chicken.name).performClick()
        waitFor("What you need")
    }

    private fun waitFor(text: String) =
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(600)
        rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theListFollowsThePortions() {
        open()
        rule.onNodeWithText("New for you · from a home recipe").assertExists()
        rule.onNodeWithText("500 g").assertExists()
        shot("need_pot")
        rule.onNodeWithText("For 1 portion").performScrollTo().performClick()
        rule.onNodeWithText("125 g").assertExists()
        shot("need_portion")
        rule.onNodeWithContentDescription("More").performScrollTo().performClick()
        rule.onNodeWithText("For 2 portions").assertExists()
        rule.onNodeWithText("250 g").assertExists()
        // The pot makes four, so the counter stops there.
        repeat(5) { rule.onNodeWithContentDescription("More").performClick() }
        rule.onNodeWithText("Add 4 portions").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(4f, added!!.single().amount)
        assertEquals(chicken.potKcal, added!!.single().kcal, 2f)
    }

    @Test fun aDishYouHaveEatenIsNotNew() {
        open(dark = true, eaten = true)
        rule.onNodeWithText("New for you", substring = true).assertDoesNotExist()
        rule.onNodeWithText("From a home recipe").assertExists()
        shot("need_dark")
    }

    @Test fun largeTextStillFits() {
        open(scale = 1.5f)
        shot("need_large")
        rule.onNodeWithText("Add 1 portion").performScrollTo()
        shot("need_large_end")
    }

    @Test fun amountsForAPortionAreKitchenWords() {
        fun line(amount: Float, unit: String, grams: Float) = DishPack.Line("x", amount, unit, grams, "", 0f)
        assertEquals("125 g", line(500f, "g", 500f).howMuch(0.25f))
        assertEquals("250 g", line(1f, "kg", 1000f).howMuch(0.25f))
        assertEquals("15 ml", line(60f, "ml", 55f).howMuch(0.25f))
        assertEquals("1½ tsp", line(2f, "tbsp", 28f).howMuch(0.25f))
        assertEquals("1 tbsp", line(4f, "tbsp", 56f).howMuch(0.25f))
        assertEquals("2 tbsp", line(0.5f, "cup", 120f).howMuch(0.25f))
        assertEquals("¼ tsp", line(1f, "tsp", 2f).howMuch(0.25f))
        assertEquals("a pinch", line(0.5f, "tsp", 1f).howMuch(0.25f))
        assertEquals("4", line(15f, "each", 23f).howMuch(0.25f))
        assertEquals("1", line(2f, "each", 0.5f).howMuch(0.25f))
        assertEquals("½", line(2f, "each", 220f).howMuch(0.25f))
        // Every line of every recipe says something for any number of portions.
        for (d in dishes) for (l in d.lines) for (n in 1..d.servings)
            assertTrue("${d.name}: ${l.ingredient} for $n", l.howMuch(n.toFloat() / d.servings).let { it.isNotBlank() && !it.startsWith("0") })
        assertEquals(listOf("garam masala"), chicken.notCounted)
    }
}
