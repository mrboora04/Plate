package com.mrboora.plate.ui.screens

import androidx.compose.ui.focus.focusRequester

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.produceState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.ui.unit.sp
import com.mrboora.plate.R
import com.mrboora.plate.ui.components.MenuLine
import com.mrboora.plate.data.Portions
import com.mrboora.plate.ui.theme.PosterType
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.mrboora.plate.ui.components.raised
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.Shelves
import com.mrboora.plate.data.Chain
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.ui.components.Eyebrow
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.components.SizeCountPicker
import com.mrboora.plate.ui.components.TABULAR
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.data.volumeNumber
import com.mrboora.plate.data.volume
import com.mrboora.plate.data.mlFrom
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val tab = TextStyle(fontFeatureSettings = TABULAR)

/** "How much did you have?" help for homemade dishes, given by the add screen to its amount sheet. */
val LocalLabelSave = androidx.compose.runtime.compositionLocalOf<((FoodItem, String) -> Unit)?> { null }

/** Beers from Plate's beer list get the can sheet (premium). */
private fun isBeerSheet(food: FoodItem): Boolean =
    com.mrboora.plate.data.Premium.on.value && com.mrboora.plate.data.BeerList.abvOf(food) != null && com.mrboora.plate.data.BeerList.choices(food) != null

/** The amount of a food logged last time (g or ml), for "Same as last time". */
val LocalLastAmount = androidx.compose.runtime.compositionLocalOf<(suspend (FoodItem) -> Float?)?> { null }

/** The kinds of milk to switch between on the amount screen, yours first. */
val LocalMilkKinds = androidx.compose.runtime.compositionLocalOf<(suspend (FoodItem) -> List<Pair<String, FoodItem>>?)?> { null }

/** Keys of recently logged foods, for the "you had it last time" dot on beer rows. */
val LocalRecentKeys = androidx.compose.runtime.compositionLocalOf<Set<String>> { emptySet() }

val LocalHomemade = androidx.compose.runtime.compositionLocalOf<(suspend (FoodItem) -> com.mrboora.plate.data.HomemadeHelp)?> { null }

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddFoodScreen(
    meal: Meal,
    dayText: String,
    recent: List<FoodItem>,
    searchLocal: suspend (String) -> List<FoodItem>,
    searchOnline: suspend (String) -> Result<List<FoodItem>>,
    lookupBarcode: suspend (String) -> Result<FoodItem?>,
    restaurantChains: suspend () -> List<Chain>,
    restaurantMenu: suspend (String) -> List<FoodItem>,
    shelfFoods: suspend (Set<String>) -> List<FoodItem>,
    didYouMean: suspend (String) -> String?,
    onRequest: (restaurant: String, item: String, details: String) -> Unit,
    onCreate: (FoodItem) -> Unit,
    onForget: (FoodItem) -> Unit,
    onAdd: (FoodItem, Float) -> Unit,
    onBack: () -> Unit,
    mixIngredients: suspend () -> Map<String, FoodItem> = { emptyMap() },
    searchIngredients: suspend (String) -> List<FoodItem> = { emptyList() },
    /** A homemade shake was built: save it and log one glass. */
    onSaveMix: (FoodItem, Float) -> Unit = { _, _ -> },
    parseMix: suspend (String) -> com.mrboora.plate.data.MixParser.Draft? = { null },
    onRemember: (word: String, label: String?) -> Unit = { _, _ -> },
    /** Text to start the search with (screenshots and shortcuts). */
    startQuery: String = "",
    /** Kinds of the same food to choose between (an egg: whole or white), from the food file. */
    foodTypes: suspend (FoodItem) -> List<Pair<String, FoodItem>>? = { null },
    /** Your saved and homemade foods matching the typed words, any order, small typos OK. */
    searchMine: suspend (String) -> List<FoodItem> = { emptyList() },
    /** One of your own foods a request is asking for, checked before the request goes out. */
    alreadyHave: suspend (restaurant: String, item: String) -> FoodItem? = { _, _ -> null },
    /** Dishes and their parts, for "Change it" and reading "burger lettuce wrap no mayo". */
    dishes: List<com.mrboora.plate.data.YourWay.Dish> = emptyList(),
    /** Logs without keeping it among your foods ("Just this once"). */
    onAddOnce: (FoodItem, Float) -> Unit = onAdd,
    /** A pack's food with ghee on it: the plain food to keep, and the row to log. */
    onAddWith: (plain: FoodItem, logged: FoodItem, amount: Float) -> Unit = { _, logged, amount -> onAddOnce(logged, amount) },
    /** The person's country: a row from another country's menu says so ("US version"). */
    country: String = "",
    /** For a homemade dish: the last amount you had and what fits the rest of this meal's day. */
    homemadeHelp: (suspend (FoodItem, Meal) -> com.mrboora.plate.data.HomemadeHelp)? = null,
    /** "Not sure what to make?" (premium): ideas, adding one, and pots cooked for later. */
    ideaHooks: IdeaHooks? = null,
    /** Adding to a meal, then back to Today with the row lit (board AddedFlow). */
    flow: AddFlow? = null,
    /** "Yours · usual around lunch" (board AddHome); without it, the recent foods as they come. */
    yours: (suspend (Meal) -> List<com.mrboora.plate.data.Yours.Row>)? = null,
    lastAmount: (suspend (FoodItem) -> Float?)? = null,
    milkKinds: (suspend (FoodItem) -> List<Pair<String, FoodItem>>?)? = null,
    /** "Not found yet": a food copied from the label, kept with its barcode. */
    onCreateFromLabel: ((FoodItem, String) -> Unit)? = null,
    /** The day's goals, for the bars on a home meal. */
    targets: com.mrboora.plate.data.Targets? = null,
) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalCountry provides country,
        LocalDayGoals provides targets,
        LocalIdeas provides ideaHooks,
        LocalAddFlow provides flow,
        LocalLastAmount provides lastAmount,
        LocalMilkKinds provides milkKinds,
        LocalLabelSave provides onCreateFromLabel,
        LocalRecentKeys provides recent.take(30).map { it.key }.toSet(),
        LocalHomemade provides homemadeHelp?.let { h -> val forMeal: suspend (FoodItem) -> com.mrboora.plate.data.HomemadeHelp = { f -> h(f, meal) }; forMeal },
    ) {
    AddFoodBody(
        meal, dayText, recent, searchLocal, searchOnline, lookupBarcode, restaurantChains, restaurantMenu, shelfFoods, didYouMean,
        onRequest, onCreate, onForget, onAdd, onBack, mixIngredients, searchIngredients, onSaveMix, parseMix, onRemember, startQuery,
        foodTypes, searchMine, alreadyHave, dishes, onAddOnce, onAddWith, yours,
    )
    }
}

/** One more country the person added: its menus aren't foreign either. */
val LocalExtraCountry = androidx.compose.runtime.compositionLocalOf { "" }

private val LocalCountry = androidx.compose.runtime.staticCompositionLocalOf { "" }

/** Tag colours from the approved board: blue for another country's version, orange for numbers that look off. */
private object SourceColors {
    val versionInk = androidx.compose.ui.graphics.Color(0xFF2F4290)
    val versionBg = androidx.compose.ui.graphics.Color(0xFFE3E8FA)
    val offInk = androidx.compose.ui.graphics.Color(0xFF8A3B0C)
    val offBg = androidx.compose.ui.graphics.Color(0xFFFBE3D0)
}

@Composable
private fun SourceTag(text: String, ink: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** The small mark on a search row, and the pop-up behind it: who added the food, and how far to trust it. */
@Composable
private fun WhoAdded(food: FoodItem, mark: String) {
    var open by remember { mutableStateOf(false) }
    Text(
        mark, style = MaterialTheme.typography.labelSmall, color = Plate.colors.muted, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "See where the numbers come from") { open = true }
            .padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
    )
    if (open) PackSheet({ open = false }) {
        val (title, how, check) = com.mrboora.plate.data.Sources.about(food)
        Text(title, style = PosterType.section)
        Text(how, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge)
        Text(check, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge)
        WideButton("Got it") { open = false }
    }
}

/** On the food page: who measured it, which country, and whether the numbers add up. */
@Composable
private fun WhereFrom(food: FoodItem, modifier: Modifier = Modifier) {
    val c = Plate.colors
    val by = com.mrboora.plate.data.Sources.measuredBy(food) ?: return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow("Where this comes from")
        @Composable fun line(label: String, value: String) = Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.titleSmall)
        }
        line("Measured by", by)
        food.countries.sorted().firstOrNull()?.let { line("Country", com.mrboora.plate.data.Country.name(it)) }
        // Nothing to say when the numbers add up (Dec 10 words); only a warning when they don't.
        if (com.mrboora.plate.data.Sources.check(food) == com.mrboora.plate.data.Sources.Check.LOOKS_OFF)
            Text("These numbers don't add up. Check the label.", style = MaterialTheme.typography.bodyMedium, color = c.carbs)
    }
}

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddFoodBody(
    meal: Meal,
    dayText: String,
    recent: List<FoodItem>,
    searchLocal: suspend (String) -> List<FoodItem>,
    searchOnline: suspend (String) -> Result<List<FoodItem>>,
    lookupBarcode: suspend (String) -> Result<FoodItem?>,
    restaurantChains: suspend () -> List<Chain>,
    restaurantMenu: suspend (String) -> List<FoodItem>,
    shelfFoods: suspend (Set<String>) -> List<FoodItem>,
    didYouMean: suspend (String) -> String?,
    onRequest: (restaurant: String, item: String, details: String) -> Unit,
    onCreate: (FoodItem) -> Unit,
    onForget: (FoodItem) -> Unit,
    onAdd: (FoodItem, Float) -> Unit,
    onBack: () -> Unit,
    mixIngredients: suspend () -> Map<String, FoodItem>,
    searchIngredients: suspend (String) -> List<FoodItem>,
    onSaveMix: (FoodItem, Float) -> Unit,
    parseMix: suspend (String) -> com.mrboora.plate.data.MixParser.Draft?,
    onRemember: (word: String, label: String?) -> Unit,
    startQuery: String,
    foodTypes: suspend (FoodItem) -> List<Pair<String, FoodItem>>?,
    searchMine: suspend (String) -> List<FoodItem>,
    alreadyHave: suspend (restaurant: String, item: String) -> FoodItem?,
    dishes: List<com.mrboora.plate.data.YourWay.Dish>,
    onAddOnce: (FoodItem, Float) -> Unit,
    onAddWith: (FoodItem, FoodItem, Float) -> Unit,
    yours: (suspend (Meal) -> List<com.mrboora.plate.data.Yours.Row>)?,
) {
    val c = Plate.colors
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf(startQuery) }
    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    // After an amount screen: back to Today with the new row lit (board AddedFlow).
    val flow = LocalAddFlow.current
    fun landed(since: Long) { if (flow != null) flow.landed(since) else onBack() }
    /** Added with + on this visit: food key to when. Those rows say "Added to lunch". */
    val plussed = remember { androidx.compose.runtime.mutableStateMapOf<String, Long>() }
    /** A meal picked on the amount screen; null uses the one that fits the time. */
    var mealPicked by rememberSaveable { mutableStateOf<Meal?>(null) }
    /** Every own food, not just the usual few. */
    var showAll by rememberSaveable { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var showMake by remember { mutableStateOf(false) }
    var showGroups by remember { mutableStateOf(false) }
    val yoursRows = produceState<List<com.mrboora.plate.data.Yours.Row>?>(null, meal) { value = yours?.invoke(meal) }.value
        ?: if (yours == null) recent.map { com.mrboora.plate.data.Yours.row(it) } else emptyList()
    var showShake by rememberSaveable { mutableStateOf(false) }
    // Typed a description like "1 banana with 30 g berries and 400 ml milk": read it into a mix.
    val isMix = com.mrboora.plate.data.MixParser.looksLikeMix(query)
    // The word "pizza" alone is enough to offer the pizza builder.
    val isPizza = com.mrboora.plate.data.MixParser.pizzaSize(query) != null
    // So are chai, roti, sandwich, omelette, rice bowl and their other words.
    val isTemplate = !com.mrboora.plate.data.Mix.isShake(query) && com.mrboora.plate.data.Templates.forText(query) != null
    val mixDraft = androidx.compose.runtime.produceState<com.mrboora.plate.data.MixParser.Draft?>(null, query) {
        value = when {
            isPizza || isTemplate -> parseMix(query)?.takeIf { it.items.isNotEmpty() }
            isMix -> parseMix(query)?.takeIf { it.items.size >= 2 }
            else -> null
        }
    }.value
    var useDraft by remember { mutableStateOf(false) }
    var eatOut by remember { mutableStateOf(false) }
    /** A typed home meal, open on its one screen. */
    var homeMeal by remember { mutableStateOf<com.mrboora.plate.data.MixParser.Draft?>(null) }
    /** A plate the home-meal page opens with ("dhaba"); null reads what was typed. */
    var readyMeal by remember { mutableStateOf<ReadyMeal?>(null) }
    /** A builder opened from a chip rather than from typing. */
    var chipDraft by remember { mutableStateOf<com.mrboora.plate.data.MixParser.Draft?>(null) }
    if (showShake) {
        ShakeBuilder(
            mixIngredients, searchIngredients, onDismiss = { showShake = false; useDraft = false; chipDraft = null },
            onSave = { food, count ->
                showShake = false
                val since = System.currentTimeMillis()
                onSaveMix(food, count)
                landed(since)
            },
            draft = if (useDraft) chipDraft ?: mixDraft else null,
            onRemember = onRemember,
            foodTypes = foodTypes,
            onCooked = LocalIdeas.current?.onCooked ?: { _, _, _ -> },
        )
    }
    var local by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    /** A dish being changed (Change it), then named and kept (Keep this version?). */
    var changing by remember { mutableStateOf<YourWayDraft?>(null) }
    var keeping by remember { mutableStateOf<YourWayDraft?>(null) }
    /** "Made by you": your own matches, shown above everything else. */
    var mine by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    /** A request that looks like one of your own foods: the food, and the request to send anyway. */
    var have by remember { mutableStateOf<Pair<FoodItem, Triple<String, String, String>>?>(null) }
    var online by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    var onlineState by remember { mutableStateOf<String?>(null) } // null idle, "loading", or a message
    var picked by remember { mutableStateOf<FoodItem?>(null) }
    /** The row it was tapped on ("r" + key…), so that row can grow into the food page and back. */
    var pickedFrom by remember { mutableStateOf<String?>(null) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    /** An amount read from the search ("two spoon"), to start the amount sheet with. */
    var pickedAmount by remember { mutableStateOf<Float?>(null) }
    var showBarcode by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    /** "Type it instead": the label pop-up opens on its numbers, without the camera. */
    var labelTyped by remember { mutableStateOf(false) }
    // The barcode that wasn't found: Create opens the label form with it.
    var unknownCode by remember { mutableStateOf<String?>(null) }
    var suggestion by remember { mutableStateOf<String?>(null) }
    var showRequest by remember { mutableStateOf(false) }
    var scanMsg by remember { mutableStateOf<String?>(null) } // "loading" while looking up a scanned code
    val context = androidx.compose.ui.platform.LocalContext.current

    val takeDish = LocalTakeDish.current
    fun lookupScanned(code: String) {
        if (com.mrboora.plate.data.DishShare.isCode(code)) { scanMsg = null; takeDish(code); return }
        scanMsg = "loading"
        scope.launch {
            lookupBarcode(code).fold(
                onSuccess = { found ->
                    if (found != null) { scanMsg = null; picked = found }
                    else { unknownCode = code; scanMsg = notFound(code) }
                },
                onFailure = { unknownCode = code; scanMsg = OFFLINE },
            )
        }
    }

    var showCamera by remember { mutableStateOf(false) }
    fun scan() { showCamera = true }
    // Backed out of the camera (often because it wouldn't read): offer typing next.
    fun closedCamera() { showCamera = false; unknownCode = null; scanMsg = "Camera couldn't read it? Type the 12 or 13 digits printed under the bars." }

    /** Google's scanner needs no camera permission, so it stands in when Plate's own camera can't open; after it, typing the number. */
    fun googleScan() {
        val options = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                com.google.mlkit.vision.barcode.common.Barcode.FORMAT_EAN_13,
                com.google.mlkit.vision.barcode.common.Barcode.FORMAT_EAN_8,
                com.google.mlkit.vision.barcode.common.Barcode.FORMAT_UPC_A,
                com.google.mlkit.vision.barcode.common.Barcode.FORMAT_UPC_E,
            )
            // Zooms in by itself on small or far codes (cans, shiny labels).
            .enableAutoZoom()
            .build()
        com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { barcode -> barcode.rawValue?.let(::lookupScanned) }
            .addOnFailureListener { showBarcode = true }
            .addOnCanceledListener { closedCamera() }
    }

    // Browsing: a shelf title ("Drinks", "Restaurants") and, for restaurants, a chain.
    var shelf by rememberSaveable { mutableStateOf<String?>(null) }
    var chain by rememberSaveable { mutableStateOf<String?>(null) }
    var chains by remember { mutableStateOf<List<Chain>>(emptyList()) }
    var shelfItems by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    val browsing = shelf != null

    // Leaving after + on some rows: Today shows them lit, the same as after an amount screen.
    fun leave() { val since = plussed.values.minOrNull(); if (since != null) landed(since) else onBack() }
    BackHandler(enabled = !browsing && plussed.isNotEmpty()) { leave() }
    BackHandler(enabled = browsing) {
        if (chain != null) chain = null else shelf = null
    }

    LaunchedEffect(shelf, chain) {
        val s = shelf?.let(Shelves::byTitle)
        val ch = chain
        shelfItems = when {
            s == null -> emptyList()
            s.restaurants && ch != null -> restaurantMenu(ch)
            s.restaurants -> { chains = restaurantChains(); emptyList() }
            else -> shelfFoods(s.cnfGroups)
        }
    }

    val packs by com.mrboora.plate.data.Packs.state.collectAsState()
    // × on a saved food takes its row away at once and searches again (2.16.12 test: it stayed).
    var forgets by remember { mutableStateOf(0) }
    val forget: (FoodItem) -> Unit = { food ->
        onForget(food)
        local = local.filter { it.key != food.key }
        forgets++
    }
    // A pack that arrives while a word is typed is searched straight away.
    LaunchedEffect(query, browsing, packs.foods, packs.canada, forgets) {
        if (browsing) return@LaunchedEffect
        delay(150)
        mine = if (query.isBlank()) emptyList() else searchMine(query)
        local = searchLocal(query)
        // "peanut butter two spoon": search the food words too, not just the whole sentence.
        val words = com.mrboora.plate.data.MixParser.foodWords(query)
        if (com.mrboora.plate.data.MixParser.hasAmount(query) && words.isNotBlank()) {
            // "peanut butter 2 spoon": search the food, and put plain foods before restaurant items.
            local = (searchLocal(words) + local).distinctBy { it.key }.sortedBy { it.brand.isNotBlank() && it.origin != com.mrboora.plate.data.Sources.PACK }
        } else if (local.size < 3 && words.isNotBlank() && words != query.trim().lowercase()) {
            local = (local + searchLocal(words)).distinctBy { it.key }
        }
        // "mcdouble no cheese", "big mac no pickles": the change words aren't food to look for
        // (2.15.28 test: they found Domino's cheese pizza, or nothing). Search without them too.
        val plain = com.mrboora.plate.data.YourWay.withoutChanges(query, dishes)
        val changed = com.mrboora.plate.data.YourWay.read(query, dishes)?.changes?.isNotEmpty() == true
        if (plain.isNotBlank() && plain != query.trim().lowercase() && (changed || local.size < 3)) {
            val (m, l) = searchMine(plain) to searchLocal(plain)
            mine = (if (changed) m + mine else mine + m).distinctBy { it.key }
            local = (if (changed) l + local else local + l).distinctBy { it.key }
        }
        val mineKeys = mine.map { it.key }.toSet()
        local = local.filter { it.key !in mineKeys }
        online = emptyList()
        onlineState = null
        // A description of a homemade mix isn't a typo: don't "correct" it.
        // Not when a result already has the words, even typed a little wrong (2.16.8 test: "mong dal"
        // found Moong Dal and still asked "Did you mean long dal?").
        suggestion = if (query.trim().length >= 3 && mine.isEmpty() && local.size < 3 && local.none { it.origin == com.mrboora.plate.data.Sources.PACK } && !com.mrboora.plate.data.MixParser.looksLikeMix(query) &&
            local.none { com.mrboora.plate.data.Spelling.sounds("${it.brand} ${it.name}", query) } &&
            !com.mrboora.plate.data.Spelling.foundAll(query, local.map { "${it.brand} ${it.name}" })) didYouMean(query)
            // Not just the query with its last letters cut off ("zqxv bhindi thin" for "... thing").
            ?.takeUnless { query.trim().lowercase().startsWith(it.trim().lowercase()) }
            // Only a suggestion that finds something ("kachri chutney" offered "kashi chunky", which found nothing).
            ?.takeIf { searchLocal(it).isNotEmpty() || searchMine(it).isNotEmpty() } else null
    }

    /** Logs the usual serving straight away: one item, or the food's serving size in grams. */
    fun quickAdd(food: FoodItem, amount: Float) {
        val since = System.currentTimeMillis()
        val before = plussed.remove(food.key)
        when {
            flow == null -> { onAdd(food, amount); onBack() }
            // Its ✓ again: take back the one just added.
            before != null -> flow.takeBack(food, before)
            else -> { flow.add(food, amount, meal); plussed[food.key] = since }
        }
    }
    /** Exactly what the row shows: a tablespoon of peanut butter, one roti, 100 g of cake. */
    fun quickAdd(food: FoodItem) = quickAdd(food, Portions.usual(food).second)

    /** Opens a builder with its usual recipe ("chai", "roti"). */
    fun openBuilder(word: String) { scope.launch { chipDraft = parseMix(word); useDraft = true; showShake = true } }

    /** "Made at home: build it now": the homemade builder, named from what was typed. */
    fun buildHomemade(text: String) {
        scope.launch {
            val typed = text.trim().lowercase()
            // "bhindi thing": read it as a home-cooked dish, so okra is in it; nothing read starts
            // empty and named as typed, never with a guessed potato (2.15.28 test).
            // Never the shake builder unless it reads like a shake: a fruit, or something to blend it in.
            chipDraft = parseMix(typed)?.takeIf { d ->
                d.template != null || d.dish != null || com.mrboora.plate.data.Mix.isShake(typed) ||
                    d.items.any { i -> i.isBase || com.mrboora.plate.data.Mix.ALL_FRUITS.any { it.first == i.label } }
            }
                ?: parseMix("$typed sabji")?.takeIf { typed.isNotBlank() && it.items.any { i -> i.said.isNotBlank() && i.said.lowercase() in typed } }
                ?: parseMix("sabji")?.let { if (typed.isBlank()) it else it.copy(items = emptyList(), word = typed) }
            useDraft = true; showShake = true
        }
    }

    /** "dhaba", "thali": the home-meal page with the usual plate on it. */
    fun openPlate() {
        scope.launch {
            readyMeal = dhabaPlate(mixIngredients()) { name -> searchLocal(name).firstOrNull { it.name.equals(name, true) } }
            homeMeal = com.mrboora.plate.data.MixParser.Draft(emptyList(), emptyList())
        }
    }

    fun runOnline() {
        if (query.isBlank()) return
        onlineState = "loading"
        scope.launch {
            searchOnline(query).fold(
                onSuccess = {
                    online = it
                    onlineState = if (it.isEmpty()) "none" else null
                },
                onFailure = { onlineState = "You seem to be offline, so the online lists can't be searched. Foods on this phone still work." },
            )
        }
    }

    val title = chain ?: shelf ?: "Add food"
    val filter = query.trim().lowercase()
    fun matches(f: FoodItem) = filter.isEmpty() || filter.split(' ').all { "${f.brand} ${f.name}".lowercase().contains(it) }

    // The food list and the food page live in one layout, so the tapped row itself grows into the
    // page (and shrinks back on Back) instead of a sheet fading in over it.
    androidx.compose.animation.SharedTransitionLayout {
    androidx.compose.animation.AnimatedContent(
        targetState = picked,
        contentKey = { it?.key },
        transitionSpec = {
            androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.KeepUntilTransitionsFinished
        },
        label = "food page",
    ) { open ->
    CompositionLocalProvider(LocalShared provides SharedScopes(this@SharedTransitionLayout, this@AnimatedContent)) {
    if (open != null && !isBeerSheet(open) && (com.mrboora.plate.data.Packs.find(open.key) == null || com.mrboora.plate.data.MilkKinds.isMilk(open))) {
        FoodPage(
            open, pickedFrom, onBack = { picked = null; pickedAmount = null; mealPicked = null },
            // Only dishes have parts to change (Dec 10 words).
            onChange = if (com.mrboora.plate.data.YourWay.dishOf(open, dishes) != null) ({ changing = YourWayDraft.of(open, dishes) }) else null,
        ) {
            CompositionLocalProvider(LocalMealPick provides if (flow == null) null else MealPick(mealPicked ?: meal, mealPicked != null) { mealPicked = it }) {
                AmountSheet(open, initial = pickedAmount, onDismiss = { picked = null; pickedAmount = null }, foodTypes = foodTypes, inline = true) { chosen, grams ->
                    val since = System.currentTimeMillis()
                    if (flow != null) {
                        // The page stays up while Today slides in; a second tap must not add it twice.
                        if (!leaving) { leaving = true; flow.add(chosen, grams, mealPicked ?: meal); landed(since) }
                    } else {
                        onAdd(chosen, grams)
                        pickedAmount = null
                        picked = null
                        landed(since)
                    }
                }
            }
        }
    } else
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    // The bar is a fixed height: two lines of the phone's biggest text don't fit, so
                    // its text grows to 1.3× at most.
                    com.mrboora.plate.ui.components.CappedText(1.3f) {
                        Column {
                            Text(title.uppercase(), style = PosterType.section, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(dayText, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
                        }
                    }
                },
                navigationIcon = {
                    IconButton({ if (chain != null) chain = null else if (shelf != null) shelf = null else leave() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = c.ground),
            )
        },
        containerColor = c.ground,
        // Above the tab bar, the bar already clears the phone's own bottom edge.
        contentWindowInsets = if (LocalAddTabs.current != null) androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0) else androidx.compose.material3.ScaffoldDefaults.contentWindowInsets,
    ) { pad ->
        // Read here: the list builder below isn't a composable, so it can't read it itself.
        val country = LocalCountry.current
        // Moving the list puts the keyboard away, so the results under it show (2.16.8 test: the
        // keyboard hid the results, so it wasn't clear whether the search found anything).
        val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
        val focus = androidx.compose.ui.platform.LocalFocusManager.current
        val hideOnScroll = remember(keyboard, focus) {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                    if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput && available.y != 0f) { keyboard?.hide(); focus.clearFocus() }
                    return androidx.compose.ui.geometry.Offset.Zero
                }
            }
        }
        CompositionLocalProvider(LocalAddedRows provides AddedRows(meal, plussed)) {
        val ideas = rememberLoadedIdeas(meal)
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).imePadding().nestedScroll(hideOnScroll),
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(if (browsing) "Filter $title" else "Search food, dish or brand") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    // Scan is in the search box too (Boora, Dec 23); a typed search shows Clear instead.
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Close, "Clear") }
                        else if (!browsing) IconButton(::scan) { Icon(Icons.Rounded.QrCodeScanner, "Scan a barcode", tint = c.accent) }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); if (!browsing) runOnline() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                )
            }

            if (!browsing && packs.line != null) item(key = "packs") { PackLine(packs, pill = false, Modifier.padding(horizontal = 4.dp)) }

            scanMsg?.let { msg ->
                item {
                    if (msg == "loading") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.size(10.dp))
                            Text("Looking up barcode…", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                        }
                    } else {
                        ScanFailedCard(
                            msg, unknownCode,
                            onLabel = { if (unknownCode == null) scanMsg = null; labelTyped = true; showCreate = true },
                            onScan = { labelTyped = false; showCreate = true },
                            onNumber = { scanMsg = null; showBarcode = true },
                            onRequest = { scanMsg = null; showRequest = true },
                            onDismiss = { scanMsg = null; unknownCode = null },
                        )
                    }
                }
            }
            // Read the shelf once: a Back press can clear it while this list is still on screen
            // (during the exit animation), so `browsing` alone can be stale here.
            val openShelf = shelf
            if (openShelf != null) {
                val s = Shelves.byTitle(openShelf)
                if (s?.restaurants == true && chain == null) {
                    item {
                        Text(
                            if (!packs.canada) "Restaurant menus are off. Turn on Canada under Your foods in Profile." else "Canadian menus come from each chain's official nutrition information. Estimated menus are for restaurants that publish none: numbers are estimated from the dish and serving size. US menus use USDA data for US recipes. Missing a place? Request it.",
                            style = MaterialTheme.typography.bodySmall, color = c.muted,
                        )
                    }
                    items(chains.filter { filter.isEmpty() || it.name.lowercase().contains(filter) }, key = { it.name }) { ch ->
                        PlateCard(Modifier.clickable { chain = ch.name; query = "" }, padding = 16.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Storefront, null, tint = c.accent)
                                Spacer(Modifier.size(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(ch.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        when {
                                            ch.estimated -> "${ch.items} items · Estimated menu"
                                            ch.canadian -> "${ch.items} items · Canadian menu"
                                            else -> "${ch.items} items · US menu"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when { ch.estimated -> c.carbs; ch.canadian -> c.good; else -> c.muted },
                                    )
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.muted)
                            }
                        }
                    }
                } else {
                    val shown = shelfItems.filter(::matches)
                    item { Eyebrow("${shown.size} items") }
                    items(shown, key = { "s" + it.key }) { FoodRow(it, "s" + it.key, { pickedFrom = "s" + it.key; picked = it }, null, ::quickAdd) }
                }
            } else if (query.isBlank()) {
                // Board AddHome: your own foods in one list, then four plain tiles for everything else.
                if (yoursRows.isNotEmpty()) {
                    item(key = "yours") {
                        Text(
                            "Yours · " + if (meal == Meal.SNACK) "usual for snacks" else "usual around ${meal.low}",
                            style = MaterialTheme.typography.titleSmall, color = c.muted, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp),
                        )
                        PlateCard(padding = 0.dp) {
                            val shown = if (showAll) yoursRows else yoursRows.take(com.mrboora.plate.data.Yours.TOP)
                            shown.forEachIndexed { i, r ->
                                YoursRow(
                                    r, "r" + r.food.key,
                                    onClick = { pickedFrom = "r" + r.food.key; pickedAmount = r.amount.takeIf { a -> !com.mrboora.plate.data.HomemadeAmount.isHomemade(r.food) && a != Portions.usual(r.food).second }; picked = r.food },
                                    onPlus = { quickAdd(r.food, r.amount) },
                                )
                                if (i < shown.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = c.line)
                            }
                        }
                        if (yoursRows.size > com.mrboora.plate.data.Yours.TOP) TextButton({ showAll = !showAll }) {
                            Text(if (showAll) "Show fewer" else "Show all your foods (${yoursRows.size})")
                        }
                    }
                }
                item(key = "ways") {
                    // The chains named from the data itself, not typed in here.
                    val names = produceState(emptyList<String>()) { value = restaurantChains().filter { it.canadian }.sortedByDescending { it.items }.take(2).map { it.name } }.value
                    Text("Add something new", style = MaterialTheme.typography.titleSmall, color = c.muted, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // India has no menus to look up, so eating out has its own way in (board EatOut).
                        if (packs.foods.isNotEmpty()) Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                            WayTile("I ate out", "Restaurant, dhaba, street food, sweets", Modifier.weight(1f)) { eatOut = true }
                        }
                        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WayTile("Make it yourself", "Homemade, chai, roti, shake…", Modifier.weight(1f), R.drawable.way_home) { showMake = true }
                            WayTile("Restaurants", if (names.isEmpty()) "Menus by chain" else names.joinToString(", ") + "…", Modifier.weight(1f), R.drawable.way_restaurants) { shelf = "Restaurants"; chain = null }
                        }
                        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WayTile("Scan a barcode", "Packaged food", Modifier.weight(1f), R.drawable.way_scan, ::scan)
                            WayTile("Browse foods", "Drinks, snacks, dishes…", Modifier.weight(1f), R.drawable.way_browse) { showGroups = true }
                        }
                    }
                }
                // Premium: favourites, leftovers and ideas from what you already cook, below the calm part.
                item { RepeatSection(meal, onMore = { runCatching { searchFocus.requestFocus() } }, loaded = ideas, onDone = { _, since -> landed(since) }) }
                item { MealIdeasCard(meal, loaded = ideas, onDone = { _, since -> landed(since) }) }
            } else {
                // "burger lettuce wrap no mayo": the dish and its changes, read as typed.
                val read = if (isPizza) null else com.mrboora.plate.data.YourWay.read(query, dishes)
                // A restaurant's own row when the words name one ("popeyes chicken sandwich no mayo", "big mac no pickles").
                val from = read?.let { com.mrboora.plate.data.YourWay.rowFor(it, mine + local, dishes) }
                // A chain's own item typed in full ("popeyes chicken sandwich"): its menu row comes
                // before the homemade sandwich builder (2.15.28 test).
                val queryWords = com.mrboora.plate.data.Spelling.words(query)
                val menuHit = from != null || local.any {
                    it.brand.isNotBlank() && it.source == FoodItem.Source.BUILT_IN && queryWords.isNotEmpty() &&
                        com.mrboora.plate.data.Spelling.words(it.brand).any { b -> b in queryWords } &&
                        com.mrboora.plate.data.MyFoods.score(query, it.name, it.brand) >= queryWords.size
                }
                val reading = read?.takeIf {
                    it.changes.isNotEmpty() || (it.dish.build && com.mrboora.plate.data.Templates.forText(query) == null)
                }
                if (reading != null) item(key = "yourway") {
                    val draft = if (from != null) YourWayDraft.of(from, dishes).copy(choice = reading.choice)
                        else YourWayDraft(reading.dish, reading.dish.title, reading.dish.unit, null, reading.choice)
                    YourWayCard(draft, onAdd = { keeping = draft }, onChange = { changing = draft }, Modifier.padding(top = 4.dp))
                }
                // Yours first only when it's what was typed; a dish that only has the word as an
                // ingredient comes after the main matches (2.16.8 test: "milk").
                val (mineTop, mineAfter) = mine.partition { com.mrboora.plate.data.MyFoods.leads(query, it.name) || local.isEmpty() }
                if (mineTop.isNotEmpty()) {
                    item { Eyebrow("Made by you", Modifier.padding(top = 4.dp)) }
                    item(key = "mine") { MealCards(mineTop, onOpen = { pickedFrom = "m" + it.key; picked = it }, onQuickAdd = ::quickAdd) }
                }
                // Typed a food with an amount ("peanut butter two spoon", "4 eggs"): add it in one tap.
                val quick = if (!isMix && com.mrboora.plate.data.MixParser.hasAmount(query)) local.asSequence()
                    .filter { it.brand.isBlank() }
                    .mapNotNull { f -> com.mrboora.plate.data.MixParser.amountFor(query, f)?.let { f to it } }
                    .firstOrNull()
                else null
                if (quick != null) item(key = "quick") {
                    val (food, amt) = quick
                    val (grams, how) = amt
                    PlateCard(Modifier.padding(top = 8.dp), padding = 14.dp) {
                        Text(food.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        // The plain answer first ("2 spoons (tablespoon, 15 ml) = 32 g"); the ml × density step is in the sheet.
                        Text(if (how.count { it == '=' } > 1) how.substringBefore(" = ") + " = " + how.substringAfterLast(" = ") else how,
                            style = MaterialTheme.typography.bodySmall, color = c.muted)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            Button({ val since = System.currentTimeMillis(); onAdd(food, grams / Portions.gramsPerMl(food)); landed(since) }) { Text("Add · ≈ %,d kcal".format(food.kcalFor(grams).roundToInt())) }
                            TextButton({ pickedAmount = grams; pickedFrom = null; picked = food }) { Text("Change") }
                        }
                    }
                }
                // A home-cooked dish or meal: tick what's in it (board ThreeWays).
                val checklist = mixDraft?.takeIf { it.template?.nameFromParts == true && !menuHit && reading == null }
                val plateWord = isPlateWord(query)
                item {
                    // Typed what's in it: show how it was read and open the builder filled in.
                if (plateWord) {
                    DhabaRow(::openPlate)
                } else if (checklist != null) {
                    HomemadeCard(checklist) { homeMeal = checklist }
                } else if (mixDraft != null && !menuHit && reading == null) {
                    PlateCard(Modifier.padding(top = 12.dp).clickable { useDraft = true; showShake = true }, padding = 14.dp) {
                        Text(
                            when {
                                mixDraft.dish != null -> "Build your pizza: size, crust, toppings, slices"
                                mixDraft.template != null -> "Make it yourself: ${mixDraft.template.title.lowercase()}. I read:"
                                else -> "Sounds homemade. I read:"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        mixDraft.items.forEach { i ->
                            Text(
                                "• ${i.label}, ${if (i.isBase && i.ml != null) "${i.ml.roundToInt()} ml" else "${i.grams.roundToInt()} g"}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (mixDraft.unknown.isNotEmpty()) {
                            Text("Not found: ${mixDraft.unknown.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = c.over)
                        }
                        val kcal = mixDraft.items.sumOf { it.food.kcalFor(it.grams).toDouble() }.roundToInt()
                        Button({ useDraft = true; showShake = true }, Modifier.padding(top = 8.dp)) { Text("Build it · ≈ %,d kcal".format(kcal)) }
                    }
                } else if (com.mrboora.plate.data.Mix.isShake(query)) {
                    PlateCard(Modifier.padding(top = 12.dp).clickable { showShake = true }, padding = 14.dp) {
                        Text("Homemade shake?", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Build it from your fruit, grams and base (milk, yogurt, oat drink or water). Plate does the math.",
                            style = MaterialTheme.typography.bodySmall, color = c.muted,
                        )
                        Button({ showShake = true }, Modifier.padding(top = 8.dp)) { Text("Open shake builder") }
                    }
                }
                }
                suggestion?.let { s ->
                    item {
                        PlateCard(Modifier.clickable { query = s }, padding = 14.dp) {
                            Text("Did you mean", style = MaterialTheme.typography.bodySmall, color = c.muted)
                            Text("\u201c$s\u201d?", style = MaterialTheme.typography.titleMedium, color = c.accent)
                        }
                    }
                }
                // Online search and its results go above the list on this phone: below a long list the
                // first test run never saw the link (step 16), and results there landed out of sight.
                if (online.isNotEmpty()) {
                    item { Eyebrow("Packaged foods · Open Food Facts & USDA", Modifier.padding(top = 8.dp)) }
                    // A regular and a zero cola can share a name and brand: calories keep row keys apart.
                    items(online, key = { "o" + it.key + "|" + it.kcal100 }) {
                        val k = "o" + it.key + "|" + it.kcal100
                        FoodRow(it, k, { pickedFrom = k; picked = it }, null, ::quickAdd)
                    }
                }
                item {
                    when (val st = onlineState) {
                        "loading" -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        null -> if (online.isEmpty() && checklist == null && (local.isNotEmpty() || mine.isNotEmpty())) SearchOnlineLink(::runOnline)
                        "none" -> Text("No packaged products online match \"${query.trim()}\".", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                        else -> Column {
                            Text(st, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                            Row {
                                TextButton({ runOnline() }) { Text("Try again") }
                                TextButton({ showRequest = true }) { Text("Request it") }
                            }
                        }
                    }
                }
                if (local.isNotEmpty()) {
                    item { Eyebrow("On this phone", Modifier.padding(top = 8.dp)) }
                    com.mrboora.plate.data.Sources.otherCountryNote(local, country)?.let { note ->
                        item { PlateCard(padding = 12.dp) { Text(note, style = MaterialTheme.typography.bodySmall, color = c.muted) } }
                    }
                    items(local, key = { "l" + it.key }) { FoodRow(it, "l" + it.key, { pickedFrom = "l" + it.key; picked = it }, forget, ::quickAdd) }
                }
                if (mineAfter.isNotEmpty()) {
                    item { Eyebrow("Made by you, with \u201c${query.trim()}\u201d in it", Modifier.padding(top = 8.dp)) }
                    items(mineAfter, key = { "m" + it.key }) { FoodRow(it, "m" + it.key, { pickedFrom = "m" + it.key; picked = it }, null, ::quickAdd) }
                }
                item {
                    // Nothing (or not the right thing) found: the three ways to add it (board ThreeWays).
                    val nothing = mine.isEmpty() && local.isEmpty() && online.isEmpty() && mixDraft == null
                    Column {
                        ThreeWaysCard(
                            title = when { checklist != null || plateWord -> null; nothing -> packs.waiting?.let { "${it.name} foods are on the way. Yours may be in there." } ?: "Not in Plate yet"; else -> "Not what you ate?" },
                            onHome = if (checklist != null || plateWord) null else ({ buildHomemade(query) }),
                            onLabel = ::scan, onRequest = { showRequest = true },
                        )
                        if (nothing && onlineState == null) SearchOnlineLink(::runOnline)
                    }
                }
            }
        }
        }
    }

    }
    }
    }
    if (showMake) ModalBottomSheet({ showMake = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("MAKE IT YOURSELF", style = PosterType.section, modifier = Modifier.padding(bottom = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BuilderTile(R.drawable.make_homemade, "Homemade") { showMake = false; openBuilder("sabji") }
                BuilderTile(R.drawable.make_shake, "Shake") { showMake = false; showShake = true }
                listOf(
                    Triple(R.drawable.make_chai, "Chai", "chai"), Triple(R.drawable.make_roti, "Roti meal", "roti"),
                    Triple(R.drawable.make_pizza, "Pizza", "pizza"), Triple(R.drawable.make_eggs, "Eggs", "omelette"),
                    Triple(R.drawable.make_sandwich, "Sandwich", "sandwich"), Triple(R.drawable.make_ricebowl, "Rice bowl", "rice bowl"),
                ).forEach { (picture, label, word) -> BuilderTile(picture, label) { showMake = false; openBuilder(word) } }
            }
            TextButton({ showMake = false; showCreate = true }, Modifier.padding(top = 8.dp)) { Text("Know the calories? Type them in") }
        }
    }
    if (showGroups) ModalBottomSheet({ showGroups = false }, containerColor = c.card) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("BROWSE FOODS", style = PosterType.section, modifier = Modifier.padding(bottom = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Shelves.all.filter { !it.restaurants }.forEach { sh -> AssistChip({ showGroups = false; shelf = sh.title; chain = null }, { Text(sh.title) }) }
            }
        }
    }
    if (showCamera) BarcodeCamera(onClose = ::closedCamera, onNoCamera = { showCamera = false; googleScan() }) { code -> showCamera = false; lookupScanned(code) }
    if (showBarcode) {
        BarcodeDialog(lookupBarcode, onDismiss = { showBarcode = false }, onOffline = { code -> showBarcode = false; unknownCode = code; scanMsg = OFFLINE }, onMissing = { code ->
            // Same next step as a scan that found nothing: add it from the label, barcode kept.
            showBarcode = false; unknownCode = code; scanMsg = notFound(code)
        }) { found ->
            showBarcode = false
            pickedFrom = null; picked = found
        }
    }
    changing?.let { d ->
        ChangeItSheet(d, searchIngredients, onDismiss = { changing = null }) { done -> changing = null; keeping = done }
    }
    keeping?.let { d ->
        KeepVersionSheet(
            d, onDismiss = { keeping = null },
            onKeep = { food -> keeping = null; picked = null; val since = System.currentTimeMillis(); onSaveMix(food, 1f); landed(since) },
            onOnce = { food -> keeping = null; picked = null; val since = System.currentTimeMillis(); onAddOnce(food, 1f); landed(since) },
        )
    }
    have?.let { (food, req) ->
        val (restaurant, item, details) = req
        ModalBottomSheet(onDismissRequest = { have = null }, containerColor = c.card) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("YOU ALREADY HAVE THIS", style = PosterType.section)
                Text(
                    "You asked for \u201c${item.trim()}\u201d. " +
                        if (food.source == FoodItem.Source.CUSTOM) "You made one yourself:" else "You've logged this before:",
                    style = MaterialTheme.typography.bodyMedium, color = c.muted,
                )
                FoodRow(food, "h" + food.key, { have = null; pickedFrom = null; picked = food }, null)
                Button({ have = null; pickedFrom = null; picked = food }, Modifier.fillMaxWidth()) { Text("Log mine") }
                TextButton({ have = null; onRequest(restaurant, item, details) }, Modifier.fillMaxWidth()) { Text("Send the request anyway") }
            }
        }
    }
    homeMeal?.let { d ->
        HomeMealScreen(
            query.trim(), d, meal, searchIngredients, onDismiss = { homeMeal = null; readyMeal = null },
            onSave = { food -> homeMeal = null; val since = System.currentTimeMillis(); onSaveMix(food, 1f); landed(since) },
            onLabel = { homeMeal = null; scan() },
            onRequest = { homeMeal = null; showRequest = true },
            ready = readyMeal,
            // Dishes first, then ingredients; restaurant items have no weight to change.
            searchDishes = { q ->
                (searchLocal(q).filter { !it.perItem && it.servingG > 0f && (it.brand.isBlank() || it.origin == com.mrboora.plate.data.Sources.PACK) } + searchIngredients(q)).distinctBy { it.name }
            },
        )
    }
    if (eatOut) EatOutSheet(packs.foods, meal, onDismiss = { eatOut = false }, onAskUs = { item, where -> onRequest("", item, "Ate out in India: $where") }) { food ->
        eatOut = false
        val since = System.currentTimeMillis()
        if (flow != null) flow.add(food, 1f, meal) else onAdd(food, 1f)
        landed(since)
    }
    if (showRequest) {
        RequestDialog(query, unknownCode?.let { "Barcode $it" }.orEmpty(), onDismiss = { showRequest = false; unknownCode = null }, onBuildShake = { showRequest = false; showShake = true }) { restaurant, item, details ->
            showRequest = false; unknownCode = null
            scope.launch {
                // Asking for something you already made? Show yours first; you can still send it.
                val yours = alreadyHave(restaurant, item)
                if (yours != null) have = yours to Triple(restaurant, item, details)
                else onRequest(restaurant, item, details)
            }
        }
    }
    // A beer from the list opens the can sheet over the list (Sheet board) instead of the food page.
    picked?.takeIf(::isBeerSheet)?.let { beer ->
        BeerSheet(beer, onDismiss = { picked = null }) { ml ->
            val since = System.currentTimeMillis()
            onAdd(beer, ml)
            picked = null
            landed(since)
        }
    }
    // A pack's food opens over the list too (board Food packs).
    picked?.takeIf { !com.mrboora.plate.data.MilkKinds.isMilk(it) }?.let { f -> com.mrboora.plate.data.Packs.find(f.key) }?.let { f ->
        PackFoodSheet(f, com.mrboora.plate.data.Packs.addOnFor(f), meal, pickedAmount, onDismiss = { picked = null; pickedAmount = null }) { logged, amount ->
            val since = System.currentTimeMillis()
            if (logged.key == f.food.key) onAdd(f.food, amount) else onAddWith(f.food, logged, amount)
            picked = null; pickedAmount = null
            landed(since)
        }
    }
    val labelSave = LocalLabelSave.current
    val code = unknownCode
    if (showCreate && code != null && labelSave != null) {
        // Closing it goes back to the card, so a barcode isn't lost by a stray tap.
        LabelScanSheet(meal, labelTyped, onDismiss = { showCreate = false }) { food, amount ->
            showCreate = false; scanMsg = null; unknownCode = null
            val since = System.currentTimeMillis()
            labelSave(food, code)
            onAdd(food, amount)
            landed(since)
        }
    } else if (showCreate) {
        CreateFoodDialog(initialName = query, onDismiss = { showCreate = false }) { food ->
            showCreate = false
            onCreate(food)
            pickedFrom = null; picked = food
        }
    }
}

/** One of your foods on the Add food home: full name, your usual amount, calories, and + for exactly that. */
@Composable
private fun YoursRow(row: com.mrboora.plate.data.Yours.Row, rowKey: String, onClick: () -> Unit, onPlus: () -> Unit) {
    val c = Plate.colors
    val food = row.food
    val added = LocalAddedRows.current?.takeIf { food.key in it.since }
    Row(
        Modifier.travels("food-$rowKey").background(c.card).fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(com.mrboora.plate.data.MilkKinds.shortName(food), style = MaterialTheme.typography.titleMedium)
            Text(added?.let { "Added to ${it.meal.low}" } ?: row.sub, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        Text("${if (food.isEstimate) "≈" else ""}${food.kcalFor(Portions.weight(food, row.amount)).roundToInt()}", style = MaterialTheme.typography.titleMedium.merge(tab))
        PlusOrDone(food.name, added != null, onPlus)
    }
}

/** + that turns into a green ✓ once it's in the diary; tapping the ✓ takes it back. */
@Composable
internal fun PlusOrDone(name: String, done: Boolean, onClick: () -> Unit) {
    val c = Plate.colors
    // The button fades to green while the + turns away and the ✓ grows in. No bounce.
    val plain = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors()
    val fill by androidx.compose.animation.animateColorAsState(if (done) c.good else plain.containerColor, tween(220), label = "fill")
    val ink by androidx.compose.animation.animateColorAsState(if (done) c.card else c.accent, tween(220), label = "ink")
    val turn by androidx.compose.animation.core.animateFloatAsState(if (done) 1f else 0f, tween(320), label = "tick")
    FilledTonalIconButton(
        onClick, Modifier.size(48.dp),
        colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(containerColor = fill, contentColor = ink),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, if (done) null else "Add $name", Modifier.graphicsLayer {
                alpha = (1f - turn * 2f).coerceAtLeast(0f); rotationZ = 90f * turn
            })
            Icon(Icons.Rounded.Check, if (done) "Added. Take back $name" else null, Modifier.graphicsLayer {
                val t = (turn * 2f - 1f).coerceAtLeast(0f)
                alpha = t; scaleX = 0.5f + 0.5f * t; scaleY = 0.5f + 0.5f * t; rotationZ = -45f * (1f - t)
            })
        }
    }
}

/** "Restaurants · McDonald's, Tim Hortons…": a plain tile, or one led by its painted picture (board AddTiles). */
@Composable
private fun WayTile(title: String, sub: String, modifier: Modifier, picture: Int? = null, onClick: () -> Unit) {
    val c = Plate.colors
    val align = if (picture == null) null else androidx.compose.ui.text.style.TextAlign.Center
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(c.card).border(1.dp, c.line, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = if (picture == null) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        if (picture != null) Painted(picture, 56.dp, Modifier.padding(bottom = 6.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, textAlign = align)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = c.muted, textAlign = align)
    }
}

/** One of Plate's painted pictures. They are one set: always drawn whole, at the same size as their neighbours. */
@Composable
private fun Painted(picture: Int, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) =
    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(picture), null, modifier.size(size))

/** A builder: its painted picture and name ("Homemade", "Chai"); tapping opens it with its usual recipe. */
@Composable
private fun BuilderTile(picture: Int, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(76.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)).clip(RoundedCornerShape(18.dp)).clickable(onClickLabel = "Make $label", onClick = onClick).padding(vertical = 4.dp),
    ) {
        Painted(picture, 68.dp)
        Spacer(Modifier.height(6.dp))
        com.mrboora.plate.ui.components.WholeWordsText(label, style = MaterialTheme.typography.labelMedium.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center))
    }
}

/** The scopes a row needs to travel into the food page (null in previews and tests without them). */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
private class SharedScopes(val layout: androidx.compose.animation.SharedTransitionScope, val visibility: androidx.compose.animation.AnimatedVisibilityScope)
private val LocalShared = androidx.compose.runtime.compositionLocalOf<SharedScopes?> { null }

/**
 * This element is the same thing on both screens: its box moves and resizes between them in
 * 300 ms. What's inside swaps at once: no fade (a fade only hides the join).
 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.travels(key: String): Modifier {
    val s = LocalShared.current ?: return this
    return with(s.layout) {
        this@travels.sharedBounds(
            rememberSharedContentState(key), s.visibility,
            enter = androidx.compose.animation.EnterTransition.None, exit = androidx.compose.animation.ExitTransition.None,
            boundsTransform = { _, _ -> androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing) },
            resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.RemeasureToBounds,
            // Round corners on the way too, as on both screens.
            clipInOverlayDuringTransition = s.layout.OverlayClip(RoundedCornerShape(24.dp)),
        )
    }
}

/** A food's page: the tapped row, grown to fill the screen, with the amount and Add. Back shrinks it back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FoodPage(food: FoodItem, fromRow: String?, onBack: () -> Unit, onChange: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val c = Plate.colors
    val tabs = LocalAddTabs.current
    androidx.compose.runtime.DisposableEffect(Unit) { tabs?.invoke(true); onDispose { tabs?.invoke(false) } }
    androidx.activity.compose.BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(c.ground).statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text("ADD FOOD", style = PosterType.section, modifier = Modifier.weight(1f))
            // Any food can be changed: no mayo, lettuce wrap, extra cheese, add fries.
            if (onChange != null) TextButton(onChange) { Text("Change what's in it") }
        }
        Column(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth()
                .let { if (fromRow != null) it.travels("food-$fromRow") else it }
                .clip(RoundedCornerShape(24.dp)).background(c.card)
                .verticalScroll(androidx.compose.foundation.rememberScrollState()),
        ) {
            content()
            // Drinks have a "Where from?" line in the amount sheet instead (2.16.0 design).
            if (!(Portions.isDrink(food) && !food.perItem && Portions.picks(food) == null)) WhereFrom(food, Modifier.padding(16.dp))
        }
    }
}

/** "Made by you" in search: square cards, two at a time with the next one peeking (board SearchCards). */
@Composable
private fun MealCards(foods: List<FoodItem>, onOpen: (FoodItem) -> Unit, onQuickAdd: (FoodItem) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = (maxWidth - 26.dp) / 2
        // Bigger text gets a taller card, so nothing is cut off.
        val tall = wide * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(foods.size, key = { foods[it].key }) { i -> MealCard(foods[i], Modifier.width(wide), tall, { onOpen(foods[i]) }) { onQuickAdd(foods[i]) } }
        }
    }
}

@Composable
private fun MealCard(food: FoodItem, modifier: Modifier, tall: androidx.compose.ui.unit.Dp, onClick: () -> Unit, onQuickAdd: () -> Unit) {
    val c = Plate.colors
    val added = LocalAddedRows.current?.takeIf { food.key in it.since }
    val (usualLabel, usualAmount) = remember(food) { Portions.usual(food) }
    val grams = Portions.weight(food, usualAmount)
    val goals = LocalDayGoals.current
    // The two macros that take the biggest share of the day's goal.
    val top = listOf(
        MacroBar("Protein", food.proteinFor(grams), goals?.proteinG ?: 100, c.protein),
        MacroBar("Carbs", food.carbsFor(grams), goals?.carbsG ?: 250, c.carbs),
        MacroBar("Fat", food.fatFor(grams), goals?.fatG ?: 60, c.fat),
    ).sortedByDescending { it.share }.take(2).filter { it.grams >= 0.5f }
    PlateCard(modifier.travels("food-m" + food.key).clickable(onClick = onClick), padding = 12.dp) {
        Column(Modifier.fillMaxWidth().heightIn(min = tall - 24.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(food.name, style = MaterialTheme.typography.titleSmall, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 4.dp)) {
                    Text("${if (food.isEstimate) "≈" else ""}${food.kcalFor(grams).roundToInt()}", style = PosterType.number.copy(fontSize = 28.sp, lineHeight = 30.sp), modifier = Modifier.alignByBaseline())
                    Text(" kcal", style = MaterialTheme.typography.bodySmall, modifier = Modifier.alignByBaseline())
                }
                Text(added?.let { "Added to ${it.meal.low}" } ?: usualLabel, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f).padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    top.forEach { m ->
                        Column {
                            Text("${m.name} ${m.grams.roundToInt()} g", style = MaterialTheme.typography.labelSmall, color = c.muted, maxLines = 1)
                            Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.line)) {
                                Box(Modifier.fillMaxWidth(m.share.coerceIn(0f, 1f)).height(4.dp).background(m.color))
                            }
                        }
                    }
                }
                PlusOrDone(food.name, added != null, onQuickAdd)
            }
        }
    }
}

private class MacroBar(val name: String, val grams: Float, goal: Int, val color: androidx.compose.ui.graphics.Color) {
    val share = grams / goal.coerceAtLeast(1)
}

@Composable
private fun FoodRow(food: FoodItem, rowKey: String, onClick: () -> Unit, onForget: ((FoodItem) -> Unit)?, onQuickAdd: ((FoodItem) -> Unit)? = null) {
    val c = Plate.colors
    val added = LocalAddedRows.current?.takeIf { onQuickAdd != null && food.key in it.since }
    PlateCard(Modifier.travels("food-$rowKey").clickable(onClick = onClick), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val approx = if (food.isEstimate) "≈" else ""
                // Menu board: the name, dots, and the calories for the amount people usually have
                // (a tablespoon of peanut butter, 5 cubes of paneer), not per 100 g.
                val (usualLabel, usualAmount) = remember(food) { Portions.usual(food) }
                if (food.key in LocalRecentKeys.current && com.mrboora.plate.data.BeerList.abvOf(food) != null) {
                    Box(Modifier.padding(bottom = 4.dp).size(10.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.accent))
                }
                MenuLine(
                    food.name, "$approx${food.kcalFor(Portions.weight(food, usualAmount)).roundToInt()}", unit = "KCAL",
                    numberStyle = PosterType.number.copy(fontSize = 24.sp, lineHeight = 24.sp), maxLines = 2,
                )
                val pack = food.origin == com.mrboora.plate.data.Sources.PACK
                val parts = buildList {
                    // Beer brands: the strength, and a dot for the one you had last time (BrandSearch board).
                    com.mrboora.plate.data.BeerList.abvOf(food)?.let { add(com.mrboora.plate.data.BeerList.abvText(it)) }
                    if (food.key in LocalRecentKeys.current && com.mrboora.plate.data.BeerList.abvOf(food) != null) add("you had it last time")
                    add(usualLabel)
                    if (!pack && food.brand.isNotBlank() && !com.mrboora.plate.data.Sources.platesOwn(food)) add(food.brand)
                    // The ≈ and the mark already say it's an estimate.
                    if (food.isEstimate && com.mrboora.plate.data.Sources.mark(food) == null) add("estimate")
                }
                // A pack's food: its name in Hindi, then the serving ("सरसों का साग, 1 bowl").
                val local = if (pack) com.mrboora.plate.data.Packs.find(food.key)?.hindi?.takeIf { it.isNotBlank() }?.let { "$it, $usualLabel" } else null
                // The food's own words lead; who added its numbers is a small grey mark at the end (board WhoAdded).
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(added?.let { "Added to ${it.meal.low}" } ?: local ?: parts.joinToString(" · "), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall.merge(tab), color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    com.mrboora.plate.data.Sources.mark(food)?.let { WhoAdded(food, it) }
                }
                // A tag only when something is different from normal.
                val version = com.mrboora.plate.data.Country.versionLabel(food, LocalCountry.current, LocalExtraCountry.current)
                val off = com.mrboora.plate.data.Sources.looksOff(food)
                if (version != null || off) {
                    Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (off) SourceTag("Numbers look off", SourceColors.offInk, SourceColors.offBg)
                        if (version != null) SourceTag(version, SourceColors.versionInk, SourceColors.versionBg)
                    }
                }
            }
            if (onForget != null && (food.source == FoodItem.Source.SAVED || food.source == FoodItem.Source.CUSTOM)) {
                IconButton({ onForget(food) }) { Icon(Icons.Rounded.Close, "Forget ${food.name}", tint = c.muted) }
            }
            if (onQuickAdd != null) {
                PlusOrDone(food.name, added != null) { onQuickAdd(food) }
            }
        }
    }
}

/** A logged food being changed: "Breakfast · 8:10 AM", its meal, and Move / Remove. */
class LoggedEdit(val subtitle: String, val meal: Meal, val onMove: (Meal) -> Unit, val onRemove: () -> Unit, val onAnother: (() -> Unit)? = null)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AmountSheet(
    food: FoodItem,
    initial: Float? = null,
    onDismiss: () -> Unit,
    foodTypes: suspend (FoodItem) -> List<Pair<String, FoodItem>>? = { null },
    /** Screenshots: draw the sheet's content in place, without the sheet window. */
    inline: Boolean = false,
    /** Changing a food already logged: its meal and time, Move and Remove (board "Change a food you logged"). */
    editing: LoggedEdit? = null,
    /** A saved homemade dish: the last amount and what fits the day, for "How much did you have?". */
    homemade: (suspend (FoodItem) -> com.mrboora.plate.data.HomemadeHelp)? = LocalHomemade.current,
    onConfirm: (FoodItem, Float) -> Unit,
) {
    val c = Plate.colors
    // Counted and spoon foods get Size · How many; some foods also a kind (an egg: whole or white).
    var types by remember(food) { mutableStateOf<List<Pair<String, FoodItem>>?>(null) }
    val milkKinds = LocalMilkKinds.current
    val milkMode = remember(food) { com.mrboora.plate.data.MilkKinds.isMilk(food) }
    LaunchedEffect(food) { types = if (milkMode) milkKinds?.invoke(food) else foodTypes(food) }
    var typeIdx by remember(food) { mutableStateOf(0) }
    val chosen = types?.getOrNull(typeIdx)?.second ?: food
    val picks = remember(chosen) { Portions.picks(chosen) }
    var text by remember(food) {
        mutableStateOf(initial?.clean() ?: when {
            food.perItem -> "1"
            // Opens on the size the list row shows and + adds (2.16.12 test: a large egg opened as regular).
            else -> (Portions.picks(food)?.let { ps -> Portions.usual(food).second.let { u -> ps.firstOrNull { kotlin.math.abs(it.each - u) < 0.5f }?.each ?: ps[1].each } }
                ?: Portions.servingAmount(food)).clean()
        })
    }
    var exact by remember(food) { mutableStateOf(false) }
    val g = text.toNumber()?.takeIf { it > 0f && it <= (if (food.perItem) 50f else 5000f) }
    var sizeIdx by remember(food) { mutableStateOf(1) }
    var count by remember(food) { mutableStateOf(1) }
    LaunchedEffect(food) { Portions.picks(food)?.let { ps -> Portions.nearest(ps, g ?: ps[1].each).let { (i, n) -> sizeIdx = i; count = n } } }
    fun pick(ps: List<Portions.Pick>, i: Int, n: Int) { sizeIdx = i; count = n.coerceIn(1, Portions.MAX_COUNT); text = (ps[i].each * count).clean() }
    // Drinks: "What did you drink from?" with one size and How many? (2.16.0 design).
    val context = androidx.compose.ui.platform.LocalContext.current
    val drinkMode = Portions.isDrink(chosen) && !food.perItem && picks == null
    // A saved homemade dish: "How much did you have?" in grams (Design 1.2, Dec 11), not 0.5×–3× chips.
    val homemadeMode = homemade != null && com.mrboora.plate.data.HomemadeAmount.isHomemade(food)
    val help by androidx.compose.runtime.produceState<com.mrboora.plate.data.HomemadeHelp?>(null, food) { value = if (homemadeMode) homemade!!(food) else null }
    val homeBowls = remember(food) { if (homemadeMode) com.mrboora.plate.data.WaterContainers.bowls(com.mrboora.plate.data.WaterContainers.load(context)) else emptyList() }
    var homeChoice by remember(food) { mutableStateOf("") }
    var homeGrams by remember(food) { mutableStateOf<Float?>(initial?.let { it * food.servingG }) }
    // Same as last time is picked when there is one (a logged dish being changed keeps its own amount).
    LaunchedEffect(help) {
        val h = help ?: return@LaunchedEffect
        if (homeChoice.isEmpty() && initial == null && h.lastGrams != null) { homeChoice = "last"; homeGrams = h.lastGrams; text = (h.lastGrams / food.servingG).clean() }
    }
    // "+ My bowl": name your katori once, then it's a chip on every bowl food.
    var addingBowl by remember { mutableStateOf(false) }
    var bowlsSaved by remember { mutableStateOf(0) }
    // Milk, and dal, sabji, rice: four choices and a counter (boards MilkFix, DalFix).
    val bowlMode = !drinkMode && !homemadeMode && picks == null && !food.perItem && Portions.bowl(food) != null
    val tileMode = bowlMode || (milkMode && drinkMode)
    val unit = if (drinkMode) "ml" else "g"
    val lastAmount = LocalLastAmount.current
    val last by androidx.compose.runtime.produceState<Float?>(null, food) { value = if (bowlMode && editing == null) lastAmount?.invoke(food) else null }
    val containers = remember(bowlsSaved) { com.mrboora.plate.data.WaterContainers.load(context) }
    val tiles = remember(food, last, containers) {
        if (!tileMode) emptyList() else if (drinkMode) com.mrboora.plate.data.AmountTiles.milk(containers) else com.mrboora.plate.data.AmountTiles.bowl(food, last, containers)
    }
    val others = remember(food, tiles) { if (bowlMode) com.mrboora.plate.data.AmountTiles.others(food, tiles, containers) else Triple(emptyList(), emptyList(), emptyList()) }
    val allTiles = tiles + others.first + others.second + others.third
    var tilePick by remember(food) { mutableStateOf(com.mrboora.plate.ui.components.TilePick("")) }
    var tileTouched by remember(food) { mutableStateOf(false) }
    val tile = allTiles.firstOrNull { it.key == tilePick.key } ?: tiles.firstOrNull()
    fun tilePicked(p: com.mrboora.plate.ui.components.TilePick, touched: Boolean = true) {
        tilePick = p
        tileTouched = tileTouched || touched
        text = (allTiles.firstOrNull { it.key == p.key }?.each?.let { it * p.times })?.clean() ?: p.exact
    }
    fun onTile(t: com.mrboora.plate.data.AmountTiles.Tile) = tilePicked(
        // "Exact amount" starts from what was picked.
        com.mrboora.plate.ui.components.TilePick(t.key, 1, if (t.each == null) tilePick.exact.takeIf { tilePick.key == t.key } ?: (g ?: 250f).roundToInt().toString() else ""),
    )
    if (addingBowl) MyBowlDialog(onDismiss = { addingBowl = false }) { name, ml ->
        val saved = com.mrboora.plate.data.WaterContainers.addBowl(context, name, ml)
        bowlsSaved++
        addingBowl = false
        // Picked straight away: the effect below lights the choice with this weight.
        Portions.myBowls(food, saved).firstOrNull { it.name == name }?.let {
            tilePick = com.mrboora.plate.ui.components.TilePick("new"); tileTouched = true
            text = it.grams.clean()
        }
    }
    LaunchedEffect(tiles) {
        if (tiles.isEmpty()) return@LaunchedEffect
        if (tileTouched) {
            // The choices changed under a pick (a new bowl): keep the amount, light what makes it.
            if (allTiles.none { it.key == tilePick.key }) {
                val at = g?.let { com.mrboora.plate.data.AmountTiles.match(allTiles, it) }
                tilePicked(at?.let { com.mrboora.plate.ui.components.TilePick(it.first, it.second) } ?: com.mrboora.plate.ui.components.TilePick(com.mrboora.plate.data.AmountTiles.EXACT, 1, text))
            }
            return@LaunchedEffect
        }
        val at = initial?.let { com.mrboora.plate.data.AmountTiles.match(tiles, it) }
        tilePicked(
            when {
                at != null -> com.mrboora.plate.ui.components.TilePick(at.first, at.second)
                initial != null -> com.mrboora.plate.ui.components.TilePick(com.mrboora.plate.data.AmountTiles.EXACT, 1, initial.clean())
                drinkMode -> com.mrboora.plate.ui.components.TilePick("cup")
                else -> com.mrboora.plate.ui.components.TilePick(tiles.first().key)
            },
            touched = false,
        )
    }
    val tileSaid = tile?.let { com.mrboora.plate.data.AmountTiles.say(it, tilePick.times, g, unit) }
    val drinks = remember(chosen) { if (drinkMode && !tileMode) Portions.drinkSizes(chosen, com.mrboora.plate.data.WaterContainers.load(context)) else emptyList() }
    // Where it starts: editing finds the size and count that make the amount; new drinks start at
    // their own can or bottle, else 1 cup.
    val start = remember(drinks) {
        when {
            drinks.isEmpty() -> null
            initial != null -> drinks.indices.firstNotNullOfOrNull { i -> (1..Portions.MAX_COUNT).firstOrNull { n -> drinks[i].ml * n == initial }?.let { i to it } }
            drinks[0].name == "½ cup" -> drinks.indexOfFirst { it.name == "1 cup" }.coerceAtLeast(0) to 1
            else -> 0 to 1
        }
    }
    var drinkIdx by remember(drinks) { mutableStateOf(start?.first ?: 0) }
    var drinkCount by remember(drinks) { mutableStateOf(start?.second ?: 1) }
    fun pour(i: Int, n: Int) { drinkIdx = i; drinkCount = n.coerceIn(1, Portions.MAX_COUNT); text = (drinks[i].ml * drinkCount).clean() }
    LaunchedEffect(drinks) {
        if (drinks.isEmpty()) return@LaunchedEffect
        if (start == null) exact = true else pour(start.first, start.second)
    }
    // Foods you weigh or scoop: one box and one row of choices at a time (board AmountCompact).
    val measured = picks == null && !drinkMode && !homemadeMode && !tileMode && !food.perItem
    var whereFrom by remember(food) { mutableStateOf(false) }
    val sheet: @Composable (@Composable () -> Unit) -> Unit = { body ->
        if (inline) Column(Modifier.background(c.card).padding(top = 16.dp)) { body() }
        else ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card) { body() }
    }
    sheet {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().imePadding().padding(bottom = 16.dp)) {
            Text(if (milkMode && tileMode && types != null) "Milk" else chosen.name, style = MaterialTheme.typography.headlineSmall)
            if (tileMode && milkMode && types != null) {
                com.mrboora.plate.ui.components.MilkKindPicker(
                    types!!, typeIdx, if (chosen.source == FoodItem.Source.CUSTOM) "the label" else com.mrboora.plate.data.Sources.measuredBy(chosen),
                    onKind = { typeIdx = it }, modifier = Modifier.padding(top = 8.dp),
                )
            } else if (food.brand.isNotBlank() && !com.mrboora.plate.data.Sources.platesOwn(food)) Text(food.brand, style = MaterialTheme.typography.bodyMedium, color = c.muted)
            if (editing != null) Text(editing.subtitle, style = MaterialTheme.typography.bodyMedium, color = c.muted)
            Spacer(Modifier.height(16.dp))
            if (tileMode && tile != null) {
                com.mrboora.plate.ui.components.AmountTilePicker(
                    if (drinkMode) "What did you drink from?" else "How much?", tiles, tile, tilePick, unit,
                    hint = if (bowlMode) "tap + for a second helping" else com.mrboora.plate.data.AmountTiles.unitWord(tile),
                    onPick = { tilePicked(it) }, onTile = ::onTile,
                )
                if (bowlMode) com.mrboora.plate.ui.components.OtherMeasures(
                    others.first, others.second, others.third, tilePick.key, ::onTile,
                    addBowl = if (com.mrboora.plate.data.WaterContainers.bowls(containers).size < com.mrboora.plate.data.WaterContainers.MAX) "+ My bowl" else null,
                    onAddBowl = { addingBowl = true }, modifier = Modifier.padding(top = 14.dp),
                )
            } else if (drinkMode && !exact) {
                com.mrboora.plate.ui.components.DrinkSizePicker(drinks, drinkIdx, drinkCount, onChange = { i, n -> pour(i, n) })
                TextButton({ exact = true }, contentPadding = PaddingValues(0.dp)) { Text("Enter exact ml") }
            } else if (picks != null && !exact && !homemadeMode) {
                val fits = g == null || kotlin.math.abs(picks[sizeIdx].each * count - g) < 1f
                SizeCountPicker(
                    picks, sizeIdx, count, onChange = { i, n -> pick(picks, i, n) },
                    types = types?.map { it.first }, type = typeIdx, things = Portions.things(chosen), fits = fits,
                    onType = { t -> typeIdx = t; Portions.picks(types!![t].second)?.let { pick(it, sizeIdx, count) } },
                )
                // What's counted: "egg", "roti", or the food itself when its serving is just "1 medium" (banana).
                val noun = (Portions.noun(chosen) ?: chosen.name.substringBefore(',').substringBefore('(').trim().lowercase().takeIf { !Portions.spoonFood(chosen) && it.isNotBlank() })?.let { n -> if (typeIdx > 0) "$n ${types!![typeIdx].first.lowercase()}" else n }
                Text(
                    if (!fits) "${(g ?: 0f).clean()} g"
                    else if (noun != null) "$count ${picks[sizeIdx].label.lowercase()} $noun${if (count > 1) "s" else ""} = ${(g ?: 0f).clean()} g"
                    else "$count ${picks[sizeIdx].hint}${if (count > 1) "s" else ""} = ${(g ?: 0f).clean()} g",
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp),
                )
                TextButton({ exact = true }, contentPadding = PaddingValues(0.dp)) { Text(if (Portions.isDrink(chosen)) "Enter exact ml" else "Enter exact grams") }
            } else if (homemadeMode) {
                HomemadeRows(food, help, homeBowls, homeGrams, homeChoice) { choice, grams ->
                    homeChoice = choice; homeGrams = grams
                    text = grams?.let { (it / food.servingG).clean() } ?: ""
                }
            } else if (measured) {
                MeasuredAmount(chosen, text) { text = it }
            } else {
            // Typed grams can go back to Size · How many.
            // Snap to the size and count nearest the typed amount, so "3 large = 414 g" can't sit over 200 g.
            if (exact && drinkMode) TextButton({
                val ml = g ?: 250f
                val i = drinks.indices.minByOrNull { kotlin.math.abs(drinks[it].ml - ml) } ?: 0
                pour(i, (ml / drinks[i].ml).roundToInt().coerceAtLeast(1))
                exact = false
            }, contentPadding = PaddingValues(0.dp)) { Text("‹ Back to sizes") }
            if (exact && picks != null) TextButton({
                Portions.nearest(picks, g ?: (picks[sizeIdx].each * count)).let { (i, n) -> pick(picks, i, n) }
                exact = false
            }, contentPadding = PaddingValues(0.dp)) { Text("‹ Back to sizes") }
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text(if (food.perItem) "How many" else if (Portions.isDrink(food)) "Exact amount (ml)" else "Exact amount (g)") }, singleLine = true,
                isError = g == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            if (food.perItem) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.5f, 1f, 2f, 3f).forEach { v ->
                    FilterChip(g == v, { text = v.clean() }, label = { Text("${v.clean()} ×") })
                }
            }
            }
            Spacer(Modifier.height(16.dp))
            // Drinks: typed ml → the weight the per-100 g values are for (250 ml milk = 258 g).
            val gg = Portions.weight(chosen, g ?: 0f)
            val poured = drinks.getOrNull(drinkIdx)?.takeIf { drinkMode && !exact && !tileMode }
            if (drinkMode || tileMode) Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.ground).padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        (if (tileMode) tileSaid?.takeIf { tile?.each != null && !it.endsWith(" $unit") }?.let { "$it · " }.orEmpty()
                        else poured?.let { Portions.drinkAmount(it.name, drinkCount) + " · " }.orEmpty()) + "${(g ?: 0f).clean()} $unit",
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                    )
                    Text("${if (chosen.isEstimate) "≈" else ""}${chosen.kcalFor(gg).roundToInt()}", style = PosterType.section)
                    Text(" kcal", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                fun part(name: String, v: Float, key: Char) = if (key in chosen.unknown) "$name –" else "$name ${v.roundToInt()} g"
                Text(
                    listOf(part("Protein", chosen.proteinFor(gg), 'p'), part("Carbs", chosen.carbsFor(gg), 'c'), part("Fat", chosen.fatFor(gg), 'f')).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 4.dp),
                )
            } else if (!measured) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Num("kcal", chosen.kcalFor(gg), estimated = chosen.isEstimate)
                Num("Protein", chosen.proteinFor(gg), "g", 'p' in chosen.unknown, 'p' in chosen.estimated)
                Num("Carbs", chosen.carbsFor(gg), "g", 'c' in chosen.unknown, 'c' in chosen.estimated)
                Num("Fat", chosen.fatFor(gg), "g", 'f' in chosen.unknown, 'f' in chosen.estimated)
            }
            if (homemadeMode) {
                Text("≈ Worked out from your recipe.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
            } else if (food.isEstimate && food.source == FoodItem.Source.CUSTOM) {
                Text("≈ Worked out from your recipe.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
            } else if (food.isEstimate) {
                Text(
                    if (food.brand == com.mrboora.plate.data.RestaurantFoods.BOWL_DISHES) "≈ = estimated from the dish and a typical cup."
                    else "≈ = estimated from the dish and serving size; this restaurant doesn't publish nutrition info.",
                    style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp),
                )
            } else if (food.estimated.isNotEmpty()) {
                Text(
                    "≈ = not published by the restaurant; worked out from its calories, protein and fat.",
                    style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (food.quality == com.mrboora.plate.data.NutritionCheck.REJECTED || food.quality in 0..49) {
                Text(
                    "Check the label: this listing's calories don't match its protein, carbs and fat, so one of them was probably typed in wrong.",
                    style = MaterialTheme.typography.bodySmall, color = c.carbs, modifier = Modifier.padding(top = 8.dp),
                )
            }
            MicroLine(chosen, gg)
            if (food.unknown.isNotEmpty()) {
                Text(
                    "– = not published${if (food.source == FoodItem.Source.ONLINE) "" else " by the restaurant"}; counted as 0 in your totals.",
                    style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp),
                )
            }
            val mealPick = LocalMealPick.current?.takeIf { editing == null }
            if (mealPick != null) MealRow(mealPick, Modifier.padding(top = 16.dp))
            Spacer(Modifier.height(if (mealPick != null) 14.dp else 20.dp))
            Button({ g?.let { onConfirm(chosen, it) } }, enabled = g != null, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(
                    if (editing != null) "Save changes"
                    else {
                        val said = when {
                            homemadeMode -> homeGrams?.let { "${it.roundToInt()} g" }
                            tileMode -> tileSaid.takeIf { g != null }?.replaceFirstChar { it.lowercase() }
                            else -> poured?.let { Portions.drinkAmount(it.name, drinkCount) }
                        }
                        val what = if (mealPick != null) " to ${mealPick.meal.low}" else if (said != null && !homemadeMode) " of ${Portions.drinkName(chosen)}" else ""
                        "Add" + (said?.let { " $it" } ?: "") + what
                    },
                )
            }
            // A dish you made can go to someone else (board ShareDish).
            if (homemadeMode && editing == null && food.source == FoodItem.Source.CUSTOM && com.mrboora.plate.data.Premium.on.value) {
                var sharing by remember { mutableStateOf(false) }
                androidx.compose.material3.OutlinedButton({ sharing = true }, Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 48.dp)) { Text("Share this dish") }
                if (sharing) ShareDishSheet(food) { sharing = false }
            }
            if (editing != null) {
                // The meal list opens here, under Save, instead of over it (board SmallFixes).
                var moving by remember { mutableStateOf(false) }
                if (!moving) {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val half = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                        // The same food again, same amount (Design 1.2 audit, Dec 15).
                        editing.onAnother?.let { another ->
                            androidx.compose.material3.OutlinedButton(another, half, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+ Add another", color = c.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                        }
                        androidx.compose.material3.OutlinedButton({ moving = true }, half, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Move to another meal", color = c.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                    }
                    TextButton(editing.onRemove, Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp)) {
                        Text("Remove from ${editing.meal.label.lowercase()}", color = c.over)
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Move to", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton({ moving = false }) { Text("Cancel") }
                    }
                    Meal.entries.filter { it != editing.meal }.forEach { m ->
                        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { moving = false; editing.onMove(m) }.padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
                            Text(m.label, style = MaterialTheme.typography.bodyLarge)
                        }
                        HorizontalDivider(color = c.line)
                    }
                }
            }
            // Drinks: one plain line in place of the long ml note and the source table; the table opens on tap.
            if (drinkMode) com.mrboora.plate.data.Sources.numbersLine(chosen)?.let { line ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                    Text(line, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.weight(1f, fill = false))
                    TextButton({ whereFrom = !whereFrom }) { Text(if (whereFrom) "Hide" else "Where from?") }
                }
                if (whereFrom) WhereFrom(chosen, Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** The vitamins and minerals this amount gives most of, as % of a day's worth ("Vitamin C 35%"). */
@Composable
private fun MicroLine(food: FoodItem, grams: Float) {
    if (food.micros.isEmpty()) return
    val factor = if (food.perItem) grams else grams / 100f
    val top = food.micros.mapNotNull { (k, v) ->
        val m = com.mrboora.plate.data.Micro.byKey(k) ?: return@mapNotNull null
        if (m.limit) null else m to (v * factor / m.dv * 100f)
    }.filter { it.second >= 5f }.sortedByDescending { it.second }.take(4)
    if (top.isEmpty()) return
    Text(
        top.joinToString(" · ") { (m, pct) -> "${m.label} ${pct.roundToInt()}%" } + " of a day's worth",
        style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted, modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun Num(label: String, v: Float, unit: String = "", unknown: Boolean = false, estimated: Boolean = false) {
    Column {
        Eyebrow(label)
        Text(if (unknown) "–" else "${if (estimated) "≈" else ""}${v.roundToInt()}$unit", style = MaterialTheme.typography.titleLarge.merge(tab))
    }
}

private fun notFound(code: String) = "$code. Copy the label once and it's saved for next time."

@Composable
private fun BarcodeDialog(lookup: suspend (String) -> Result<FoodItem?>, onDismiss: () -> Unit, onOffline: (String) -> Unit, onMissing: (String) -> Unit, onFound: (FoodItem) -> Unit) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Look up a barcode") },
        text = {
            Column {
                Text("Type the number under the barcode on the pack.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    code, { code = it.filter(Char::isDigit) }, label = { Text("Barcode number") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = code.length >= 6 && !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        lookup(code).fold(
                            onSuccess = { if (it != null) onFound(it) else onMissing(code) },
                            onFailure = { onOffline(code) },
                        )
                        busy = false
                    }
                },
            ) { Text(if (busy) "Looking…" else "Look up") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CreateFoodDialog(initialName: String, onDismiss: () -> Unit, onCreate: (FoodItem) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    var kcal by remember { mutableStateOf("") }
    var p by remember { mutableStateOf("") }
    var cb by remember { mutableStateOf("") }
    var f by remember { mutableStateOf("") }
    var serving by remember { mutableStateOf("100") }
    var brand by remember { mutableStateOf("") }
    var perItem by remember { mutableStateOf(true) }
    val kcalN = kcal.toNumber()
    val servingN = if (perItem) 1f else serving.toNumber()
    val maxKcal = if (perItem) 5000f else 900f
    val ok = name.isNotBlank() && kcalN != null && kcalN in 0f..maxKcal && servingN != null && servingN > 0f
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add your own food") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(perItem, { perItem = true }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Per item") }
                    SegmentedButton(!perItem, { perItem = false }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Per 100 g") }
                }
                Text(
                    if (perItem) "For restaurant food: copy the numbers for one item from the restaurant's menu, app or nutrition guide."
                    else "Values per 100 g, as printed on most packaged-food labels.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(name, { name = it }, label = { Text(if (perItem) "Item, e.g. Papa Burger" else "Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(brand, { brand = it }, label = { Text("Restaurant or brand (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Small(if (perItem) "kcal per item" else "kcal", kcal, { kcal = it }, Modifier.weight(1f))
                    if (!perItem) Small("Serving g", serving, { serving = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Small("Protein", p, { p = it }, Modifier.weight(1f))
                    Small("Carbs", cb, { cb = it }, Modifier.weight(1f))
                    Small("Fat", f, { f = it }, Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                onCreate(
                    FoodItem(
                        name.trim(), brand.trim(), kcalN!!, p.toNumber() ?: 0f, cb.toNumber() ?: 0f, f.toNumber() ?: 0f,
                        servingN!!, source = FoodItem.Source.CUSTOM, perItem = perItem,
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Small(label: String, v: String, on: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(v, on, label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = modifier)
}

@Composable
private fun RequestDialog(initial: String, initialDetails: String, onDismiss: () -> Unit, onBuildShake: () -> Unit, onSend: (String, String, String) -> Unit) {
    var restaurant by remember { mutableStateOf("") }
    var item by remember { mutableStateOf(initial) }
    var details by remember { mutableStateOf(initialDetails) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ask us to add it") },
        text = { RequestForm(restaurant, item, details, { restaurant = it }, { item = it }, { details = it }, onBuildShake) },
        confirmButton = {
            TextButton({ onSend(restaurant, item, details) }, enabled = com.mrboora.plate.data.Requests.problem(restaurant, item, details) == null) { Text("Write the email") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** The request's three boxes: restaurant, menu item, and anything specific. */
@Composable
internal fun RequestForm(
    restaurant: String, item: String, details: String,
    onRestaurant: (String) -> Unit, onItem: (String) -> Unit, onDetails: (String) -> Unit,
    onBuildShake: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The food comes first: plain foods (a banana skin, a fruit, a spice) matter to everyone.
        OutlinedTextField(item, onItem, label = { Text("Food") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(restaurant, onRestaurant, label = { Text("From (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            details, onDetails, label = { Text("Anything specific? (optional)") },
            placeholder = { Text("A size, a flavour, a brand, or how it's made") },
            minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth(),
        )
        Text("Then tap Send in your email.", style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
        // A homemade shake doesn't need a request: the builder makes it now.
        if (restaurant.isBlank() && com.mrboora.plate.data.Mix.isShake(item)) {
            Text("Homemade shake? You don't need to wait for it:", style = MaterialTheme.typography.bodyMedium)
            Button(onBuildShake) { Text("Build it now") }
        }
    }
}

/** − or + on the amount's counter, raised like the choices under it. */
@Composable
private fun StepButton(sign: String, onClick: () -> Unit) {
    val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        Modifier.size(48.dp, 51.dp).raised(false, androidx.compose.foundation.shape.CircleShape, touch)
            .clickable(touch, androidx.compose.foundation.LocalIndication.current, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics { contentDescription = if (sign == "+") "More" else "Less" },
        contentAlignment = Alignment.Center,
    ) { Text(sign, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge) }
}

/**
 * A food you weigh or scoop (board AmountCompact, approved Dec 23): a label box with the exact
 * amount on its counter, then Grams, Spoons and cups, or Your hand, one row at a time.
 */
@Composable
internal fun MeasuredAmount(food: FoodItem, text: String, onText: (String) -> Unit) {
    val c = Plate.colors
    val g = text.toNumber()?.takeIf { it > 0f && it <= 5000f }
    val serving = remember(food) { Portions.servingAmount(food) }
    val grams = remember(food) {
        buildList {
            val chip = Portions.servingChip(food).split(" · ")
            add(Triple(chip.first(), chip.getOrNull(1), serving))
            if (serving != 100f) add(Triple("× 2", null, serving * 2))
            listOf(50f, 100f, 200f).filter { it != serving }.forEach { add(Triple("${it.clean()} g", null, it)) }
        }
    }
    fun tiles(ps: List<Portions.Portion>) = ps.map { Triple(it.name, "${if (it.exact) "" else "≈"}${it.grams.clean()} ${it.unit}", it.grams) }
    val kitchen = remember(food) { tiles(Portions.kitchen(food)) }
    val hand = remember(food) { tiles(Portions.hand(food)) }
    val rows = listOf("Grams" to grams, "Spoons and cups" to kitchen, "Your hand" to hand).filter { it.second.isNotEmpty() }
    // Opens on the row that holds the amount it starts at.
    var tab by remember(food) { mutableStateOf(rows.indexOfFirst { r -> r.second.any { it.third == g } }.coerceAtLeast(0)) }
    val gg = Portions.weight(food, g ?: 0f)
    var typing by remember(food) { mutableStateOf(false) }
    fun step(by: Int) {
        val v = g ?: 0f
        val size = if (v + by < 10f) 1f else if (v + by < 50f) 5f else 10f
        onText((v + by * size).coerceIn(1f, 5000f).clean())
    }

    Column(Modifier.fillMaxWidth().border(1.dp, c.muted, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                Text("${if (food.isEstimate) "≈" else ""}${food.kcalFor(gg).roundToInt()}", style = PosterType.section)
                Text(" kcal", style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            StepButton("−") { step(-1) }
            androidx.compose.foundation.text.BasicTextField(
                text, onText, singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = if (g == null) c.over else c.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                // An edge, so it reads as something to type in (board AmountCompact).
                modifier = Modifier.padding(start = 6.dp).width((60 * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.3f)).dp).heightIn(min = 44.dp).border(2.dp, if (g == null && text.isNotBlank()) c.over else c.ink, RoundedCornerShape(12.dp))
                    .semantics { contentDescription = "Exact amount in grams" },
                decorationBox = { field -> Box(Modifier.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) { field() } },
            )
            Text(" g", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(end = 6.dp))
            StepButton("+") { step(1) }
        }
        androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 8.dp), thickness = 2.dp, color = c.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                Triple("Protein", food.proteinFor(gg), 'p' to c.protein),
                Triple("Carbs", food.carbsFor(gg), 'c' to c.carbs),
                Triple("Fat", food.fatFor(gg), 'f' to c.fat),
            ).forEach { (name, v, k) ->
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodySmall, color = c.muted)
                    Text(
                        if (k.first in food.unknown) "–" else (if (k.first in food.estimated) "≈" else "") + (if (v < 10f) v.clean() else "${v.roundToInt()}") + " g",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().height(3.dp).background(k.second))
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.ground).padding(4.dp)) {
        rows.forEachIndexed { i, r ->
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(if (tab == i) c.line else c.ground).clickable { tab = i; typing = false },
                contentAlignment = Alignment.Center,
            ) { Text(r.first, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
    }
    Spacer(Modifier.height(10.dp))
    val row = rows.getOrNull(tab)?.second.orEmpty()
    // One lit choice, even when two weigh the same.
    val lit = row.indexOfFirst { it.third == g }
    @Composable
    fun Tile(modifier: Modifier, name: String, sub: String?, on: Boolean, pencil: Boolean = false, onClick: () -> Unit) {
        val touch = remember(name) { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Column(
            modifier.fillMaxHeight().heightIn(min = 59.dp).raised(on, RoundedCornerShape(14.dp), touch)
                .clickable(touch, androidx.compose.foundation.LocalIndication.current, onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Large text needs the whole width for the words.
                if (pencil && androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.2f) Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp))
                Text(name, style = MaterialTheme.typography.labelLarge, color = c.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            if (sub != null) Text(sub, style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
    /** "Your grams", tapped: the same box takes the number, starting from what's there. */
    @Composable
    fun OwnBox(modifier: Modifier) {
        var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(text, androidx.compose.ui.text.TextRange(0, text.length))) }
        val focus = remember { androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        val style = MaterialTheme.typography.titleMedium.copy(color = c.ink)
        val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Row(
            modifier.fillMaxHeight().heightIn(min = 59.dp).raised(true, RoundedCornerShape(14.dp), touch, typing = true)
                .clickable(touch, null) { focus.requestFocus() }.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.text.BasicTextField(
                // − and + change it too.
                if (field.text == text) field else field.copy(text = text, selection = androidx.compose.ui.text.TextRange(text.length)),
                { v -> if (v.text.length <= 6 && v.text.all { it.isDigit() || it == '.' || it == ',' }) { field = v; if (v.text != text) onText(v.text) } },
                singleLine = true, textStyle = style, cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Min).widthIn(min = 12.dp).focusRequester(focus).semantics { contentDescription = "Your grams" },
            )
            Text(" g", style = style)
        }
    }
    val tiles: List<@Composable (Modifier) -> Unit> = row.mapIndexed<Triple<String, String?, Float>, @Composable (Modifier) -> Unit> { i, (name, sub, amount) ->
        { m -> Tile(m, name, sub, i == lit && !typing) { typing = false; onText(amount.clean()) } }
    } + (if (tab == 0) listOf<@Composable (Modifier) -> Unit>({ m ->
        if (typing) OwnBox(m) else Tile(m, "Your grams", null, on = false, pencil = true) { typing = true }
    }) else emptyList())
    val across = if (tiles.size > 5) 3 else tiles.size.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(across).forEach { line ->
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { it(Modifier.weight(1f)) }
                repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * "+ My bowl" (Dec 11): the same name-and-size step as a water bottle, for the katori or bowl dal
 * and sabji are eaten from. Saved with the drink containers, edited in the same list on Today.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MyBowlDialog(onDismiss: () -> Unit, onSave: (String, Int) -> Unit) {
    val u = com.mrboora.plate.ui.components.LocalUnits.current
    val context = androidx.compose.ui.platform.LocalContext.current
    // A name that is free: saving under a taken one replaces that bowl.
    var name by remember { mutableStateOf(com.mrboora.plate.data.WaterContainers.freeBowlName(com.mrboora.plate.data.WaterContainers.load(context))) }
    var size by remember { mutableStateOf("") }
    val ml = size.toNumber()?.let(u::mlFrom)?.takeIf { it in 20..3000 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your bowl") },
        text = {
            Column {
                Text("Name the bowl you eat dal and sabji from, and how much it holds.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.mrboora.plate.data.WaterContainers.bowlPresets.forEach { p ->
                        FilterChip(ml == p.ml, { size = u.volumeNumber(p.ml).replace(",", "") }, label = { Text("${p.name} · ${u.volume(p.ml)}") })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(name, { name = it.take(14) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        size, { size = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6) }, label = { Text(u.volume.label) },
                        singleLine = true, modifier = Modifier.width(90.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                Text(
                    "Not sure? Fill it with water and weigh it: 1 g of water is 1 ml.",
                    style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted, modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton({ onSave(name.trim(), ml!!) }, enabled = name.isNotBlank() && ml != null) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}


/**
 * "How much did you have?" for a homemade dish: I weighed it, Same as last time, your bowl, and
 * Fits your day. No red and no "over" here: a dish you made is logged, not judged.
 */
@Composable
private fun HomemadeRows(
    food: FoodItem,
    help: com.mrboora.plate.data.HomemadeHelp?,
    bowls: List<com.mrboora.plate.data.WaterContainers.Container>,
    grams: Float?,
    choice: String,
    onPick: (String, Float?) -> Unit,
) {
    val c = Plate.colors
    Text("How much did you have?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
    @Composable
    fun row(key: String, title: String, sub: String, g: Float?, on: Boolean = false, extra: (@Composable () -> Unit)? = null) {
        val picked = choice == key
        val bg = if (on) c.dayOn else if (picked) c.ground else androidx.compose.ui.graphics.Color.Transparent
        val ink = if (on) c.onDay else c.ink
        Column(
            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(bg)
                .border(if (picked) 2.dp else 1.dp, if (picked) (if (on) c.onDay else c.ink) else c.muted.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                .clickable { onPick(key, g ?: grams) }.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = ink)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = if (on) c.onDay else c.muted)
            extra?.invoke()
        }
    }
    var typed by remember(food) { mutableStateOf(if (choice == "weighed") grams?.roundToInt()?.toString().orEmpty() else "") }
    row("weighed", "I weighed it", "Type the grams", null) {
        if (choice == "weighed") OutlinedTextField(
            typed, { v -> typed = v.filter { it.isDigit() }.take(4); onPick("weighed", typed.toFloatOrNull()?.takeIf { it > 0f }) },
            label = { Text("Grams") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
    help?.lastGrams?.let { g -> row("last", "Same as last time", "${g.roundToInt()} g · ${help.lastWhen}", g) }
    val d = Portions.density(food).first
    bowls.forEach { b ->
        val g = (b.ml * d / 5f).roundToInt() * 5f
        row("bowl:${b.name}", b.name, "${g.roundToInt()} g · your size", g)
    }
    help?.fitsGrams?.let { g -> row("fits", "✓ Fits your day", "${g.roundToInt()} g · leaves room for the rest of today", g, on = true) }
}
