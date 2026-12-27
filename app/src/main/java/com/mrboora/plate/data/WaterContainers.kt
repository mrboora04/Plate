package com.mrboora.plate.data

import android.content.Context

/**
 * What each person drinks water from: their bottle, glass or cup, with its size. One tap on the
 * Today card adds that container's amount, so a 500 ml bottle is one tap, not two.
 *
 * Bowls live in the same list ("My katori", Dec 11): the person's own katori or bowl and its size,
 * offered on dal, sabji, rice, curry and curd. A bowl is never a water button and never offered
 * for a drink; a bottle is never offered for dal.
 */
object WaterContainers {
    data class Container(val name: String, val ml: Int, val bowl: Boolean = false)

    fun drinks(list: List<Container>): List<Container> = list.filter { !it.bowl }
    fun bowls(list: List<Container>): List<Container> = list.filter { it.bowl }

    /** Quick sizes for a bowl: most katoris hold ½ to 1 cup. */
    val bowlPresets = listOf(Container("½ cup", 125, true), Container("¾ cup", 190, true), Container("1 cup", 250, true))

    /** Starting set: a glass and the common 500 ml bottle. Anyone can change these. */
    val defaults = listOf(Container("Glass", 250), Container("Bottle", 500))

    /** Sizes to pick from when adding one. */
    val presets = listOf(
        Container("Cup", 200), Container("Glass", 250), Container("Can", 355), Container("Bottle", 500),
        Container("Bottle", 750), Container("Bottle", 1000), Container("Big bottle", 1500),
    )

    const val MAX = 4
    private const val PREFS = "plate_water"
    private const val KEY = "containers"

    fun load(c: Context): List<Container> {
        val raw = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return defaults
        val all = decode(raw)
        // Never without something to drink from, even if only bowls were saved.
        return if (drinks(all).isEmpty()) defaults + all else all
    }

    /** Up to [MAX] of each kind. */
    fun save(c: Context, list: List<Container>) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, encode(drinks(list).take(MAX) + bowls(list).take(MAX))).apply()
    }

    /** "Katori", then "Bowl", "Bowl 2"...: the first one not used by a saved bowl. */
    fun freeBowlName(saved: List<Container>): String {
        val taken = bowls(saved).map { it.name.trim().lowercase() }.toSet()
        return (sequenceOf("Katori", "Bowl") + generateSequence(2) { it + 1 }.map { "Bowl $it" }).first { it.lowercase() !in taken }
    }

    /** Adds one bowl (or replaces the one with the same name). */
    fun addBowl(c: Context, name: String, ml: Int): List<Container> {
        val all = load(c).filterNot { it.bowl && it.name.equals(name, ignoreCase = true) } + Container(name, ml, true)
        save(c, all)
        return load(c)
    }

    /** "Bottle:500|Glass:250|Katori:175:b". Names lose any | or : so the format can't break. */
    fun encode(list: List<Container>): String =
        list.joinToString("|") { "${it.name.replace(Regex("[|:]"), " ").trim()}:${it.ml}" + if (it.bowl) ":b" else "" }

    fun decode(raw: String): List<Container> = raw.split('|').mapNotNull { part ->
        val bowl = part.endsWith(":b")
        val p = if (bowl) part.removeSuffix(":b") else part
        val name = p.substringBeforeLast(':').trim()
        val ml = p.substringAfterLast(':').toIntOrNull()
        if (name.isBlank() || ml == null || ml !in 20..3000) null else Container(name, ml, bowl)
    }

    /** "½ Bottle" helpers for containers big enough that people often drink part of one. */
    fun halves(list: List<Container>): List<Container> = drinks(list).filter { it.ml >= 500 }.map { Container("½ ${it.name}", it.ml / 2) }

    /** A water button: what it says, how much it adds, and whether it's a whole container (filled) or a half (outlined). */
    data class Button(val label: String, val ml: Int, val whole: Boolean)

    /**
     * The one list of water buttons, in order, used everywhere: the water card in the app, the
     * home-screen widgets and the long-press shortcut. Whole containers first, then halves.
     * Places with less room show the first few, in this same order.
     */
    fun buttons(list: List<Container>, units: Units.Prefs = Units.Prefs()): List<Button> =
        drinks(list).map { Button("+ ${it.name} ${units.volume(it.ml)}", it.ml, whole = true) } +
            halves(list).map { Button(it.name, it.ml, whole = false) }

    /** A goal typed in fl oz lands a millilitre or two off a round one (67.6 fl oz is 1,999 ml): the round one is meant. */
    fun roundGoal(ml: Int): Int = ((ml + 25) / 50 * 50).let { if (kotlin.math.abs(it - ml) <= 2) it else ml }

    /** Drops on the water card and the widgets: one per 250 ml of the goal (1 to 16), filled as you drink. */
    fun drops(goalMl: Int): Int = (roundGoal(goalMl) / 250).coerceIn(1, 16)
    fun filledDrops(ml: Int): Int = ml / 250

    /** The saved containers' buttons. */
    fun buttons(c: Context): List<Button> = buttons(load(c), Units.load(c))
}
