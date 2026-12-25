package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mrboora.plate.data.Meal
import com.mrboora.plate.ui.screens.AddFoodScreen
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Painted pictures on Add food's ways in and in "Make it yourself" (boards AddTiles, MakeSheet). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PaintedPicturesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun flow(name: String, dark: Boolean) {
        rule.setContent {
            PlateTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                    AddFoodScreen(
                        Meal.DINNER, "Today", emptyList(),
                        { emptyList() }, { Result.success(emptyList()) }, { Result.success(null) }, { emptyList() }, { emptyList() }, { emptyList() },
                        { null }, { _, _, _ -> }, {}, {}, { _, _ -> }, {},
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Browse foods").performScrollTo()
        shot("pictures_ways$name")
        rule.onNodeWithText("Make it yourself").performScrollTo().performClick()
        rule.waitForIdle()
        listOf("Homemade", "Shake", "Chai", "Roti meal", "Pizza", "Eggs", "Sandwich", "Rice bowl").forEach { rule.onNodeWithText(it).assertExists() }
        shot("pictures_make$name")
    }
    @Test fun pictures() = flow("", false)
    @Test fun picturesDark() = flow("_dark", true)
    @Test fun picturesLarge() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); flow("_large", false) }
}
