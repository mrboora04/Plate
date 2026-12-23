package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RiceBowl
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MealIdeas
import com.mrboora.plate.ui.theme.Plate
import kotlin.math.roundToInt

/** What the add screen needs for "Not sure what to make?" (premium). */
class IdeaHooks(
    val ideas: suspend (Meal) -> List<MealIdeas.Idea>,
    val onAdd: (Meal, MealIdeas.Idea, List<MealIdeas.Part>) -> Unit,
    /** A pot made for more than one sitting: one portion, portions made, eaten now. */
    val onCooked: (FoodItem, Int, Float) -> Unit,
    val onClearLeftover: (FoodItem) -> Unit = {},
    val favourites: suspend (Meal) -> List<MealIdeas.Idea> = { emptyList() },
    val lastNight: suspend () -> List<MealIdeas.Part> = { emptyList() },
    /** All usual plates for a meal with the person's edits (board FavMore). */
    val favouriteListing: suspend (Meal) -> com.mrboora.plate.data.Favourites.Listing? = { null },
    val saveFavourite: (String, com.mrboora.plate.data.Favourites.Edit) -> Unit = { _, _ -> },
    /** The home recipe behind a dish idea, for "What you need". */
    val recipe: suspend (FoodItem) -> com.mrboora.plate.data.DishPack.Dish? = { null },
    /** Whether this dish was ever logged: a recipe nobody here has eaten says "New for you". */
    val eatenBefore: suspend (FoodItem) -> Boolean = { false },
)

val LocalIdeas = compositionLocalOf<IdeaHooks?> { null }

/**
 * What the sections under Add food show. Held by the screen, not the sections: a list item that
 * scrolls away is thrown out, and one that came back empty and then grew stopped a fast scroll
 * halfway (2.16.12 test).
 */
class LoadedIdeas {
    var ranked by mutableStateOf<List<MealIdeas.Idea>?>(null)
    var favourites by mutableStateOf<List<MealIdeas.Idea>>(emptyList())
    var lastNight by mutableStateOf<List<MealIdeas.Part>>(emptyList())
    var version by mutableStateOf(0)
    val cleared = androidx.compose.runtime.mutableStateListOf<String>()
}

@Composable
fun rememberLoadedIdeas(meal: Meal): LoadedIdeas {
    val loaded = remember(meal) { LoadedIdeas() }
    val hooks = LocalIdeas.current ?: return loaded
    if (!com.mrboora.plate.data.Premium.on.value) return loaded
    androidx.compose.runtime.LaunchedEffect(loaded) { loaded.ranked = hooks.ideas(meal) }
    androidx.compose.runtime.LaunchedEffect(loaded, loaded.version) { loaded.favourites = hooks.favourites(meal) }
    androidx.compose.runtime.LaunchedEffect(loaded) { loaded.lastNight = hooks.lastNight() }
    return loaded
}

/**
 * "Not sure what to make?" under the search box (Design 1.2 mockup, approved Dec 15). Two or three
 * ideas from dishes the person already cooks, leftovers first. Hidden when there's nothing to show.
 */
@Composable
fun MealIdeasCard(meal: Meal, loaded: LoadedIdeas = rememberLoadedIdeas(meal), onDone: (name: String, since: Long) -> Unit) {
    val hooks = LocalIdeas.current ?: return
    if (!com.mrboora.plate.data.Premium.on.value) return
    val c = Plate.colors
    // Worked out once per visit, so the list holds still while the screen is open.
    val ranked = loaded.ranked ?: return
    if (ranked.isEmpty()) return
    var page by rememberSaveable { mutableStateOf(0) }
    var open by remember { mutableStateOf<MealIdeas.Idea?>(null) }
    // Cleared leftovers go at once, without working the list out again.
    val cleared = loaded.cleared
    val shown = ranked.filter { it.kind != MealIdeas.Kind.LEFTOVER || it.usual.first().food.key !in cleared }
    if (shown.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text("Not sure what to make?", style = MaterialTheme.typography.titleMedium)
            Text(
                if (ranked.first().kind == MealIdeas.Kind.START) "A few ideas to start with" else "From what you cook, and Plate's home recipes",
                style = MaterialTheme.typography.bodySmall, color = c.muted,
            )
        }
        MealIdeas.page(shown, page).forEach { idea ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.card)
                    .border(1.dp, c.muted.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                    .clickable { open = idea }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.RiceBowl, null, tint = c.accent, modifier = Modifier.size(36.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(idea.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("${MealIdeas.line(idea.sized)} · ${idea.reason}", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    if (idea.fits) Text("Fits your day", style = MaterialTheme.typography.bodySmall, color = c.good)
                }
            }
        }
        if (shown.size > 3) TextButton({ page++ }) { Text("Show other ideas") }
        Text("Tap an idea to see the amount and add it. Only dishes Plate can count are shown.", style = MaterialTheme.typography.bodySmall, color = c.muted)
    }
    open?.let { idea -> IdeaSheet(idea, onDismiss = { open = null },
        onClear = if (idea.kind == MealIdeas.Kind.LEFTOVER) ({ val f = idea.usual.first().food; hooks.onClearLeftover(f); cleared += f.key; open = null }) else null) { parts -> val since = System.currentTimeMillis(); hooks.onAdd(meal, idea, parts); open = null; onDone(idea.name, since) } }
}

/** "Idea amount: sized to your day": each part with − and +, Fits your day or Your usual, one Add. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IdeaSheet(idea: MealIdeas.Idea, onDismiss: () -> Unit, onClear: (() -> Unit)? = null, onAdd: (List<MealIdeas.Part>) -> Unit) {
    val c = Plate.colors
    // A home recipe has its own page: what to buy and cook, then how many portions (board WhatYouNeed).
    if (idea.kind == MealIdeas.Kind.DISH || idea.kind == MealIdeas.Kind.START) {
        val hooks = LocalIdeas.current
        val found = produceState<Pair<com.mrboora.plate.data.DishPack.Dish?, Boolean>?>(null, idea) {
            val f = idea.usual.first().food
            value = hooks?.recipe?.invoke(f) to (hooks?.eatenBefore?.invoke(f) ?: false)
        }.value ?: return
        val dish = found.first
        if (dish != null && dish.lines.isNotEmpty()) {
            RecipeSheet(idea, dish, found.second, onDismiss, onAdd)
            return
        }
    }
    val amounts = remember(idea) { mutableStateListOf(*idea.sized.map { it.amount }.toTypedArray()) }
    val parts = idea.usual.mapIndexed { i, p -> p.copy(amount = amounts[i]) }
    val onFits = idea.fits && parts.map { it.amount } == idea.sized.map { it.amount }
    val onUsual = parts.map { it.amount } == idea.usual.map { it.amount }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card) {
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.RiceBowl, null, tint = c.accent, modifier = Modifier.size(40.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(idea.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        when (idea.kind) {
                            MealIdeas.Kind.LEFTOVER -> "Your recipe, left from your pot"
                            MealIdeas.Kind.USUAL -> "What you usually have"
                            MealIdeas.Kind.DISH, MealIdeas.Kind.START -> "Plate's estimate · from a home recipe"
                        },
                        style = MaterialTheme.typography.bodyMedium, color = c.muted,
                    )
                }
            }
            if (onFits) {
                Column(
                    Modifier.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.dayOn)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text("✓ Fits your day", color = c.onDay, fontWeight = FontWeight.SemiBold)
                    Text("Picked for what's left today and the meals still to come", style = MaterialTheme.typography.bodySmall, color = c.onDay)
                }
            }
            Spacer(Modifier.height(8.dp))
            parts.forEachIndexed { i, p ->
                val step = MealIdeas.step(p.food, idea.usual[i].amount)
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(MealIdeas.shortName(p.food.name).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
                        Text(MealIdeas.amount(p), style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    FilledTonalIconButton({ amounts[i] = (amounts[i] - step).coerceAtLeast(step) }, Modifier.size(48.dp)) { Text("−", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { contentDescription = "Less" }) }
                    Text(MealIdeas.amount(p).substringBefore(" · "), Modifier.width(84.dp), style = MaterialTheme.typography.titleMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
                    FilledTonalIconButton({ amounts[i] = amounts[i] + step }, Modifier.size(48.dp)) { Text("+", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { contentDescription = "More" }) }
                }
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (idea.fits) FilterChip(onFits, { idea.sized.forEachIndexed { i, s -> amounts[i] = s.amount } }, { Text("Fits your day") })
                // A recipe idea was never eaten, so it has no "usual" to go back to (finding AC).
                if (idea.kind == MealIdeas.Kind.USUAL || idea.kind == MealIdeas.Kind.LEFTOVER)
                    FilterChip(onUsual, { idea.usual.forEachIndexed { i, u -> amounts[i] = u.amount } }, { Text("Your usual") })
            }
            Button({ onAdd(parts) }, Modifier.fillMaxWidth().padding(top = 20.dp).height(56.dp)) {
                Text("Add ${idea.name.replaceFirstChar { it.lowercase() }}")
            }
            Text(
                "≈ %,d kcal".format(idea.kcal(parts).roundToInt()), Modifier.fillMaxWidth().padding(top = 10.dp),
                style = MaterialTheme.typography.bodySmall, color = c.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (onClear != null) TextButton(onClear, Modifier.align(Alignment.CenterHorizontally)) { Text("None left, clear it") }
        }
    }
}

/** "1 portion", "1½ portions". */
private fun portions(n: Float) = "${MealIdeas.frac(n)} ${if (n > 1.01f) "portions" else "portion"}"

/**
 * A home recipe (board WhatYouNeed, from the 2.16.8 test: "I don't know what I need to make this"):
 * the ingredients for the whole pot or just the portions eaten now, then one Add.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RecipeSheet(
    idea: MealIdeas.Idea, dish: com.mrboora.plate.data.DishPack.Dish, eatenBefore: Boolean,
    onDismiss: () -> Unit, onAdd: (List<MealIdeas.Part>) -> Unit,
) {
    val c = Plate.colors
    val part = idea.usual.first()
    val step = MealIdeas.pieceStep(part.food)
    var n by remember(idea) { mutableStateOf(idea.sized.first().amount.coerceIn(step, dish.servings.toFloat())) }
    var wholePot by remember(idea) { mutableStateOf(true) }
    // A long recipe starts short, so Add stays close (2.16.12 test).
    var all by remember(idea) { mutableStateOf(false) }
    val now = listOf(part.copy(amount = n))
    val lines = remember(dish) { dish.lines.sortedByDescending { it.grams } }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card, contentColor = c.ink) {
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 24.dp)) {
            Text(idea.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                if (eatenBefore) "From a home recipe" else "New for you · from a home recipe",
                Modifier.padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 10.dp, vertical = 3.dp),
                style = MaterialTheme.typography.bodySmall, color = c.ink,
            )
            Text(
                "The whole pot makes about %d portions · ≈%,d kcal each".format(dish.servings, part.kcal.roundToInt()),
                Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted,
            )
            // Wraps under the title at large text sizes.
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("What you need", Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(wholePot, { wholePot = true }, { Text("Whole pot") })
                    FilterChip(!wholePot, { wholePot = false }, { Text("For ${portions(n)}") })
                }
            }
            val share = if (wholePot) 1f else n / dish.servings
            val short = !all && lines.size > 8
            val listed = if (short) lines.take(6) else lines
            listed.forEachIndexed { i, l ->
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(l.what, Modifier.weight(1f).padding(end = 10.dp), style = MaterialTheme.typography.bodyLarge)
                    Text(l.howMuch(share), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                }
                if (i < listed.lastIndex) Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.muted.copy(alpha = 0.2f)))
            }
            if (lines.size > 8) TextButton({ all = !all }, Modifier.heightIn(min = 48.dp)) { Text(if (short) "Show all ${lines.size}" else "Show fewer") }
            Text(
                (if (dish.notCounted.isEmpty()) "" else "Plus ${dish.notCounted.joinToString(" and ")} (not counted). ") +
                    "Amounts from the recipe; portions are a guess.",
                Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = c.muted,
            )
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("How many portions?", style = MaterialTheme.typography.titleMedium)
                    Text("What you'll eat now", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
                FilledTonalIconButton({ n = (n - step).coerceAtLeast(step) }, Modifier.size(48.dp)) { Text("−", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { contentDescription = "Less" }) }
                Text(MealIdeas.frac(n), Modifier.width(44.dp), style = MaterialTheme.typography.titleLarge,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
                FilledTonalIconButton({ n = (n + step).coerceAtMost(dish.servings.toFloat()) }, Modifier.size(48.dp)) { Text("+", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { contentDescription = "More" }) }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(c.ground)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(portions(n), style = MaterialTheme.typography.bodyLarge)
                    if (idea.fits && n == idea.sized.first().amount) Text("Fits your day", style = MaterialTheme.typography.bodySmall, color = c.good)
                }
                Text("≈%,d".format(idea.kcal(now).roundToInt()), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(" kcal", style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            Button({ onAdd(now) }, Modifier.fillMaxWidth().padding(top = 14.dp).height(56.dp)) { Text("Add ${portions(n)}") }
        }
    }
}

/**
 * "Your favourites" and "Leftovers from last night?" (Repeat board, premium): your usual plates
 * as one-tap circles at your usual size, and last night's dinner again. Adding stays on the
 * screen with Undo.
 */
@Composable
fun RepeatSection(meal: Meal, onMore: () -> Unit, loaded: LoadedIdeas = rememberLoadedIdeas(meal), onDone: (name: String, since: Long) -> Unit) {
    val hooks = LocalIdeas.current ?: return
    if (!com.mrboora.plate.data.Premium.on.value) return
    val c = Plate.colors
    var more by rememberSaveable { mutableStateOf(false) }
    val favs = loaded.favourites
    val night = loaded.lastNight
    var some by remember { mutableStateOf<MealIdeas.Idea?>(null) }
    fun add(idea: MealIdeas.Idea, parts: List<MealIdeas.Part>) {
        val since = System.currentTimeMillis()
        hooks.onAdd(meal, idea, parts)
        onDone(idea.name, since)
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (favs.isNotEmpty()) Column {
            Text("Your favourites", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                favs.forEach { f ->
                    Fav(f.name.replaceFirstChar { it.uppercase() }, icon = com.mrboora.plate.ui.components.FoodKind.of(f).icon) { add(f, f.usual) }
                }
                Fav("More", plus = true, onClick = { more = true })
            }
            Text("One tap, your usual size.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
        }
        if (night.isNotEmpty() && meal != Meal.BREAKFAST) {
            val idea = MealIdeas.Idea(MealIdeas.nameOf(night), MealIdeas.Kind.USUAL, night, night, false, "last night")
            val homemade = night.any { it.food.brand == "Homemade" }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card)
                    .border(1.dp, c.muted.copy(alpha = 0.25f), RoundedCornerShape(24.dp)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.RiceBowl, null, tint = c.accent, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(if (homemade) "Leftovers from last night?" else "Last night's dinner", style = MaterialTheme.typography.titleMedium)
                        Text(idea.name, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button({ add(idea, night) }, Modifier.weight(1f).height(48.dp)) { Text("Add it all") }
                    androidx.compose.material3.OutlinedButton({ some = idea }, Modifier.height(48.dp)) { Text("Just some") }
                }
            }
        }
    }
    some?.let { idea -> IdeaSheet(idea, onDismiss = { some = null }) { parts -> some = null; add(idea, parts) } }
    if (more) FavSheet(
        meal, hooks, loaded.version,
        onSaved = { loaded.version++ },
        onDismiss = { more = false },
        onAdd = { idea -> more = false; add(idea, idea.usual) },
    )
}

private fun plural(meal: Meal) = when (meal) {
    Meal.BREAKFAST -> "breakfasts"; Meal.LUNCH -> "lunches"; Meal.DINNER -> "dinners"; Meal.SNACK -> "snacks"
}

/**
 * "+ More" under Your favourites (board FavMore, Boora's OK Dec 16): every usual plate for this
 * meal with Edit and Add, then an edit page for name, usual size, top 3 and hide. Edits live in
 * prefs ([com.mrboora.plate.data.Favourites]); the log never changes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavSheet(meal: Meal, hooks: IdeaHooks, version: Int, onSaved: () -> Unit, onDismiss: () -> Unit, onAdd: (MealIdeas.Idea) -> Unit) {
    val c = Plate.colors
    val F = com.mrboora.plate.data.Favourites
    val listing = produceState<com.mrboora.plate.data.Favourites.Listing?>(null, meal, version) { value = hooks.favouriteListing(meal) }.value
    var editing by remember { mutableStateOf<MealIdeas.Idea?>(null) }
    var showHidden by remember { mutableStateOf(false) }
    val title = "Your usual ${plural(meal)}"
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card) {
        Column(
            Modifier.padding(horizontal = 18.dp).padding(bottom = 24.dp)
                .verticalScroll(androidx.compose.foundation.rememberScrollState()),
        ) {
            val e = editing
            if (listing == null) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            } else if (e == null) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("From what you've logged. Edit one to change its size or name.", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
                listing.shown.forEach { idea ->
                    FavRow(idea, F.keyOf(meal, idea) in listing.pinned, onEdit = { editing = idea }, onAdd = { onAdd(idea) })
                }
                if (listing.hidden.isNotEmpty()) {
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${listing.hidden.size} hidden · ", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                        TextButton({ showHidden = !showHidden }) { Text(if (showHidden) "Hide list" else "Show") }
                    }
                    if (showHidden) listing.hidden.forEach { idea ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(idea.name, style = MaterialTheme.typography.titleMedium)
                                Text(MealIdeas.line(idea.usual), style = MaterialTheme.typography.bodySmall, color = c.muted)
                            }
                            androidx.compose.material3.OutlinedButton({
                                val key = F.keyOf(meal, idea)
                                val orig = listing.original[key] ?: idea
                                hooks.saveFavourite(key, F.editFor(orig, idea.name, idea.usual.map { it.amount }, pinned = false, hidden = false))
                                onSaved()
                            }, Modifier.heightIn(min = 48.dp)) { Text("Show again") }
                        }
                    }
                }
            } else {
                val key = F.keyOf(meal, e)
                val orig = listing.original[key] ?: e
                var name by rememberSaveable(key) { mutableStateOf(e.name) }
                val amounts = remember(key) { mutableStateListOf(*e.usual.map { it.amount }.toTypedArray()) }
                var pinned by rememberSaveable(key) { mutableStateOf(key in listing.pinned) }
                val parts = e.usual.mapIndexed { i, p -> p.copy(amount = amounts[i]) }
                TextButton({ editing = null }, Modifier.heightIn(min = 48.dp)) { Text("‹ $title") }
                Text("Edit ${e.name}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Name", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 16.dp))
                androidx.compose.material3.OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().padding(top = 6.dp), singleLine = true)
                Text("Your usual size", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 16.dp))
                parts.forEachIndexed { i, p ->
                    val step = MealIdeas.step(p.food, orig.usual.getOrNull(i)?.amount ?: p.amount)
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(MealIdeas.shortName(p.food.name).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
                            Text(MealIdeas.amount(p), style = MaterialTheme.typography.bodySmall, color = c.muted)
                        }
                        FilledTonalIconButton({ amounts[i] = (amounts[i] - step).coerceAtLeast(step) }, Modifier.size(48.dp)) { Text("−", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { contentDescription = "Less" }) }
                        Spacer(Modifier.width(10.dp))
                        FilledTonalIconButton({ amounts[i] = amounts[i] + step }, Modifier.size(48.dp)) { Text("+", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { contentDescription = "More" }) }
                    }
                }
                Text("Adds up to ≈ ${parts.sumOf { it.kcal.toDouble() }.roundToInt()} kcal", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                Row(Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Keep in your top 3", style = MaterialTheme.typography.titleMedium)
                        Text("Always shows first at ${meal.label.lowercase()}", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    androidx.compose.material3.Switch(pinned, { pinned = it })
                }
                Button({
                    hooks.saveFavourite(key, F.editFor(orig, name, amounts.toList(), pinned))
                    onSaved(); editing = null
                }, Modifier.fillMaxWidth().padding(top = 18.dp).height(54.dp)) { Text("Save") }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton({
                        hooks.saveFavourite(key, F.editFor(orig, name, amounts.toList(), pinned = false, hidden = true))
                        onSaved(); editing = null
                    }, Modifier.heightIn(min = 48.dp)) { Text("Hide from favourites") }
                    Spacer(Modifier.weight(1f))
                    Text("Your log doesn't change.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
        }
    }
}

@Composable
private fun FavRow(idea: MealIdeas.Idea, pinned: Boolean, onEdit: () -> Unit, onAdd: () -> Unit) {
    val c = Plate.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(idea.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
                if (pinned) Text(
                    "Top 3", style = MaterialTheme.typography.labelSmall, color = c.accent,
                    modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(10.dp)).background(c.track).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Text("${MealIdeas.line(idea.usual)} · ≈ ${idea.kcal(idea.usual).roundToInt()} kcal", style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        Spacer(Modifier.width(8.dp))
        androidx.compose.material3.OutlinedButton(onEdit, Modifier.heightIn(min = 48.dp)) { Text("Edit") }
        Spacer(Modifier.width(8.dp))
        Button(onAdd, Modifier.heightIn(min = 48.dp)) { Text("Add") }
    }
}

@Composable
private fun Fav(label: String, plus: Boolean = false, icon: androidx.compose.ui.graphics.vector.ImageVector = com.mrboora.plate.ui.components.FoodKind.BOWL.icon, onClick: () -> Unit) {
    val c = Plate.colors
    Column(
        Modifier.width(84.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(64.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.card)
                .border(1.dp, c.muted.copy(alpha = 0.25f), androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (plus) Text("+", style = MaterialTheme.typography.headlineSmall, color = c.muted)
            else Icon(icon, null, tint = c.accent, modifier = Modifier.size(30.dp))
        }
        Text(label, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2,
            modifier = Modifier.padding(top = 6.dp), overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/**
 * A beer's amount (Sheet board, Dec 15): two sizes as cans to tap, "Other size" for the rest,
 * How many, and the kcal small under the button. The picked can gives a small shake, unless the
 * phone asks for less motion.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BeerSheet(food: FoodItem, onDismiss: () -> Unit, onAdd: (Float) -> Unit) {
    val c = Plate.colors
    val (two, rest) = com.mrboora.plate.data.BeerList.choices(food) ?: (listOf(food.servingG.roundToInt()) to emptyList())
    var ml by rememberSaveable { mutableStateOf(com.mrboora.plate.data.BeerList.startMl(food)?.takeIf { it in two } ?: two.last()) }
    var count by rememberSaveable { mutableStateOf(1) }
    var other by rememberSaveable { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val calm = remember {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val abv = com.mrboora.plate.data.BeerList.abvOf(food)
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 24.dp)) {
            Text(food.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            abv?.let { Text("${com.mrboora.plate.data.BeerList.abvText(it)} beer", style = MaterialTheme.typography.bodyMedium, color = c.muted) }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                two.forEach { size ->
                    val picked = ml == size
                    val tilt = remember { androidx.compose.animation.core.Animatable(0f) }
                    androidx.compose.runtime.LaunchedEffect(picked) {
                        if (picked && !calm) {
                            for (a in listOf(-7f, 6f, -3f, 0f)) tilt.animateTo(a, androidx.compose.animation.core.tween(110))
                        }
                    }
                    Column(
                        Modifier.clip(RoundedCornerShape(18.dp)).clickable(onClickLabel = "${com.mrboora.plate.data.BeerList.sizeName(size)}, $size ml") { ml = size }
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // A plain can, taller for more ml; the one not picked is faded.
                        val h = (60 + (size - 300) / 4).coerceIn(56, 150).dp
                        androidx.compose.foundation.layout.Box(
                            Modifier.width(52.dp).height(h).graphicsLayerRotate(tilt.value)
                                .clip(RoundedCornerShape(10.dp)).background(if (picked) c.accent else c.muted.copy(alpha = 0.35f)),
                        )
                        Text(com.mrboora.plate.data.BeerList.sizeName(size).replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.titleSmall, color = if (picked) c.ink else c.muted, modifier = Modifier.padding(top = 8.dp))
                        Text("$size ml", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
            }
            if (rest.isNotEmpty()) {
                TextButton({ other = !other }, Modifier.align(Alignment.CenterHorizontally)) { Text("Other size") }
                if (other) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    rest.forEach { s -> FilterChip(ml == s, { ml = s }, { Text("$s ml") }) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("How many?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                FilledTonalIconButton({ if (count > 1) count-- }, Modifier.size(48.dp)) { Text("−", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { contentDescription = "Less" }) }
                Text("$count", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 18.dp))
                FilledTonalIconButton({ count++ }, Modifier.size(48.dp)) { Text("+", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { contentDescription = "More" }) }
            }
            val word = com.mrboora.plate.data.BeerList.sizeName(ml)
            Button({ onAdd((ml * count).toFloat()) }, Modifier.fillMaxWidth().padding(top = 20.dp).height(56.dp)) {
                Text("Add $count $word${if (count > 1) (if (word.endsWith("s")) "es" else "s") else ""}")
            }
            Text("%,d kcal".format(food.kcalFor(com.mrboora.plate.data.Portions.weight(food, (ml * count).toFloat())).roundToInt()),
                Modifier.fillMaxWidth().padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = c.muted,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

private fun Modifier.graphicsLayerRotate(deg: Float) = this.then(Modifier.graphicsLayer {
    rotationZ = deg
    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
})
