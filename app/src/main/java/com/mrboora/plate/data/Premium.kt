package com.mrboora.plate.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * The premium switch (Boora, Dec 15: everything after 2.16 is premium). Nothing is sold yet, so
 * test builds get an on/off switch on Profile to see the app as a paying user or a free one.
 * Public builds (updates from main) have every feature on, free for now (Boora, Dec 31), and no
 * switch. The version that is sold will lock them here.
 * Free forever: logging, kcal/protein/carbs/fat, water, and every bug fix.
 */
object Premium {
    private const val PREFS = "plate_premium"
    private const val KEY = "on"

    /** Test builds only: the switch is shown and premium starts on. */
    fun testBuild(branch: String = com.mrboora.plate.BuildConfig.UPDATE_BRANCH): Boolean = branch != "main"

    /** Read by screens; changes redraw them. */
    val on = mutableStateOf(false)

    fun load(context: Context, test: Boolean = testBuild()) {
        on.value = !test || context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)
    }

    fun set(context: Context, value: Boolean) {
        if (!testBuild()) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
        on.value = value
    }
}
