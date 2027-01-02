package com.mrboora.plate.data

/**
 * Foods weighed dry: 40 g of oats is what goes in the pot, not 40 g of porridge (nutrition, Jan 2).
 * Rice, dal, poha and the like count as cooked unless "raw" or "dry" was typed.
 */
object DryFoods {
    private const val WHITE_RICE = "Grains, rice, white, long-grain, regular, dry"
    private const val BROWN_RICE = "Grains, rice, brown, long-grain, dry"
    private const val LENTILS = "Lentils, mature seeds, dry"
    private const val CHANA = "Chickpeas (garbanzo beans, bengal gram), mature seeds, dry"
    private const val RAJMA = "Beans, kidney, dark red, mature seeds, dry"
    private const val ARHAR = "Peas, pigeon (red gram), mature seeds, dry"
    private const val OATS = "Cereal, hot, oats (oatmeal), instant: regular, dry"
    private const val MAIDA = "Grains, wheat flour, white, all purpose, bleached"

    private const val SOYA = "Soya chunks, dry"
    private const val RAGI = "Ragi flour"

    /** Always dry. */
    private val ALWAYS = mapOf(
        "oats" to OATS, "oat" to OATS, "oatmeal" to OATS, "atta" to "Grains, wheat flour, whole wheat", "besan" to "Chickpea flour (besan)", "maida" to MAIDA,
        "soya chunks" to SOYA, "soya chunk" to SOYA, "soy chunks" to SOYA, "soya bari" to SOYA, "nutrela" to SOYA, "ragi flour" to RAGI, "ragi atta" to RAGI, "ragi ka atta" to RAGI,
    )
    private val WHEN_SAID = ALWAYS + mapOf(
        "rice" to WHITE_RICE, "chawal" to WHITE_RICE, "white rice" to WHITE_RICE, "basmati rice" to WHITE_RICE, "brown rice" to BROWN_RICE,
        "dal" to LENTILS, "daal" to LENTILS, "lentils" to LENTILS, "masoor dal" to "Lentils, pink, mature seeds, dry",
        "moong dal" to "Beans, legumes, mung (green gram), mature seeds, dry", "urad dal" to "Beans, mungo, mature seeds, dry",
        "arhar dal" to ARHAR, "toor dal" to ARHAR, "chana" to CHANA, "chole" to CHANA, "chickpeas" to CHANA, "rajma" to RAJMA, "kidney beans" to RAJMA,
    )
    private val SAID = setOf("raw", "dry", "uncooked", "kaccha", "kacha", "kachha", "sukha", "sookha")

    /** The name of the dry food for [typed], or null to read it as cooked. */
    fun of(typed: String): String? {
        val words = typed.lowercase().split(' ').filter { it.isNotBlank() }
        val rest = words.filter { it !in SAID }.joinToString(" ")
        return if (rest.length < typed.length) WHEN_SAID[rest] else ALWAYS[rest]
    }
}
