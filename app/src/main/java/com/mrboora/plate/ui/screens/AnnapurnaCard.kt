package com.mrboora.plate.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.R
import com.mrboora.plate.data.AnnapurnaFoods
import com.mrboora.plate.data.AnnapurnaFoods.Kind
import com.mrboora.plate.data.Packs
import com.mrboora.plate.data.Portions
import com.mrboora.plate.data.Sources
import com.mrboora.plate.ui.components.MenuLine
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.components.raised
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlin.math.roundToInt

/** What the rows and buttons of [AnnapurnaCard] do. */
internal class AnnapurnaActions(
    /** A row tapped: its amount screen. */
    val onOpen: (AnnapurnaFoods.Line, AnnapurnaFoods.Row) -> Unit,
    val onPlus: (AnnapurnaFoods.Line, AnnapurnaFoods.Row) -> Unit,
    val onForget: (AnnapurnaFoods.Line) -> Unit,
    /** "None of these": the other ways to add it. */
    val onNone: () -> Unit,
    val onMake: () -> Unit,
    val onRequest: () -> Unit,
)

/**
 * The foods Annapurna read from what was typed (board Annapurna, states 1 to 7). [makeWith] is the
 * ingredient "Make it yourself" starts with. [forgotten]: words just forgotten, which ask again.
 */
@Composable
internal fun AnnapurnaCard(reading: AnnapurnaFoods.Reading, makeWith: String?, forgotten: String?, act: AnnapurnaActions) {
    val c = Plate.colors
    val lines = reading.lines
    val one = lines.size == 1
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val hers = lines.any { l -> l.rows.any { it.food.origin == Sources.PACK } }
        if (hers && one && lines[0].kind == Kind.SURE) MatchedBy()
        // Foods she's sure of share a card; a question gets its own, in the order they were typed.
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.kind == Kind.SURE) {
                val sure = lines.drop(i).takeWhile { it.kind == Kind.SURE }
                Rows(sure.map { it to it.rows[0] }, act)
                i += sure.size
                continue
            }
            when (line.kind) {
                Kind.CHOOSE, Kind.OTHER -> {
                    if (line.typed == forgotten) Forgotten(line.typed)
                    Question(if (line.typed == forgotten) "Which one?" else "Which ${line.typed}?")
                    Rows(line.rows.map { line to it }, act, onNone = act.onNone.takeIf { one })
                }
                Kind.PICKED -> {
                    PlateCard(padding = 0.dp) { FoodLine(line, line.rows[0], act) { PickedBefore { act.onForget(line) } } }
                    if (one && line.rows.size > 1) {
                        Question("Or one of these?")
                        Rows(line.rows.drop(1).map { line to it }, act)
                    }
                }
                Kind.LIKE -> IsItLike(line, act, showNone = one)
                Kind.MAKE -> {
                    NotInPlate(line.typed.takeIf { !one }, "Make it once and Plate adds up the calories.")
                    MakeItRow(makeWith.takeIf { one }, act.onMake)
                    CloseOnes(line, line.close.ifEmpty { if (one) line.rows else emptyList() }, act)
                }
                Kind.REQUEST -> {
                    NotInPlate(line.typed.takeIf { !one }, if (line.close.isEmpty()) "Plate has nothing close enough to suggest." else "Add a close one, or ask for it.", act.onRequest)
                    CloseOnes(line, line.close, act)
                }
                Kind.SURE -> Unit
            }
            i++
        }
        if (hers && !(one && lines[0].kind == Kind.SURE)) MatchedBy()
    }
}

@Composable
private fun CloseOnes(line: AnnapurnaFoods.Line, rows: List<AnnapurnaFoods.Row>, act: AnnapurnaActions) {
    if (rows.isEmpty()) return
    Text("Close ones", style = MaterialTheme.typography.titleSmall, color = Plate.colors.muted, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
    Rows(rows.map { line to it }, act)
}

@Composable
private fun MatchedBy() =
    Text("Matched by Annapurna · Plate’s estimate", Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)

@Composable
private fun Question(text: String) =
    Text(text, Modifier.padding(horizontal = 4.dp, vertical = 2.dp), style = MaterialTheme.typography.titleMedium)

@Composable
private fun Forgotten(typed: String) = PlateCard(padding = 14.dp) {
    Text("Forgotten. “$typed” asks you again.", style = MaterialTheme.typography.bodyMedium, color = Plate.colors.muted)
}

@Composable
private fun Rows(rows: List<Pair<AnnapurnaFoods.Line, AnnapurnaFoods.Row>>, act: AnnapurnaActions, onNone: (() -> Unit)? = null) {
    val c = Plate.colors
    PlateCard(padding = 0.dp) {
        rows.forEachIndexed { i, (line, row) ->
            FoodLine(line, row, act)
            if (i < rows.lastIndex || onNone != null) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = c.line)
        }
        if (onNone != null) TextButton(onNone, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("None of these") }
    }
}

/** A food: its name, calories for the amount typed, its Hindi name and that amount, and +. */
@Composable
private fun FoodLine(line: AnnapurnaFoods.Line, row: AnnapurnaFoods.Row, act: AnnapurnaActions, below: (@Composable () -> Unit)? = null) {
    val c = Plate.colors
    val food = row.food
    val added = LocalAddedRows.current?.get(line.key(food))
    Row(
        Modifier.fillMaxWidth().clickable { act.onOpen(line, row) }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            val kcal = food.kcalFor(Portions.weight(food, added?.amount ?: row.amount)).roundToInt()
            MenuLine(
                food.name, (if (food.isEstimate) "≈" else "") + "%,d".format(kcal), unit = "KCAL",
                numberStyle = PosterType.number.copy(fontSize = 24.sp, lineHeight = 24.sp),
                maxLines = if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f) 3 else 2, // the end of a name is often the word that was typed
            )
            val hindi = remember(food.key) { Packs.find(food.key)?.hindi.orEmpty() }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    added?.let { "Added to ${it.meal.low}" } ?: listOf(hindi.takeIf { !row.had }.orEmpty(), row.label).filter { it.isNotBlank() }.joinToString(", "),
                    Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
                // A licence that has to be named (paneer) stays one tap away, behind the same @ as on every row.
                if (Sources.credit(food) != null) Sources.mark(food)?.let { WhoAdded(food, it) }
            }
            DairyLine(food)
            below?.invoke()
        }
        PlusOrDone(food.name, added != null, gold = row.had) { act.onPlus(line, row) }
    }
}

@Composable
private fun PickedBefore(onForget: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text("You picked this before", Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
    TextButton(onForget) { Text("Forget") }
}

/** "Is it like mutton curry?": a stand-in, never offered as the dish itself. */
@Composable
private fun IsItLike(line: AnnapurnaFoods.Line, act: AnnapurnaActions, showNone: Boolean) {
    val c = Plate.colors
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).drawBehind {
            drawRoundRect(c.card)
            drawRoundRect(
                c.muted, style = Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                cornerRadius = CornerRadius(24.dp.toPx()),
            )
        }.padding(vertical = 14.dp),
    ) {
        Text("Is it like ${line.rows[0].food.name.lowercase()}?", Modifier.padding(horizontal = 14.dp), style = MaterialTheme.typography.titleLarge)
        Text(
            "“${line.typed}” isn’t in Plate. This would be a stand-in, not the same dish.",
            Modifier.padding(horizontal = 14.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = c.muted,
        )
        HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = c.line)
        FoodLine(line, line.rows[0], act)
        if (showNone) {
            val touch = remember { MutableInteractionSource() }
            Text(
                "No, something else",
                Modifier.padding(horizontal = 14.dp).fillMaxWidth().raised(false, RoundedCornerShape(24.dp), touch)
                    .clickable(touch, null, role = Role.Button, onClick = act.onNone).padding(14.dp),
                style = MaterialTheme.typography.titleSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

/** [typed] is named when the line had other foods too. */
@Composable
private fun NotInPlate(typed: String?, sub: String, onRequest: (() -> Unit)? = null) = PlateCard(padding = 14.dp) {
    Text(if (typed == null) "Not in Plate yet" else "“$typed” isn’t in Plate yet", style = MaterialTheme.typography.titleMedium)
    Text(sub, style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
    if (onRequest != null) Button(onRequest, Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 48.dp)) { Text("Request it") }
}

@Composable
internal fun MakeItRow(with: String?, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().raised(false, RoundedCornerShape(16.dp), touch).clickable(touch, null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Image(painterResource(R.drawable.way_home), null, Modifier.size(56.dp))
        Column(Modifier.weight(1f)) {
            Text("Make it yourself", style = MaterialTheme.typography.titleMedium)
            Text(if (with == null) "Homemade" else "Homemade, starting with $with", style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
        }
    }
}
