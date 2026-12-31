package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrboora.plate.ui.components.FullScreenDialog
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType

/** One feature: what it does, then why it's there. */
internal class PremiumFeature(val name: String, val does: String, val why: String)

/** Only what works in this build. A feature is added here when it ships, never before. */
internal val PREMIUM = listOf(
    PremiumFeature("Nutrients", "Vitamins, minerals, fibre, salt and sugar, against your own daily targets.", "Shows what your usual food is short on."),
    PremiumFeature("Vitamins, said your way", "What's good in a food, in plain words, by name, or in full numbers.", "You don't need to know nutrition to use it."),
    PremiumFeature("Your log vs your scale", "Every week or two, see if what you logged matches your weigh-ins. Missed days show as \u2248 estimates.", "So you can see if your log matches your weight."),
    PremiumFeature("Irregular day", "One switch for a day with more work or walking than usual. Your aim follows that day's steps, or a workout you add, until midnight.", "Moved more than usual? Turn on Irregular day and your aim goes up."),
    PremiumFeature("Your day line", "Your day on one line at the top of Today, with dish pictures and ideas at your usual times.", "See when you ate at a glance."),
    PremiumFeature("Your favourites", "The plates you make most, first on Add food.", "Your usual meal in one tap."),
    PremiumFeature("Foods I don't eat", "Meal ideas and tips skip what you don't eat.", "No ideas you can't use."),
    PremiumFeature("Not sure what to make?", "Ideas from your leftovers and the plates you usually make.", "Fewer \u201cwhat's for dinner\u201d moments."),
    PremiumFeature("Beer by brand", "Find your beer by name and %, with its real can and bottle sizes.", "No guessing the size."),
    PremiumFeature("Home dishes", "Regional dishes, estimated from usual home recipes.", "Your food, not a close match."),
    PremiumFeature("Scan a label", "Point the camera at a nutrition label and check what it read.", "No typing the numbers."),
    PremiumFeature("Log a delivery order", "Share a screenshot of your order and pick what you ate.", "The whole meal in one go."),
    PremiumFeature("Share a dish", "Send a dish you made to someone, with its recipe and numbers.", "One of you builds it, both of you log it."),
    PremiumFeature("Fill in an old dish", "Open a dish you saved before and add what's in it.", "Old dishes can show vitamins too."),
)

/**
 * "What's in Premium" (board PremiumInfo): opened from Profile and from every locked card. No price, no buy button.
 * In the main app everything is on, so it is the list of what Plate can do (board MainAll).
 */
@Composable
fun PremiumInfo(test: Boolean = com.mrboora.plate.data.Premium.testBuild(), onDismiss: () -> Unit) = FullScreenDialog(onDismiss) {
    val c = Plate.colors
    Column(Modifier.fillMaxSize().background(c.ground).statusBarsPadding().navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text(if (test) "PREMIUM" else "WHAT PLATE CAN DO", style = PosterType.section)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            PlateCard(padding = 16.dp) {
                Text(if (test) "What's in Premium" else "More than calories", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(if (test) "Extra tools for when you want more than calories." else "Extra tools, all on and free for now.", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 6.dp))
                Note("${if (test) "Free stays free" else "Always free"}: calories, protein, carbs, fat, water, your foods and Progress.")
                // Beer by brand is Canadian cans and bottles, so India doesn't list it (board PremiumList).
                val india = com.mrboora.plate.data.Country.get(androidx.compose.ui.platform.LocalContext.current) == "IN"
                PREMIUM.filterNot { india && it.name == "Beer by brand" }.forEachIndexed { i, f ->
                    if (i > 0) HorizontalDivider(color = c.line)
                    Column(Modifier.padding(vertical = 12.dp).semantics(mergeDescendants = true) {}) {
                        Text(f.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(f.does, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 3.dp))
                        Text(f.why, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 3.dp))
                    }
                }
                if (test) Note("Premium is on for you while Plate is in testing. The price comes later.")
            }
        }
    }
}

@Composable
private fun Note(text: String) = Text(
    text, style = MaterialTheme.typography.bodyMedium,
    modifier = Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Plate.colors.ground).padding(12.dp),
)
