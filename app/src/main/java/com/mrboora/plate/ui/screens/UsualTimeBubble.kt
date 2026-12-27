package com.mrboora.plate.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.UsualTime
import com.mrboora.plate.ui.components.reduceMotion
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlin.math.roundToInt

/** The Add food tab is second of four: where the bubble's tail points and what it grows from. */
private const val ADD_TAB = 0.375f

/**
 * "Your 4:20 snack?" (board UsualTime): the one or two foods usually had about now, each added with
 * its +. It grows out of the Add food tab and goes back into it.
 */
@Composable
internal fun UsualTimeBubble(
    foods: List<UsualTime.Food>, title: String,
    /** Adds the food; again on its ✓ takes it back. */
    onAdd: (UsualTime.Food, Boolean) -> Unit,
    /** After it has gone. True when it was closed with ×: not again today. */
    onGone: (Boolean) -> Unit,
    onNever: () -> Unit,
) {
    val c = Plate.colors
    val still = reduceMotion()
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    var byX by remember { mutableStateOf(false) }
    var never by remember { mutableStateOf(false) }
    var why by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf(setOf<Long>()) }
    LaunchedEffect(shown.isIdle, shown.currentState) {
        if (shown.isIdle && !shown.currentState && !shown.targetState) { if (never) onNever(); onGone(byX) }
    }
    Box(Modifier.fillMaxSize()) {
        // Tapping beside it closes it, like any pop-up.
        AnimatedVisibility(shown, enter = if (still) EnterTransition.None else fadeIn(tween(250)), exit = if (still) ExitTransition.None else fadeOut(tween(250))) {
            Box(
                Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.scrim.copy(alpha = 0.4f))
                    .clickable(remember { MutableInteractionSource() }, indication = null) { shown.targetState = false }.clearAndSetSemantics {},
            )
        }
        val from = TransformOrigin(ADD_TAB, 1f)
        AnimatedVisibility(
            shown, Modifier.align(Alignment.BottomCenter),
            enter = if (still) EnterTransition.None else scaleIn(tween(250), 0.1f, from) + fadeIn(tween(150)),
            exit = if (still) ExitTransition.None else scaleOut(tween(250), 0.1f, from) + fadeOut(tween(250)),
        ) {
            Column(
                Modifier.padding(horizontal = 14.dp).padding(bottom = 16.dp).fillMaxWidth()
                    .drawWithContent {
                        // The tail covers the bubble's edge where they meet, so the two read as one shape.
                        val x = ADD_TAB * (size.width + 28.dp.toPx()) - 14.dp.toPx()
                        val tail = Path().apply { moveTo(x - 11.dp.toPx(), size.height - 2.dp.toPx()); lineTo(x, size.height + 11.dp.toPx()); lineTo(x + 11.dp.toPx(), size.height - 2.dp.toPx()) }
                        drawContent()
                        drawPath(tail, c.card)
                        drawPath(tail, c.accent.copy(alpha = 0.35f), style = Stroke(2.dp.toPx()))
                    }
                    .clip(RoundedCornerShape(30.dp)).background(c.card).border(2.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(30.dp))
                    .semantics { paneTitle = title }
                    .animateContentSize().heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f).padding(start = 6.dp), style = PosterType.section)
                    IconButton({ byX = true; shown.targetState = false }) { Icon(Icons.Rounded.Close, "Close", tint = c.muted) }
                }
                Text("You often have ${if (foods.size == 1) "this" else "these"} about now.", Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted)
                foods.forEach { f ->
                    val e = f.last
                    Row(
                        Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(40.dp)).background(c.ground).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(com.mrboora.plate.data.MilkKinds.rowName(e.name, e.brand), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(com.mrboora.plate.data.CountedDish.brand(e.name, e.brand).takeIf { it != com.mrboora.plate.data.Sources.PLATE_LIST }.orEmpty(), e.amountText).filter { it.isNotBlank() }.joinToString(", "),
                                style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text("%,d".format(e.kcal.roundToInt()), style = PosterType.number)
                        PlusOrDone(e.name, e.id in added) { onAdd(f, e.id !in added); added = if (e.id in added) added - e.id else added + e.id }
                    }
                }
                TextButton({ why = !why }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text(if (why) "Hide" else "Why these?") }
                if (why) {
                    Text(
                        foods.joinToString(" ") { "You logged ${it.last.name} about this time on ${it.days} of the last ${UsualTime.BACK} days." } +
                            " Plate works this out on your phone and sends it nowhere.",
                        Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton({ never = true; byX = true; shown.targetState = false }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Don't show this") }
                }
            }
        }
    }
}

/** "Your 4:20 snack?" */
internal fun usualTitle(now: java.time.LocalTime, meal: com.mrboora.plate.data.Meal): String =
    "Your ${now.format(java.time.format.DateTimeFormatter.ofPattern("h:mm", java.util.Locale.ENGLISH))} ${if (meal == com.mrboora.plate.data.Meal.SNACK) "snack" else meal.label.lowercase()}?"
