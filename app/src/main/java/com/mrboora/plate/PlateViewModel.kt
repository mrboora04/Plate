package com.mrboora.plate

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.DayTotal
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.OpenFoodFacts
import com.mrboora.plate.data.PlateDatabase
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.RestaurantFoods
import com.mrboora.plate.data.SavedFood
import com.mrboora.plate.data.Targets
import com.mrboora.plate.data.Water
import com.mrboora.plate.data.WeightEntry
import com.mrboora.plate.data.toItem
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

sealed interface ProfileState {
    data object Loading : ProfileState
    data class Ready(val profile: Profile?) : ProfileState
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlateViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = PlateDatabase.get(app).dao()
    private val canadian = CanadianFoods(app)
    private val restaurants = RestaurantFoods(app)

    /** The person's country for food results, from the phone at first ([com.mrboora.plate.data.Country]). */
    private val _country = MutableStateFlow(com.mrboora.plate.data.Country.get(app))
    val country: StateFlow<String> = _country
    fun setCountry(code: String) {
        com.mrboora.plate.data.Country.set(getApplication(), code)
        _country.value = com.mrboora.plate.data.Country.get(getApplication())
        _extraCountry.value = com.mrboora.plate.data.Country.extra(getApplication())
        countriesChanged()
    }

    /** One more country the person's food comes from, if they added one. */
    private val _extraCountry = MutableStateFlow(run { com.mrboora.plate.data.Packs.tidy(app); com.mrboora.plate.data.Country.extra(app) })
    val extraCountry: StateFlow<String> = _extraCountry
    /** Adding a country turns its menus or foods on, and removing it turns them off. */
    fun setExtraCountry(code: String) {
        val app = getApplication<Application>()
        val was = _extraCountry.value
        com.mrboora.plate.data.Country.setExtra(app, code)
        _extraCountry.value = com.mrboora.plate.data.Country.extra(app)
        val india = com.mrboora.plate.data.Packs.INDIA
        if (was == india && code != india) com.mrboora.plate.data.Packs.places.filter { it.country == india }.forEach { com.mrboora.plate.data.Packs.remove(app, it.id) }
        if (code == india) addPlace(india)
        countriesChanged()
    }

    /** Reads which menus are on again. With the US on and Canada off, its own menus come instead of the Canadian ones. */
    private fun countriesChanged() {
        com.mrboora.plate.data.Packs.load(getApplication())
        val on = com.mrboora.plate.data.Packs.state.value
        restaurants.noCanada = !on.canada && on.us
        restaurants.country = if (restaurants.noCanada) com.mrboora.plate.data.Country.US else _country.value
    }

    // ---- Food packs: a place's own foods ([com.mrboora.plate.data.Packs]) ----

    val packs: StateFlow<com.mrboora.plate.data.Packs.State> = com.mrboora.plate.data.Packs.state
    private val _askPlace = MutableStateFlow(com.mrboora.plate.data.Packs.shouldAsk(app, _country.value))
    /** The first open in India: "Which foods are yours?". */
    val askPlace: StateFlow<Boolean> = _askPlace
    fun placeAsked() { com.mrboora.plate.data.Packs.asked(getApplication()); _askPlace.value = false }
    fun addPlace(id: String) { _askPlace.value = false; com.mrboora.plate.data.Packs.add(getApplication(), id); syncPacks() }
    fun removePlace(id: String) = com.mrboora.plate.data.Packs.remove(getApplication(), id)

    /** Gets missing or newer packs now; what can't be had yet is left to a job that waits for internet. */
    private fun syncPacks() = viewModelScope.launch {
        if (!com.mrboora.plate.data.Packs.sync(getApplication())) com.mrboora.plate.data.Packs.later(getApplication())
    }

    /** Canada's menus need Canada, US ones the US (Canada also shows them as "US version"); home dishes and Plate's own list stay. */
    private fun shown(food: FoodItem): Boolean = com.mrboora.plate.data.Packs.state.value.let { it.canada || it.us && com.mrboora.plate.data.Country.CA !in food.countries } ||
        food.brand == com.mrboora.plate.data.RestaurantFoods.BOWL_DISHES || com.mrboora.plate.data.Sources.platesOwn(food)

    /** A pack's food with something on it is logged as one row, and only the plain food is kept as yours. */
    fun addWith(meal: Meal, plain: FoodItem, logged: FoodItem, amount: Float) = viewModelScope.launch {
        addEntry(meal, logged, amount, remember = false).join()
        rememberFood(plain)
    }

    /** A newer Plate release, if there is one. Checked when the app opens. */
    private val _update = MutableStateFlow<com.mrboora.plate.data.UpdateInfo?>(null)
    val update: StateFlow<com.mrboora.plate.data.UpdateInfo?> = _update

    /** One-off messages for the snackbar (declared before init, which uses it), e.g. after cleaning up installers. */
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice
    fun showNotice(text: String) { _notice.value = text }
    fun noticeShown() { _notice.value = null }

    init {
        val freed = com.mrboora.plate.data.AppUpdates.cleanUpInstalled(getApplication())
        if (freed > 0) _notice.value = "Updated. Removed the old installer (%.0f MB freed)".format(freed / 1_048_576.0)
        viewModelScope.launch { _update.value = com.mrboora.plate.data.AppUpdates.check(getApplication()) }
        countriesChanged()
        syncPacks()
        // Milk logged or saved before 2.16.10 has too much B12; rows already right are left alone.
        viewModelScope.launch(Dispatchers.Default) {
            com.mrboora.plate.data.MilkB12.correct(dao)
            // Then dishes built when an ingredient had no vitamins yet. Most phones have none, so the lists stay unread.
            val blank = dao.allSaved().filter { it.custom && it.micros.isBlank() && it.recipe.isNotBlank() }
            if (blank.isNotEmpty()) {
                val known = mixIngredients()
                blank.mapNotNull { s -> com.mrboora.plate.data.MicroFill.fromRecipe(s) { n -> known[n] ?: canadian.byName(n) ?: FoodCatalog.foods.firstOrNull { it.name == n } } }
                    .forEach { dao.saveFood(it) }
            }
        }
        // On opening, and whenever a pack changes (the wait lets a new pack or menu settle).
        viewModelScope.launch { packs.map { it.foods }.distinctUntilChanged().collect { kotlinx.coroutines.delay(2000); recheckMissed() } }
        // Opening the app checks waiting requests too: Android may run the hourly check late.
        viewModelScope.launch {
            val app = getApplication<Application>()
            if (com.mrboora.plate.data.Requests.pending(app).isNotEmpty()) {
                com.mrboora.plate.data.MenuUpdates.notify(app, com.mrboora.plate.data.MenuUpdates.refresh(app))
                if (com.mrboora.plate.data.Requests.pending(app).isEmpty()) com.mrboora.plate.data.MenuUpdates.stopWatching(app)
                reloadRequests()
            }
            com.mrboora.plate.data.MenuUpdates.takeUnseen(app).takeIf { it.isNotEmpty() }?.let { added ->
                _notice.value = "Added to Plate: " + added.joinToString(", ") + ". Search for it to log it."
            }
        }
    }

    /** "Later" hides the card; the update badge on Today stays until the app is updated. */
    private val _updateCardHidden = MutableStateFlow(false)
    val updateCardHidden: StateFlow<Boolean> = _updateCardHidden
    fun dismissUpdate() { _updateCardHidden.value = true }
    fun showUpdate() { _updateCardHidden.value = false }

    @Volatile private var vocab: Pair<Long, Set<String>>? = null

    /** A corrected query for typos ("osmaos" -> "osmows"), or null if the words are already known. */
    suspend fun didYouMean(query: String): String? = withContext(Dispatchers.Default) {
        val names = restaurants.names()
        val v = vocab?.takeIf { it.first == restaurants.stamp }?.second ?: (names + canadian.names() + FoodCatalog.foods.map { it.name } +
            beers.all().flatMap { listOf(it.food.name, it.food.brand) + it.aliases })
            .flatMap(com.mrboora.plate.data.Spelling::words).toSet().also { vocab = restaurants.stamp to it }
        com.mrboora.plate.data.Spelling.suggest(query, v)
    }

    /** The user's food requests, newest first, for the Profile list. */
    private val _requests = MutableStateFlow(com.mrboora.plate.data.Requests.all(app).sortedByDescending { it.createdAt })
    val requests: StateFlow<List<com.mrboora.plate.data.FoodRequest>> = _requests
    fun reloadRequests() { _requests.value = com.mrboora.plate.data.Requests.all(getApplication()).sortedByDescending { it.createdAt } }

    private val _missedWords = MutableStateFlow(com.mrboora.plate.data.MissedWords.load(app))
    /** What was typed on Add food and isn't in Plate, newest first. */
    val missedWords: StateFlow<List<com.mrboora.plate.data.MissedWords.Word>> = _missedWords
    fun setMissedWords(words: List<com.mrboora.plate.data.MissedWords.Word>) { com.mrboora.plate.data.MissedWords.save(getApplication(), words); _missedWords.value = words }
    fun noteMissed(typed: List<String>, none: Boolean) =
        setMissedWords(com.mrboora.plate.data.MissedWords.with(_missedWords.value, typed, none, System.currentTimeMillis()))

    /** Words Plate finds now leave the list. One "None of these" was tapped for stays: Plate had foods for it then too. */
    private suspend fun recheckMissed() {
        val found = _missedWords.value.filter { !it.none && findsNow(it.typed) }.map { it.typed }.toSet()
        if (found.isNotEmpty()) setMissedWords(_missedWords.value.filter { it.typed !in found })
    }
    private suspend fun findsNow(typed: String): Boolean {
        val read = com.mrboora.plate.data.AnnapurnaFoods.read(getApplication(), typed, packs.value.foods, other = ::searchLocal).lines
        if (read.isNotEmpty() && read.all { it.kind.found }) return true
        return com.mrboora.plate.data.MissedWords.isFound(typed, searchLocal(typed))
    }

    /** The food an added request became, with its real numbers (null while waiting, or for a homemade dish). */
    suspend fun requestFood(r: com.mrboora.plate.data.FoodRequest): FoodItem? = withContext(Dispatchers.Default) {
        val (brand, name) = r.addedAs.split('\t').let { if (it.size == 2) it[0] to it[1] else return@withContext null }
        restaurants.menu(brand).firstOrNull { it.name == name }
    }

    /** "Log it" from a request's pop-up: one serving, today; the list shows it as logged. */
    fun logRequest(r: com.mrboora.plate.data.FoodRequest, food: FoodItem) = viewModelScope.launch {
        val grams = com.mrboora.plate.data.Portions.usual(food).second
        dao.addEntry(
            FoodEntry(
                day = today(), meal = mealNow(), name = food.name, brand = food.brand, grams = grams,
                unit = if (food.perItem) "item" else if (com.mrboora.plate.data.Portions.isDrink(food)) "ml" else "g", portion = grams,
                kcal = food.kcalFor(w(food, grams)), protein = food.proteinFor(w(food, grams)),
                carbs = food.carbsFor(w(food, grams)), fat = food.fatFor(w(food, grams)),
                micros = com.mrboora.plate.data.Micro.encode(com.mrboora.plate.data.Micro.forAmount(food, grams)),
                kind = com.mrboora.plate.data.AddHabit.kindOf(food), unknown = food.unknown,
            )
        )
        rememberFood(food)
        com.mrboora.plate.data.Requests.markLogged(getApplication(), r.id)
        reloadRequests()
    }

    /** "Check now" from a waiting request's pop-up. */
    /** Checks now and waits for the answer, so the request pop-up can say "Checked, still waiting". */
    suspend fun checkRequests() {
        val app = getApplication<Application>()
        runCatching { com.mrboora.plate.data.MenuUpdates.notify(app, com.mrboora.plate.data.MenuUpdates.refresh(app)) }
        reloadRequests()
    }

    fun deleteRequest(id: Long) {
        val app = getApplication<Application>()
        com.mrboora.plate.data.Requests.delete(app, id)
        if (com.mrboora.plate.data.Requests.pending(app).isEmpty()) com.mrboora.plate.data.MenuUpdates.stopWatching(app)
        reloadRequests()
    }

    fun saveRequest(restaurant: String, item: String, details: String = "") {
        val r = com.mrboora.plate.data.Requests.add(getApplication(), restaurant, item, details)
        // Check every hour until it arrives (only for requests the phone can recognise by itself).
        if (r.trackable) com.mrboora.plate.data.MenuUpdates.watch(getApplication())
        reloadRequests()
    }

    suspend fun restaurantChains(): List<com.mrboora.plate.data.Chain> = withContext(Dispatchers.Default) {
        restaurants.chains().filter { packs.value.canada || packs.value.us || it.name == com.mrboora.plate.data.RestaurantFoods.BOWL_DISHES || it.name == com.mrboora.plate.data.Sources.PLATE_LIST }
    }

    suspend fun restaurantMenu(chain: String): List<FoodItem> = withContext(Dispatchers.Default) { restaurants.menu(chain) }

    /** Kinds to choose between for a food, from the food file itself (an egg: whole or white). */
    suspend fun foodTypes(food: FoodItem): List<Pair<String, FoodItem>>? =
        withContext(Dispatchers.Default) { com.mrboora.plate.data.Portions.types(food, canadian::startingWith) }

    suspend fun shelfFoods(groups: Set<String>): List<FoodItem> = withContext(Dispatchers.Default) { canadian.inGroups(groups) }

    val profileState: StateFlow<ProfileState> = dao.profile()
        .map<Profile?, ProfileState> { p -> ProfileState.Ready(p?.copy(waterGoalMl = com.mrboora.plate.data.WaterContainers.roundGoal(p.waterGoalMl))) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ProfileState.Loading)

    private val _day = MutableStateFlow(today())
    val day: StateFlow<Long> = _day

    /** The date Plate is on. It moves at midnight also while Plate stays open ([checkDay]). */
    private val _today = MutableStateFlow(today())
    val todayDay: StateFlow<Long> = _today

    /**
     * Has midnight passed? Without this, food eaten after it was added to yesterday until Plate was closed
     * (Boora's audit comment, Dec 28). A past day someone is looking at stays.
     */
    fun checkDay(now: Long = today()) {
        val was = _today.value
        if (now == was) return
        if (_day.value == was) _day.value = now
        _today.value = now
        refreshSteps()
        refreshWidgets()
    }

    /** The days the line on Today can be dragged back to. */
    fun lately(): kotlinx.coroutines.flow.Flow<List<FoodEntry>> = if (com.mrboora.plate.data.Premium.on.value) dao.entriesBetween(today() - com.mrboora.plate.ui.screens.LINE_DAYS, today()) else kotlinx.coroutines.flow.flowOf(emptyList())

    val entries: StateFlow<List<FoodEntry>> = _day.flatMapLatest { dao.entries(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The diary day's rows with vitamins and minerals looked up where they were logged without them. */
    val nutrientEntries: StateFlow<List<FoodEntry>> = combine(entries, dao.savedFoods()) { e, saved ->
        val find = microSource(saved)
        e.map { com.mrboora.plate.data.MicroFill.fill(it, canadian::byName, find) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Where a row's micros can come from: the saved food, Plate's everyday list, or Health Canada by name. */
    private fun microSource(saved: List<com.mrboora.plate.data.SavedFood>): (FoodEntry) -> FoodItem? {
        val byKey = saved.filter { it.micros.isNotBlank() }.associateBy { it.key }
        return { e ->
            byKey[com.mrboora.plate.data.MicroFill.key(e)]?.toItem()
                ?: FoodCatalog.foods.firstOrNull { it.name == e.name && it.micros.isNotEmpty() }
                ?: (if (e.brand.isBlank()) canadian.byName(e.name) else null)
                ?: dishPortions().firstOrNull { it.name == e.name && it.brand == e.brand && it.micros.isNotEmpty() }
        }
    }

    val waterMl: StateFlow<Int> = _day.flatMapLatest { d -> dao.water(d).map { it?.ml ?: 0 } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    // Today's real numbers for the forecast on Profile, whatever day the diary is showing.
    val todayEntries: StateFlow<List<FoodEntry>> = _today.flatMapLatest { dao.entries(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val todayWaterMl: StateFlow<Int> = _today.flatMapLatest { d -> dao.water(d).map { it?.ml ?: 0 } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val todayWorkouts: StateFlow<List<com.mrboora.plate.data.Workout>> = _today.flatMapLatest { dao.workouts(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Workout kcal per day for the last 120 days, for the forecast's average. */
    val workoutsByDay: StateFlow<Map<Long, Int>> = _today.flatMapLatest { dao.workoutsBetween(it - 120, it) }
        .map { list -> list.groupBy { it.day }.mapValues { (_, w) -> w.sumOf { it.kcal } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun addWorkout(kind: String, minutes: Int, kcal: Int) = viewModelScope.launch {
        dao.addWorkout(com.mrboora.plate.data.Workout(day = today(), kind = kind, minutes = minutes, kcal = kcal))
    }
    fun deleteWorkout(w: com.mrboora.plate.data.Workout) = viewModelScope.launch { dao.deleteWorkout(w) }

    val weights: StateFlow<List<WeightEntry>> = dao.weights()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Last 7 days ending today, with zero-filled gaps. */
    val week: StateFlow<List<DayTotal>> = _today.flatMapLatest { t ->
        dao.dailyTotals(t - 6, t).map { totals ->
            val byDay = totals.associateBy { it.day }
            (t - 6..t).map { byDay[it] ?: DayTotal(it, 0f) }
        }
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentFoods: StateFlow<List<FoodItem>> = dao.recentFoods().map { list -> list.map(::current) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * A saved food as it should be shown now. Restaurant items use today's menu numbers (so a
     * correction, like A&W carbs, reaches foods logged before it); foods people made stay as entered.
     */
    private fun current(saved: SavedFood): FoodItem {
        val item = saved.toItem()
        if (saved.custom) return com.mrboora.plate.data.CountedDish.sized(item)
        return (restaurants.find(saved.key) ?: com.mrboora.plate.data.Packs.find(saved.key)?.food)?.copy(source = FoodItem.Source.SAVED)
            ?: com.mrboora.plate.data.MicroFill.saved(item, canadian::byName)
    }

    /** The latest logged weight, falling back to the profile's weight. */
    val currentWeight: StateFlow<Float?> = combine(profileState, weights) { s, w ->
        w.lastOrNull()?.kg ?: (s as? ProfileState.Ready)?.profile?.weightKg
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The person's own daily-burn adjustment, 1 until they Apply a "log vs scale" suggestion. */
    private val _burnFactor = MutableStateFlow(com.mrboora.plate.data.BurnFactor.get(app))
    val burnFactor: StateFlow<Float> = _burnFactor

    /** Apply a suggestion: only from its sheet's Apply button, never by itself. */
    fun applyBurnFactor(factor: Float) {
        com.mrboora.plate.data.BurnFactor.apply(getApplication(), factor, today())
        _burnFactor.value = com.mrboora.plate.data.BurnFactor.get(getApplication())
        refreshWidgets()
    }

    /** Undo from Profile: back to Plate's formula. */
    fun clearBurnFactor() {
        com.mrboora.plate.data.BurnFactor.clear(getApplication())
        _burnFactor.value = 1f
        refreshWidgets()
    }

    /** Regular day / Irregular day (premium, [com.mrboora.plate.data.WeekBurn]): what's set, and the steps if on. */
    private val _weekBurn = MutableStateFlow(com.mrboora.plate.data.WeekBurn.load(app))
    private val _steps = MutableStateFlow<com.mrboora.plate.data.HealthSteps.Read?>(null)
    /** The kcal added on each irregular day, by epoch day. */
    private val _extras = MutableStateFlow(com.mrboora.plate.data.WeekBurn.extras(app))
    /** The aim each day ended with ([com.mrboora.plate.data.WeekBurn.DayAim]). */
    private val _dayAims = MutableStateFlow(com.mrboora.plate.data.WeekBurn.dayAims(app))
    /** Health Connect was opened to allow steps: they go on as soon as it says yes. */
    private var waitingForSteps = false
    // Runs here, after all of them exist: called from the first init it crashed on opening (2.16.6).
    init { refreshSteps() }
    val weekBurn: StateFlow<com.mrboora.plate.data.WeekBurn.Setup> = _weekBurn

    fun saveWeekBurn(s: com.mrboora.plate.data.WeekBurn.Setup) {
        com.mrboora.plate.data.WeekBurn.save(getApplication(), s)
        _weekBurn.value = s
        if (!s.stepsOn) see(null)
        waitingForSteps = false
        refreshSteps()
        refreshWidgets()
    }

    /** Steps read but not used yet: the person sees the new aim first and says yes or no (board StepsGoal). */
    private val _offer = MutableStateFlow<com.mrboora.plate.data.HealthSteps.Read?>(null)
    val stepsOffer: StateFlow<com.mrboora.plate.data.HealthSteps.Read?> = _offer
    /** The level behind the aim they last saw. */
    private val _seen = MutableStateFlow(com.mrboora.plate.data.WeekBurn.seen(app))
    val seenLevel: StateFlow<com.mrboora.plate.data.WeekBurn.Seen?> = _seen
    private fun see(s: com.mrboora.plate.data.WeekBurn.Seen?) {
        if (_seen.value == s) return
        _seen.value = s
        com.mrboora.plate.data.WeekBurn.saveSeen(getApplication(), s)
    }

    /** The phone allows steps: ask first when they'd change the aim, else just turn them on. */
    fun offerSteps() {
        waitingForSteps = false
        viewModelScope.launch {
            val p = (profileState.value as? ProfileState.Ready)?.profile ?: return@launch
            val now = p.copy(weightKg = currentWeight.value ?: p.weightKg)
            val read = com.mrboora.plate.data.HealthSteps.read(getApplication(), LocalDate.now())
            if (_weekBurn.value.stepsOn) return@launch
            if (read != null && com.mrboora.plate.data.WeekBurn.offer(now, _burnFactor.value, aimsOf(now), read) != null) _offer.value = read
            else {
                // Not shown a new aim: if steps move it later, that is told.
                see(com.mrboora.plate.data.WeekBurn.Seen(p.activity.factor, steps = false))
                saveWeekBurn(_weekBurn.value.copy(stepsOn = true))
            }
        }
    }

    fun useSteps() {
        _steps.value = _offer.value ?: return
        _offer.value = null
        see(null)
        saveWeekBurn(_weekBurn.value.copy(stepsOn = true))
    }

    /** "Keep", or the pop-up was closed without an answer. */
    fun keepWithoutSteps() { _offer.value = null; waitingForSteps = false }

    /** The pop-up that says why the aim moved was opened. */
    fun lookedAtAim() { _seen.value?.takeIf { !it.looked }?.let { see(it.copy(looked = true)) } }

    fun waitForSteps() { waitingForSteps = true }

    /** Steps as last read; null when they're off or not read yet. */
    val steps: StateFlow<com.mrboora.plate.data.HealthSteps.Read?> = _steps

    /** Reads steps again (only when the person turned steps on). [onRead] gets today's count. */
    fun refreshSteps(onRead: (Long) -> Unit = {}) {
        val H = com.mrboora.plate.data.HealthSteps
        if (!_weekBurn.value.stepsOn && !waitingForSteps) { _steps.value = null; return }
        viewModelScope.launch {
            if (!_weekBurn.value.stepsOn) {
                if (H.granted(getApplication())) offerSteps()
                return@launch
            }
            val now = LocalDate.now()
            // Health Connect didn't answer: keep what was read earlier today.
            val read = H.read(getApplication(), now) ?: _steps.value?.takeIf { it.day == now.toEpochDay() } ?: com.mrboora.plate.data.HealthSteps.Read(now.toEpochDay(), answered = false)
            if (_weekBurn.value.stepsOn) _steps.value = read
            onRead(read.today)
        }
    }

    /**
     * The burn level behind the forecast: the very one the regular aim is made of, so eating the aim
     * always moves toward the goal (nutrition's audit, Dec 28; before, it was resting × 1.2 plus
     * logged workouts with steps off). Workouts aren't added: the level already holds them. The same
     * every day, so one irregular day doesn't move the goal date.
     */
    fun forecastLevels(): ((Long) -> Float)? {
        val p = (profileState.value as? ProfileState.Ready)?.profile ?: return null
        val level = regularLevel(p) * _burnFactor.value
        return { level }
    }

    /** Steps are on but not read yet: the level they last gave. */
    private fun heldLevel(s: com.mrboora.plate.data.WeekBurn.Setup, r: com.mrboora.plate.data.HealthSteps.Read?): Float? =
        if (s.stepsOn && r == null) com.mrboora.plate.data.WeekBurn.stepsLevel(getApplication()) else null

    /** The regular aim of [p] as every screen works it out; for Edit profile's preview. */
    fun regularAim(p: com.mrboora.plate.data.Profile): Targets = aimsOf(p).regular

    /** The activity level behind the regular aim. */
    fun regularLevel(p: com.mrboora.plate.data.Profile): Float = if (!com.mrboora.plate.data.Premium.on.value) p.activity.factor
        else heldLevel(_weekBurn.value, _steps.value) ?: com.mrboora.plate.data.WeekBurn.regularFactor(_weekBurn.value, p.activity.factor, _steps.value?.usual)

    /** The regular aim and today's, for [p] at its current weight. */
    private fun aimsOf(p: com.mrboora.plate.data.Profile, burn: Float = _burnFactor.value, s: com.mrboora.plate.data.WeekBurn.Setup = _weekBurn.value, r: com.mrboora.plate.data.HealthSteps.Read? = _steps.value, workouts: List<com.mrboora.plate.data.Workout> = emptyList()): com.mrboora.plate.data.WeekBurn.Aims {
        val W = com.mrboora.plate.data.WeekBurn
        return if (com.mrboora.plate.data.Premium.on.value) W.aims(p, burn, s, r, today(), _extras.value[today()] ?: 0, heldLevel(s, r), workouts)
        else W.aims(p, burn, com.mrboora.plate.data.WeekBurn.Setup(), null, today())
    }

    val aims: StateFlow<com.mrboora.plate.data.WeekBurn.Aims?> = _today.flatMapLatest { d ->
        combine(profileState, currentWeight, _burnFactor, combine(_weekBurn, dao.workouts(d), ::Pair), _steps) { s, w, f, (wb, wo), st ->
            val p = (s as? ProfileState.Ready)?.profile ?: return@combine null
            val now = if (w != null) p.copy(weightKg = w) else p
            aimsOf(now, f, wb, st, wo).also { rememberAims(it, now, wb, st) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Keeps today's extra for tomorrow's diary, and what the widgets need. */
    private fun rememberAims(a: com.mrboora.plate.data.WeekBurn.Aims, p: com.mrboora.plate.data.Profile, s: com.mrboora.plate.data.WeekBurn.Setup, r: com.mrboora.plate.data.HealthSteps.Read?) {
        val W = com.mrboora.plate.data.WeekBurn
        val premium = com.mrboora.plate.data.Premium.on.value
        if (premium && s.stepsOn && r == null) return
        val day = com.mrboora.plate.data.WeekBurn.DayAim(
            a.today.kcal, a.today.proteinG, a.today.carbsG, a.today.fatG,
            if (premium) W.regularFactor(s, p.activity.factor, r?.usual) else p.activity.factor, a.extra,
        )
        if (_dayAims.value[today()] != day) {
            _dayAims.value = _dayAims.value + (today() to day)
            W.saveDayAims(getApplication(), _dayAims.value)
        }
        if (!premium) return
        if (s.stepsOn && r?.answered == true) see(W.follow(_seen.value, day.level, r.usual != null, today()) { Nutrition.targets(p, _burnFactor.value, it).kcal })
        val level = if (s.stepsOn && r?.usual != null) W.regularFactor(s, p.activity.factor, r.usual) else null
        val extras = if (a.extra > 0) _extras.value + (today() to a.extra) else _extras.value - today()
        if (level == W.stepsLevel(getApplication()) && extras == _extras.value) return
        W.saveStepsLevel(getApplication(), level)
        W.saveExtras(getApplication(), extras)
        _extras.value = extras
        refreshWidgets()
    }

    val targets: StateFlow<Targets?> = aims.map { it?.today }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The aim [day] had: the regular one, plus its extra if it was an irregular day. */
    fun targetsOn(day: Long): Targets? {
        val a = aims.value ?: return null
        if (day == today()) return a.today
        // The aim it ended with. A day from before Plate kept them is judged as it was until now.
        _dayAims.value[day]?.let { return a.regular.copy(
            kcal = it.kcal, proteinG = it.proteinG, carbsG = it.carbsG, fatG = it.fatG,
            // Its own level and extra: how red a day is doesn't change when the level does.
            tdee = (a.regular.bmr * it.level * _burnFactor.value + it.extra).roundToInt(),
        ) }
        val extra = _extras.value[day]?.takeIf { com.mrboora.plate.data.Premium.on.value } ?: return a.regular
        val p = (profileState.value as? ProfileState.Ready)?.profile ?: return a.regular
        val factor = com.mrboora.plate.data.WeekBurn.regularFactor(_weekBurn.value, p.activity.factor, _steps.value?.usual)
        return Nutrition.targets(p.copy(weightKg = currentWeight.value ?: p.weightKg), _burnFactor.value, factor, extra)
    }

    /** What the person said about days with very little logged ([com.mrboora.plate.data.DayAnswers]). */
    private val _dayAnswers = MutableStateFlow(com.mrboora.plate.data.DayAnswers.load(app))

    fun answerDay(day: Long, a: com.mrboora.plate.data.DayAnswers.Answer) {
        com.mrboora.plate.data.DayAnswers.save(getApplication(), day, a, today())
        _dayAnswers.value = com.mrboora.plate.data.DayAnswers.load(getApplication())
    }

    /** "No, add the rest": what a past day already has, its usual meal, the typed line read, and adding it. */
    suspend fun mealsOn(day: Long): Set<Meal> = withContext(Dispatchers.Default) { dao.entriesIn(day, day).map { it.meal }.toSet() }

    suspend fun usualMeal(day: Long, meal: Meal): com.mrboora.plate.data.UsualMeal.Estimate? = withContext(Dispatchers.Default) {
        val t = today()
        com.mrboora.plate.data.UsualMeal.of(dao.entriesIn(minOf(day, t - com.mrboora.plate.data.UsualMeal.BACK), t), day, meal, t)
    }

    suspend fun readRest(text: String, meal: Meal): List<com.mrboora.plate.data.RestFoods.Line> =
        com.mrboora.plate.data.RestFoods.read(getApplication(), text, packs.value.foods, usualAmounts(meal), ::parseMix, ::searchLocal)

    fun addRest(day: Long, meal: Meal, foods: List<com.mrboora.plate.data.RestFoods.Pick>, usual: com.mrboora.plate.data.UsualMeal.Estimate?) = viewModelScope.launch {
        // At the time that meal is usually eaten, not now: it's for a past day.
        val minute = usualTime(meal) ?: when (meal) { Meal.BREAKFAST -> 8 * 60; Meal.LUNCH -> 13 * 60; Meal.DINNER -> 19 * 60; Meal.SNACK -> 16 * 60 }
        val at = com.mrboora.plate.data.WhenEaten.millis(day, minute)
        foods.forEach { dao.addEntry(entryOf(day, meal, it.food, it.amount, at)); rememberFood(it.food) }
        usual?.let { dao.addEntry(com.mrboora.plate.data.UsualMeal.entry(day, it, at)) }
        answerDay(day, com.mrboora.plate.data.DayAnswers.Answer.ADDED)
    }

    /** The last 120 days, one summary per logged day, newest first. */
    val history: StateFlow<List<com.mrboora.plate.data.DaySummary>> = _today.flatMapLatest { t ->
        combine(
            dao.entriesBetween(t - 120, t),
            dao.waterBetween(t - 120, t),
            weights,
            aims,
            _extras,
        ) { e, w, kg, a, _ -> com.mrboora.plate.data.History.summarise(e, w, kg, a?.regular?.kcal ?: 0, { d -> targetsOn(d)?.tdee ?: 0 }) { d -> targetsOn(d)?.kcal ?: 0 } }
    }
        .combine(_dayAnswers) { h, said -> if (said.isEmpty()) h else h.map { d -> said[d.day]?.let { d.copy(answer = it) } ?: d } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** "Your log vs your scale" for the last weeks (premium; shown in test builds). */
    val bodyCheck: StateFlow<com.mrboora.plate.data.BodyCheck.Result?> = combine(profileState, history, weights, workoutsByDay) { s, h, w, wk ->
        val p = (s as? ProfileState.Ready)?.profile ?: return@combine null
        com.mrboora.plate.data.BodyCheck.check(p, h, w, wk, today(), aimOf = { d ->
            _dayAims.value[d]?.let { it.level to it.extra.toFloat() } ?: (regularLevel(p) to (_extras.value[d]?.toFloat() ?: 0f))
        })
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Days the person chose to skip in the missed-days sheet. */
    private val _skippedDays = MutableStateFlow(com.mrboora.plate.data.MissedDays.skipped(app))
    val skippedDays: StateFlow<Set<Long>> = _skippedDays

    fun skipDay(day: Long) {
        com.mrboora.plate.data.MissedDays.skip(getApplication(), day)
        _skippedDays.value = com.mrboora.plate.data.MissedDays.skipped(getApplication())
    }

    /** "Use ≈ usual" for a missed day: one marked entry, editable, replaced by real food. */
    fun useEstimate(day: Long, e: com.mrboora.plate.data.MissedDays.Estimate) = viewModelScope.launch {
        dao.deleteEstimates(day)
        dao.addEntry(com.mrboora.plate.data.MissedDays.entry(day, e))
        refreshWidgets()
    }

    /** "Edit number" on an estimated day. */
    fun setEstimateKcal(entry: FoodEntry, kcal: Float) = viewModelScope.launch {
        val r = if (entry.kcal > 0f) kcal / entry.kcal else 1f
        dao.updateEntry(entry.copy(kcal = kcal, protein = entry.protein * r, carbs = entry.carbs * r, fat = entry.fat * r))
    }

    fun showDay(day: Long) { _day.value = day.coerceAtMost(today()) }

    fun shiftDay(by: Long) {
        _day.value = (_day.value + by).coerceAtMost(today())
    }

    fun goToToday() { _day.value = today() }

    fun saveProfile(profile: Profile, logWeight: Boolean) = viewModelScope.launch {
        dao.saveProfile(profile)
        // Only the first time (setup), and only from a weight Plate didn't already have a start for.
        if (logWeight && dao.weights().first().isEmpty()) com.mrboora.plate.data.StartWeight.setIfMissing(getApplication(), profile.weightKg)
        if (logWeight) dao.saveWeight(WeightEntry(today(), profile.weightKg))
    }

    /** ml of a drink → the grams its per-100 g values need (250 ml milk = 258 g); anything else as is. */
    private fun w(food: FoodItem, amount: Float) = com.mrboora.plate.data.Portions.weight(food, amount)

    private fun entryOf(day: Long, meal: Meal, food: FoodItem, grams: Float, at: Long = System.currentTimeMillis()) =
        FoodEntry(
            day = day, meal = meal, name = food.name, brand = food.brand, grams = grams,
            unit = if (food.perItem) "item" else if (com.mrboora.plate.data.Portions.isDrink(food)) "ml" else "g",
            portion = grams,
            kcal = food.kcalFor(w(food, grams)), protein = food.proteinFor(w(food, grams)),
            carbs = food.carbsFor(w(food, grams)), fat = food.fatFor(w(food, grams)),
            micros = com.mrboora.plate.data.Micro.encode(com.mrboora.plate.data.Micro.forAmount(food, grams)),
            kind = com.mrboora.plate.data.AddHabit.kindOf(food, fromPot = food.perItem &&
                com.mrboora.plate.data.Leftovers.load(getApplication()).any { it.key == food.key }),
            createdAt = at, unknown = food.unknown,
        )

    /** An order read from a shared picture, waiting for "Add what I ate" (board OrderShot). */
    private val _order = MutableStateFlow<com.mrboora.plate.data.OrderShot.Order?>(null)
    val order: StateFlow<com.mrboora.plate.data.OrderShot.Order?> = _order
    fun closeOrder() { _order.value = null }

    fun readOrder(uri: android.net.Uri) = viewModelScope.launch {
        val app = getApplication<android.app.Application>()
        fun unready(e: Throwable?) = (e as? com.google.mlkit.common.MlKitException)?.errorCode == com.google.mlkit.common.MlKitException.UNAVAILABLE
        // Never answering counts as not reading it: sharing a picture must always end in something on screen.
        suspend fun attempt() = runCatching { kotlinx.coroutines.withTimeoutOrNull(30_000) { com.mrboora.plate.data.OrderReader.read(app, uri) } }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        var result = attempt()
        if (unready(result.exceptionOrNull())) {
            // The first time, the phone fetches its text reader: wait for it rather than ask for the picture again.
            _notice.value = "Getting Plate's text reader ready. Your order opens by itself, in a minute or so."
            var left = 18
            while (left-- > 0 && unready(result.exceptionOrNull())) { kotlinx.coroutines.delay(5_000); result = attempt() }
        }
        val read = result.getOrNull() ?: run {
            _notice.value = if (unready(result.exceptionOrNull())) "The text reader isn't ready yet. Share the picture again later." else "Couldn't read that picture. Try another one."
            return@launch
        }
        val menus = restaurantChains().associate { it.name to com.mrboora.plate.data.OrderShot.menu(restaurantMenu(it.name), _country.value) }
        val found = withContext(Dispatchers.Default) { com.mrboora.plate.data.OrderShot.read(read.lines, menus, read.bill) }
        if (found.rows.isEmpty()) _notice.value = "Couldn't find any food in that picture." else _order.value = found
    }

    /** A dish somebody sent, waiting for "Save to my foods" (board ShareDish). */
    private val _dish = MutableStateFlow<FoodItem?>(null)
    val dish: StateFlow<FoodItem?> = _dish
    fun closeDish() { _dish.value = null }

    fun takeDish(uri: android.net.Uri) = viewModelScope.launch {
        offerDish(withContext(Dispatchers.IO) { com.mrboora.plate.data.DishShare.fromFile(getApplication(), uri) })
    }
    fun takeDishCode(code: String) = offerDish(com.mrboora.plate.data.DishShare.fromCode(code))

    private fun offerDish(food: FoodItem?) {
        if (food == null) _notice.value = "That isn't a dish Plate can read. Ask them to send it again." else _dish.value = food
    }

    /** Your own copy, never over a dish you already have. */
    fun saveDish(food: FoodItem) = viewModelScope.launch {
        keepDish(food)
    }
    private suspend fun keepDish(food: FoodItem): FoodItem =
        com.mrboora.plate.data.DishShare.freeName(food, dao.allSaved().map { it.key }.toSet()).also { dao.saveFood(it.toSaved(custom = true)) }

    /** "Add to dinner" on a dish somebody sent: kept in your foods, and [n] of them logged. */
    fun addDish(food: FoodItem, meal: Meal, n: Float) = viewModelScope.launch { addEntry(meal, keepDish(food), n) }

    /** The rows of an order just added: logged at the time it was ordered, so Today can't tell them by the clock. */
    private val _orderRows = MutableStateFlow<Set<Long>>(emptySet())
    val orderRows: StateFlow<Set<Long>> = _orderRows
    fun orderRowsSeen() { _orderRows.value = emptySet() }

    /** What was eaten from an order, on the day and at the time it was ordered. */
    fun addOrder(at: java.time.LocalDateTime, meal: Meal, eaten: List<Pair<FoodItem, Int>>) = viewModelScope.launch {
        val day = at.toLocalDate().toEpochDay()
        val time = at.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        dao.deleteEstimates(day)
        val rows = eaten.map { (food, n) ->
            dao.addEntry(entryOf(day, meal, food, n * com.mrboora.plate.data.Portions.usual(food).second, time)).also { rememberFood(food) }
        }
        _day.value = day
        _orderRows.value = rows.toSet()
    }

    /** [remember]: false for a one-off ("Just this once"), so it isn't kept among your foods. */
    fun addEntry(meal: Meal, food: FoodItem, grams: Float, remember: Boolean = true) = viewModelScope.launch {
        dao.deleteEstimates(_day.value)
        dao.deleteUsualMeal(_day.value, meal)
        dao.addEntry(entryOf(_day.value, meal, food, grams))
        if (remember) rememberFood(food)
        // Eating from a pot leaves fewer leftovers (per-portion foods only).
        if (food.perItem) {
            val L = com.mrboora.plate.data.Leftovers
            val app = getApplication<android.app.Application>()
            val pots = L.load(app)
            if (pots.any { it.key == food.key }) L.save(app, L.used(pots, food, grams))
        }
    }

    /** Dishes and their parts for "Change it" (assets/dish_parts.txt). */
    val dishes: List<com.mrboora.plate.data.YourWay.Dish> by lazy { com.mrboora.plate.data.YourWay.load(getApplication()) }

    /** Undo on a food added from the Nutrients tab: takes back that one row. */
    fun undoAdd(food: FoodItem, since: Long) = viewModelScope.launch {
        dao.entriesIn(_day.value, _day.value).filter { it.name == food.name && it.brand == food.brand && it.createdAt >= since }
            .maxByOrNull { it.createdAt }?.let { remove(it) }
    }

    fun deleteEntry(entry: FoodEntry) = viewModelScope.launch { remove(entry) }

    /** Out of the diary, and back in its pot of leftovers. */
    private suspend fun remove(entry: FoodEntry) { dao.deleteEntry(entry); toPot(entry, entry.grams) }

    /** In the diary again, or once more: out of its pot. */
    private suspend fun insert(entry: FoodEntry) { dao.addEntry(entry); toPot(entry, -entry.grams) }

    private fun toPot(entry: FoodEntry, portions: Float) {
        val L = com.mrboora.plate.data.Leftovers
        val app = getApplication<android.app.Application>()
        val pots = L.load(app)
        val now = L.back(pots, entry, portions)
        if (now != pots) L.save(app, now)
    }

    /** One more of the same portion (another glass, another slice) on the same row. */
    fun addPortion(entry: FoodEntry) = viewModelScope.launch { dao.updateEntry(entry.withAmount(entry.grams + entry.step)); toPot(entry, -entry.step) }

    /** Sets an exact amount; calories and macros scale with it. */
    fun setAmount(entry: FoodEntry, amount: Float) = viewModelScope.launch {
        if (amount > 0f) { dao.updateEntry(entry.withAmount(amount)); toPot(entry, entry.grams - amount) }
    }

    fun restoreEntry(entry: FoodEntry) = viewModelScope.launch { insert(entry.copy(id = 0)) }

    /** "Keep it" on a food just removed: the very same row again. */
    fun putBack(entry: FoodEntry) = viewModelScope.launch { dao.deleteEntry(entry); insert(entry) }

    /** The ✓ on an Add food row, tapped again: takes back that one food, nothing else added since. */
    fun takeBack(food: FoodItem, since: Long) = viewModelScope.launch {
        dao.entriesIn(_day.value, _day.value)
            .filter { it.createdAt >= since && it.name == food.name && it.brand == food.brand }
            .minByOrNull { it.createdAt }?.let { remove(it) }
    }

    /** What's usually had about now, for the usual-time bubble ([com.mrboora.plate.data.UsualTime]). */
    suspend fun usualNow(now: java.time.ZonedDateTime = java.time.ZonedDateTime.now()): List<com.mrboora.plate.data.UsualTime.Food> = withContext(Dispatchers.Default) {
        val today = now.toLocalDate().toEpochDay()
        val saved = dao.allSaved()
        val food = foodOfRow(saved.associateBy { it.key })
        val hidden = avoided(saved)
        com.mrboora.plate.data.UsualTime.find(
            dao.entriesIn(today - com.mrboora.plate.data.UsualTime.BACK, today).filterNot { e -> food(e)?.let(hidden) ?: false }, now,
        )
    }

    /** The meal by the clock where they live: one rule for everything that isn't told a meal. */
    fun mealNow(): Meal = com.mrboora.plate.data.StartMeal.clock(java.time.LocalTime.now().hour, _country.value == "IN")

    /** Logs a past food again today, as it was; [undo] takes that one back. */
    fun logUsual(entry: FoodEntry, undo: Boolean) = viewModelScope.launch {
        val day = today()
        if (undo) dao.entriesIn(day, day).filter { it.name == entry.name && it.brand == entry.brand }.maxByOrNull { it.createdAt }?.let { remove(it) }
        else {
            dao.deleteEstimates(day)
            insert(entry.copy(id = 0, day = day, meal = mealNow(), createdAt = System.currentTimeMillis()))
        }
    }

    /** "Add another": the same food and amount, logged now. */
    fun duplicateEntry(entry: FoodEntry) = viewModelScope.launch { insert(entry.copy(id = 0, createdAt = System.currentTimeMillis())) }

    /** Move a logged food to another meal ("Change a food you logged", Dec 10). */
    fun moveEntry(entry: FoodEntry, meal: Meal) = viewModelScope.launch { dao.updateEntry(entry.copy(meal = meal)) }

    /** "When did you eat?" (board AteAt): the meal and the time of a logged food. */
    fun setWhen(entry: FoodEntry, meal: Meal, at: Long) = viewModelScope.launch { dao.updateEntry(entry.copy(meal = meal, createdAt = at)) }

    /** When [meal] is usually eaten, in minutes from midnight; null with too few days to say. */
    suspend fun usualTime(meal: Meal): Int? = withContext(Dispatchers.Default) {
        com.mrboora.plate.data.WhenEaten.usual(dao.entriesIn(today() - com.mrboora.plate.data.WhenEaten.BACK, today() - 1), meal)
    }

    /**
     * The food behind a logged row, for the How much sheet: its own sizes and words when it was saved
     * (name and brand), with numbers taken from the row itself so the sheet matches what was logged.
     */
    suspend fun foodFor(e: FoodEntry): FoodItem {
        val saved = dao.allSaved().firstOrNull { it.name == e.name && it.brand == e.brand }?.let { current(it) }
            ?: FoodCatalog.foods.firstOrNull { it.name == e.name }
        val base = saved?.let { com.mrboora.plate.data.CountedDish.asLogged(it, e) }
        val per = if (e.grams > 0f) (if (e.unit == "item") 1f / e.grams else 100f / e.grams) else 0f
        val item = e.unit == "item"
        return (base ?: FoodItem(e.name, e.brand, 0f, 0f, 0f, 0f, e.portion.takeIf { it > 0f } ?: e.grams)).copy(
            kcal100 = e.kcal * per, protein100 = e.protein * per, carbs100 = e.carbs * per, fat100 = e.fat * per,
            perItem = item,
            // Logged in ml: keep it a drink and count ml as they were logged.
            drink = e.unit == "ml",
            // A row from before 2.16.19 doesn't say what was missing: a 0 the food itself doesn't know is "–".
            unknown = "pcf".filter { it in e.unknown || base != null && it in base.unknown && (when (it) { 'p' -> e.protein; 'c' -> e.carbs; else -> e.fat }) == 0f },
        )
    }

    fun createFood(food: FoodItem) = viewModelScope.launch {
        dao.saveFood(food.toSaved(custom = true))
    }

    /** A food copied from a label, saved with its barcode, if it was scanned, so the next scan finds it. */
    fun createFromLabel(food: FoodItem, barcode: String) = viewModelScope.launch {
        dao.saveFood(food.toSaved(custom = true))
        com.mrboora.plate.data.Barcodes.remember(getApplication(), barcode, food.key)
    }

    // ---- Make-it-yourself (shake builder) ----

    /** The builder's ingredients by exact Health Canada name, with mixed berries and water worked out. */
    suspend fun mixIngredients(): Map<String, FoodItem> = withContext(Dispatchers.Default) {
        val names = (com.mrboora.plate.data.Mix.ALL_FRUITS + com.mrboora.plate.data.Mix.EXTRAS + com.mrboora.plate.data.Mix.ALL_BASES + com.mrboora.plate.data.Mix.TOPPINGS)
            .map { it.second }.toSet() + com.mrboora.plate.data.Mix.BERRY_PARTS + com.mrboora.plate.data.Mix.CRUST_FOODS + com.mrboora.plate.data.Templates.foodNames
        // Health Canada first; Plate's own list for things it lacks (paneer).
        val found = names.mapNotNull { n -> (canadian.byName(n) ?: FoodCatalog.foods.firstOrNull { it.name == n })?.let { n to it } }.toMap().toMutableMap()
        com.mrboora.plate.data.Mix.mixedBerries(com.mrboora.plate.data.Mix.BERRY_PARTS.mapNotNull { found[it] })
            ?.let { found[com.mrboora.plate.data.Mix.MIXED_BERRIES] = it }
        com.mrboora.plate.data.Mix.run { listOf(water, buffaloMilk, chaach) }.forEach { found[it.name] = it }
        found
    }

    /** Any Health Canada food as an ingredient (per 100 g, so restaurant items are left out). */
    suspend fun searchIngredients(query: String): List<FoodItem> =
        withContext(Dispatchers.Default) {
            val q = query.trim()
            // "aloo", "gajar": search the potato and the carrot, not look-alike words.
            val meal = com.mrboora.plate.data.Templates.MEAL
            val label = meal.aliases.firstOrNull { it.first == q.lowercase() }?.second
            val chip = meal.chips.firstOrNull { it.first == label }?.second?.let { mixIngredients()[it] }
            val own = chip?.takeIf { !it.name.contains("raw", true) }
            // "mooli" → radish: the twins list puts Health Canada's word first.
            val term = label?.lowercase() ?: twinGroups.firstOrNull { q.lowercase() in it }?.first() ?: q
            val found = com.mrboora.plate.data.CanadianFoods.cookedFirst(canadian.search(term, 60), term, canadian::groupOf)
            // Health Canada calls lauki "Gourd, white flowered", so our own name for it is the only way in.
            (listOfNotNull(own) + found).distinctBy { it.name }.take(12)
                .ifEmpty { listOfNotNull(chip?.copy(name = "$label, raw")) }
        }

    /** One food for a word in a typed line: a name with that very word before one that only has its letters ("rum" in "Crumpets"). */
    private fun mixFood(name: String): FoodItem? {
        val S = com.mrboora.plate.data.Spelling
        val q = S.listedAs(name) ?: name
        val found = canadian.search(q, 12)
        return found.firstOrNull { f -> S.words(q).all { S.startsWord(f.name.lowercase(), it.removeSuffix("s")) } } ?: found.firstOrNull()
    }

    /** Reads a homemade mix typed in plain English ("1 banana with 30 g berries and 400 ml milk"). */
    suspend fun parseMix(text: String): com.mrboora.plate.data.MixParser.Draft {
        val foods = mixIngredients()
        return withContext(Dispatchers.Default) {
            com.mrboora.plate.data.MixParser.parse(text, foods, ::mixFood, com.mrboora.plate.data.UserAliases.load(getApplication()))
        }
    }

    /** Remember (or forget, with null) what a word means for this user, e.g. "milk" → "Milk 3.25%". */
    fun rememberReading(word: String, label: String?) {
        if (label == null) com.mrboora.plate.data.UserAliases.forget(getApplication(), word)
        else com.mrboora.plate.data.UserAliases.remember(getApplication(), word, label)
    }

    /** The dish being saved, under the name it's kept by; its pot takes that name too ([cooked]). */
    private var keeping: kotlinx.coroutines.Deferred<FoodItem>? = null

    /** Saves the mix as one of your foods, never over another recipe with that name, and logs one glass of it. */
    fun saveMix(meal: Meal, food: FoodItem, count: Float = 1f): kotlinx.coroutines.Job {
        val named = viewModelScope.async { com.mrboora.plate.data.Mix.keepName(food, dao.allSaved()) }
        keeping = named
        return viewModelScope.launch {
            val kept = named.await()
            dao.saveFood(kept.toSaved(custom = true))
            addEntry(meal, kept, count)
        }
    }

    suspend fun fruitsHad(): Set<String> = withContext(Dispatchers.Default) { com.mrboora.plate.data.Mix.fruitsHad(dao.allSaved().map { it.name }) }

    /** For the builders' chips: the eight used most come first. */
    suspend fun ingredientUse(): Map<String, Int> = withContext(Dispatchers.Default) { com.mrboora.plate.data.Mix.uses(dao.allSaved().map { it.name to it.recipe }) }
    suspend fun foodsLogged(): Set<String> = withContext(Dispatchers.Default) { dao.allSaved().map { it.name }.toSet() }

    fun forgetFood(food: FoodItem) = viewModelScope.launch { dao.deleteFood(food.key) }

    private suspend fun rememberFood(food: FoodItem) {
        val existing = dao.savedFood(food.key)
        val kept = food.toSaved(custom = existing?.custom == true || food.source == FoodItem.Source.CUSTOM)
        // Logging it again from a place that doesn't carry the recipe mustn't lose it.
        dao.saveFood(if (kept.recipe.isEmpty() && existing != null) kept.copy(recipe = existing.recipe) else kept)
    }

    /** Redraws the home-screen widgets. */
    private fun refreshWidgets() = viewModelScope.launch { com.mrboora.plate.widget.PlateWidgets.updateAll(getApplication()) }

    /** kg or lb, cm or ft in, ml or fl oz: the phone's default until the user picks. */
    private val _units = MutableStateFlow(com.mrboora.plate.data.Units.load(app))
    val units: StateFlow<com.mrboora.plate.data.Units.Prefs> = _units
    fun setUnits(p: com.mrboora.plate.data.Units.Prefs) {
        com.mrboora.plate.data.Units.save(getApplication(), p)
        _units.value = p
        // The widgets and the shortcut say "+ Bottle 500 ml" or "+ Bottle 16.9 fl oz" too.
        com.mrboora.plate.widget.Shortcuts.publish(getApplication())
        refreshWidgets()
    }

    private val _waterContainers = MutableStateFlow(com.mrboora.plate.data.WaterContainers.load(app))
    val waterContainers: StateFlow<List<com.mrboora.plate.data.WaterContainers.Container>> = _waterContainers
    fun saveWaterContainers(list: List<com.mrboora.plate.data.WaterContainers.Container>) {
        com.mrboora.plate.data.WaterContainers.save(getApplication(), list)
        _waterContainers.value = com.mrboora.plate.data.WaterContainers.load(getApplication())
        com.mrboora.plate.widget.Shortcuts.publish(getApplication())
        refreshWidgets()
    }

    fun addWater(deltaMl: Int) = viewModelScope.launch {
        val d = _day.value
        val now = dao.waterNow(d)?.ml ?: 0
        dao.saveWater(Water(d, (now + deltaMl).coerceIn(0, 10_000)))
    }

    fun logWeight(kg: Float) = viewModelScope.launch { dao.saveWeight(WeightEntry(today(), kg)) }

    fun deleteWeight(entry: WeightEntry) = viewModelScope.launch { dao.deleteWeight(entry) }

    /** Spelling twins from assets (dal/daal, sabji/sabzi, roti/chapati). */
    private val twinGroups by lazy {
        runCatching { com.mrboora.plate.data.Spelling.parseTwins(getApplication<android.app.Application>().assets.open("spelling_twins.txt").bufferedReader().readLines()) }.getOrDefault(emptyList())
    }

    /** Premium: Canadian beers by brand and alias (assets/beer_canada.csv). */
    private val beers by lazy { com.mrboora.plate.data.BeerList(getApplication()) }

    suspend fun searchLocal(query: String): List<FoodItem> {
        val q = com.mrboora.plate.data.Numbers.ascii(query).trim()
        if (q.isEmpty()) return emptyList()
        val variants = listOfNotNull(com.mrboora.plate.data.Spelling.listedAs(q)) + com.mrboora.plate.data.Spelling.twins(q, twinGroups)
        val seen = HashSet<String>()
        // Your place's own foods first; one that only has the word in its English name comes a little lower.
        val local = withContext(Dispatchers.Default) { variants.map { v -> com.mrboora.plate.data.Packs.search(v, abroad = _country.value != "IN") } }
        val top = local.flatMap { it.foods.take(it.first) }.filter { seen.add(it.key) }
        val lower = local.flatMap { it.foods.drop(it.first) }.filter { seen.add(it.key) }
        val common = com.mrboora.plate.data.Spelling.fullNameOnly(searchCommon(q, variants, seen), q)
        val rest = com.mrboora.plate.data.Packs.withoutTwins(common, top + lower)
        return com.mrboora.plate.data.Packs.plainFirst(q, top, top + rest.take(PACK_AFTER) + lower + rest.drop(PACK_AFTER))
            .let { found -> com.mrboora.plate.data.Mix.sourdoughFirst(q, found) { canadian.byName(com.mrboora.plate.data.Mix.SOURDOUGH) } }
    }

    private suspend fun searchCommon(q: String, variants: List<String>, seen: HashSet<String>): List<FoodItem> {
        val spelled = com.mrboora.plate.data.Spelling.exactFirst(variants.flatMap { searchOne(it) }.filter { seen.add(it.key) }, variants)
        // After every real match: names that sound the same, words joined or split.
        val found = if (spelled.size >= 8) spelled else spelled + withContext(Dispatchers.Default) {
            val S = com.mrboora.plate.data.Spelling
            val mine = dao.allSaved().filter { S.sounds("${it.brand} ${it.name}", q) }.map { current(it) }
            val everyday = com.mrboora.plate.data.FoodCatalog.foods.filter { S.sounds(it.name, q) }
            (mine + everyday + restaurants.soundsLike(q).filter(::shown) + canadian.soundsLike(q)).filter { seen.add(it.key) }
        }
        if (!com.mrboora.plate.data.Premium.on.value || !packs.value.canada) return found
        // Brands first (Busch Ice, Keith's), Health Canada's plain beer after them (BrandSearch board).
        val brands = withContext(Dispatchers.Default) { beers.search(q) }.filter { seen.add(it.key) }
        if (brands.isEmpty()) return found
        val all = brands + found
        val generic = all.filter { it.origin == com.mrboora.plate.data.Sources.HEALTH_CANADA && "beer" in it.name.lowercase() && "root" !in it.name.lowercase() }.toSet()
        return all.filter { it !in generic } + generic
    }

    private suspend fun searchOne(q: String): List<FoodItem> {
        val saved = withContext(Dispatchers.Default) { dao.searchSaved(q).map(::current) }
        val keys = saved.map { it.key }.toMutableSet()
        val everyday = FoodCatalog.search(q).filter { keys.add(it.key) }
        val (chains, canada) = withContext(Dispatchers.Default) { restaurants.search(q).filter(::shown) to canadian.search(q) }
        // A vegetable dish, however it's named ("potato and carrot sabji", "aloo gajar ki sabzi",
        // "carrot potato stew"): a chart row with exactly those vegetables comes first.
        val dish = if (com.mrboora.plate.data.Templates.forText(q)?.reasoned == true) withContext(Dispatchers.Default) {
            val veg = com.mrboora.plate.data.HomeDish.vegetables(q)
            if (veg.isEmpty()) emptyList() else restaurants.search(veg.joinToString(" ").lowercase())
                .filter { com.mrboora.plate.data.HomeDish.vegetables(it.name).toSet() == veg.toSet() }
        } else emptyList()
        val rest = saved + chains.filter { keys.add(it.key) } + everyday + canada.filter { keys.add(it.key) }
        val found = dish.filter { keys.add(it.key) } + com.mrboora.plate.data.MyFoods.namedFirst(q, rest)
        if (!com.mrboora.plate.data.Premium.on.value) return found
        // Home dishes, promised on the premium page but never searched before (Dec 28).
        return found + withContext(Dispatchers.Default) { com.mrboora.plate.data.DishPack.search(q, homeDishes(com.mrboora.plate.data.DishPack::searched), found + packs.value.foods.map { it.food }) }.filter { keys.add(it.key) }
    }

    /**
     * What the day being filled in must still leave room for, [meal] included. A past day is over: a snack
     * leaves room only for the meals not logged there, whatever the time is now.
     */
    private fun stillOn(day: Long, meal: Meal, eaten: List<FoodEntry>): Set<Meal> = com.mrboora.plate.data.HomemadeAmount.still(
        meal, eaten.filter { it.unit != com.mrboora.plate.data.MissedDays.UNIT }.map { it.meal }.toSet(), if (day == today()) java.time.LocalTime.now().hour else 0, _country.value == "IN",
    )

    /** The aim of the day being filled in: today's with its workouts, or the one a past day had. */
    private suspend fun aimOn(day: Long, prof: Profile): Targets =
        if (day == today()) aimsOf(prof, workouts = dao.workouts(day).first()).today else targetsOn(day) ?: aimsOf(prof).regular

    /** "How much did you have?" for a homemade dish: the last amount and what fits the rest of [meal]'s day. */
    suspend fun homemadeHelp(food: FoodItem, meal: com.mrboora.plate.data.Meal): com.mrboora.plate.data.HomemadeHelp = withContext(Dispatchers.Default) {
        val H = com.mrboora.plate.data.HomemadeAmount
        val t = today()
        // Yesterday filled in this morning is measured against yesterday.
        val d = _day.value
        val last = dao.lastOf(food.name, food.brand)?.takeIf { it.day >= t - com.mrboora.plate.data.UsualAmount.DAYS }
        val p = dao.profile().first()
        val counted = com.mrboora.plate.data.CountedDish.of(food) != null
        val (fits, left) = p?.takeUnless(Nutrition::noTarget)?.let { prof ->
            val kg = currentWeight.value ?: prof.weightKg
            val target = aimOn(d, prof.copy(weightKg = kg)).kcal
            val entries = dao.entriesIn(d - H.WINDOW_DAYS, d)
            val logged = entries.filter { it.day == d }.sumOf { it.kcal.toDouble() }.toFloat()
            val shares = H.shares(entries, d, com.mrboora.plate.data.Forecast.halfLoggedBelow(prof, kg))
            val still = stillOn(d, meal, entries.filter { it.day == d })
            H.fits(food, target, logged, meal, shares, still) to H.budget(target, logged, meal, shares, still)
        } ?: (null to null)
        com.mrboora.plate.data.HomemadeHelp(
            lastGrams = last?.let { if (it.unit == "item") it.grams * food.servingG else it.grams }?.let { (it / 5f).roundToInt() * 5f },
            lastWhen = last?.let { H.whenLabel(it.day, it.meal, t) }.orEmpty(),
            fitsGrams = fits,
            lastCount = last?.takeIf { counted }?.let { if (it.unit == "item") it.grams else com.mrboora.plate.data.CountedDish.countOf(it.grams, food.servingG) },
            kcalLeft = left, kcalEach = food.kcal100,
        )
    }

    /** Plate's home dishes (dish pack 1, premium), one portion each. */
    private val dishPack by lazy { com.mrboora.plate.data.DishPack(getApplication()) }

    /** One portion of each home dish, with vitamins and minerals from its Health Canada ingredients. */
    @Volatile private var dishPortionsCache: List<FoodItem>? = null
    private fun dishPortions(): List<FoodItem> = dishPortionsCache ?: dishPack.all()
        .map { d -> d.portion(potMicros = d.potMicros { canadian.byName(it) }) }
        .also { dishPortionsCache = it }

    /** Home dishes that are [right] for a place in the app; the rest stay for what's already in the diary. */
    private fun homeDishes(right: (com.mrboora.plate.data.DishPack.Dish) -> Boolean): List<FoodItem> =
        dishPack.all().filter(right).map { it.name to it.region }.toSet().let { ok -> dishPortions().filter { (it.name to it.brand) in ok } }

    /** The home recipe a dish portion came from, for "What you need" on its sheet (2.16.8 test). */
    suspend fun recipeOf(food: FoodItem): com.mrboora.plate.data.DishPack.Dish? = withContext(Dispatchers.Default) {
        dishPack.all().firstOrNull { it.name == food.name && it.region == food.brand }
    }

    /** Whether [food] is anywhere in the diary, so a dish logged before isn't called "New for you". */
    suspend fun eatenBefore(food: FoodItem): Boolean = dao.lastOf(food.name, food.brand) != null

    /**
     * "Not sure what to make?" for [meal] (premium, Dec 15): leftovers, your usual plates, then
     * home dishes, sized to what's left of the day being filled in. Worked out from the diary on the phone.
     */
    suspend fun mealIdeas(meal: Meal): List<com.mrboora.plate.data.MealIdeas.Idea> = withContext(Dispatchers.Default) {
        val I = com.mrboora.plate.data.MealIdeas
        val H = com.mrboora.plate.data.HomemadeAmount
        val t = today()
        val d = _day.value
        val now = System.currentTimeMillis()
        val history = dao.entriesIn(t - I.HISTORY_DAYS, t)
        val saved = dao.allSaved()
        val food = foodOfRow(saved.associateBy { it.key })
        val prof = dao.profile().first()
        var budget: Float? = null
        var proteinLow = false
        if (prof != null && !Nutrition.noTarget(prof)) {
            val kg = currentWeight.value ?: prof.weightKg
            val targets = aimOn(d, prof.copy(weightKg = kg))
            val todays = if (d >= t - I.HISTORY_DAYS) history.filter { it.day == d } else dao.entriesIn(d, d)
            val logged = todays.sumOf { it.kcal.toDouble() }.toFloat()
            val shares = H.shares(history, t, com.mrboora.plate.data.Forecast.halfLoggedBelow(prof, kg))
            budget = I.budget(targets.kcal, logged, meal, shares, stillOn(d, meal, todays))
            // Low on protein: less of the day's protein than of its calories so far.
            val p = todays.sumOf { it.protein.toDouble() }.toFloat()
            proteinLow = targets.proteinG > 0 && targets.kcal > 0 && p / targets.proteinG < logged / targets.kcal - 0.1f
        }
        val pots = com.mrboora.plate.data.Leftovers.active(com.mrboora.plate.data.Leftovers.load(getApplication()), now)
        I.rank(
            meal, history, com.mrboora.plate.data.Leftovers.asIdeaPots(pots),
            homeDishes(com.mrboora.plate.data.DishPack::complete), food, budget, proteinLow, now, hidden = avoided(saved),
        )
    }

    /**
     * What "Foods I don't eat" hides, by what a food is made of. Used by every place that suggests a
     * food, so an allergy can't be suggested anywhere. Search still finds everything.
     */
    private fun avoided(saved: List<com.mrboora.plate.data.SavedFood>): (FoodItem) -> Boolean = avoidFilter(saved)?.let { it::hides } ?: { false }

    /** The quiet lines on Add food (board HasDairy); null when there is nothing the person doesn't eat. */
    suspend fun avoids(): com.mrboora.plate.data.FoodsIDontEat.Avoids? = withContext(Dispatchers.Default) {
        val filter = avoidFilter(dao.allSaved()) ?: return@withContext null
        val D = com.mrboora.plate.data.FoodsIDontEat
        val avoid = _nutrientSettings.value.avoid
        com.mrboora.plate.data.FoodsIDontEat.Avoids(filter::dairyLine, D.allergic(avoid, D.milkAllergy(getApplication())), D.expand(avoid, avoidTags).map { it.tag }.toSet())
    }

    private fun avoidFilter(saved: List<com.mrboora.plate.data.SavedFood>): com.mrboora.plate.data.FoodsIDontEat.Filter? {
        val tags = com.mrboora.plate.data.FoodsIDontEat.expand(_nutrientSettings.value.avoid, avoidTags)
        if (tags.isEmpty()) return null
        val recipes = saved.filter { it.recipe.isNotBlank() }.associateBy { it.key }
        return com.mrboora.plate.data.FoodsIDontEat.Filter(
            tags, canadian::groupOf, { name -> dishPack.all().firstOrNull { it.name == name } },
            { com.mrboora.plate.data.Packs.state.value.foods }, { key -> recipes[key]?.let { com.mrboora.plate.data.Recipe.decode(it.recipe) } },
        )
    }

    /** A diary row's food: the saved food if there is one, else the row itself (per unit eaten). */
    private fun foodOfRow(saved: Map<String, com.mrboora.plate.data.SavedFood>): (FoodEntry) -> FoodItem? = { e ->
        saved[e.name.trim().lowercase() + "|" + e.brand.trim().lowercase()]?.let(::current)
            ?: if (e.grams <= 0f) null else if (e.unit == "item") FoodItem(e.name, e.brand, e.kcal / e.grams, e.protein / e.grams, e.carbs / e.grams, e.fat / e.grams, 1f, perItem = true)
            else FoodItem(e.name, e.brand, e.kcal / e.grams * 100f, e.protein / e.grams * 100f, e.carbs / e.grams * 100f, e.fat / e.grams * 100f, e.grams)
    }

    /** "Your favourites" (Repeat board, premium): your three most usual plates for [meal], at your usual size. */
    suspend fun favourites(meal: Meal): List<com.mrboora.plate.data.MealIdeas.Idea> = favouriteListing(meal).shown.take(3)

    /** Every usual plate for [meal] with the person's edits, for the "More" sheet (board FavMore). */
    suspend fun favouriteListing(meal: Meal): com.mrboora.plate.data.Favourites.Listing = withContext(Dispatchers.Default) {
        val I = com.mrboora.plate.data.MealIdeas
        val t = today()
        val real = I.realHistory(dao.entriesIn(t - I.HISTORY_DAYS, t))
        val saved = dao.allSaved()
        val hidden = avoided(saved)
        val all = I.usualPlates(real, meal, food = foodOfRow(saved.associateBy { it.key }))
            .filter { (parts, _) -> parts.none { hidden(it.food) } }
            .sortedWith(compareByDescending<Pair<List<com.mrboora.plate.data.MealIdeas.Part>, Int>> { it.second }.thenBy { I.nameOf(it.first) })
            .map { (parts, _) -> com.mrboora.plate.data.MealIdeas.Idea(I.nameOf(parts), com.mrboora.plate.data.MealIdeas.Kind.USUAL, parts, parts, false, "your usual") }
        com.mrboora.plate.data.Favourites.apply(meal, all, com.mrboora.plate.data.Favourites.load(getApplication()))
    }

    /** The Add food tab's picture for [hour] (index into [com.mrboora.plate.data.AddHabit.ICON]). */
    suspend fun addIcon(hour: Int): Int = withContext(Dispatchers.Default) {
        val t = today()
        com.mrboora.plate.data.AddHabit.iconFor(dao.entriesIn(t - com.mrboora.plate.data.AddHabit.DAYS, t), hour)
    }

    /** The Nutrients card's own settings: what the multivitamin counted from each day on, and foods not eaten. */
    data class NutrientSettings(val multi: com.mrboora.plate.data.Multivitamin.Log, val avoid: Set<String>, val ownBottle: Boolean = false)
    val multivitamin: Map<String, Float> by lazy {
        getApplication<Application>().assets.open("multivitamin.csv").bufferedReader().useLines { com.mrboora.plate.data.Multivitamin.parse(it) }
    }
    private val _nutrientSettings = MutableStateFlow(
        NutrientSettings(
            com.mrboora.plate.data.Multivitamin.load(app, multivitamin), com.mrboora.plate.data.FoodsIDontEat.chosen(app),
            com.mrboora.plate.data.Multivitamin.bottle(app) != null,
        ),
    )
    val nutrientSettings: StateFlow<NutrientSettings> = _nutrientSettings

    private val driRows by lazy {
        getApplication<Application>().assets.open("dri_targets.csv").bufferedReader().useLines { com.mrboora.plate.data.NutrientGoals.parse(it) }
    }
    val avoidTags by lazy {
        getApplication<Application>().assets.open("foods_i_dont_eat.csv").bufferedReader().useLines { com.mrboora.plate.data.FoodsIDontEat.parse(it) }
    }

    /** The person's own targets by age and sex, with saturated fat from today's kcal target. */
    fun nutrientGoals(kcal: Int): com.mrboora.plate.data.NutrientGoals {
        val p = (profileState.value as? ProfileState.Ready)?.profile ?: return com.mrboora.plate.data.NutrientGoals.LABEL
        return com.mrboora.plate.data.NutrientGoals.forPerson(driRows, p.sex, p.age, kcal, india = _country.value == "IN")
    }

    /** What the multivitamin adds on [day], or nothing. */
    fun multiOn(day: Long): Map<String, Float> =
        _nutrientSettings.value.multi.on(day)

    /** What's on the bottle: the person's own, or the common adult one. */
    fun bottle(): Map<String, Float> = com.mrboora.plate.data.Multivitamin.bottle(getApplication()) ?: multivitamin

    fun setMultivitamin(on: Boolean) {
        countFromToday(if (on) bottle() else emptyMap())
    }

    /** "Save my multivitamin": counts from today; older days keep what they counted. */
    fun saveBottle(amounts: Map<String, Float>) {
        com.mrboora.plate.data.Multivitamin.saveBottle(getApplication(), amounts)
        countFromToday(amounts)
        _nutrientSettings.value = _nutrientSettings.value.copy(ownBottle = true)
    }

    private fun countFromToday(amounts: Map<String, Float>) {
        val log = _nutrientSettings.value.multi.change(today(), amounts)
        com.mrboora.plate.data.Multivitamin.save(getApplication(), log)
        _nutrientSettings.value = _nutrientSettings.value.copy(multi = log)
    }

    fun setAvoid(tags: Set<String>) {
        com.mrboora.plate.data.FoodsIDontEat.save(getApplication(), tags)
        _nutrientSettings.value = _nutrientSettings.value.copy(avoid = tags)
    }

    /** "All nutrients" for 7 or 30 days ending today (board NutriLite). */
    suspend fun nutrientRange(days: Int, goals: com.mrboora.plate.data.NutrientGoals): com.mrboora.plate.data.NutrientsDay.Range = withContext(Dispatchers.Default) {
        val t = today()
        val find = microSource(dao.allSaved())
        com.mrboora.plate.data.NutrientsDay.range(dao.entriesIn(t - days + 1, t).map { com.mrboora.plate.data.MicroFill.fill(it, canadian::byName, find) }, t, days, goals, ::multiOn)
    }

    /** Each logged day's nutrients from [from] to [to], for Progress. */
    suspend fun nutrientDays(from: Long, to: Long): Map<Long, com.mrboora.plate.data.NutrientsDay.DayInfo> = withContext(Dispatchers.Default) {
        val find = microSource(dao.allSaved())
        com.mrboora.plate.data.NutrientsDay.days(dao.entriesIn(from, to).map { com.mrboora.plate.data.MicroFill.fill(it, canadian::byName, find) }, ::multiOn)
    }

    /**
     * One tip from the person's own foods at their usual amount for [m], kept the same all day
     * while it still fits (nutrition rule, Dec 6).
     */
    suspend fun nutrientTip(
        m: com.mrboora.plate.data.Micro, t: com.mrboora.plate.data.NutrientsDay.Today, kcalLeft: Float, goals: com.mrboora.plate.data.NutrientGoals,
    ): com.mrboora.plate.data.NutrientsDay.Tip? = withContext(Dispatchers.Default) {
        val N = com.mrboora.plate.data.NutrientsDay
        val now = System.currentTimeMillis()
        val day = today()
        val recent = dao.entriesIn(day - 1, day).filter { now - it.createdAt < 3 * 3_600_000L }.map { "${it.name.trim().lowercase()}|${it.brand.trim().lowercase()}" }.toSet()
        val saved = dao.allSaved()
        val hidden = avoided(saved)
        val foods = saved.map { it.toItem() }.filter { it.micros.isNotEmpty() }
            .filter { f -> !hidden(f) }
            .map { f ->
            f to (dao.lastOf(f.name, f.brand)?.takeIf { it.grams > 0f }?.grams ?: com.mrboora.plate.data.Portions.usual(f).second)
        }
        val prefs = getApplication<android.app.Application>().getSharedPreferences("plate_nutrients", android.content.Context.MODE_PRIVATE)
        val kept = prefs.getString("tip ${m.key}", "").orEmpty().split('\t')
        if (kept.size == 3 && kept[0] == day.toString() && kept[1] == m.key) {
            foods.firstOrNull { it.first.key == kept[2] }?.let { one -> N.tip(m, t, listOf(one), kcalLeft, g = goals)?.let { return@withContext it } }
        }
        N.tip(m, t, foods, kcalLeft, recent, goals)?.also { prefs.edit().putString("tip ${m.key}", "$day\t${m.key}\t${it.food.key}").apply() }
    }

    /** Saves the person's edit to one favourite (prefs only; the log doesn't change). */
    fun saveFavourite(key: String, edit: com.mrboora.plate.data.Favourites.Edit) {
        val F = com.mrboora.plate.data.Favourites
        val app = getApplication<android.app.Application>()
        F.save(app, F.load(app) + (key to edit))
    }

    /** Last night's dinner as it was logged, for "Leftovers from last night?"; empty if nothing was logged. */
    suspend fun lastNight(): List<com.mrboora.plate.data.MealIdeas.Part> = withContext(Dispatchers.Default) {
        val t = today()
        val saved = dao.allSaved()
        val food = foodOfRow(saved.associateBy { it.key })
        val hidden = avoided(saved)
        val rows = dao.entriesIn(t - 1, t - 1).filter { it.meal == Meal.DINNER && it.unit != com.mrboora.plate.data.MissedDays.UNIT && it.grams > 0f }
        val I = com.mrboora.plate.data.MealIdeas
        rows.mapNotNull { e -> food(e)?.let { com.mrboora.plate.data.MealIdeas.Part(it, I.weighed(e, it).grams) } }
            // Part of a dinner isn't the dinner: one food you don't eat hides it all.
            .takeIf { I.isDinner(it) && it.none { p -> hidden(p.food) } }.orEmpty()
    }

    /** "Clear leftovers": the pot is gone at once. */
    fun clearLeftover(food: FoodItem) {
        val L = com.mrboora.plate.data.Leftovers
        val app = getApplication<android.app.Application>()
        L.save(app, L.clear(L.load(app), food))
    }

    /** Logs every part of an idea; a leftover uses up its portions. */
    fun addIdea(meal: Meal, idea: com.mrboora.plate.data.MealIdeas.Idea, parts: List<com.mrboora.plate.data.MealIdeas.Part>) {
        parts.forEach { p -> addEntry(meal, p.food, p.amount, remember = idea.kind != com.mrboora.plate.data.MealIdeas.Kind.LEFTOVER) }
    }

    /** A pot made for [portions] sittings, [eaten] of them logged now: the rest are leftovers for 48 h. */
    fun cooked(portion: FoodItem, portions: Int, eaten: Float) {
        val L = com.mrboora.plate.data.Leftovers
        val app = getApplication<android.app.Application>()
        // Called right after saveMix, whose addEntry takes off what was eaten now: start the pot full.
        val named = keeping
        viewModelScope.launch {
            val kept = named?.await()?.takeIf { it.copy(name = portion.name) == portion } ?: portion
            L.save(app, L.cooked(L.load(app), kept, portions.toFloat(), 0f, System.currentTimeMillis()))
        }
    }

    /** Your saved and homemade foods matching any of the typed words, for "Made by you" on top. */
    suspend fun searchMine(query: String): List<FoodItem> = withContext(Dispatchers.Default) {
        // Only what you made: a Health Canada food you once logged isn't "made by you" (beer search, Dec 11).
        val own = dao.allSaved().filter { it.custom }
        val foods = mixIngredients()
        val aliases = com.mrboora.plate.data.UserAliases.load(getApplication())
        val same = com.mrboora.plate.data.MyFoods.sameMeal(query, own) { text ->
            com.mrboora.plate.data.MixParser.parse(text, foods, ::mixFood, aliases)
        }
        (same + com.mrboora.plate.data.MyFoods.search(query, own)).distinct().map(::current)
    }

    /** One of your own foods that a request is asking for, so you can log yours instead. */
    suspend fun alreadyHave(restaurant: String, item: String): FoodItem? = withContext(Dispatchers.Default) {
        com.mrboora.plate.data.MyFoods.alreadyHave(restaurant, item, dao.allSaved())?.let(::current)
    }

    /** "Yours · usual around lunch" on Add food: your foods and dishes, the ones you have at [meal] first. */
    suspend fun yours(meal: Meal): List<com.mrboora.plate.data.Yours.Row> = withContext(Dispatchers.Default) {
        val t = today()
        com.mrboora.plate.data.Yours.rows(
            dao.allSaved().sortedByDescending { it.lastUsed }.map(::current),
            dao.entriesIn(t - com.mrboora.plate.data.Yours.DAYS, t), meal,
        )
    }

    /** The meal Add food opens on for the day on show, and why. */
    suspend fun startMeal(): com.mrboora.plate.data.StartMeal.Start = withContext(Dispatchers.Default) {
        val t = today(); val day = _day.value
        val entries = dao.entriesIn(t - com.mrboora.plate.data.StartMeal.BACK, t) + if (day < t - com.mrboora.plate.data.StartMeal.BACK) dao.entriesIn(day, day) else emptyList()
        com.mrboora.plate.data.StartMeal.of(entries, day, java.time.ZonedDateTime.now(), _country.value == "IN")
    }

    /** The amount each food you've had is offered at, for [meal]. */
    suspend fun usualAmounts(meal: Meal): com.mrboora.plate.data.UsualAmount = withContext(Dispatchers.Default) {
        val t = today()
        com.mrboora.plate.data.UsualAmount(dao.entriesIn(t - com.mrboora.plate.data.UsualAmount.DAYS, t), meal)
    }

    /** How much of [food] was logged last time, in the unit it's measured in now. Too long ago is no longer "last time". */
    suspend fun lastAmount(food: FoodItem): Float? = withContext(Dispatchers.Default) {
        dao.lastOf(food.name, food.brand)?.takeIf { it.unit == com.mrboora.plate.data.UsualAmount.unit(food) && it.day >= today() - com.mrboora.plate.data.UsualAmount.DAYS }?.grams
    }

    /** The milks to switch between on the amount screen: yours, most logged first, then Health Canada's, or in India the kinds sold there. */
    private val families by lazy { com.mrboora.plate.data.FoodFamilies.load(getApplication()) }

    /** The kinds to switch between on the amount sheet: milk, or any family with two or more on the phone. */
    suspend fun milkKinds(food: FoodItem): List<Pair<String, FoodItem>>? = withContext(Dispatchers.Default) {
        val counts = dao.timesLogged().first().associate { it.name to it.n }
        val mine = dao.allSaved().filter { it.name.contains("milk", ignoreCase = true) || it.name.contains("doodh", ignoreCase = true) }.map(::current)
            .sortedByDescending { counts["${it.brand.trim()}|${it.name.trim()}".lowercase()] ?: 0 }
        com.mrboora.plate.data.MilkKinds.of(food, mine, canadian::byName, india = _country.value == "IN")
            ?: families.of(food, canadian::byName)
    }

    suspend fun searchOnline(query: String): Result<List<FoodItem>> = runCatching { com.mrboora.plate.data.OnlineFoods.search(query, _country.value, _extraCountry.value) }

    suspend fun lookupBarcode(code: String): Result<FoodItem?> = runCatching {
        // Your own food from the label first, then Open Food Facts.
        com.mrboora.plate.data.Barcodes.keyFor(getApplication(), code)?.let { k -> dao.savedFood(k)?.let(::current) } ?: OpenFoodFacts.barcode(code)
    }

    fun resetAll() = viewModelScope.launch {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            PlateDatabase.get(getApplication()).clearAllTables()
            com.mrboora.plate.data.Selfies.deleteAll(getApplication())
            com.mrboora.plate.data.Selfies.setLocked(getApplication(), false)
            com.mrboora.plate.data.Selfies.setReminder(getApplication(), false)
            com.mrboora.plate.data.StartWeight.clear(getApplication())
            // Also what's about the person but kept outside the diary (audit, Dec 28).
            listOf("plate_week_burn", "plate_burn", "plate_counted", "plate_nutrients", "plate_annapurna", com.mrboora.plate.data.MissedWords.PREFS,
                // Pots, favourites, requests, scanned barcodes, typed menu calories, skipped days, remembered words.
                "plate_leftovers", "plate_favourites", "plate_requests", "plate_barcodes", "eat_out_menu", "plate_missed_days", com.mrboora.plate.data.DayAnswers.PREFS, "dhaba_had", "plate_aliases").forEach {
                getApplication<Application>().getSharedPreferences(it, android.content.Context.MODE_PRIVATE).edit().clear().commit()
            }
        }
        _weekBurn.value = com.mrboora.plate.data.WeekBurn.load(getApplication())
        _extras.value = emptyMap()
        _dayAims.value = emptyMap()
        _skippedDays.value = emptySet()
        _dayAnswers.value = emptyMap()
        _missedWords.value = emptyList()
        reloadRequests()
        _steps.value = null
        _offer.value = null
        _seen.value = null
        _burnFactor.value = 1f
        com.mrboora.plate.data.CountedDish.load(getApplication())
        _nutrientSettings.value = NutrientSettings(com.mrboora.plate.data.Multivitamin.load(getApplication(), multivitamin), emptySet())
        refreshWidgets()
        refreshSelfies()
    }

    // ---- Selfie of the day ----------------------------------------------------------------

    private val _selfieDays = kotlinx.coroutines.flow.MutableStateFlow<List<Long>>(emptyList())
    /** Days with a selfie, oldest first. */
    val selfieDays: kotlinx.coroutines.flow.StateFlow<List<Long>> = _selfieDays

    /** Bumped whenever a selfie changes, so pictures on screen reload. */
    private val _selfieVersion = kotlinx.coroutines.flow.MutableStateFlow(0)
    val selfieVersion: kotlinx.coroutines.flow.StateFlow<Int> = _selfieVersion

    /** With the lock on: true once the phone's screen lock was confirmed, until Plate leaves the screen. */
    private val _selfiesUnlocked = kotlinx.coroutines.flow.MutableStateFlow(false)
    val selfiesUnlocked: kotlinx.coroutines.flow.StateFlow<Boolean> = _selfiesUnlocked
    fun unlockSelfies() { _selfiesUnlocked.value = true }
    fun lockSelfies() { _selfiesUnlocked.value = false }

    fun refreshSelfies() = viewModelScope.launch {
        _selfieDays.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.mrboora.plate.data.Selfies.days(getApplication())
        }
        _selfieVersion.value++
    }

    /** Saves the camera's photo, or [picked] from the gallery, as [day]'s selfie. */
    fun saveSelfie(day: Long, picked: android.net.Uri? = null, done: (Boolean) -> Unit = {}) = viewModelScope.launch {
        val ok = if (picked == null) com.mrboora.plate.data.Selfies.saveCapture(getApplication(), day)
        else com.mrboora.plate.data.Selfies.save(getApplication(), picked, day)
        refreshSelfies()
        done(ok)
    }

    fun deleteSelfie(day: Long) = viewModelScope.launch {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.mrboora.plate.data.Selfies.delete(getApplication(), day) }
        refreshSelfies()
    }

    // Declared after the selfie state above, so it exists when this runs.
    init {
        refreshSelfies()
        // Whenever today's food or water changes in the app, the home-screen widgets follow.
        viewModelScope.launch {
            combine(dao.entries(today()), dao.water(today())) { e, w -> e.sumOf { it.kcal.toDouble() } to (w?.ml ?: 0) }
                .distinctUntilChanged()
                .collect { com.mrboora.plate.widget.PlateWidgets.updateAll(getApplication()) }
        }
    }

    private fun FoodItem.toSaved(custom: Boolean) = SavedFood(
        key, name.trim(), brand.trim(), kcal100, protein100, carbs100, fat100, servingG, custom,
        System.currentTimeMillis(), perItem, estimated, servingLabel, drink,
        com.mrboora.plate.data.Micro.encode(micros), recipe?.encode().orEmpty(), unknown, quality,
    )

    companion object {
        /** Where pack foods found only by their English name go: after this many of the common ones. */
        private const val PACK_AFTER = 5
        fun today(): Long = LocalDate.now().toEpochDay()
    }
}
