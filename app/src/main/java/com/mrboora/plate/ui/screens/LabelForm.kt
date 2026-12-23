package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.Barcodes
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.NutritionCheck
import com.mrboora.plate.ui.theme.Plate

/**
 * "Not found yet" (Design 1.2 LabelForm, approved Dec 15): copy the Nutrition Facts box for a
 * barcode Plate doesn't know. Per serving, as Canadian labels print it; 2×2 numbers; sugars
 * optional (blank = no data). Saved on the phone with its barcode. Scanning the label comes later.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabelFormScreen(
    barcode: String,
    onDismiss: () -> Unit,
    /** Tests and screenshots: draw the form in place, without the dialog window. */
    inline: Boolean = false,
    onSave: (FoodItem) -> Unit,
) {
    val c = Plate.colors
    var name by rememberSaveable { mutableStateOf("") }
    var brand by rememberSaveable { mutableStateOf("") }
    var serving by rememberSaveable { mutableStateOf("") }
    var ml by rememberSaveable { mutableStateOf(false) }
    var kcal by rememberSaveable { mutableStateOf("") }
    var p by rememberSaveable { mutableStateOf("") }
    var cb by rememberSaveable { mutableStateOf("") }
    var f by rememberSaveable { mutableStateOf("") }
    var sugars by rememberSaveable { mutableStateOf("") }
    // "How do you measure it?" (board LabelUse, approved Dec 23). Blank = Spoon for a spice, else Grams.
    var how by rememberSaveable { mutableStateOf("") }
    var weighs by rememberSaveable { mutableStateOf<Int?>(null) }
    val measuring = how.ifBlank { if (com.mrboora.plate.data.Portions.isSpice(name)) "Spoon" else "Grams" }
    val weight = weighs ?: when (measuring) {
        "Spoon" -> com.mrboora.plate.data.Portions.spoonGuess(name)
        "Cup" -> com.mrboora.plate.data.Portions.cupGuess(name)
        else -> 50
    }
    val measure = if (ml) null else when (measuring) {
        "Spoon" -> "1 teaspoon" to weight
        "Cup" -> "1 cup" to weight
        "Piece" -> "1 piece" to weight
        else -> null
    }
    fun num(s: String) = s.replace(',', '.').toFloatOrNull()?.takeIf { it >= 0f }
    val servingN = num(serving)?.takeIf { it > 0f }
    val ok = name.isNotBlank() && servingN != null && num(kcal) != null
    val food = if (ok) Barcodes.fromLabel(name, brand, servingN!!, ml, num(kcal)!!, num(p) ?: 0f, num(cb) ?: 0f, num(f) ?: 0f, num(sugars), measure) else null
    // The adds-up check stays quiet unless it fails.
    val off = food != null && p.isNotBlank() && cb.isNotBlank() && f.isNotBlank() &&
        NutritionCheck.fit(food.kcal100, food.protein100, food.carbs100, food.fat100) != NutritionCheck.Fit.OK
    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize().background(c.ground).statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Column {
                    Text("Not found yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Barcode $barcode", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Plate doesn't know this barcode. Copy the Nutrition Facts box and it's saved for next time.",
                    style = MaterialTheme.typography.bodyMedium, color = c.muted)
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(brand, { brand = it }, label = { Text("Brand (if any)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(serving, { serving = it }, label = { Text("Serving size", maxLines = 1) }, singleLine = true,
                        suffix = { Text(if (ml) "ml" else "g") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(0.7f))
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(!ml, { ml = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("g") }
                    SegmentedButton(ml, { ml = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("ml") }
                }
                // Labels that print their numbers per 100 g or 100 ml: one tap fills the serving.
                FilterChip(servingN == 100f, { serving = "100" }, { Text(if (ml) "My label says per 100 ml" else "My label says per 100 g") })
                @Composable
                fun box(label: String, v: String, set: (String) -> Unit, m: Modifier) = OutlinedTextField(
                    v, set, label = { Text(label, maxLines = 1) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = m,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    box("Calories", kcal, { kcal = it }, Modifier.weight(1f))
                    box("Protein (g)", p, { p = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    box("Carbs (g)", cb, { cb = it }, Modifier.weight(1f))
                    box("Fat (g)", f, { f = it }, Modifier.weight(1f))
                }
                box("Sugars (g), optional", sugars, { sugars = it }, Modifier.fillMaxWidth())
                if (!ml) Column(
                    Modifier.fillMaxWidth().border(1.dp, c.line, RoundedCornerShape(20.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("How do you measure it?", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Spoon", "Cup", "Piece", "Grams").forEach { m ->
                            FilterChip(measuring == m, { how = m; weighs = null }, { Text(m) })
                        }
                    }
                    if (measuring != "Grams") {
                        val step = if (measuring == "Spoon") 1 else 5
                        val one = when (measuring) { "Spoon" -> "teaspoon"; "Cup" -> "cup"; else -> "piece" }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("1 $one weighs about", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            IconButton({ weighs = (weight - step).coerceAtLeast(1) }) { Text("−", style = MaterialTheme.typography.titleLarge) }
                            Text("$weight g", style = MaterialTheme.typography.titleSmall)
                            IconButton({ weighs = (weight + step).coerceAtMost(999) }) { Text("+", style = MaterialTheme.typography.titleLarge) }
                        }
                        Text(
                            "When you add it: " + when (measuring) {
                                "Spoon" -> "½ tsp, 1 tsp, 1 tbsp, grams"
                                "Cup" -> "spoons, cups, your hand, grams"
                                else -> "small, regular, large and how many, or grams"
                            },
                            style = MaterialTheme.typography.bodySmall, color = c.muted,
                        )
                    }
                }
                if (off) Text("These numbers don't add up. Check the label.", style = MaterialTheme.typography.bodySmall, color = c.carbs)
                Text("Saved on this phone with its barcode. Source: From the label.", style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            Button({ food?.let(onSave) }, enabled = food != null, modifier = Modifier.fillMaxWidth().padding(20.dp).height(56.dp)) {
                Text("Save and add")
            }
        }
    }
    if (inline) content()
    else com.mrboora.plate.ui.components.FullScreenDialog(onDismiss) { content() }
}
