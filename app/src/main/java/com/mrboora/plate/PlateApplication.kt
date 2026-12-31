package com.mrboora.plate

import android.app.Application

/** Starts the crash catcher before anything else runs (screens, widgets, background checks). */
class PlateApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        com.mrboora.plate.data.CrashLog.install(this)
        com.mrboora.plate.data.Numbers.apply()
        com.mrboora.plate.data.Premium.load(this)
        com.mrboora.plate.data.NutrientsShown.load(this)
        com.mrboora.plate.data.TodayExtras.load(this)
        com.mrboora.plate.data.Explain.load(this)
        com.mrboora.plate.data.CountedDish.load(this)
        com.mrboora.plate.widget.PlateWidgets.atMidnight(this)
    }

    /** A new phone language resets Java's locale: keep numbers English with 0-9 digits. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        com.mrboora.plate.data.Numbers.apply()
    }
}
