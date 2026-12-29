package com.mrboora.plate.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.MixParser
import com.mrboora.plate.ui.theme.Plate

/*
 * A food that isn't in the list (board ThreeWays, Boora's OK Dec 22): made at home, has a label,
 * or from a restaurant or shop. A home meal opens on one screen (HomeMeal.kt).
 */

/** The barcode couldn't be looked up; the label form still works. */
internal const val OFFLINE = "Can't look it up offline. You can still type the label."

/** A typed home meal: what it comes to, and a tap to its one screen. */
@Composable
internal fun HomemadeCard(draft: MixParser.Draft, onOpen: () -> Unit) {
    val names = draft.items.joinToString(", ") { it.said.ifBlank { it.label }.lowercase() }.replaceFirstChar { it.uppercase() }
    HomemadeTotals(mealTotals(mealRows(draft)), names, Modifier.padding(top = 12.dp), onOpen = onOpen)
}

/** The ways to add a food that isn't in the list. No [onHome] under a homemade card, which is
 * that way already; no [onRequest] under Annapurna's "Request it". */
@Composable
internal fun ThreeWaysCard(title: String?, onHome: (() -> Unit)?, onLabel: () -> Unit, onRequest: (() -> Unit)?) {
    Column {
        if (title != null) DashedTitle(title)
        if (onHome != null) Way("Made at home", onHome)
        Way("Has a label", onLabel)
        if (onRequest != null) Way("Restaurant or shop", onRequest, "Ask us to add it".takeIf { onHome != null })
    }
}

/** The dashed box that says what happened. */
@Composable
private fun DashedTitle(title: String) {
    val ink = Plate.colors.muted
    Box(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 104.dp).drawBehind {
            drawRoundRect(ink, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))), cornerRadius = CornerRadius(14.dp.toPx()))
        }.padding(16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) }
}

@Composable
private fun Way(title: String, onClick: () -> Unit, sub: String? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
        }
        Text("\u203a", style = MaterialTheme.typography.titleLarge, color = Plate.colors.accent)
    }
}

@Composable
internal fun SearchOnlineLink(onClick: () -> Unit) {
    TextButton(onClick) { Text("Search packaged foods online") }
}

/** A scan that didn't end in a food: an unknown code, no internet, or a camera that couldn't read it. */
@Composable
internal fun ScanFailedCard(msg: String, code: String?, onLabel: () -> Unit, onScan: () -> Unit, onNumber: () -> Unit, onRequest: () -> Unit, onDismiss: () -> Unit) {
    val c = Plate.colors
    val unknown = code != null && msg != OFFLINE
    Column {
        DashedTitle(if (unknown) "New barcode" else "Couldn't read it")
        Text(if (unknown) code!! else msg, style = MaterialTheme.typography.bodyMedium, color = c.muted)
        if (unknown) Text("Take a photo of its label and Plate fills it in.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        // A label can be kept only with its barcode (board LabelScan).
        if (code != null) {
            Button(onScan, Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 54.dp)) { Text("Scan the label") }
            TextButton(onLabel, Modifier.align(Alignment.CenterHorizontally)) { Text("Type it instead") }
        } else Button(onLabel, Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp)) { Text("Type its label") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onNumber) { Text(if (code == null) "Type the number" else "Fix the number") }
            if (code != null) TextButton(onRequest) { Text("Ask us to add it") }
        }
        TextButton(onDismiss, Modifier.align(Alignment.CenterHorizontally)) { Text("Dismiss") }
    }
}
