package com.mrboora.plate.data

import kotlin.math.roundToInt

/**
 * The person's own nutrient targets (nutrition thread, Dec 16): Health Canada / NASEM Dietary
 * Reference Intakes by age and sex, from assets/dri_targets.csv. In India the salt limit is the World Health Organization's. Under 19, or no row: the label
 * daily value ([Micro.dv]). Saturated fat is 10% of the kcal target ÷ 9.
 *
 * "High" only where the upper limit counts food (ul_counts_food = yes); salt, sugar and saturated
 * fat stay "more than a day's worth" lines instead.
 */
class NutrientGoals(private val targets: Map<Micro, Float>, private val uppers: Map<Micro, Float>, val personal: Boolean, private val whoSalt: Boolean = false) {
    fun target(m: Micro): Float = targets[m] ?: m.dv
    /** Above this from food is "high"; null for most (and always for the keep-under ones). */
    fun upper(m: Micro): Float? = if (m.limit) null else uppers[m]
    fun pct(m: Micro, amount: Float): Int = ((amount / target(m) * 100f) / 5f).roundToInt() * 5

    /** Where the numbers come from, under the card. */
    val source: String get() = (if (personal) "Targets: Health Canada, for your age and sex." else "Targets: Health Canada daily values.") +
        if (whoSalt) " Salt limit: World Health Organization." else ""

    /** "8 mg a day for you", "from food only · 15 µg a day for you", "under 2,300 mg a day". */
    fun targetLine(m: Micro): String {
        val n = target(m)
        val amount = (if (n >= 10f) "%,d".format(n.roundToInt()) else "%.1f".format(n).removeSuffix(".0")) + " " + m.unit
        return when {
            m == Micro.SODIUM -> "under $amount a day"
            m == Micro.SUGARS || (m.limit && !personal) -> "Health Canada's $amount daily value"
            m.limit -> "under $amount a day for you"
            personal -> "$amount a day for you"
            else -> "$amount a day"
        }
    }

    data class Row(val key: String, val sex: String, val ageMin: Int, val ageMax: Int, val target: String, val upper: Float?, val ulFood: Boolean)

    companion object {
        /** 2,000 mg of sodium, about 5 g of salt a day. */
        const val WHO_SODIUM = 2000f
        val LABEL = NutrientGoals(emptyMap(), emptyMap(), personal = false)

        fun parse(lines: Sequence<String>): List<Row> = lines.drop(1).filter { it.isNotBlank() }.mapNotNull { l ->
            val c = splitCsv(l)
            if (c.size < 9) return@mapNotNull null
            Row(c[0], c[1], c[2].toIntOrNull() ?: return@mapNotNull null, c[3].toIntOrNull() ?: 200, c[4],
                c[7].toFloatOrNull(), c[8].trim().equals("yes", true))
        }.toList()

        /** Targets for [sex] at [age]; [kcal] = the day's kcal target, for saturated fat. */
        fun forPerson(rows: List<Row>, sex: Sex?, age: Int, kcal: Int, india: Boolean = false): NutrientGoals {
            val salt = if (india) mapOf(Micro.SODIUM to WHO_SODIUM) else emptyMap()
            if (sex == null || age < 19) return if (india) NutrientGoals(salt, emptyMap(), personal = false, whoSalt = true) else LABEL
            val s = if (sex == Sex.MALE) "M" else "F"
            val targets = mutableMapOf<Micro, Float>()
            val uppers = mutableMapOf<Micro, Float>()
            for (r in rows) {
                val m = Micro.byKey(r.key) ?: continue
                if (r.sex != "any" && r.sex != s) continue
                if (age !in r.ageMin..r.ageMax) continue
                val t = if (r.target.endsWith("%kcal")) {
                    val share = r.target.removeSuffix("%kcal").toFloatOrNull() ?: continue
                    kcal * share / 100f / 9f
                } else r.target.toFloatOrNull() ?: continue
                targets[m] = t
                if (r.ulFood && r.upper != null) uppers[m] = r.upper
            }
            return NutrientGoals(targets + salt, uppers, personal = true, whoSalt = india)
        }
    }
}
