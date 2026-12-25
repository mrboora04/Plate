package com.mrboora.plate.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrboora.plate.ui.theme.Plate
import kotlinx.coroutines.launch

/**
 * The bottom bar (boards "One tab to the next" and "Tab icons", Boora's OK Dec 16).
 * One pink bubble slides sideways to the picked tab and stays raised; the old icon settles back
 * to its outline and the new one turns filled once the bubble is nearly there. Smooth slow-down,
 * no spring or overshoot. Each icon has its own small touch (steam, + badge, ring sweep) that plays
 * once on arrival. With animations off there is no bubble, rise, steam or sweep: the picked icon
 * just turns pink and filled.
 */
object TabBar {
    val LABELS = listOf("Today", "Add food", "Progress", "Profile")
    const val SLIDE_MS = 500
    const val TURN_DELAY_MS = 300
    const val TURN_MS = 250
    /** The old icon fading into the new one. */
    const val MIX_MS = 300
    val EASE = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
}

/** True when the phone's animator scale is 0 (Settings ▸ Accessibility ▸ Remove animations). */
@Composable
fun reduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/**
 * Which of each tab's five icons shows (board "A new icon each time", Boora Dec 16). Today, Progress
 * and Profile change to a different one at random each time they turn on or off; Add food shows
 * the kind the person usually adds at this time of day. Kept above the bar so leaving for Add food
 * and coming back doesn't reshuffle.
 */
class TabIconPicks(private val random: kotlin.random.Random = kotlin.random.Random.Default) {
    val now = androidx.compose.runtime.mutableStateListOf(*Array(4) { if (it == 1) 0 else random.nextInt(5) })
    val before = androidx.compose.runtime.mutableStateListOf(*Array(4) { now[it] })

    /** A different icon for [tab] than the one it shows now, skipping any in [skip]. */
    fun change(tab: Int, skip: Set<Int> = emptySet()) {
        if (tab == 1) return
        val choices = (0 until 5).filter { it != now[tab] && it !in skip }
        if (choices.isEmpty()) return
        before[tab] = now[tab]
        now[tab] = choices[random.nextInt(choices.size)]
    }
}

/**
 * @param selected the tab shown now (0 Today, 1 Add food, 2 Progress, 3 Profile).
 * @param from where the bubble was when the bar was last on screen, so coming back from Add food
 *   slides it home instead of jumping.
 * @param addKind which Add food icon fits now (0 home cooking, 1 eating out, 2 drinks, 3 big pots, 4 packaged).
 * @param letter the first letter of the person's name, for Profile's "Your first letter"; null leaves that one out.
 */
@Composable
fun PlateTabBar(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    from: Int = selected,
    still: Boolean = reduceMotion(),
    picks: TabIconPicks = remember { TabIconPicks() },
    addKind: Int = 0,
    letter: Char? = null,
    /** Where between the tabs a finger is dragging the page now (1.4), or null: the bubble goes with it. */
    drag: () -> Float? = { null },
) {
    val c = Plate.colors
    val dark = c.ground.luminance() < 0.5f
    val idle = lerp(c.ink, c.muted, 0.5f)
    // The app's own light pink for the picked tab (Boora, Dec 16); dark mode keeps its pink.
    val bubble = if (dark) c.accent else c.pink
    val onBubble = if (dark) c.onAccent else c.ink
    val labelOn = if (dark) c.accent else Color(0xFFA8305B)
    val skip = if (letter == null) mapOf(3 to setOf(3)) else emptyMap()
    androidx.compose.runtime.SideEffect { if (letter == null && picks.now[3] == 3) picks.change(3, setOf(3)) }
    val add = addKind.coerceIn(0, 4)
    val pos = remember { Animatable(from.toFloat()) }
    // Per tab: rise (0 rest → 1 raised into the bubble), on (outline → filled), touch (its own motion,
    // in ms), mix (the old icon fading into the new one).
    val rise = remember { List(4) { Animatable(if (it == from && !still) 1f else 0f) } }
    val on = remember { List(4) { Animatable(if (it == from) 1f else 0f) } }
    val touch = remember { List(4) { Animatable(if (it == from) TabArt.TOUCH_MS else 0f) } }
    val mix = remember { List(4) { Animatable(1f) } }
    var shownBefore by remember { androidx.compose.runtime.mutableIntStateOf(from) }
    val picked by androidx.compose.runtime.rememberUpdatedState(selected.toFloat())
    fun near(tab: Int, x: Float) = (1f - kotlin.math.abs(x - tab)).coerceIn(0f, 1f)
    // While a page is dragged the bubble follows it; let go, it slides on from there.
    LaunchedEffect(still) {
        if (!still) androidx.compose.runtime.snapshotFlow(drag).collect { x ->
            if (x != null) { pos.snapTo(x); for (i in 0..3) rise[i].snapTo(near(i, x)) }
            else if (pos.value != pos.targetValue || pos.value != picked) {
                launch { pos.animateTo(picked, tween(TabBar.SLIDE_MS, easing = TabBar.EASE)) }
                for (i in 0..3) launch { rise[i].animateTo(near(i, picked), tween(TabBar.SLIDE_MS, easing = TabBar.EASE)) }
            }
        }
    }
    LaunchedEffect(selected, still) {
        val left = shownBefore
        shownBefore = selected
        // Only the tab you tapped and the one that turned off change their picture.
        if (left != selected) {
            for (t in setOf(left, selected)) { picks.change(t, skip[t].orEmpty()); mix[t].snapTo(if (still) 1f else 0f) }
        }
        if (still) {
            pos.snapTo(selected.toFloat())
            for (i in 0..3) {
                rise[i].snapTo(0f); on[i].snapTo(if (i == selected) 1f else 0f)
                touch[i].snapTo(if (i == selected) TabArt.TOUCH_MS else 0f)
            }
            return@LaunchedEffect
        }
        launch { pos.animateTo(selected.toFloat(), tween(TabBar.SLIDE_MS, easing = TabBar.EASE)) }
        for (i in 0..3) {
            if (mix[i].value < 1f) launch { mix[i].animateTo(1f, tween(TabBar.MIX_MS)) }
            if (i == selected) {
                launch { rise[i].animateTo(1f, tween(TabBar.SLIDE_MS, easing = TabBar.EASE)) }
                if (on[i].value < 1f || left != selected) {
                    touch[i].snapTo(0f)
                    launch { on[i].animateTo(1f, tween(TabBar.TURN_MS, delayMillis = TabBar.TURN_DELAY_MS)) }
                    // The touch plays once the new icon has faded in.
                    launch { touch[i].animateTo(TabArt.TOUCH_MS, tween(TabArt.TOUCH_MS.toInt(), delayMillis = TabBar.MIX_MS, easing = LinearEasing)) }
                }
            } else {
                launch { rise[i].animateTo(0f, tween(TabBar.SLIDE_MS, easing = TabBar.EASE)) }
                launch { on[i].animateTo(0f, tween(TabBar.TURN_MS)) }
            }
        }
    }
    Box(
        modifier.fillMaxWidth()
            .background(c.card, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .drawBehind {
                    if (still) return@drawBehind
                    val slot = size.width / 4f
                    val cx = slot * (pos.value + 0.5f)
                    // Icon area centre is 12 dp (top padding) + 16 dp; the bubble sits 20 dp above it.
                    val cy = (12f + 16f - 20f).dp.toPx()
                    val r = 28.dp.toPx()
                    // A soft pink shadow under the bubble (board: 0 8 18 at 32%), then a thin ring of the page colour.
                    drawIntoCanvas { canvas ->
                        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = c.ground.toArgb()
                            setShadowLayer(9.dp.toPx(), 0f, 8.dp.toPx(), bubble.copy(alpha = if (dark) 0.22f else 0.4f).toArgb())
                        }
                        canvas.nativeCanvas.drawCircle(cx, cy, r + 5.dp.toPx(), paint)
                    }
                    drawCircle(bubble, r, Offset(cx, cy))
                }
                .padding(top = 12.dp, bottom = 10.dp)
                .selectableGroup(),
        ) {
            TabBar.LABELS.forEachIndexed { i, label ->
                val isOn = i == selected
                Column(
                    Modifier.weight(1f).heightIn(min = 56.dp)
                        .selectable(selected = isOn, role = Role.Tab, onClick = { if (!isOn) onSelect(i) }), // the tab you are on does nothing (Boora, Dec 16)
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(width = 56.dp, height = 32.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(24.dp).offset(y = (-20f * rise[i].value).dp)) {
                            val f = on[i].value
                            val k = TabArt.Colors(
                                ink = if (still) lerp(idle, c.accent, f) else lerp(idle, onBubble, f),
                                // What shows through the cut-outs: the bubble when it is under the icon.
                                behind = if (still) c.card else lerp(c.card, bubble, rise[i].value),
                                card = c.card, white = if (still) Color.White else onBubble, accent = c.accent, still = still,
                            )
                            val set = TabIconData.ALL[i]
                            val m = mix[i].value
                            with(TabArt) {
                                if (m < 1f && i != 1) drawIcon(set[picks.before[i]], f, touch[i].value, 1f - m, k, letter)
                                drawIcon(set[if (i == 1) add else picks.now[i]], f, touch[i].value, if (i == 1) 1f else m, k, letter)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isOn) labelOn else c.muted,
                        fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
