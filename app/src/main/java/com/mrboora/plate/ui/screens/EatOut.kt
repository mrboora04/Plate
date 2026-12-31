package com.mrboora.plate.ui.screens

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.EatOut
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.PackFood
import com.mrboora.plate.ui.components.raised
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlin.math.roundToInt

/** "Ate out" (board EatOut, Boora's OK Dec 25): where, what, and a likely number to add. [onMenus]: the chains' menus, when they're on. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EatOutSheet(foods: List<PackFood>, meal: Meal, onDismiss: () -> Unit, onAskUs: (item: String, place: String) -> Unit, onMenus: (() -> Unit)? = null, onAdd: (FoodItem) -> Unit) {
    val c = Plate.colors
    val context = LocalContext.current
    var place by remember { mutableStateOf(EatOut.Place.RESTAURANT) }
    val picks = remember { mutableStateListOf<EatOut.Pick>() }
    val menus = remember { EatOut.typed(context) }
    var extra by remember { mutableStateOf(false) }
    /** The row whose "Why?" is open. */
    var why by remember { mutableIntStateOf(-1) }
    var q by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    val total = EatOut.total(picks, extra)
    // With large text the total and button would leave the list no room: scroll it all together.
    val big = LocalDensity.current.fontScale >= 1.5f

    fun put(pick: EatOut.Pick) {
        val at = picks.indexOfFirst { it.name == pick.name }
        val known = pick.copy(menu = pick.menu ?: menus[pick.name])
        if (at >= 0) picks[at] = known else picks.add(known)
        why = -1
    }
    fun cut(i: Int) { picks.removeAt(i); why = -1 }

    val avoids = LocalAvoids.current
    val dishes = remember(place, foods, avoids) { EatOut.usual(place, foods, avoids?.let { it::leavesOut }) }
    val list: @Composable () -> Unit = {
        FlowRow(Modifier.padding(top = 14.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            dishes.forEach { d ->
                val at = picks.indexOfFirst { it.dish?.key == d.key && !it.like }
                Key(if (at >= 0) "\u2713 ${d.name}" else d.name, at >= 0, Role.Checkbox) { if (at >= 0) cut(at) else put(EatOut.Pick(d.name, d)) }
            }
        }
        if (avoids?.dairy == true) Text(com.mrboora.plate.data.FoodsIDontEat.LEFT_OUT, Modifier.padding(top = 8.dp, bottom = 12.dp), style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = c.muted)
        picks.forEachIndexed { i, p ->
            HorizontalDivider(color = c.line)
            PickRow(p, extra, why == i, onWhy = { why = if (why == i) -1 else i }, onMenu = { picks[i] = p.copy(menu = it) }) { n -> if (n <= 0f) cut(i) else picks[i] = p.copy(n = n) }
        }
        if (picks.any { it.menu == null && it.dish?.savoury == true }) {
            HorizontalDivider(color = c.line)
            Box(Modifier.padding(top = 12.dp, bottom = 8.dp)) { Key(if (extra) "\u2713 It had extra butter or ghee" else "+ It had extra butter or ghee", extra, Role.Checkbox) { extra = !extra } }
        }
    }

    val add: @Composable (Modifier) -> Unit = { m ->
        Button(
            {
                // Still on screen while it slides away: a second tap must not add it twice.
                if (!sent) { sent = true; EatOut.remember(context, picks); onAdd(EatOut.food(picks, extra)) }
            }, m.heightIn(min = 54.dp), enabled = picks.isNotEmpty() && total.kcal > 0,
        ) { Text("Add to ${meal.low}", style = MaterialTheme.typography.titleMedium) }
    }
    val foot: @Composable () -> Unit = {
        HorizontalDivider(color = c.line)
        val numbers: @Composable (Modifier) -> Unit = { m ->
            Column(m.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Row {
                    Text("${if (total.estimate) "\u2248" else ""}${"%,d".format(total.kcal)}", Modifier.alignByBaseline(), style = PosterType.number, maxLines = 1)
                    Text("kcal", Modifier.alignByBaseline().padding(start = 4.dp), style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                Text(
                    when {
                        picks.isEmpty() -> "Tap what you had"
                        total.low == null -> "Your numbers"
                        else -> (if (total.rough) "Rough guess, " else "Likely ") + "%,d to %,d".format(total.low, total.high)
                    }, style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
            }
        }
        if (big) numbers(Modifier.fillMaxWidth().padding(top = 12.dp))
        else Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { numbers(Modifier.weight(1f)); add(Modifier.widthIn(min = 168.dp)) }
        if (picks.isNotEmpty()) Text(
            if (total.typed > 0) "No info for protein, carbs and fat"
            else "Protein ${total.protein} g · Carbs ${total.carbs} g · Fat ${total.fat} g",
            style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp),
        )
    }

    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card, contentColor = c.ink) {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxHeight(0.94f).padding(horizontal = 20.dp).navigationBarsPadding().imePadding().padding(bottom = 14.dp)) {
            // With large text everything above the button scrolls, and the button stays in reach.
            Column(Modifier.weight(1f).then(if (big) Modifier.verticalScroll(scroll) else Modifier)) {
                // Takes the first focus, so the keyboard doesn't open by itself.
                Text("Where did you eat?", Modifier.focusTarget(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (big) FlowRow(Modifier.padding(top = 12.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EatOut.Place.entries.forEach { p -> Key(p.label, p == place, Role.RadioButton) { place = p } }
                } else Row(Modifier.padding(top = 12.dp, bottom = 16.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    EatOut.Place.entries.forEach { p -> Key(p.label, p == place, Role.RadioButton, Modifier.weight(if (p == EatOut.Place.RESTAURANT) 1.25f else if (p == EatOut.Place.STREET) 1.2f else 0.92f).fillMaxHeight(), side = 4) { place = p } }
                }
                if (onMenus != null) TextButton(onMenus, Modifier.padding(bottom = 6.dp).heightIn(min = 48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) { Text("At a chain? See the menus") }
                DishSearch(q, { q = it }, foods, menus, place, if (avoids?.dairy == true) (dishes.take(2).joinToString { it.name }.lowercase().replaceFirstChar { it.uppercase() } + "\u2026") else place.hint, onAskUs) { put(it); q = "" }
                if (big) { list(); foot() }
                else {
                    Column(Modifier.weight(1f).verticalScroll(scroll)) { list() }
                    foot()
                }
            }
            if (big) add(Modifier.fillMaxWidth().padding(top = 10.dp))
        }
    }
}

/** One thing eaten: its amount and calories, "Why?" for where the number comes from, and − n +. */
@Composable
private fun PickRow(p: EatOut.Pick, extra: Boolean, open: Boolean, onWhy: () -> Unit, onMenu: (Int?) -> Unit, onCount: (Float) -> Unit) {
    val c = Plate.colors
    val kcal = "%,d".format(p.kcal(extra).roundToInt())
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f).heightIn(min = 44.dp).clickable(onClickLabel = if (open) "Hide" else "Why?", role = Role.Button, onClick = onWhy)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium)
                val amount = p.dish?.amount(p.n) ?: "${EatOut.count(p.n)} ${if (p.n > 1f) "servings" else "serving"}"
                FlowText("$amount · " + if (p.menu != null) "$kcal kcal, your number" else "\u2248$kcal kcal", if (open) "Hide" else "Why?")
            }
            val last = p.n <= 0.5f
            Round(if (last) "\u00d7" else "\u2212", if (last) "Remove ${p.name}" else "Less ${p.name}") { onCount(p.n - 0.5f) }
            Text(EatOut.count(p.n), Modifier.widthIn(min = 28.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Round("+", "More ${p.name}") { onCount((p.n + p.step).coerceAtMost(9f)) }
        }
        if (open) {
            val d = p.dish
            Text(
                if (p.menu != null || d == null) "We use the number you typed, and remember it for next time."
                else (if (p.like) "Counted like ${d.name.lowercase()}, the closest you picked. " else "") + "%,d".format(d.kcal(p.n).roundToInt()) + " kcal is from ${d.source}" +
                    (if (extra && d.savoury) ", plus ${(d.extraKcal * p.n).roundToInt()} for extra butter." else ".") + " Restaurants vary.",
                style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 4.dp),
            )
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KcalBox(p.menu?.toString().orEmpty(), "Menu calories for ${p.name}") { v -> onMenu(v.toIntOrNull()?.takeIf { it > 0 }) }
                Text("Menu shows calories? Type them and we use yours.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowText(text: String, link: String) = FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
    Text(link, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Plate.colors.accent)
}

/** Search in the bar itself, up to three dishes under it; a dish Plate doesn't have can be counted like one, or typed. */
@Composable
private fun DishSearch(
    q: String, onText: (String) -> Unit, foods: List<PackFood>, menus: Map<String, Int>, place: EatOut.Place, hint: String,
    onAskUs: (String, String) -> Unit, onPick: (EatOut.Pick) -> Unit,
) {
    val c = Plate.colors
    val focus = LocalFocusManager.current
    val field = remember { FocusRequester() }
    val touch = remember { MutableInteractionSource() }
    val found = remember(q, foods) { EatOut.search(q, foods) }
    val open = found.said.length > 1
    // A dish only known by the calories typed for it before.
    val mine = if (open) menus.filterKeys { k -> k.contains(found.said, true) && found.dishes.none { it.name == k && !found.closest } }.entries.take(2) else emptyList()
    val lost = open && mine.isEmpty() && (found.closest || found.dishes.isEmpty())
    var own by remember(found.said) { mutableStateOf("") }
    val said = found.said.replaceFirstChar { it.uppercase() }
    fun pick(p: EatOut.Pick) { focus.clearFocus(); onPick(p) }
    val dark = c.ground.luminance() < 0.5f
    Column(
        Modifier.fillMaxWidth().then(
            if (open) RoundedCornerShape(26.dp).let { Modifier.padding(bottom = 3.dp).clip(it).background(if (dark) c.line else c.card).border(2.dp, c.ink, it) }
            else Modifier.raised(false, RoundedCornerShape(32.dp), touch),
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 62.dp).clickable(touch, null) { field.requestFocus() }.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(48.dp).background(c.accent, CircleShape), contentAlignment = Alignment.Center) { Lens(c.onAccent) }
            Column(Modifier.weight(1f)) {
                val style = MaterialTheme.typography.titleMedium.copy(color = c.ink)
                BasicTextField(
                    q, { onText(it.take(40)) }, singleLine = true, textStyle = style, cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth().focusRequester(field).semantics { contentDescription = "What did you have?" },
                    decorationBox = { inner -> Box { if (q.isEmpty()) Text("What did you have?", style = style); inner() } },
                )
                Text(
                    when {
                        !open -> hint
                        !lost -> "Tap to add it"
                        found.dishes.isEmpty() -> "Not in our list yet"
                        else -> "Not in our list yet. Is it like one of these?"
                    }, style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
            }
        }
        if (open) Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
            mine.forEach { (name, kcal) -> Hit(name, "$kcal kcal, your number") { pick(EatOut.Pick(name, null, found.n, kcal)) } }
            if (mine.isEmpty() || !found.closest) found.dishes.take(3 - mine.size).forEach { d ->
                Hit(d.name, (if (lost) "Closest we have, " else "") + "1 ${d.word}, about ${"%,d".format(d.kcal(1f).roundToInt())} kcal") {
                    pick(if (lost) EatOut.Pick(said, d, found.n, like = true) else EatOut.Pick(d.name, d, found.n))
                }
            }
            if (lost) {
                HorizontalDivider(color = c.ink.copy(alpha = 0.12f))
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KcalBox(own, "Calories on the menu") { own = it }
                    Text("Or type it, if the menu shows calories", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.muted)
                    val kcal = own.toIntOrNull()?.takeIf { it > 0 }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).clickable(enabled = kcal != null, role = Role.Button) { pick(EatOut.Pick(said, null, found.n, kcal)) }.semantics { contentDescription = "Add with my number" },
                        contentAlignment = Alignment.Center,
                    ) { Plus() }
                }
                TextButton({ onAskUs(said, place.label) }) { Text("Ask us to add it") }
            }
        }
    }
}

@Composable
private fun Hit(name: String, sub: String, onClick: () -> Unit) {
    val c = Plate.colors
    HorizontalDivider(color = c.ink.copy(alpha = 0.12f))
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClickLabel = "Add", onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        Plus()
    }
}

@Composable
private fun Plus() = Box(Modifier.size(32.dp).background(Plate.colors.accent, CircleShape).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
    Text("+", style = MaterialTheme.typography.titleMedium, color = Plate.colors.onAccent)
}

@Composable
private fun KcalBox(text: String, says: String, onText: (String) -> Unit) {
    val c = Plate.colors
    val style = MaterialTheme.typography.titleMedium.copy(color = c.ink)
    BasicTextField(
        text, { v -> onText(v.filter(Char::isDigit).take(4)) }, singleLine = true, textStyle = style, cursorBrush = SolidColor(c.accent),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.width(104.dp).semantics { contentDescription = says },
        decorationBox = { inner ->
            Box(Modifier.heightIn(min = 44.dp).border(1.dp, c.muted.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) Text("kcal", style = style, color = c.muted)
                inner()
            }
        },
    )
}

/** A key that stays pushed in while chosen. */
@Composable
internal fun Key(text: String, on: Boolean, role: Role, modifier: Modifier = Modifier, side: Int = 13, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val shape: Shape = RoundedCornerShape(14.dp)
    Box(
        modifier.heightIn(min = 47.dp).raised(on, shape, touch)
            .then(if (role == Role.Checkbox) Modifier.toggleable(on, touch, LocalIndication.current, role = role) { onClick() } else Modifier.selectable(on, touch, LocalIndication.current, role = role, onClick = onClick))
            .padding(horizontal = side.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = Plate.colors.ink, textAlign = TextAlign.Center) }
}

@Composable
private fun Round(sign: String, says: String, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier.size(44.dp, 47.dp).raised(false, CircleShape, touch).clickable(touch, LocalIndication.current, role = Role.Button, onClick = onClick).semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) { Text(sign, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge, color = Plate.colors.accent, fontWeight = FontWeight.Bold) }
}
