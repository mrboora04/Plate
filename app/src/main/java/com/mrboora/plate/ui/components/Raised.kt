package com.mrboora.plate.ui.components

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.mrboora.plate.ui.theme.Plate

private val EDGE = 3.dp

/**
 * A choice that looks like a button (board SelectRing): it stands on a small edge, goes down while
 * it's pressed, and stays down with a ring in the text colour once it's the chosen one.
 */
@Composable
internal fun Modifier.raised(chosen: Boolean, shape: Shape, touch: InteractionSource, typing: Boolean = false, ring: Color? = null): Modifier {
    val c = Plate.colors
    val dark = c.ground.luminance() < 0.5f
    val pressed by touch.collectIsPressedAsState()
    val sunk by animateFloatAsState(if (pressed || chosen) 1f else 0f, tween(90), label = "pressed")
    val edge = if (dark) c.ground else c.track
    val fill = if (chosen) (if (dark) c.ground else if (typing) c.card else c.track) else if (dark) c.line else c.card
    return padding(bottom = EDGE)
        .graphicsLayer { translationY = EDGE.toPx() * sunk }
        .drawBehind { if (sunk < 1f) translate(top = EDGE.toPx() * (1 - sunk)) { drawOutline(shape.createOutline(size, layoutDirection, this), edge) } }
        .clip(shape).background(fill)
        .border(if (ring != null) 1.5.dp else if (chosen) 2.dp else 1.dp, ring ?: if (chosen) c.ink else c.line, shape)
        // The light on the top edge, only seen in dark.
        .drawWithContent {
            drawContent()
            if (dark && sunk < 1f) drawLine(c.ink.copy(alpha = 0.14f * (1 - sunk)), Offset(size.height.coerceAtMost(28.dp.toPx()) / 2, 0.5.dp.toPx()), Offset(size.width - size.height.coerceAtMost(28.dp.toPx()) / 2, 0.5.dp.toPx()), 1.dp.toPx())
        }
}

/**
 * The same ring round the chosen one of Material's chips and buttons, in dark: there its fill is
 * hardly lighter than the rest (Profile audit, Dec 28). Null when it isn't needed.
 */
@Composable
internal fun chosenRing(chosen: Boolean): androidx.compose.foundation.BorderStroke? {
    val c = Plate.colors
    return if (chosen && c.ground.luminance() < 0.5f) androidx.compose.foundation.BorderStroke(2.dp, c.ink) else null
}

/**
 * One of a few to pick, in the builders, amounts and setup (board SameLook): [raised], where Material's flat chip was.
 * [ring]: gold for one the person has had before.
 */
@Composable
internal fun RaisedChip(
    selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier,
    ring: Color? = null, enabled: Boolean = true, side: androidx.compose.ui.unit.Dp = 14.dp, role: androidx.compose.ui.semantics.Role = androidx.compose.ui.semantics.Role.Checkbox,
) {
    val touch = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.foundation.layout.Box(
        modifier.minimumInteractiveComponentSize().heightIn(min = 38.dp + EDGE).raised(selected, androidx.compose.foundation.shape.RoundedCornerShape(12.dp), touch, ring = ring)
            .selectable(selected, touch, androidx.compose.foundation.LocalIndication.current, enabled = enabled, role = role, onClick = onClick)
            .padding(horizontal = side, vertical = 6.dp),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Plate.colors.ink) {
            androidx.compose.material3.ProvideTextStyle(androidx.compose.material3.MaterialTheme.typography.labelLarge, label)
        }
    }
}
