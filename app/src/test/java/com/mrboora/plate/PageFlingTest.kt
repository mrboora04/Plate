package com.mrboora.plate

import androidx.activity.ComponentActivity
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.mrboora.plate.ui.KeepSideways
import com.mrboora.plate.ui.PAGE
import com.mrboora.plate.ui.stillWhenSettled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A list flung to its end inside the app's pager: the pager mustn't keep it waiting before it stretches. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PageFlingTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val held = mutableListOf<Long>()
    private lateinit var pages: PagerState

    private fun show(fixed: Boolean) = rule.setContent {
        pages = rememberPagerState { 2 }
        val slide = PagerDefaults.flingBehavior(pages, snapAnimationSpec = PAGE, snapPositionalThreshold = 0.18f)
        val used = if (fixed) stillWhenSettled(pages, slide) else slide
        val timed = object : TargetedFlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float, onRemainingDistanceUpdated: (Float) -> Unit): Float {
                val from = rule.mainClock.currentTime
                val left = with(used) { performFling(initialVelocity, onRemainingDistanceUpdated) }
                held += rule.mainClock.currentTime - from
                return left
            }
        }
        HorizontalPager(pages, Modifier.fillMaxSize().testTag("pages"), flingBehavior = timed) { page ->
            Box(Modifier.fillMaxSize().nestedScroll(KeepSideways)) {
                LazyColumn(Modifier.fillMaxSize().testTag("list$page")) { items(40) { Text("Row $it", Modifier.height(48.dp)) } }
            }
        }
    }

    private fun flingToTheEnd(): Long {
        repeat(4) { rule.onNodeWithTag("list0").performTouchInput { swipeUp(durationMillis = 60) }; rule.waitForIdle() }
        assertTrue("the pager is handed the end of a list's fling", held.isNotEmpty())
        return held.max()
    }

    /** The cause: left to itself the timed slide runs for its whole length with nowhere to go. */
    @Test fun theTimedSlideHoldsTheEndOfAList() {
        show(fixed = false)
        val ms = flingToTheEnd()
        assertTrue("held $ms ms", ms >= 250)
    }

    @Test fun aSettledPagerLetsGoAtOnce() {
        show(fixed = true)
        val ms = flingToTheEnd()
        assertTrue("held $ms ms", ms < 50)
    }

    @Test fun aSidewaysSwipeStillTurnsThePage() {
        show(fixed = true)
        rule.onNodeWithTag("pages").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(1, pages.currentPage)
    }
}
