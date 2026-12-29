package com.mrboora.plate.data

import kotlin.math.roundToInt

/**
 * The lighter Nutrients card on Today (board NutriLite, Boora's OK Dec 16, audit update OK'd the
 * same day; premium). Plain words, no bars: "about 25% of yours", rounded to 5%, against the
 * person's own Health Canada targets ([NutrientGoals]). Foods with no info are named and never
 * counted as 0; estimated (≈) and unlogged days don't count. A multivitamin added once counts
 * every day. Coverage is by calories; under 60% the card shows no gap, tip or salt line.
 */
object NutrientsDay {
    /** Shown as "Keep under", in this order. */
    val LIMITS = listOf(Micro.SODIUM, Micro.SUGARS, Micro.SAT_FAT)
    /** Shown as "Getting enough", in this order. */
    val NEEDS = Micro.entries.filter { !it.limit }

    /** Under this share of today's kcal with info, gaps and tips wait. */
    const val MIN_KNOWN = 0.6f
    /** No gap before this many meals, unless it's this hour or later. */
    const val EARLY_MEALS = 2
    const val EARLY_UNTIL_HOUR = 18

    fun name(m: Micro) = when (m) {
        Micro.SODIUM -> "Salt (sodium)"
        Micro.SUGARS -> "Sugar"
        else -> m.label
    }

    /** Share of the target, rounded to the nearest 5%. */
    fun pct(m: Micro, amount: Float, g: NutrientGoals = NutrientGoals.LABEL): Int = g.pct(m, amount)

    fun worth(p: Int) = "about $p% of a day's worth"
    /** Needs read "of yours" (the person's own target); limits keep "of a day's worth". */
    fun share(m: Micro, p: Int, g: NutrientGoals) = if (m.limit || !g.personal) worth(p) else "about $p% of yours"

    private fun counted(e: FoodEntry) = e.unit != MissedDays.UNIT

    /**
     * Today's totals from the foods that have info, and the foods that don't. [known]: nutrients
     * at least one food today has a number for. The rest are unknown, never 0. [kcalKnown] and
     * [kcal] give coverage by calories. [meals]: how many meals have food.
     */
    data class Today(
        val totals: Map<String, Float>, val withInfo: Int, val foods: Int, val noInfo: List<String>,
        val known: Set<String> = totals.keys, val kcalKnown: Float = 0f, val kcal: Float = 0f, val meals: Int = 0,
        /** kcal of today's foods that have a number for each nutrient. */
        val kcalWith: Map<String, Float> = emptyMap(),
        /** What a multivitamin added. */
        val multi: Map<String, Float> = emptyMap(),
        /** Nutrients a food has a number for; the rest of [known] come only from the multivitamin. */
        val fromFood: Set<String> = known,
    ) {
        /** The multivitamin has it and no food today has a number for it: what the food gave is unknown. */
        fun onlyMulti(m: Micro): Boolean = m.key in known && m.key !in fromFood
        /** The multivitamin alone reaches the target, whatever the food gave. */
        fun multiEnough(m: Micro, g: NutrientGoals): Boolean = !m.limit && (multi[m.key] ?: 0f) >= g.target(m)

        /** Share of today's kcal from foods with a number for [m]; a multivitamin says nothing about the food. */
        fun knownShare(m: Micro): Float = when {
            m.key !in fromFood -> 0f
            kcal <= 0f -> 1f
            else -> (kcalWith[m.key] ?: 0f) / kcal
        }
        /** Share of today's kcal from foods with info; 1 when nothing has kcal. */
        val knownShare: Float get() = if (kcal <= 0f) (if (foods == 0) 0f else withInfo.toFloat() / foods) else kcalKnown / kcal
    }

    /** [multi]: what a multivitamin adds today, when the person added one. */
    fun today(entries: List<FoodEntry>, multi: Map<String, Float> = emptyMap()): Today {
        val rows = entries.filter(::counted)
        val (info, none) = rows.partition { it.micros.isNotBlank() }
        val maps = info.map { it.microsMap }
        val totals = Micro.sum(maps + listOf(multi).filter { it.isNotEmpty() && rows.isNotEmpty() })
        val known = maps.flatMap { it.keys }.toSet() + if (rows.isNotEmpty()) multi.keys else emptySet()
        return Today(
            totals, info.size, rows.size, none.map { it.name }.distinct(), known,
            info.sumOf { it.kcal.toDouble() }.toFloat(), rows.sumOf { it.kcal.toDouble() }.toFloat(), rows.map { it.meal }.distinct().size,
            Micro.entries.associate { m -> m.key to info.filter { m.key in it.microsMap }.sumOf { it.kcal.toDouble() }.toFloat() },
            if (rows.isNotEmpty()) multi else emptyMap(), maps.flatMap { it.keys }.toSet(),
        )
    }

    /**
     * The short list (Boora's OK, Dec 17): these 8 to reach, in this tie order, plus the 3 limits.
     * Vegetarian or vegan: B12 and iron go first.
     */
    val SHOWN = listOf(Micro.FIBRE, Micro.IRON, Micro.CALCIUM, Micro.VIT_D, Micro.POTASSIUM, Micro.MAGNESIUM, Micro.VIT_B12, Micro.FOLATE)
    val EARLY_SET = listOf(Micro.FIBRE, Micro.IRON, Micro.CALCIUM, Micro.VIT_D)
    const val MIN_NUTRIENT_KNOWN = 0.6f
    const val SHORT_ROWS = 3
    const val LIMIT_SHOW_PCT = 75

    fun order(veg: Boolean): List<Micro> =
        if (veg) listOf(Micro.VIT_B12, Micro.IRON) + SHOWN.filter { it != Micro.VIT_B12 && it != Micro.IRON } else SHOWN

    /** "Lowest today": up to 3 of [SHOWN] with at least 60% info, under their target, lowest first. */
    fun lowest(t: Today, g: NutrientGoals, veg: Boolean): List<Micro> {
        val tie = order(veg)
        return tie.filter { t.knownShare(it) >= MIN_NUTRIENT_KNOWN }
            .map { it to g.pct(it, t.totals[it.key] ?: 0f) }
            .filter { it.second < 100 }
            .sortedWith(compareBy<Pair<Micro, Int>> { it.second }.thenBy { tie.indexOf(it.first) })
            .take(SHORT_ROWS).map { it.first }
    }

    /** The one limit to show in the short view: the highest, only when it's at 75% or more. */
    fun topLimit(t: Today, g: NutrientGoals): Micro? =
        LIMITS.filter { it.key in t.known }.map { it to g.pct(it, t.totals[it.key] ?: 0f) }
            .filter { it.second >= LIMIT_SHOW_PCT }.maxByOrNull { it.second }?.first

    /** In "Show all": at or over the target reads "Enough". */
    fun valueAll(m: Micro, t: Today, g: NutrientGoals): String =
        if (!m.limit && m.key in t.known && g.pct(m, t.totals[m.key] ?: 0f) >= 100) "Enough" else value(m, t, g)

    /** What the closed card shows. */
    enum class State { NOTHING, EARLY, LOW_INFO, NORMAL }

    fun state(t: Today, isToday: Boolean, hour: Int): State = when {
        t.foods == 0 -> State.NOTHING
        t.knownShare < MIN_KNOWN -> State.LOW_INFO
        isToday && t.meals < EARLY_MEALS && hour < EARLY_UNTIL_HOUR -> State.EARLY
        else -> State.NORMAL
    }

    fun message(s: State): String? = when (s) {
        State.NOTHING -> "Nothing logged yet today. Nutrients show here once you add food."
        State.EARLY -> "Your gaps show after 2 meals or after 6 PM."
        State.LOW_INFO -> "Not enough info yet. Some foods today have no nutrient info, so gaps and tips wait."
        State.NORMAL -> null
    }

    /** "Known for 82% of today's food. Chicken wrap: no info." Null with nothing logged. */
    fun coverage(t: Today, isToday: Boolean = true, early: Boolean = false): String? {
        if (t.foods == 0) return null
        val p = (t.knownShare * 100f).roundToInt().coerceIn(0, 100)
        val whose = if (isToday) "today's food" else "this day's food"
        val head = "Known for $p% of $whose" + if (early && t.noInfo.isEmpty()) " so far." else "."
        if (t.noInfo.isEmpty()) return head
        // A meal made at home is named by what's in it; cut at the comma it read "Rice: no info".
        val names = t.noInfo.map { if (" & " in it) it else MealIdeas.shortName(it) }
        val first = names.first().replaceFirstChar { it.uppercase() }
        val who = when (names.size) {
            1 -> first
            2 -> "$first and ${names[1].lowercase()}"
            else -> "$first and ${names.size - 1} more"
        }
        return "$head $who: no info."
    }

    /** "about 45% of yours", or "No info" when no food today has a number for it. */
    fun value(m: Micro, t: Today, g: NutrientGoals = NutrientGoals.LABEL): String {
        if (m.key !in t.known) return NO_INFO
        val amount = t.totals[m.key] ?: 0f
        val words = share(m, g.pct(m, amount), g) + if (t.onlyMulti(m)) " from your multivitamin, food not known" else ""
        return if (g.upper(m)?.let { amount > it } == true) "$words · above the upper limit" else words
    }
    const val NO_INFO = "No info"

    /** "Enough on 3 of 6 days" (1 day, not 1 days). */
    fun ofDays(n: Int, days: Int) = "$n of $days ${if (days == 1) "day" else "days"}"

    /** The one to reach with the least so far today; null when no food today has any info. */
    fun least(t: Today, g: NutrientGoals = NutrientGoals.LABEL): Micro? =
        if (t.withInfo == 0) null else NEEDS.filter { it.key in t.fromFood }.minByOrNull { (t.totals[it.key] ?: 0f) / g.target(it) }

    /** Salt, sugar or saturated fat near a day's worth (about 80% or more). */
    fun nearLimits(t: Today, g: NutrientGoals = NutrientGoals.LABEL): List<Pair<Micro, Int>> =
        LIMITS.filter { it.key in t.known }.mapNotNull { m -> g.pct(m, t.totals[m.key] ?: 0f).takeIf { it >= 80 }?.let { m to it } }

    /** One line in "See all nutrients" for 7 or 30 days. */
    data class Range(val days: Int, val estimated: Int, val enough: Map<Micro, Int>, val over: Map<Micro, Int>, val known: Map<Micro, Int> = emptyMap()) {
        /** Days that had a number for [m] (a day with no food giving one isn't counted as 0). */
        fun daysFor(m: Micro): Int = known[m] ?: days
    }

    /**
     * Over [days] days ending [today]: a day counts when it has logged food and no estimate.
     * Enough = at least the person's target; over = more than a day's worth (limits).
     * A nutrient's days are only those where [DayInfo.mark] can tell, as in the day-by-day view.
     * [multi]: what a multivitamin adds on each day.
     */
    fun range(
        entries: List<FoodEntry>, today: Long, days: Int, g: NutrientGoals = NutrientGoals.LABEL,
        multi: (Long) -> Map<String, Float> = { emptyMap() },
    ): Range {
        val byDay = entries.filter { it.day in (today - days + 1)..today }.groupBy { it.day }
        val estimated = byDay.count { (_, r) -> r.any { !counted(it) } }
        val real = byDay.filterValues { r -> r.isNotEmpty() && r.all(::counted) }
        val infos = real.map { (d, r) -> DayInfo(today(r, multi(d)), false) }
        fun told(m: Micro) = infos.filter { it.mark(m, g) in TOLD }
        val enough = NEEDS.associateWith { m -> told(m).count { it.mark(m, g) == Mark.ENOUGH } }
        val over = LIMITS.associateWith { m -> told(m).count { (it.today.totals[m.key] ?: 0f) > g.target(m) } }
        val known = (NEEDS + LIMITS).associateWith { m -> told(m).size }
        return Range(real.size, estimated, enough, over, known)
    }

    /** How one day went for one nutrient, for Progress's nutrient calendar and week. */
    enum class Mark { NOT_LOGGED, ESTIMATED, UNKNOWN, ENOUGH, UNDER }

    private val TOLD = setOf(Mark.ENOUGH, Mark.UNDER)

    /** One logged day's nutrients. */
    data class DayInfo(val today: Today, val estimated: Boolean) {
        /**
         * Under is only said when at least 60% of that day's food has a number for [m]. What is known
         * reaching the target is enough, or over a limit, whatever the rest held (nutrition, Dec 28).
         */
        fun mark(m: Micro, g: NutrientGoals): Mark = when {
            estimated -> Mark.ESTIMATED
            today.foods == 0 -> Mark.NOT_LOGGED
            today.multiEnough(m, g) || (today.totals[m.key] ?: 0f) >= g.target(m) -> Mark.ENOUGH
            today.knownShare(m) < MIN_NUTRIENT_KNOWN -> Mark.UNKNOWN
            else -> Mark.UNDER
        }
    }

    fun days(entries: List<FoodEntry>, multi: (Long) -> Map<String, Float> = { emptyMap() }): Map<Long, DayInfo> =
        entries.groupBy { it.day }.mapValues { (d, rows) -> DayInfo(today(rows, multi(d)), rows.any { !counted(it) }) }

    /**
     * What a month's food was good in (under 18, board TeenGaps): up to three nutrients that gave the biggest
     * share of a day on average. Only one that's known on at least half of
     * the logged days is named, and a multivitamin isn't food.
     */
    fun goodInMonth(days: Collection<DayInfo>, g: NutrientGoals): List<Micro> {
        val logged = days.filter { !it.estimated && it.today.foods > 0 }
        return Micro.entries.filter { !it.limit && g.target(it) > 0f }.mapNotNull { m ->
            val known = logged.filter { it.today.knownShare(m) >= MIN_NUTRIENT_KNOWN }
            if (known.isEmpty() || known.size * 2 < logged.size) null
            else m to known.sumOf { ((it.today.totals[m.key] ?: 0f) - (it.today.multi[m.key] ?: 0f)).toDouble() } / known.size / g.target(m) * 100
        }.filter { it.second >= Explain.GOOD }.sortedByDescending { it.second }.take(3).map { it.first }
    }

    /** The four on Progress, in the order they show. */
    val PROGRESS = listOf(Micro.VIT_D, Micro.CALCIUM, Micro.IRON, Micro.FIBRE)

    /** "0.8", "410", "1,080". */
    fun number(v: Float): String = if (v < 10f) "%.1f".format(v).removeSuffix(".0") else "%,d".format(v.roundToInt())

    fun footer(estimated: Int, g: NutrientGoals = NutrientGoals.LABEL): String {
        return g.source + when (estimated) {
            0 -> ""
            1 -> " 1 estimated day (≈) and days not logged are left out."
            else -> " $estimated estimated days (≈) and days not logged are left out."
        }
    }

    /** A tip: one of the person's own foods at their usual amount. */
    data class Tip(val food: FoodItem, val amount: Float, val label: String, val adds: Int, val nutrient: Micro)

    /**
     * The best of [foods] (the person's own, with their usual amount) for [m]: the one that adds
     * the most, fits [kcalLeft], and doesn't take salt, sugar or saturated fat over a day's worth.
     * Once one is over, only foods that add to it are left out (nutrition's audit, Dec 28).
     * Skips anything in [skip] (logged in the last few hours). Null when none fits.
     */
    fun tip(
        m: Micro, t: Today, foods: List<Pair<FoodItem, Float>>, kcalLeft: Float, skip: Set<String> = emptySet(),
        g: NutrientGoals = NutrientGoals.LABEL,
    ): Tip? =
        foods.asSequence()
            .filter { (f, _) -> f.key !in skip && (f.micros[m.key] ?: 0f) > 0f }
            .mapNotNull { (f, amount) ->
                val adds = Micro.forAmount(f, amount)
                val kcal = f.kcalFor(Portions.weight(f, amount))
                if (kcal > kcalLeft) return@mapNotNull null
                val pushes = LIMITS.any { l ->
                    val soFar = t.totals[l.key] ?: 0f
                    val more = adds[l.key]
                    // Under 1% of a day is nothing: a banana's 1 mg of sodium. Not listed counts as some.
                    if (more == null) soFar > g.target(l) else more >= g.target(l) * 0.01f && soFar + more > g.target(l)
                }
                if (pushes) return@mapNotNull null
                val p = g.pct(m, adds[m.key] ?: 0f)
                if (p < 5) null else Tip(f, amount, amountLabel(f, amount), p, m)
            }
            .maxWithOrNull(compareBy<Tip> { it.adds }.thenBy { it.food.name })

    /** "1 cup of your 3.25% milk". */
    fun amountLabel(f: FoodItem, amount: Float): String {
        val said = MealIdeas.amount(MealIdeas.Part(f, amount)).substringBefore(" · ")
        if (f.perItem) return "your $said"
        val unit = if (Portions.isDrink(f)) cups(amount) ?: said.replace(Regex("(\\d) g$"), "$1 ml") else said
        return "$unit of your ${MealIdeas.shortName(f.name)}"
    }

    /** Say a drink aloud in cups (250 ml) when it's a whole quarter: "1 cup", "½ cup", "1½ cups". */
    fun cups(ml: Float): String? {
        val q = (ml / 62.5f).roundToInt()
        if (q <= 0 || kotlin.math.abs(q * 62.5f - ml) > 5f) return null
        val whole = q / 4
        val part = listOf("", "¼", "½", "¾")[q % 4]
        val n = (if (whole > 0) "$whole" else "") + part
        return "$n ${if (q <= 4) "cup" else "cups"}"
    }

    /** "zinc, iron and vitamins A, C, E, K, B6" for the nutrients with no info. */
    fun noInfoLine(ms: List<Micro>): String? {
        if (ms.isEmpty()) return null
        val vit = ms.filter { it.label.startsWith("Vitamin ") }.map { it.label.removePrefix("Vitamin ") }
        val other = ms.filter { !it.label.startsWith("Vitamin ") }.map { name(it).lowercase() }
        val v = when (vit.size) { 0 -> null; 1 -> "vitamin ${vit[0]}"; else -> "vitamins ${vit.joinToString(", ")}" }
        return "No info yet: " + (other + listOfNotNull(v)).joinToString(", ")
    }

    /** Fewer logged days than this and 7 / 30 days show one line instead of counts. */
    const val MIN_RANGE_DAYS = 3
    const val FEW_DAYS = "Counts show after 3 logged days."
}
