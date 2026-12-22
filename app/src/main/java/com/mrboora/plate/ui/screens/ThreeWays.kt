package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.MixParser
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.theme.Plate
import kotlin.math.roundToInt

/*
 * A food that isn't in the list (board ThreeWays, Boora's OK Dec 22): made at home, has a label,
 * or from a restaurant or shop. A home meal shows what was read as a list to tick.
 */

/** The barcode couldn't be looked up; the label form still works. */
internal const val OFFLINE = "Can't look it up offline. You can still type the label."

/** "Is this what's in it?": what was read from the typed meal, ticked; the builder opens with what stays ticked. */
@Composable
internal fun HomemadeChecklist(draft: MixParser.Draft, onMake: (MixParser.Draft) -> Unit) {
    val c = Plate.colors
    var off by remember(draft) { mutableStateOf(emptySet<Int>()) }
    fun make() = onMake(if (off.isEmpty()) draft else draft.copy(items = draft.items.filterIndexed { i, _ -> i !in off }, trimmed = true))
    PlateCard(Modifier.padding(top = 12.dp), padding = 16.dp) {
        Text(
            "Homemade", style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.background(c.track, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 3.dp),
        )
        Text("Is this what's in it?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
        draft.items.forEachIndexed { i, item ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(i !in off, role = Role.Checkbox) { on -> off = if (on) off - i else off + i },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(i !in off, null)
                Text(readName(item), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(readAmount(draft, item), style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            HorizontalDivider(color = c.line)
        }
        if (draft.unknown.isNotEmpty()) Text(
            "Plate doesn't know " + draft.unknown.joinToString(", ") { "\u201c$it\u201d" } + ". Add it on the next page if it's in the dish.",
            style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp),
        )
        TextButton(::make, contentPadding = PaddingValues(0.dp)) { Text("+ Add something else") }
        val n = draft.items.size - off.size
        Button(::make, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = n > 0) {
            Text(if (n == 0) "Tick at least one" else "Make it with $n ${if (n == 1) "thing" else "things"}")
        }
        Text("Next you set how much of each. It's saved as your dish.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
    }
}

/** In the user's own word, with the food it means: "Aloo (potato)". */
private fun readName(i: MixParser.Item): String {
    val said = i.said.replaceFirstChar { it.uppercase() }
    return if (i.said.isBlank() || i.said.contains(i.label, true) || i.label.contains(i.said, true)) said.ifBlank { i.label } else "$said (${i.label.lowercase()})"
}

/** "1 cup", "1 medium" when it's the usual amount; else what it weighs. */
private fun readAmount(d: MixParser.Draft, i: MixParser.Item): String =
    d.template?.takeIf { !it.reasoned }?.quick?.get(i.label)?.getOrNull(1)?.takeIf { it.second == i.grams }?.first
        ?: "${if (i.how.endsWith("weighed")) "" else "≈ "}${i.grams.roundToInt()} g"

/** The ways to add a food that isn't in the list. No [onHome] under a homemade checklist, which is that way already. */
@Composable
internal fun ThreeWaysCard(title: String?, onHome: (() -> Unit)?, onLabel: () -> Unit, onRequest: () -> Unit) {
    val c = Plate.colors
    PlateCard(padding = 16.dp) {
        if (title != null) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text("Where is it from?", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 4.dp))
        }
        if (onHome != null) { Way("Made at home", "Tick what went in it", onHome); HorizontalDivider(color = c.line) }
        Way("Has a label", "Scan the barcode, or type what the label says", onLabel)
        HorizontalDivider(color = c.line)
        Way("From a restaurant or shop", "Ask us to add it", onRequest)
    }
}

@Composable
private fun Way(title: String, note: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(note, style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
internal fun SearchOnlineLink(onClick: () -> Unit) {
    TextButton(onClick) { Text("Search packaged foods online") }
}

/** A scan that didn't end in a food: an unknown code, no internet, or a camera that couldn't read it. */
@Composable
internal fun ScanFailedCard(msg: String, code: String?, onLabel: () -> Unit, onNumber: () -> Unit, onRequest: () -> Unit, onDismiss: () -> Unit) {
    val c = Plate.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PlateCard(padding = 16.dp) {
            if (code != null && msg != OFFLINE) Text("Plate doesn't know this barcode", style = MaterialTheme.typography.titleMedium)
            Text(msg, style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 4.dp))
            Button(onLabel, Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp)) { Text("Type the label") }
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(top = 6.dp)) {
                TextButton(onNumber, contentPadding = PaddingValues(0.dp)) { Text(if (code == null) "Type the number" else "Fix the number") }
                TextButton(onDismiss, contentPadding = PaddingValues(0.dp)) { Text("Dismiss") }
            }
        }
        if (code != null) PlateCard(padding = 16.dp) { Way("No label on it", "Ask us to add it", onRequest) }
    }
}
