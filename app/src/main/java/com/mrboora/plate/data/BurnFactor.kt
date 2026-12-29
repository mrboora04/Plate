package com.mrboora.plate.data

import android.content.Context

/**
 * The person's own daily-burn adjustment from "your log vs your scale" ([BodyCheck]). Saved only
 * when they tap Apply on its suggestion, and undone from Profile. 1 = Plate's formula as is.
 */
object BurnFactor {
    private fun prefs(c: Context) = c.getSharedPreferences("plate_burn", Context.MODE_PRIVATE)

    // One applied before [BodyCheck] measured against the activity level counted activity twice: asked again.
    fun get(c: Context): Float = (if (prefs(c).getInt("base", 1) == 2) prefs(c).getFloat("factor", 1f) else 1f).coerceIn(BodyCheck.MIN_FACTOR, BodyCheck.MAX_FACTOR)

    /** The day it was applied, or 0. */
    fun appliedOn(c: Context): Long = prefs(c).getLong("day", 0L)

    fun apply(c: Context, factor: Float, day: Long) {
        prefs(c).edit().putFloat("factor", factor.coerceIn(BodyCheck.MIN_FACTOR, BodyCheck.MAX_FACTOR)).putLong("day", day).putInt("base", 2).apply()
    }

    fun clear(c: Context) = prefs(c).edit().clear().apply()

    /** "−7%" / "+5%" for a factor. */
    fun percentText(factor: Float): String {
        val pct = Math.round((factor - 1f) * 100f)
        return if (pct < 0) "−${-pct}%" else "+$pct%"
    }
}
