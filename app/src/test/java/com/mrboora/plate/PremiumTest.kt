package com.mrboora.plate

import com.mrboora.plate.data.Premium
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The premium switch shows only in test builds; public builds (from main) never offer it. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
class PremiumTest {
    @Test
    fun switchOnlyInTestBuilds() {
        assertTrue(Premium.testBuild("testing"))
        assertFalse(Premium.testBuild("main"))
    }

    /** Boora, Dec 31: in the main app every feature is on, free for now. */
    @Test
    fun everythingIsOnInTheMainApp() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        Premium.set(app, false); assertFalse(Premium.on.value)
        Premium.load(app, test = false); assertTrue(Premium.on.value)
        Premium.set(app, true)
    }
}
