package com.mrboora.plate.data

import android.content.Context

/**
 * The foods in one typed line, for "Add the rest" (board ForecastWait): Annapurna's reading where India's foods are on,
 * the normal search for the rest. A food is only counted once it's clear which one it is.
 */
object RestFoods {
    data class Pick(val food: FoodItem, val amount: Float)

    /**
     * One food as typed. [sure]: the one in [picks] that counts already; null asks "Which dal?". [change]: it was
     * picked before, so the others stay a tap away. No [picks]: Plate doesn't know it.
     */
    data class Line(val typed: String, val picks: List<Pick>, val sure: Int? = null, val change: Boolean = false, /** Plate doesn't know it: [picks] are the closest ones, never counted without a tap. */ val close: Boolean = false, private val nth: Int = 0) {
        /** "2 roti, dal, 1 roti": each roti is its own line. */
        val id: String get() = if (nth == 0) typed else "$typed#$nth"
        internal fun nth(n: Int) = copy(nth = n)
    }

    private val BETWEEN = Regex("""\s*(?:[,;\n+&]|\band\b|\baur\b|\bon\b(?! (?:the )?(?:side|top|cob)\b))\s*""", RegexOption.IGNORE_CASE)
    private const val CHOICES = 4

    internal fun pieces(text: String): List<String> = text.split(BETWEEN).map { it.trim() }.filter { it.isNotEmpty() }

    suspend fun read(context: Context, text: String, foods: List<PackFood>, usual: UsualAmount, plate: suspend (String) -> MixParser.Draft? = { null }, search: suspend (String) -> List<FoodItem>): List<Line> {
        val seen = HashMap<String, Int>()
        return lines(context, text, foods, usual, plate, search).map { l -> l.nth(seen[l.typed] ?: 0).also { seen[l.typed] = (seen[l.typed] ?: 0) + 1 } }
    }

    private suspend fun lines(context: Context, text: String, foods: List<PackFood>, usual: UsualAmount, plate: suspend (String) -> MixParser.Draft?, search: suspend (String) -> List<FoodItem>): List<Line> {
        suspend fun hers(t: String) = AnnapurnaFoods.read(context, t, foods, plate, search).lines.map { of(it, usual) }
        val all = hers(text)
        if (all.isNotEmpty()) return all
        val pieces = pieces(text)
        return pieces.flatMap { p -> (if (pieces.size > 1) hers(p) else emptyList()).ifEmpty { listOf(searched(p, usual, search)) } }
    }

    private fun of(l: AnnapurnaFoods.Line, usual: UsualAmount): Line {
        val picks = l.rows.map { it.at(usual).let { r -> Pick(r.food, r.amount) } }
        return when (l.kind) {
            AnnapurnaFoods.Kind.SURE -> Line(l.typed, picks.take(1), 0)
            AnnapurnaFoods.Kind.PICKED -> Line(l.typed, picks, 0, change = picks.size > 1)
            AnnapurnaFoods.Kind.CHOOSE, AnnapurnaFoods.Kind.LIKE -> Line(l.typed, picks)
            AnnapurnaFoods.Kind.OTHER -> clear(l.typed, l.typed, picks, usual)
            AnnapurnaFoods.Kind.MAKE, AnnapurnaFoods.Kind.REQUEST -> Line(l.typed, l.close.map { it.at(usual).let { r -> Pick(r.food, r.amount) } }, close = l.close.isNotEmpty())
        }
    }

    private suspend fun searched(piece: String, usual: UsualAmount, search: suspend (String) -> List<FoodItem>): Line {
        val words = MixParser.foodWords(piece).ifBlank { piece }
        val found = search(words).filter { Spelling.foundAll(words, listOf("${it.brand} ${it.name}")) }
        return clear(piece, words, found.take(20).map { Pick(it, amount(piece, it) ?: usual.of(it)?.amount ?: Portions.usual(it).second) }, usual)
    }

    /** How much was typed, in the unit the food is logged in: a drink is logged in ml. */
    private fun amount(piece: String, food: FoodItem): Float? = MixParser.amountFor(piece, food)?.let { (n, how) ->
        if (!food.perItem && Portions.isDrink(food) && "g/ml" in how) n / Mix.mlToGrams(food, 1f) else n
    }?.takeIf { it > 0f }

    /** One that was had before, one with that very name or the only one found is clear; anything else is asked. */
    private fun clear(typed: String, words: String, found: List<Pick>, usual: UsualAmount): Line {
        val had = found.firstOrNull { usual.of(it.food) != null }
        val named = found.firstOrNull { Packs.plain(it.food.name) == Packs.plain(words) }
        val first = had ?: named ?: found.singleOrNull()
        val picks = (listOfNotNull(first) + found).distinctBy { it.food.key }.take(CHOICES)
        return Line(typed, picks, if (first == null) null else 0, change = had != null && picks.size > 1)
    }

    /** What one tap on − or + changes: a piece, half a bowl or cup, a spoon. */
    fun step(food: FoodItem): Float {
        if (food.perItem) return 1f
        val serving = Packs.find(food.key)?.serving ?: food.servingLabel
        val count = serving.substringBefore(' ').toFloatOrNull()?.takeIf { it > 0f } ?: 1f
        val usual = Portions.usual(food).second
        return when {
            HALVES.containsMatchIn(serving) -> usual / 2f
            food.servingG > 0f && Portions.countUnit(food) != null -> food.servingG / count
            food.servingG > 0f && count > 1f && food.origin == Sources.PACK -> food.servingG / count
            usual >= 100f && !Portions.isDrink(food) -> usual / 2f
            else -> usual
        }
    }
    private val HALVES = Regex("""\b(bowl|plate|katori|thali)\b""")
}
