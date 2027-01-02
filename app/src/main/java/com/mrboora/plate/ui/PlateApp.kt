package com.mrboora.plate.ui

import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mrboora.plate.PlateViewModel
import com.mrboora.plate.ProfileState
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.ui.screens.AddFoodScreen
import com.mrboora.plate.ui.screens.OnboardingScreen
import com.mrboora.plate.ui.screens.ProfileForm
import com.mrboora.plate.ui.screens.ProfileScreen
import com.mrboora.plate.ui.screens.ProgressScreen
import com.mrboora.plate.ui.screens.TodayScreen
import com.mrboora.plate.ui.screens.dayLabel
import com.mrboora.plate.ui.theme.Plate
import kotlinx.coroutines.launch

/** The four tabs, in the order they lie side by side. */
private const val TODAY = 0
private const val ADD = 1
private const val PROGRESS = 2
private const val PROFILE = 3
private const val HOME = "home"

internal val PAGE = androidx.compose.animation.core.tween<Float>(320, easing = com.mrboora.plate.ui.components.TabBar.EASE)

/** A card that swipes sideways keeps its own drag at its last slide: the page doesn't change under it. */
/**
 * A list that reaches its top or bottom hands what's left of the fling to the pager, and only stretches
 * once the pager is done with it. The page slide is timed, so even from nothing to nothing it held the
 * stretch back for its whole 320 ms, which looked like a jerk. A pager already on its page answers at once.
 */
internal fun stillWhenSettled(pager: androidx.compose.foundation.pager.PagerState, slide: androidx.compose.foundation.gestures.TargetedFlingBehavior) =
    object : androidx.compose.foundation.gestures.TargetedFlingBehavior {
        override suspend fun androidx.compose.foundation.gestures.ScrollScope.performFling(initialVelocity: Float, onRemainingDistanceUpdated: (Float) -> Unit): Float =
            if (initialVelocity == 0f && kotlin.math.abs(pager.currentPageOffsetFraction) < 0.001f) 0f
            else with(slide) { performFling(initialVelocity, onRemainingDistanceUpdated) }
    }

internal val KeepSideways = object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource) =
        androidx.compose.ui.geometry.Offset(available.x, 0f)
    override suspend fun onPostFling(consumed: androidx.compose.ui.unit.Velocity, available: androidx.compose.ui.unit.Velocity) =
        androidx.compose.ui.unit.Velocity(available.x, 0f)
}

@Composable
fun PlateApp(vm: PlateViewModel = viewModel()) {
    val state by vm.profileState.collectAsStateWithLifecycle()
    val units by vm.units.collectAsStateWithLifecycle()
    val homeCountry by vm.country.collectAsStateWithLifecycle()
    val extraCountry by vm.extraCountry.collectAsStateWithLifecycle()
    val homePacks by vm.packs.collectAsStateWithLifecycle()
    androidx.compose.runtime.CompositionLocalProvider(
        com.mrboora.plate.ui.components.LocalUnits provides units,
        com.mrboora.plate.ui.screens.LocalTakeDish provides { code -> if (com.mrboora.plate.data.Premium.on.value) vm.takeDishCode(code) else vm.showNotice("Dishes from friends are part of Plate premium.") },
        com.mrboora.plate.ui.screens.LocalFruitsHad provides { vm.fruitsHad() },
        com.mrboora.plate.ui.screens.LocalIngredientUse provides { vm.ingredientUse() },
        com.mrboora.plate.ui.screens.LocalFoodsLogged provides { vm.foodsLogged() },
        com.mrboora.plate.ui.screens.LocalExtraCountry provides extraCountry,
        com.mrboora.plate.ui.screens.LocalHomes provides (setOf(homeCountry, extraCountry).filter { it.isNotEmpty() } + homePacks.chosen.map { it.country }).toSet(),
    ) {
        Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
            when (val s = state) {
                ProfileState.Loading -> Unit
                is ProfileState.Ready ->
                    if (s.profile == null) OnboardingScreen(onUnits = vm::setUnits) { vm.saveProfile(it, logWeight = true) }
                    else {
                        // A food's vitamins are said against this person's own day.
                        val kcal = vm.targets.collectAsStateWithLifecycle().value?.kcal ?: 0
                        val goals = remember(kcal, s.profile, homeCountry) { vm.nutrientGoals(kcal) }
                        androidx.compose.runtime.CompositionLocalProvider(com.mrboora.plate.ui.screens.LocalNutrientGoals provides goals) { Main(vm, s.profile) }
                    }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Main(vm: PlateViewModel, profile: Profile) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    // Which screen is open, for a crash report (no content, just the screen's name).
    val editing = backStack?.destination?.route == "edit"
    val still = com.mrboora.plate.ui.components.reduceMotion()
    // The four tabs lie side by side (board PageMotion): drag sideways or tap a tab, and the page slides.
    val pager = androidx.compose.foundation.pager.rememberPagerState { 4 }
    /** The tab that's open; it changes when a drag is let go, not halfway through it. */
    var at by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(TODAY) }
    val route = if (editing) "edit" else listOf("today", "add", "progress", "profile")[at]
    com.mrboora.plate.data.CrashLog.screen = route
    // Plate closed by itself last time: offer to send what went wrong (only if the user taps Send).
    val appContext = androidx.compose.ui.platform.LocalContext.current
    var crash by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.mrboora.plate.data.CrashLog.take(appContext)) }
    crash?.let { report ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { crash = null },
            title = { Text("Plate closed unexpectedly") },
            text = { Text("It saved what went wrong: the error, the screen and your phone model. No food, weight or photos. Send it so it can be fixed?") },
            confirmButton = {
                androidx.compose.material3.TextButton({
                    crash = null
                    val email = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
                        .putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(com.mrboora.plate.data.Requests.EMAIL))
                        .putExtra(android.content.Intent.EXTRA_SUBJECT, "Plate crash report")
                        .putExtra(android.content.Intent.EXTRA_TEXT, report)
                    runCatching { appContext.startActivity(email) }
                }) { Text("Send report") }
            },
            dismissButton = { androidx.compose.material3.TextButton({ crash = null }) { Text("Not now") } },
        )
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val targets = vm.targets.collectAsStateWithLifecycle().value ?: Nutrition.targets(profile)
    // Under 18: no calorie target, and nothing worked out from one (boards TodayTeen, TeenRest).
    val noTarget = Nutrition.noTarget(profile)
    val day by vm.day.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val nutrientEntries by vm.nutrientEntries.collectAsStateWithLifecycle()
    val water by vm.waterMl.collectAsStateWithLifecycle()
    val weights by vm.weights.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val recent by vm.recentFoods.collectAsStateWithLifecycle()
    // Set after Add on an amount screen: Today shows what was logged since then lit (board AddedFlow).
    var landedSince by remember { mutableStateOf<Long?>(null) }
    val country by vm.country.collectAsStateWithLifecycle()

    // ---- Moving between the tabs.
    var foodPage by remember { mutableStateOf(false) }
    /** Counts visits to Add food, so each one starts clean. */
    var addVisit by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    /** The meal picked at the top of Add food, or set by an order; null is the one [StartMeal] picks. */
    var addMeal by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Meal?>(null) }
    var addWhy by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var addOpened by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableLongStateOf(Long.MAX_VALUE) }
    /** Where Add food was opened from, for the back button. */
    var addFrom by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(TODAY) }
    fun arrive(tab: Int) {
        if (tab == at) return
        if (tab == ADD) { addFrom = at; addOpened = System.currentTimeMillis() }
        // Today lights what was added on this visit, however Add food was left.
        else if (at == ADD && landedSince == null && entries.any { it.createdAt >= addOpened }) landedSince = addOpened
        at = tab
    }
    fun go(tab: Int) {
        arrive(tab)
        if (editing) nav.popBackStack(HOME, false)
        scope.launch { if (still) pager.scrollToPage(tab) else pager.animateScrollToPage(tab, animationSpec = PAGE) }
    }
    fun openAdd(meal: Meal? = null, why: String = "") { if (at != ADD) addVisit++; addMeal = meal; addWhy = why; go(ADD) }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    val arrived by androidx.compose.runtime.rememberUpdatedState(::arrive)
    androidx.compose.runtime.LaunchedEffect(pager) {
        androidx.compose.runtime.snapshotFlow { if (dragged) null else pager.targetPage }.collect { if (it != null) arrived(it) }
    }
    androidx.compose.runtime.LaunchedEffect(pager.settledPage, at) {
        if (at != ADD && pager.settledPage != ADD) { addVisit++; addMeal = null; foodPage = false }
    }
    val packs by vm.packs.collectAsStateWithLifecycle()
    val askPlace by vm.askPlace.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val updateCardHidden by vm.updateCardHidden.collectAsStateWithLifecycle()
    val currentKg = vm.currentWeight.collectAsStateWithLifecycle().value ?: profile.weightKg
    val waterContainers by vm.waterContainers.collectAsStateWithLifecycle()
    val units by vm.units.collectAsStateWithLifecycle()
    val requests by vm.requests.collectAsStateWithLifecycle()
    val todayMeals by vm.todayEntries.collectAsStateWithLifecycle()
    val todayWater by vm.todayWaterMl.collectAsStateWithLifecycle()
    val todayWorkouts by vm.todayWorkouts.collectAsStateWithLifecycle()
    val selfieDays by vm.selfieDays.collectAsStateWithLifecycle()
    val selfieVersion by vm.selfieVersion.collectAsStateWithLifecycle()
    val selfiesShown by vm.selfiesUnlocked.collectAsStateWithLifecycle()
    val bodyCheck by vm.bodyCheck.collectAsStateWithLifecycle()
    val burnFactor by vm.burnFactor.collectAsStateWithLifecycle()
    val skippedDays by vm.skippedDays.collectAsStateWithLifecycle()
    // The missed-days sheet shows once per app open; "Decide later" hides it until next time.
    var missedLater by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current
    // What to do once the person has answered (allowed or not), for a switch that needs notifications.
    var notifyThen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<((Boolean) -> Unit)?>(null) }
    fun answered(granted: Boolean) { notifyThen?.invoke(granted); notifyThen = null }
    val notifyPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> answered(granted) }
    // Earn the yes before asking: Plate's own reason first, Android's prompt only after "Yes".
    var notifyAsk by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Pair<String, String>?>(null) }
    /** [force]: the person just turned on something that needs notifications, so ask even if they said Not now here before. */
    fun askNotify(spot: String, reason: String, force: Boolean = false, then: ((Boolean) -> Unit)? = null) {
        if (com.mrboora.plate.data.NotifyAsk.needed(context) && (force || !com.mrboora.plate.data.NotifyAsk.declined(context, spot))) {
            notifyThen = then
            notifyAsk = spot to reason
        }
    }
    // One question at a time: what's asked on opening comes first, and this one, which can wait, last.
    val today0 = PlateViewModel.today()
    val missed = remember(history, skippedDays, today0) { com.mrboora.plate.data.MissedDays.missed(history, today0, skippedDays) }
    val missedDaysDue = crash == null && !noTarget && !askPlace && !missedLater && day == today0 && missed.isNotEmpty() && !com.mrboora.plate.data.MissedDays.putOffToday(context, today0)
    var usual by remember { mutableStateOf<Pair<String, List<com.mrboora.plate.data.UsualTime.Food>>?>(null) }
    val othersAsk = askPlace || missedDaysDue || usual != null
    notifyAsk?.takeIf { (spot, _) -> spot != "updates" || !othersAsk }?.let { (spot, reason) ->
        androidx.compose.material3.AlertDialog(
            // A tap beside it is a "Not now" too.
            onDismissRequest = { notifyAsk = null; com.mrboora.plate.data.NotifyAsk.decline(context, spot); answered(false) },
            title = { Text("Turn on notifications?") },
            text = { Text(reason) },
            confirmButton = {
                androidx.compose.material3.TextButton({
                    notifyAsk = null
                    notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("Yes, tell me") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton({ notifyAsk = null; com.mrboora.plate.data.NotifyAsk.decline(context, spot); answered(false) }) { Text("Not now") }
            },
        )
    }
    // After a few days of real use: updates are worth a note.
    androidx.compose.runtime.LaunchedEffect(history.count { it.kcal > 0f } >= 3) {
        if (history.count { it.kcal > 0f } >= 3) askNotify("updates", "Get a note when a new version of Plate is ready? It installs from inside the app, when you choose.")
    }

    // One-off messages from the app (e.g. "removed the old installer").
    val notice by vm.notice.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(notice) {
        notice?.let { snackbar.showSnackbar(it, withDismissAction = true); vm.noticeShown() }
    }

    // "Clean up old Plate installers": Android lets Plate delete only files you pick, so open the
    // file picker on Downloads; only files named Plate….apk are deleted.
    val pickInstallers = androidx.activity.compose.rememberLauncherForActivityResult(
        object : androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments() {
            override fun createIntent(context: android.content.Context, input: Array<String>) = super.createIntent(context, input).apply {
                putExtra(
                    android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                    android.provider.DocumentsContract.buildRootUri("com.android.providers.downloads.documents", "downloads"),
                )
            }
        },
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val (count, bytes, skipped) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.mrboora.plate.data.AppUpdates.deletePicked(context, uris)
            }
            val mb = "%.0f MB".format(bytes / 1_048_576.0)
            snackbar.showSnackbar(
                when {
                    count == 0 && skipped > 0 -> "Nothing deleted: only files named Plate….apk can be removed here."
                    skipped > 0 -> "Deleted $count old installer${if (count == 1) "" else "s"} ($mb). Skipped $skipped other file${if (skipped == 1) "" else "s"}."
                    else -> "Deleted $count old installer${if (count == 1) "" else "s"}, $mb freed."
                },
                withDismissAction = true,
            )
        }
    }

    // Opened from the update notification: start the download right away.
    val updateRequested by com.mrboora.plate.MainActivity.updateRequested
    androidx.compose.runtime.LaunchedEffect(updateRequested, update) {
        val info = update
        if (updateRequested && info != null) {
            com.mrboora.plate.MainActivity.updateRequested.value = false
            vm.showUpdate()
            com.mrboora.plate.data.AppUpdates.oneTap(context, info)
        }
    }

    // ---- Selfie of the day: blurred until asked, behind the screen lock if that's on, hidden again when Plate leaves the screen.
    var selfieLock by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.mrboora.plate.data.Selfies.locked(context)) }
    var selfieReminder by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.mrboora.plate.data.Selfies.reminder(context)) }
    var selfieHour by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(com.mrboora.plate.data.Selfies.reminderHour(context)) }
    var comparing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) { vm.lockSelfies(); comparing = false }
            // Today's steps have moved on, or were turned off in Health Connect meanwhile.
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) { vm.checkDay(); vm.refreshSteps() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    // Left open over midnight: the phone's own minute tick moves Plate to the new day.
    androidx.compose.runtime.DisposableEffect(context) {
        val clock = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: android.content.Intent?) = vm.checkDay()
        }
        val changes = android.content.IntentFilter(android.content.Intent.ACTION_TIME_TICK).apply {
            addAction(android.content.Intent.ACTION_TIME_CHANGED)
            addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
        }
        androidx.core.content.ContextCompat.registerReceiver(context, clock, changes, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(clock) }
    }
    // Read here so everything that asks for today's date is drawn again when it moves.
    vm.todayDay.collectAsStateWithLifecycle().value
    val revealSelfies = com.mrboora.plate.ui.components.rememberSelfieUnlock(selfieLock) { vm.unlockSelfies() }
    var compareAfterUnlock by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(selfiesShown, compareAfterUnlock) {
        if (selfiesShown && compareAfterUnlock) { compareAfterUnlock = false; comparing = true }
    }
    fun selfieSaved(ok: Boolean) {
        if (ok) vm.unlockSelfies() // you just took it: show it
        else scope.launch { snackbar.showSnackbar("Couldn't save that photo. Try another one.") }
    }
    val takers = com.mrboora.plate.ui.components.rememberSelfieTakers(
        onCaptured = { vm.saveSelfie(day, done = ::selfieSaved) },
        onRefused = { scope.launch { snackbar.showSnackbar("A selfie needs the camera. You can allow it for Plate in your phone's Settings.") } },
        onNoCamera = { scope.launch { snackbar.showSnackbar("No camera app found. Pick a photo instead.") } },
    )
    if (comparing) com.mrboora.plate.ui.components.SelfieCompare(selfieDays, selfieVersion) { comparing = false }

    // Long-press shortcuts on the Plate icon.
    var openWeightLog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val shortcut by com.mrboora.plate.MainActivity.shortcut
    androidx.compose.runtime.LaunchedEffect(shortcut) {
        val s = shortcut ?: return@LaunchedEffect
        com.mrboora.plate.MainActivity.shortcut.value = null
        vm.goToToday()
        when (s) {
            com.mrboora.plate.widget.Shortcuts.WATER -> {
                val b = com.mrboora.plate.data.WaterContainers.buttons(waterContainers, units).first()
                vm.addWater(b.ml)
                vm.showNotice("Added ${b.ml} ml of water")
            }
            com.mrboora.plate.widget.Shortcuts.FOOD -> openAdd()
            com.mrboora.plate.widget.Shortcuts.SELFIE -> takers.takePhoto()
            com.mrboora.plate.widget.Shortcuts.WEIGHT -> {
                openWeightLog = true
                go(PROGRESS)
            }
        }
    }

    // A picture shared to Plate: read on the phone, then the order opens over Today (board OrderShot).
    val sharedOrder by com.mrboora.plate.MainActivity.sharedOrder
    androidx.compose.runtime.LaunchedEffect(sharedOrder) {
        val uri = sharedOrder ?: return@LaunchedEffect
        com.mrboora.plate.MainActivity.sharedOrder.value = null
        go(TODAY)
        if (com.mrboora.plate.data.Premium.on.value) vm.readOrder(uri)
        else vm.showNotice("Reading an order is part of Plate premium.") // a message shown here would stop with this effect
    }
    // A dish somebody sent: opened as a file, or its code scanned (board ShareDish).
    val sharedDish by com.mrboora.plate.MainActivity.sharedDish
    androidx.compose.runtime.LaunchedEffect(sharedDish) {
        val uri = sharedDish ?: return@LaunchedEffect
        com.mrboora.plate.MainActivity.sharedDish.value = null
        if (com.mrboora.plate.data.Premium.on.value) vm.takeDish(uri)
        else vm.showNotice("Dishes from friends are part of Plate premium.")
    }
    val dish by vm.dish.collectAsStateWithLifecycle()
    dish?.let { d ->
        // Scanned from Add food: its day and meal. Opened from a message: today, and the meal it's time for.
        androidx.compose.runtime.LaunchedEffect(d) { if (at != ADD) vm.goToToday() }
        val start = androidx.compose.runtime.produceState<Meal?>(null, d, day) { value = vm.startMeal().meal }.value
        val meal = addMeal?.takeIf { at == ADD } ?: start
        if (meal != null) com.mrboora.plate.ui.screens.DishForYouSheet(d, onDismiss = vm::closeDish, meal = meal, onAdd = { n ->
            val since = System.currentTimeMillis()
            vm.addDish(d, meal, n); landedSince = since; go(TODAY)
        }) { vm.saveDish(d) }
    }
    val orderRows by vm.orderRows.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(orderRows) { if (orderRows.isNotEmpty()) { landedSince = System.currentTimeMillis(); go(TODAY) } }
    val order by vm.order.collectAsStateWithLifecycle()
    /** An ordered food Plate has no menu numbers for, searched for on Add food. */
    var orderSearch by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    var orderBuild by remember { androidx.compose.runtime.mutableStateOf(false) }

    // ---- Food requests. Plate can't see whether the email was sent, so it asks when you come back,
    // and only then saves the request (Profile's "Waiting") and offers a heads-up when it's in.
    // Before (test 2.15.24), a discarded email still showed as Waiting, and the notification
    // question popped up behind the email app.
    var sentCheck by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<List<String>?>(null) }
    var awaitingEmail by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<List<String>?>(null) }
    fun requestLabel(restaurant: String, item: String, details: String) =
        listOf(item, restaurant).filter { it.isNotBlank() }.joinToString(" from ").ifBlank { details.take(40) }
    /** A saved request being sent again: it's already in the list, so it isn't added twice. */
    var resending by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    fun keepRequest(restaurant: String, item: String, details: String) {
        if (resending != null) { resending = null; return }
        vm.saveRequest(restaurant, item, details)
        askNotify("requests", "Want a heads-up when “${requestLabel(restaurant, item, details)}” is in Plate? You'll see it straight away and can add it in one tap.")
    }
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            // Back from the email app: ask whether it went.
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && awaitingEmail != null) { sentCheck = awaitingEmail; awaitingEmail = null }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    sentCheck?.let { (restaurant, item, details) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { sentCheck = null; resending = null },
            title = { Text("Did you send it?") },
            text = { Text("Plate can't see your email app. If you sent it, Plate keeps “${requestLabel(restaurant, item, details)}” under Your requests on Profile and watches for it.") },
            confirmButton = {
                androidx.compose.material3.TextButton({ sentCheck = null; keepRequest(restaurant, item, details) }) { Text("Yes, I sent it") }
            },
            dismissButton = { androidx.compose.material3.TextButton({ sentCheck = null; resending = null }) { Text("No") } },
        )
    }

    /** Opens a pre-filled email; the request is saved once you say it was sent. */
    fun sendRequest(restaurant: String, item: String, details: String) {
        val what = requestLabel(restaurant, item, details)
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
        val email = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
            .putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(com.mrboora.plate.data.Requests.EMAIL))
            .putExtra(android.content.Intent.EXTRA_SUBJECT, "Plate food request: $what")
            .putExtra(
                android.content.Intent.EXTRA_TEXT,
                "Please add this to Plate:\n\nFood: ${item.ifBlank { "-" }}\nRestaurant: ${restaurant.ifBlank { "- (not from a restaurant)" }}" +
                    (if (details.isNotBlank()) "\nDetails: ${details.trim()}" else "") + "\n\nPlate $version",
            )
        try {
            awaitingEmail = listOf(restaurant, item, details)
            context.startActivity(email)
        } catch (e: android.content.ActivityNotFoundException) {
            // No email app: nothing was sent, but keep the request so the phone still watches for it.
            awaitingEmail = null
            keepRequest(restaurant, item, details)
            scope.launch { snackbar.showSnackbar("No email app found. Saved under Your requests on Profile; send it later.") }
        }
    }

    /** The words Plate missed, in an email the person sends. False: no email app. */
    fun emailMissed(words: List<com.mrboora.plate.data.MissedWords.Word>): Boolean = try {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
                .putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(com.mrboora.plate.data.Requests.EMAIL))
                .putExtra(android.content.Intent.EXTRA_SUBJECT, "Words Plate missed")
                .putExtra(android.content.Intent.EXTRA_TEXT, com.mrboora.plate.data.MissedWords.email(words)),
        )
        true
    } catch (e: android.content.ActivityNotFoundException) { false }

    val forecast = @Composable {
        val weekSetup by vm.weekBurn.collectAsStateWithLifecycle()
        val stepsRead by vm.steps.collectAsStateWithLifecycle()
        val premiumOn = com.mrboora.plate.data.Premium.on.value
        val applied by vm.burnFactor.collectAsStateWithLifecycle()
        val levelFor = remember(weekSetup, stepsRead == null, stepsRead?.usual, profile, premiumOn, applied) { vm.forecastLevels() }
        com.mrboora.plate.ui.screens.ForecastInput(
            todayMeals, todayWater, todayWorkouts, weights, PlateViewModel.today(),
            history = history, levelFor = levelFor, onAnswer = vm::answerDay,
            rest = remember { com.mrboora.plate.ui.screens.RestActions(vm::mealsOn, vm::usualMeal, vm::readRest) { d, m, f, e -> vm.addRest(d, m, f, e) } },
        )
    }

    // Regular day / Irregular day (premium): what's set, and turning steps on through Health Connect.
    val aims = vm.aims.collectAsStateWithLifecycle().value
    val regular: com.mrboora.plate.ui.screens.RegularDay? = if (!com.mrboora.plate.data.Premium.on.value || aims == null) null else {
        val W = com.mrboora.plate.data.WeekBurn
        val H = com.mrboora.plate.data.HealthSteps
        val setup by vm.weekBurn.collectAsStateWithLifecycle()
        val read by vm.steps.collectAsStateWithLifecycle()
        val offered by vm.stepsOffer.collectAsStateWithLifecycle()
        val seen by vm.seenLevel.collectAsStateWithLifecycle()
        fun turnOn() { W.saveRefused(context, 0); if (vm.weekBurn.value.stepsOn) vm.refreshSteps() else vm.offerSteps() }
        fun openHealth() {
            vm.waitForSteps()
            runCatching { context.startActivity(androidx.health.connect.client.HealthConnectClient.getHealthConnectManageDataIntent(context)) }
        }
        fun openAccess() {
            vm.waitForSteps()
            H.accessPages(context).firstOrNull { page -> runCatching { context.startActivity(page) }.isSuccess }
        }
        fun getHealth() {
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=com.google.android.apps.healthdata"))) }
        }
        val ask = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.health.connect.client.PermissionController.createRequestPermissionResultContract(),
        ) { got ->
            if (got.containsAll(H.PERMISSIONS)) turnOn()
            // The pop-up that asked still says steps are off, and has the way to allow them.
            else W.saveRefused(context, W.refused(context) + 1)
        }
        // [pressed]: they asked for steps themselves, so a phone that no longer shows its question opens Health Connect.
        fun allow(pressed: Boolean) {
            if (!H.available(context)) { if (pressed) getHealth(); return }
            scope.launch {
                when {
                    H.granted(context) -> turnOn()
                    W.refused(context) < W.MOST_ASKS -> runCatching { ask.launch(H.PERMISSIONS) }
                    pressed -> openAccess()
                }
            }
        }
        val me = profile.copy(weightKg = currentKg)
        val today = PlateViewModel.today()
        val moved = seen?.takeIf { setup.stepsOn && it.fresh(today) }
        val was = moved?.from?.let { com.mrboora.plate.data.Nutrition.targets(me, burnFactor, it).kcal }?.takeIf { it != aims.regular.kcal }
        val state = com.mrboora.plate.data.WeekBurn.DayState(setup, read, aims, me, today, offered?.let { W.offer(me, burnFactor, aims, it) }, was, dot = was != null && moved?.looked == false, workouts = todayWorkouts)
        com.mrboora.plate.ui.screens.RegularDay(
            state,
            onIrregular = { on ->
                vm.saveWeekBurn(setup.copy(irregular = if (on) PlateViewModel.today() else null))
            },
            onSteps = { on -> if (on) allow(pressed = true) else if (offered != null) vm.keepWithoutSteps() else vm.saveWeekBurn(setup.copy(stepsOn = false)) },
            onAllow = { allow(pressed = true) },
            // Look again; still nothing: Health Connect shows which app should be counting.
            onCheck = { vm.refreshSteps { if (it == 0L) openHealth() } },
            onLook = { vm.refreshSteps(); vm.lookedAtAim() },
            onUse = vm::useSteps, onKeep = vm::keepWithoutSteps,
            onAddWorkout = { k, m, kcal -> vm.addWorkout(k, m, kcal) }, onRemoveWorkout = { vm.deleteWorkout(it) },
        )
    }

    // Add food keeps the tabs under it; a food's amount page takes the whole screen.
    val onAddFood = at == ADD
    val showBar = !editing && !(onAddFood && foodPage)
    // Hidden, not closed, while a food from it is being looked up on Add food.
    order?.takeIf { !onAddFood }?.let { o ->
        com.mrboora.plate.ui.screens.OrderSheet(
            o, onDismiss = vm::closeOrder,
            onBuild = { name ->
                vm.showDay(o.time().toLocalDate().toEpochDay())
                orderSearch = name; orderBuild = true
                openAdd(com.mrboora.plate.data.StartMeal.clock(o.time().hour, country == "IN"), com.mrboora.plate.data.StartMeal.ORDER)
            },
            start = com.mrboora.plate.data.StartMeal.clock(o.time().hour, country == "IN"),
            onAdd = { at, meal, eaten -> vm.addOrder(at, meal, eaten) },
        )
    }
    val iconPicks = remember { com.mrboora.plate.ui.components.TabIconPicks() }
    // Add food's picture follows what you usually add at this time of day (checked each time the bar shows).
    val hourNow = java.time.LocalTime.now().hour
    val addKind = androidx.compose.runtime.produceState(0, hourNow, route, entries.size) { value = vm.addIcon(hourNow) }.value
    Scaffold(
        containerColor = Plate.colors.ground,
        snackbarHost = {
            // The app's own dark card with a green edge and green Undo (Boora's card pick, Dec 23).
            val c = Plate.colors
            SnackbarHost(snackbar) { data ->
                val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                androidx.compose.material3.Snackbar(
                    modifier = Modifier.padding(12.dp).border(1.dp, c.good, shape),
                    shape = shape, containerColor = c.card, contentColor = c.ink,
                    action = data.visuals.actionLabel?.let { label ->
                        { androidx.compose.material3.TextButton({ data.performAction() }) { androidx.compose.material3.Text(label, color = c.good) } }
                    },
                    dismissAction = if (!data.visuals.withDismissAction) null else ({
                        androidx.compose.material3.IconButton({ data.dismiss() }) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Close, "Dismiss", tint = c.muted)
                        }
                    }),
                ) { androidx.compose.material3.Text(data.visuals.message) }
            }
        },
        bottomBar = {
            if (showBar) {
                // Today, Add food, Progress, Profile (boards "One tab to the next" + "Tab icons").
                com.mrboora.plate.ui.components.PlateTabBar(
                    selected = at,
                    still = still,
                    picks = iconPicks,
                    addKind = addKind,
                    letter = profile.name.trim().firstOrNull { it.isLetter() },
                    onSelect = ::go,
                )
            }
        },
    ) { pad ->
        // The status bar stays clear: lists stop below it instead of scrolling under the clock, where
        // a row can't be tapped (test 2.15.24: Profile's "Body weight kg / lb" under the status bar).
        val content = PaddingValues(bottom = pad.calculateBottomPadding() + 28.dp)
        NavHost(nav, startDestination = HOME, modifier = Modifier.padding(top = pad.calculateTopPadding())
            // Consumed, so screens with their own statusBarsPadding (Add food, builders) don't add it twice.
            .consumeWindowInsets(PaddingValues(top = pad.calculateTopPadding()))) {
            composable(HOME) {
                // Back goes to Today first; from Add food, to where it was opened.
                androidx.activity.compose.BackHandler(at != TODAY) { go(if (onAddFood && addFrom != ADD) addFrom else TODAY) }
                androidx.compose.foundation.pager.HorizontalPager(
                    pager, Modifier.fillMaxSize(), userScrollEnabled = !foodPage, verticalAlignment = Alignment.Top,
                    flingBehavior = stillWhenSettled(pager, androidx.compose.foundation.pager.PagerDefaults.flingBehavior(pager, snapAnimationSpec = PAGE, snapPositionalThreshold = 0.18f)),
                ) { page ->
                Box(Modifier.fillMaxSize().nestedScroll(KeepSideways)) {
                when (page) {
            TODAY -> {
                val nutrientSettings by vm.nutrientSettings.collectAsStateWithLifecycle()
                // A past day keeps the aim it had.
                val dayTargets = if (day == PlateViewModel.today()) targets else remember(day, aims, history) { vm.targetsOn(day) } ?: targets
                val nutrientGoals = remember(dayTargets.kcal, profile, vm.country.collectAsStateWithLifecycle().value) { vm.nutrientGoals(dayTargets.kcal) }
                val nutrientHooks = if (!com.mrboora.plate.data.Premium.on.value) null else remember(vm, nutrientSettings, day, profile.age) {
                    com.mrboora.plate.ui.screens.NutrientHooks(
                        vm::nutrientRange, vm::nutrientTip, { tip -> vm.addEntry(vm.mealNow(), tip.food, tip.amount) },
                        onUndoTip = { tip, since -> vm.undoAdd(tip.food, since) },
                        multiToday = vm.multiOn(day), multiOn = nutrientSettings.multi.isOn, onMulti = vm::setMultivitamin,
                        bottle = vm.bottle(), ownBottle = nutrientSettings.ownBottle, onBottle = vm::saveBottle, age = profile.age,
                        avoid = nutrientSettings.avoid,
                    )
                }
                TodayScreen(
                    profile, dayTargets, day, entries, water, content,
                    onShiftDay = vm::shiftDay, onToday = vm::goToToday,
                    onAdd = { openAdd() },
                    onDelete = { vm.deleteEntry(it) },
                    onPutBack = vm::putBack,
                    onWater = vm::addWater,
                    onAddPortion = vm::addPortion,
                    onDuplicate = vm::duplicateEntry,
                    onSetAmount = vm::setAmount,
                    updateVersion = update?.versionName,
                    onUpdateTap = { update?.let { vm.showUpdate(); com.mrboora.plate.data.AppUpdates.oneTap(context, it) } },
                    dayLine = com.mrboora.plate.data.Premium.on.value,
                    lately = remember(day) { vm.lately() }.collectAsStateWithLifecycle(emptyList()).value,
                    pictures = com.mrboora.plate.data.Premium.on.value && com.mrboora.plate.data.TodayExtras.pictures.value,
                    waterContainers = waterContainers,
                    onSaveContainers = vm::saveWaterContainers,
                    onSetEstimate = vm::setEstimateKcal,
                    foodFor = vm::foodFor,
                    onMove = { e, m -> vm.moveEntry(e, m) },
                    whenAte = if (!com.mrboora.plate.data.Premium.on.value) null else remember(vm) {
                        com.mrboora.plate.ui.screens.WhenAte({ e, m, at -> vm.setWhen(e, m, at); snackbar.currentSnackbarData?.dismiss() }, vm::usualTime)
                    },
                    landed = landedSince?.let { since ->
                        com.mrboora.plate.ui.screens.Landed(since, onRemove = { vm.deleteEntry(it) }, onPutBack = { vm.restoreEntry(it) }, onDone = { landedSince = null; vm.orderRowsSeen() }, ids = orderRows)
                    },
                    nutrientsTab = nutrientHooks?.let { hooks ->
                        {
                            val eaten = entries.filter { it.unit != com.mrboora.plate.data.MissedDays.UNIT }.sumOf { it.kcal.toDouble() }.toFloat()
                            com.mrboora.plate.ui.screens.NutrientsCard(nutrientEntries, day == PlateViewModel.today(), if (noTarget) dayTargets.kcal.toFloat() else dayTargets.kcal - eaten, nutrientGoals, hooks)
                        }
                    },
                    nutrientsLow = nutrientHooks?.let { com.mrboora.plate.ui.screens.nutrientsLow(nutrientEntries, day == PlateViewModel.today(), nutrientGoals, it) } == true,
                    nutrients = {
                        val pad = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        if (nutrientHooks == null && day == PlateViewModel.today()) {
                            var justHid by remember { mutableStateOf(false) }
                            val hidden by com.mrboora.plate.data.NutrientsShown.hidden
                            var premiumInfo by remember { mutableStateOf(false) }
                            if (premiumInfo) com.mrboora.plate.ui.screens.PremiumInfo { premiumInfo = false }
                            if (!hidden) com.mrboora.plate.ui.screens.NutrientsTeaser(
                                onSee = { premiumInfo = true },
                                onHide = { com.mrboora.plate.data.NutrientsShown.set(context, true); justHid = true },
                                modifier = pad,
                            ) else if (justHid) com.mrboora.plate.ui.screens.NutrientsHiddenLine(
                                { com.mrboora.plate.data.NutrientsShown.set(context, false); justHid = false }, pad,
                            )
                        }
                    },
                    regular = regular, nutrientEntries = nutrientEntries,
                    selfie = {
                        val has = day in selfieDays
                        // Past days only show a card when there's a photo, to keep old diaries tidy.
                        if (has || day == PlateViewModel.today()) {
                            com.mrboora.plate.ui.components.SelfieCard(
                                day = day, has = has, version = selfieVersion, revealed = selfiesShown, locked = selfieLock,
                                canCompare = selfieDays.size >= 2, takers = takers,
                                onReveal = revealSelfies, onHide = vm::lockSelfies, onCompare = { comparing = true },
                                onDelete = { vm.deleteSelfie(day) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    },
                    banner = {
                        update?.takeIf { !updateCardHidden }?.let { info ->
                            com.mrboora.plate.ui.components.UpdateCard(info, onLater = vm::dismissUpdate, modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        com.mrboora.plate.ui.screens.PackLine(packs, pill = true, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    },
                )
                // India's first open: which foods are yours (board Food packs). Anything but a place means the common foods.
                if (askPlace) com.mrboora.plate.data.Packs.places.first().let { place ->
                    com.mrboora.plate.ui.screens.WhichFoodsSheet(
                        place, onPick = { vm.addPlace(place.id) }, onCommon = { vm.addPlace(com.mrboora.plate.data.Packs.INDIA) },
                        onAskFor = { state -> vm.addPlace(com.mrboora.plate.data.Packs.INDIA); sendRequest("", "Foods from $state", "") },
                    )
                }
                // "Your 4:20 snack?" (board UsualTime): once a day for a meal, only when Today is free of other pop-ups.
                val quiet = !askPlace && landedSince == null && crash == null && notifyAsk == null && sentCheck == null && !comparing && snackbar.currentSnackbarData == null && at == TODAY && !pager.isScrollInProgress
                androidx.compose.runtime.LaunchedEffect(quiet, missedDaysDue, day) {
                    val meal = vm.mealNow()
                    val today1 = PlateViewModel.today()
                    if (!quiet || missedDaysDue || usual != null || day != today1 || !com.mrboora.plate.data.Premium.on.value || !com.mrboora.plate.data.TodayExtras.mayShow(context, today1, meal)) return@LaunchedEffect
                    kotlinx.coroutines.delay(700)
                    val found = vm.usualNow()
                    if (found.isNotEmpty()) {
                        com.mrboora.plate.data.TodayExtras.shown(context, today1, meal)
                        usual = com.mrboora.plate.ui.screens.usualTitle(java.time.LocalTime.now(), meal) to found
                    }
                }
                usual?.let { (title, foods) ->
                    Box(Modifier.padding(bottom = pad.calculateBottomPadding())) {
                        com.mrboora.plate.ui.screens.UsualTimeBubble(
                            foods, title, onAdd = { f, on -> vm.logUsual(f.last, undo = !on) },
                            onGone = { byX -> if (byX) com.mrboora.plate.data.TodayExtras.closed(context, PlateViewModel.today()); usual = null },
                            onNever = { com.mrboora.plate.data.TodayExtras.setUsual(context, false) },
                        )
                    }
                }
                // Unlogged days in the last week (mockup "Missed a day?"): asked once, on today's page.
                if (missedDaysDue) {
                    com.mrboora.plate.ui.screens.MissedDaysSheet(
                        missed, history, com.mrboora.plate.data.Forecast.halfLoggedBelow(profile, currentKg),
                        onSkip = vm::skipDay,
                        onUse = { d, e -> vm.useEstimate(d, e) },
                        onLogNow = { d -> missedLater = true; vm.showDay(d) },
                        onLater = { missedLater = true; com.mrboora.plate.data.MissedDays.putOff(context, today0) },
                    )
                }
            }
            PROGRESS -> {
                // The weight dialog opens once from the shortcut, then the flag is cleared.
                androidx.compose.runtime.LaunchedEffect(Unit) { openWeightLog = false }
                ProgressScreen(
                    profile, aims?.regular ?: targets, weights, history, content, vm::logWeight, vm::deleteWeight,
                    startLogging = openWeightLog, aimOn = { vm.targetsOn(it)?.kcal },
                    slides = if (!com.mrboora.plate.data.Premium.on.value) null else com.mrboora.plate.ui.screens.ProgressNutrients(
                        remember(targets.kcal, profile, vm.country.collectAsStateWithLifecycle().value) { vm.nutrientGoals(targets.kcal) }, forecast(), vm::nutrientDays,
                    ),
                    selfieDays = selfieDays.toSet(), selfieVersion = selfieVersion,
                    selfiesUnlocked = selfiesShown, onUnlockSelfies = revealSelfies,
                    selfies = {
                        com.mrboora.plate.ui.components.SelfieProgressCard(
                            selfieDays,
                            onCompare = { if (selfiesShown) comparing = true else { compareAfterUnlock = true; revealSelfies() } },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    },
                    logScaleSays = bodyCheck?.takeIf { com.mrboora.plate.data.Premium.on.value }?.let { com.mrboora.plate.ui.screens.logScaleSays(it) },
                    logScale = { addWeight ->
                        // Premium (Dec 7): hidden when the premium switch is off.
                        bodyCheck?.takeIf { com.mrboora.plate.data.Premium.on.value }?.let { r ->
                            com.mrboora.plate.ui.screens.LogScaleCard(
                                r, profile, currentKg, burnFactor, PlateViewModel.today(),
                                onApply = vm::applyBurnFactor, onAddWeight = addWeight,
                                level = vm.regularLevel(profile.copy(weightKg = currentKg)),
                            )
                        }
                    },
                    onOpenDay = { d ->
                        vm.showDay(d)
                        go(TODAY)
                    },
                )
            }
            PROFILE -> {
                val nutrientSettings by vm.nutrientSettings.collectAsStateWithLifecycle()
                ProfileScreen(
                    // Every day's target: an irregular day's extra stays on Today.
                    profile, aims?.regular ?: targets, currentKg, com.mrboora.plate.data.StartWeight.get(context) ?: weights.firstOrNull()?.kg ?: profile.weightKg, content,
                    onEdit = { nav.navigate("edit") },
                    onReset = vm::resetAll,
                    onUnits = vm::setUnits,
                    country = country,
                    onCountry = vm::setCountry,
                    phoneCountry = remember { com.mrboora.plate.data.Country.detect(context) },
                    extraCountry = com.mrboora.plate.ui.screens.LocalExtraCountry.current, onExtraCountry = vm::setExtraCountry,
                    packs = packs, onAddPlace = vm::addPlace, onRemovePlace = vm::removePlace,
                    missed = com.mrboora.plate.ui.screens.MissedList(vm.missedWords.collectAsStateWithLifecycle().value, vm::setMissedWords, ::emailMissed) { text, undo ->
                        scope.launch {
                            val tapped = snackbar.showSnackbar(text, if (undo != null) "Undo" else null, duration = androidx.compose.material3.SnackbarDuration.Short)
                            if (undo != null && tapped == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.setMissedWords(undo)
                        }
                    },
                    requests = requests, requestFood = vm::requestFood, onLogRequest = { r, f -> vm.logRequest(r, f) }, onCheckRequests = { vm.checkRequests() }, onDeleteRequest = vm::deleteRequest, onResendRequest = { r -> resending = r.id; sendRequest(r.restaurant, r.item, r.details) },
                    burnFactor = burnFactor, onUndoBurn = vm::clearBurnFactor,
                    avoid = if (com.mrboora.plate.data.Premium.on.value) nutrientSettings.avoid else null, onAvoid = vm::setAvoid,
                    photos = com.mrboora.plate.ui.screens.ProfilePhotos(selfieDays, selfieVersion, selfiesShown, selfieLock, revealSelfies),
                    onCleanInstallers = {
                        runCatching { pickInstallers.launch(arrayOf("application/vnd.android.package-archive")) }
                            .onFailure { scope.launch { snackbar.showSnackbar("No file manager found to pick the files.") } }
                    },
                    forecast = forecast(),
                    regular = regular,
                    selfieSettings = {
                        com.mrboora.plate.ui.components.SelfieSettings(
                            count = selfieDays.size, locked = selfieLock, canLock = com.mrboora.plate.data.Selfies.canLock(context),
                            reminder = selfieReminder, reminderHour = selfieHour,
                            onLock = { on ->
                                com.mrboora.plate.data.Selfies.setLocked(context, on); selfieLock = on
                                if (on) vm.lockSelfies()
                            },
                            onReminder = { on, h ->
                                fun apply(v: Boolean) { com.mrboora.plate.data.Selfies.setReminder(context, v, h); selfieReminder = v; selfieHour = h }
                                if (on && com.mrboora.plate.data.NotifyAsk.needed(context)) {
                                    // The reminder switches on only once notifications are allowed: in test 2.15.24 it
                                    // stayed on after "Don't allow", promising a nudge that could never show.
                                    askNotify("selfie", "A nudge at ${if (h == 0) 12 else if (h > 12) h - 12 else h} ${if (h < 12) "AM" else "PM"} if you haven't taken today's selfie. It needs notifications on.", force = true) { granted ->
                                        apply(granted)
                                        if (!granted) scope.launch { snackbar.showSnackbar("The daily reminder needs notifications. You can allow them for Plate in your phone's Settings.") }
                                    }
                                } else apply(on)
                            },
                            onDeleteAll = {
                                vm.lockSelfies()
                                scope.launch {
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.mrboora.plate.data.Selfies.deleteAll(context) }
                                    vm.refreshSelfies()
                                }
                            },
                            onCompare = { if (selfiesShown) comparing = true else { compareAfterUnlock = true; revealSelfies() } },
                        )
                    },
                )
            }
            ADD -> androidx.compose.runtime.key(addVisit) {
                // Worked out when Add food opens, and kept: what's added meanwhile doesn't move it to another meal.
                val start = androidx.compose.runtime.produceState<com.mrboora.plate.data.StartMeal.Start?>(null, addOpened, day, country) { value = vm.startMeal() }.value
                    ?: remember { com.mrboora.plate.data.StartMeal.of(emptyList(), java.time.LocalDate.now().toEpochDay(), java.time.ZonedDateTime.now(), country == "IN") }
                val meal = addMeal ?: start.meal
                val asked = remember { orderSearch }
                val build = remember { orderBuild }
                androidx.compose.runtime.LaunchedEffect(Unit) { orderSearch = ""; orderBuild = false }
                val below = if (foodPage) 0.dp else pad.calculateBottomPadding()
                Box(Modifier.padding(bottom = below).consumeWindowInsets(PaddingValues(bottom = below))) {
                androidx.compose.runtime.CompositionLocalProvider(com.mrboora.plate.ui.screens.LocalAddTabs provides { open: Boolean -> foodPage = open }) {
                AddFoodScreen(
                    meal = meal,
                    mealWhy = if (addMeal != null) addWhy else start.why,
                    onMeal = { addMeal = it; addWhy = com.mrboora.plate.data.StartMeal.PICKED },
                    usualAmounts = vm::usualAmounts,
                    startQuery = asked,
                    startBuild = build,
                    dayText = dayLabel(day),
                    recent = recent,
                    searchLocal = vm::searchLocal,
                    searchOnline = vm::searchOnline,
                    lookupBarcode = vm::lookupBarcode,
                    restaurantChains = vm::restaurantChains,
                    restaurantMenu = vm::restaurantMenu,
                    shelfFoods = vm::shelfFoods,
                    foodTypes = vm::foodTypes,
                    didYouMean = vm::didYouMean,
                    onRequest = { restaurant, item, details -> sendRequest(restaurant, item, details) },
                    onMissed = vm::noteMissed,
                    onCreate = { vm.createFood(it) },
                    onForget = { vm.forgetFood(it) },
                    onAdd = { food, g -> vm.addEntry(meal, food, g) },
                    onBack = { go(if (addFrom != ADD) addFrom else TODAY) },
                    mixIngredients = vm::mixIngredients,
                    searchIngredients = vm::searchIngredients,
                    onSaveMix = { food, count -> vm.saveMix(meal, food, count) },
                    parseMix = vm::parseMix,
                    onRemember = vm::rememberReading,
                    searchMine = vm::searchMine,
                    alreadyHave = vm::alreadyHave,
                    dishes = vm.dishes,
                    country = country,
                    onAddOnce = { food, n -> vm.addEntry(meal, food, n, remember = false) },
                    onAddWith = { plain, logged, n -> vm.addWith(meal, plain, logged, n) },
                    homemadeHelp = vm::homemadeHelp,
                    ideaHooks = remember(vm) { com.mrboora.plate.ui.screens.IdeaHooks(vm::mealIdeas, vm::addIdea, vm::cooked, vm::clearLeftover, vm::favourites, vm::lastNight, vm::favouriteListing, vm::saveFavourite, vm::recipeOf, vm::eatenBefore, vm::setAvoid) },
                    flow = com.mrboora.plate.ui.screens.AddFlow(
                        add = { food, amount, m -> vm.addEntry(m, food, amount) },
                        landed = { since -> landedSince = since; go(TODAY) },
                        takeBack = { food, since -> vm.takeBack(food, since) },
                        addWith = { plain, logged, n, m -> vm.addWith(m, plain, logged, n) },
                    ),
                    avoids = androidx.compose.runtime.produceState<com.mrboora.plate.data.FoodsIDontEat.Avoids?>(null, vm.nutrientSettings.collectAsStateWithLifecycle().value.avoid, packs.foods, com.mrboora.plate.data.Premium.on.value) {
                        value = if (com.mrboora.plate.data.Premium.on.value) vm.avoids() else null
                    }.value,
                    yours = vm::yours,
                    lastAmount = vm::lastAmount,
                    milkKinds = vm::milkKinds,
                    onCreateFromLabel = vm::createFromLabel,
                    targets = targets.takeUnless { noTarget },
                )
                }
                }
            }
                }
                }
                }
            }
            composable("edit") {
                Scaffold(
                    containerColor = Plate.colors.ground,
                    topBar = {
                        TopAppBar(
                            title = { Text("Edit profile") },
                            navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = Plate.colors.ground),
                        )
                    },
                ) { p ->
                    Column(Modifier.padding(p).imePadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
                        ProfileForm(profile.copy(weightKg = currentKg), "Save changes", onUnits = vm::setUnits, targetsFor = vm::regularAim) { updated ->
                            // A changed weight on this form counts as today's weigh-in.
                            vm.saveProfile(updated, logWeight = updated.weightKg != currentKg)
                            nav.popBackStack()
                        }
                    }
                }
            }
        }
    }
}
