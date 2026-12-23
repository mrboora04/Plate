package com.mrboora.plate.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.MealIdeas
import com.mrboora.plate.data.Portions

/** The picture on a favourite: what kind of food it is (board SmallFixes). Anything else keeps the bowl. */
enum class FoodKind(private vararg val paths: String) {
    BOWL("M3 11h18a9 9 0 0 1-18 0z", "M9 7c-1-1 1-2 0-3M14 7c-1-1 1-2 0-3"),
    ROTI("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0z", "M9 9h.01M15 10h.01M11 15h.01M15 15h.01"),
    CUP("M5 9h11v5a5 5 0 0 1-5 5h-1a5 5 0 0 1-5-5z", "M16 11h1a2.5 2.5 0 0 1 0 5h-1M9 6V4M12 6V4"),
    FRUIT("M5 5c1 8 7 13 15 11-2 4-9 5-13 1S3 8 5 5z");

    val icon: ImageVector by lazy {
        ImageVector.Builder("FoodKind.$name", 30.dp, 30.dp, 24f, 24f).apply {
            paths.forEach {
                addPath(
                    addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }

    companion object {
        private val BREAD = Regex("""\b(roti|rotis|chapati|chapatti|phulka|paratha|parathas|naan|puri|kulcha|thepla|bread|toast|tortilla|pita|bagel)\b""")
        private val FRUITS = Regex("""\b(bananas?|apples?|oranges?|mango(es)?|grapes?|pears?|peach(es)?|kiwis?|papaya|pineapple|watermelon|melon|strawberr(y|ies)|blueberr(y|ies)|raspberr(y|ies)|berries|guava|pomegranate|plums?|cherr(y|ies)|dates|clementines?|mandarins?|avocados?)\b""")
        /** "Banana bread" is bread, "mango pickle" and "apple pie" aren't fruit. */
        private val MADE = Regex("""\b(pie|cake|muffin|pickle|chutney|jam|curry|sandwich|chips|ice cream|bar|yogh?urt|yogourt|cereal|butter)\b""")

        /** A saved "Beer 6%" is counted by the can, so it doesn't pass as a drink by weight. */
        private val ALCOHOL = Regex("""\b(beer|lager|cider|wine)\b""")

        /** By the food there's most to say about: the first part of the plate. */
        fun of(idea: MealIdeas.Idea): FoodKind {
            val food = idea.usual.firstOrNull()?.food ?: return BOWL
            val n = food.name.lowercase()
            return when {
                Portions.isDrink(food) || (ALCOHOL.containsMatchIn(n) && !MADE.containsMatchIn(n) && "batter" !in n) || n.startsWith("chai") || n.startsWith("coffee with") || n.startsWith("tea with") -> CUP
                BREAD.containsMatchIn(n) && "sandwich" !in n -> ROTI
                FRUITS.containsMatchIn(n) && !MADE.containsMatchIn(n) -> FRUIT
                else -> BOWL
            }
        }
    }
}
