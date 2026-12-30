package dev.johnoreilly.galwaybus

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.johnoreilly.galwaybus.account.Account
import dev.johnoreilly.galwaybus.account.AccountError
import dev.johnoreilly.galwaybus.account.AccountResult
import dev.johnoreilly.galwaybus.account.AccountService
import dev.johnoreilly.galwaybus.account.FavouritesSync
import dev.johnoreilly.galwaybus.account.SignInProvider
import dev.johnoreilly.galwaybus.location.LocationProvider
import dev.johnoreilly.galwaybus.location.LocationResult
import dev.johnoreilly.galwaybus.location.NearbyStop
import dev.johnoreilly.galwaybus.location.UserLocation
import dev.johnoreilly.galwaybus.location.nearestTo
import dev.johnoreilly.galwaybus.map.MapPoint
import dev.johnoreilly.galwaybus.map.toImageBitmap
import dev.johnoreilly.galwaybus.map.toMapPoints
import dev.johnoreilly.galwaybus.model.BusLocation
import dev.johnoreilly.galwaybus.model.DepartureTime
import dev.johnoreilly.galwaybus.model.FavouriteStop
import dev.johnoreilly.galwaybus.model.Route
import dev.johnoreilly.galwaybus.model.Stop
import dev.johnoreilly.galwaybus.scan.StopMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** State of the "stops near me" screen. */
sealed interface NearbyState {
    data object Idle : NearbyState
    data object Loading : NearbyState
    /** A device fix was obtained; [nearbyStops] are ordered around [location]. */
    data class Located(val location: UserLocation) : NearbyState
    /** Location permission was refused. */
    data object PermissionDenied : NearbyState
    /** No device fix (e.g. desktop); [nearbyStops] fall back to Galway city centre. */
    data object Unavailable : NearbyState
}

/**
 * One stop's departures as last fetched. A failed fetch keeps [departures] from before it, and is
 * told apart from a stop that really has nothing due: null means nothing has ever arrived.
 */
data class StopBoard(
    val departures: List<DepartureTime>? = null,
    /** The latest fetch failed; the next successful one clears it. */
    val failed: Boolean = false,
    /** When [departures] was fetched. */
    val updatedMs: Long? = null,
    /** The live feed is down and [departures] are the timetable's times alone. */
    val timetableOnly: Boolean = false
) {
    /** The board after a fetch that returned [fetched], or null if it failed. */
    internal fun after(fetched: GalwayBusRepository.StopDepartures?): StopBoard =
        if (fetched != null) StopBoard(
            fetched.times,
            updatedMs = nowEpochMilliseconds(),
            // Early in an outage the backend still sends the last delays it knew.
            timetableOnly = isMeaningfullyStale(fetched.stale, fetched.staleSeconds) &&
                fetched.times.isNotEmpty() && fetched.times.none { it.isLive }
        ) else copy(failed = true)
}

class GalwayBusViewModel(
    private val repository: GalwayBusRepository,
    private val autoRefreshIntervalMs: Long = 30_000L,
    /** Sign-in, on platforms that have it. */
    private val accounts: AccountService? = null,
    /** Crash reports and usage statistics, on platforms that have them. */
    private val diagnostics: Diagnostics? = null
) : ViewModel() {

    private val _routes = MutableStateFlow<List<Route>>(emptyList())
    val routes: StateFlow<List<Route>> = _routes.asStateFlow()

    var selectedRouteNum by mutableStateOf<String?>(null)
        private set

    /** In-app UI language override (BCP-47 tag, e.g. "en"/"ga"); null follows the device locale. */
    var appLanguage: String? by mutableStateOf(readPref(LANGUAGE_PREF_KEY)?.ifBlank { null })
        private set

    fun selectAppLanguage(tag: String?) {
        appLanguage = tag
        writePref(LANGUAGE_PREF_KEY, tag ?: "")
    }

    /** UI theme override; defaults to following the system. */
    var themeMode: ThemeMode by mutableStateOf(
        readPref(THEME_PREF_KEY)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
    )
        private set

    fun selectThemeMode(mode: ThemeMode) {
        themeMode = mode
        writePref(THEME_PREF_KEY, mode.name)
    }

    /**
     * True when the feed has been unreachable long enough to be worth telling someone. Both bus
     * maps read the same /bus.json (one cached fetch behind the repository), so one flag covers
     * both — the UI uses it to say the feed is down rather than implying no buses are running.
     *
     * The backend polls NTA about as often as its rate limit allows, so a single missed poll is
     * routine, not an outage — flagging every one of those made the "not live" chip flap on and
     * off during ordinary rate-limiting. [isMeaningfullyStale] only trips it once the served data
     * is actually old enough to matter, or its age is unknown (no fallback existed at all, which
     * is worse, not better).
     */
    private val _busFeedStale = MutableStateFlow(false)
    val busFeedStale: StateFlow<Boolean> = _busFeedStale.asStateFlow()

    private val _busPositions = MutableStateFlow<List<BusLocation>>(emptyList())
    val busPositions: StateFlow<List<BusLocation>> = _busPositions.asStateFlow()

    private val _routeStops = MutableStateFlow<List<List<Stop>>>(emptyList())
    val routeStops: StateFlow<List<List<Stop>>> = _routeStops.asStateFlow()

    // Road geometry per direction for the selected route, index-aligned with routeStops, and the
    // tracked trip's own line (which can be a variant of its direction's).
    private val _routeShapes = MutableStateFlow<List<List<MapPoint>>>(emptyList())
    val routeShapes: StateFlow<List<List<MapPoint>>> = _routeShapes.asStateFlow()

    private val _trackedShape = MutableStateFlow<List<MapPoint>>(emptyList())
    val trackedShape: StateFlow<List<MapPoint>> = _trackedShape.asStateFlow()

    // One vehicle picked out of the several running a route, so the route map can show that trip's
    // own path and times rather than the direction's generic line.
    var selectedRouteBus by mutableStateOf<BusLocation?>(null)
        private set

    private val _selectedBusShape = MutableStateFlow<List<MapPoint>>(emptyList())
    val selectedBusShape: StateFlow<List<MapPoint>> = _selectedBusShape.asStateFlow()

    private val _directionHeadsigns = MutableStateFlow<List<String>>(emptyList())
    val directionHeadsigns: StateFlow<List<String>> = _directionHeadsigns.asStateFlow()

    var selectedDirection by mutableStateOf(0)
        private set

    var isLoadingPositions by mutableStateOf(false)
        private set

    var isRefreshing by mutableStateOf(false)
        private set

    var lastUpdatedEpochMs by mutableStateOf<Long?>(null)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    var selectedStopRef by mutableStateOf<String?>(null)
        private set

    private val _stopDepartures = MutableStateFlow(StopBoard())
    val stopDepartures: StateFlow<StopBoard> = _stopDepartures.asStateFlow()

    // ── Favourites ──────────────────────────────────────────────────────────
    private val _favourites = MutableStateFlow<List<FavouriteStop>>(emptyList())
    val favourites: StateFlow<List<FavouriteStop>> = _favourites.asStateFlow()

    /** Upcoming departures per favourite stop, keyed by stop ref; absent until its first fetch ends. */
    private val _favouriteDepartures = MutableStateFlow<Map<String, StopBoard>>(emptyMap())
    val favouriteDepartures: StateFlow<Map<String, StopBoard>> = _favouriteDepartures.asStateFlow()

    var isLoadingFavourites by mutableStateOf(false)
        private set

    var trackedTripId by mutableStateOf<String?>(null)
        private set

    var trackedStopRef by mutableStateOf<String?>(null)
        private set

    var trackedDeparture by mutableStateOf<DepartureTime?>(null)
        private set

    private val _allBusPositions = MutableStateFlow<List<BusLocation>>(emptyList())
    val allBusPositions: StateFlow<List<BusLocation>> = _allBusPositions.asStateFlow()

    /** True once the first all-buses fetch attempt has finished (success or not). */
    var hasLoadedAllBuses by mutableStateOf(false)
        private set

    /** When we last actually received bus positions (not just polled) — null until the first one. */
    var allBusesUpdatedMs by mutableStateOf<Long?>(null)
        private set

    private val _allStops = MutableStateFlow<List<Stop>>(emptyList())
    val allStops: StateFlow<List<Stop>> = _allStops.asStateFlow()

    // ── Stop selected on the map (departures bottom sheet) ─────────────────
    var mapStop by mutableStateOf<Stop?>(null)
        private set

    private val _mapStopDepartures = MutableStateFlow(StopBoard())
    val mapStopDepartures: StateFlow<StopBoard> = _mapStopDepartures.asStateFlow()

    private var mapStopJob: Job? = null

    // ── Nearby stops (device location) ─────────────────────────────────────
    private val locationProvider = LocationProvider()

    var nearbyState by mutableStateOf<NearbyState>(NearbyState.Idle)
        private set

    private val _nearbyStops = MutableStateFlow<List<NearbyStop>>(emptyList())
    val nearbyStops: StateFlow<List<NearbyStop>> = _nearbyStops.asStateFlow()

    private var autoRefreshJob: Job? = null
    private var allBusesJob: Job? = null
    private var favouritesJob: Job? = null
    private var stopDeparturesJob: Job? = null

    /**
     * Last resort for background work. An exception escaping a `launch` is fatal on iOS — it takes
     * the whole app down with a stack of nothing but coroutine machinery, which says nothing about
     * what actually failed. Guarding each launch individually was tried twice and missed a case
     * both times, so this catches whatever is left: the user sees a message instead of the app
     * vanishing, and the log names the exception so the next report is diagnosable.
     *
     * It is a net, not a substitute for handling failure where it happens — anything that can fail
     * predictably should still say something useful about it locally.
     */
    private val coroutineFailureNet = CoroutineExceptionHandler { context, throwable ->
        println("GalwayBus: unhandled failure in $context — ${throwable::class.simpleName}: ${throwable.message}")
        diagnostics?.recordError(throwable)
        errorMessage = throwable.message ?: throwable::class.simpleName
    }

    /** [viewModelScope.launch] with the net attached. Use this rather than launching directly. */
    private fun launchSafely(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit): Job =
        viewModelScope.launch(coroutineFailureNet, block = block)

    val diagnosticsSupported: Boolean = diagnostics != null

    var shareUsage by mutableStateOf(readPref(SHARE_USAGE_PREF_KEY) == "1")
        private set

    /** Whether the user has yet to say if usage statistics can be shared. */
    var askAboutUsage by mutableStateOf(diagnostics != null && readPref(SHARE_USAGE_PREF_KEY) == null)
        private set

    fun chooseUsage(enabled: Boolean) {
        shareUsage = enabled
        writePref(SHARE_USAGE_PREF_KEY, if (enabled) "1" else "0")
        askAboutUsage = false
        diagnostics?.setUsage(enabled)
    }

    fun screenShown(name: String) {
        if (shareUsage) diagnostics?.screenShown(name)
    }

    private val favouritesSync = accounts?.let { service ->
        FavouritesSync(
            accounts = service,
            scope = viewModelScope,
            local = { _favourites.value },
            applyRemote = { stops ->
                _favourites.value = stops
                repository.saveFavouriteStops(stops)
                refreshFavouriteDepartures()
            }
        )
    }

    val accountsSupported: Boolean = accounts != null

    val signInProviders: List<SignInProvider> = accounts?.providers.orEmpty()

    /** The signed-in account, or null when signed out. */
    val account: StateFlow<Account?> = accounts?.account ?: MutableStateFlow(null)

    /** Whether the account is known to have the stops shown. */
    val favouritesSynced: StateFlow<Boolean> = favouritesSync?.synced ?: MutableStateFlow(false)

    /** The signed-in user's photo, once loaded. */
    var accountPhoto by mutableStateOf<ImageBitmap?>(null)
        private set

    /** Set when the user has just signed in, until the app has said so. */
    var justSignedIn by mutableStateOf(false)
        private set

    fun signedInShown() {
        justSignedIn = false
    }

    fun clearAccountError() {
        accountError = null
    }

    /** True while signing in or out, or deleting the account. */
    var accountBusy by mutableStateOf(false)
        private set

    /** What last went wrong with the account, until the next attempt. */
    var accountError by mutableStateOf<AccountError?>(null)
        private set

    init {
        _favourites.value = repository.getFavouriteStops()
        diagnostics?.setUsage(shareUsage)
        favouritesSync?.let { sync ->
            launchSafely { sync.run() }
            launchSafely { followAccountPhoto() }
        }
        // Stops and routes come from the backend now; before they were read from a file bundled in
        // the app and could not fail, so this ran unguarded. An unhandled failure in a launch takes
        // the whole app down, so a backend hiccup must degrade to an empty list and a message.
        launchSafely {
            try {
                _allStops.value = repository.getStops()

                // Fix for existing favourites that might have missing stopId (showing as 0 or empty)
                val current = _favourites.value
                if (current.isNotEmpty() && (current.any { it.stopId == "0" || it.stopId.isEmpty() })) {
                    val allStops = _allStops.value
                    val updated = current.map { fav ->
                        if (fav.stopId == "0" || fav.stopId.isEmpty()) {
                            val stop = allStops.find { it.stop_ref == fav.stopRef }
                            if (stop != null) fav.copy(stopId = stop.stop_id) else fav
                        } else fav
                    }
                    if (updated != current) {
                        saveFavourites(updated)
                    }
                }

                _routes.value = repository.getRoutes().values
                    .sortedBy { it.short_name.toIntOrNull() ?: Int.MAX_VALUE }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Nothing is cached on failure, so any later call (opening Near me, picking a
                // route) retries rather than leaving the app permanently empty.
                errorMessage = e.message ?: e::class.simpleName
            }
        }
        refreshFavouriteDepartures()
        startFavouritesPolling()
        startAllBusesPolling()
        // Restore the route the user was viewing last session.
        repository.getLastViewedRoute()?.let { selectRouteInternal(it) }
    }

    private fun startAllBusesPolling() {
        allBusesJob?.cancel()
        allBusesJob = launchSafely {
            while (isActive) {
                refreshAllBusPositions()
                delay(autoRefreshIntervalMs)
            }
        }
    }

    fun refreshAllBusPositions() {
        launchSafely {
            try {
                val feed = repository.getBusPositions()
                _allBusPositions.value = feed.all
                _busFeedStale.value = isMeaningfullyStale(feed.stale, feed.staleSeconds)
                if (feed.all.isNotEmpty()) allBusesUpdatedMs = nowEpochMilliseconds()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Network/parse failure: keep whatever we last showed rather than blanking, but
                // stop presenting it as live — from here the map is as unreachable as a dead feed.
                _busFeedStale.value = true
                logDebug("allBuses fetch failed: ${e::class.simpleName}: ${e.message}")
            } finally {
                hasLoadedAllBuses = true
            }
        }
    }

    /**
     * Resolves OCR text scanned off a stop plate to a known stop (by its printed stop code),
     * or null if the text holds no recognisable stop code. The scan screen opens the departures
     * sheet for a match via [selectMapStop].
     */
    fun matchScannedStop(recognizedText: String): Stop? =
        StopMatcher.match(recognizedText, _allStops.value)

    /** Shows the departures sheet for a stop, keeping it up to date until [clearMapStop]. */
    fun selectMapStop(stop: Stop) {
        mapStop = stop
        _mapStopDepartures.value = StopBoard()
        mapStopJob?.cancel()
        mapStopJob = launchSafely {
            while (isActive) {
                val fetched = fetchDepartures(stop.stop_ref)
                _mapStopDepartures.update { it.after(fetched) }
                delay(autoRefreshIntervalMs)
            }
        }
    }

    /** Tries the open sheet's departures again now, rather than at the next refresh. */
    fun retryMapStop() {
        mapStop?.let { selectMapStop(it) }
    }

    /** A stop's departures, or null if they couldn't be fetched. */
    private suspend fun fetchDepartures(stopRef: String): GalwayBusRepository.StopDepartures? = try {
        repository.getStopDeparturesWithLive(stopRef)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logDebug("stop=$stopRef departures fetch failed: ${e::class.simpleName}: ${e.message}")
        null
    }

    /**
     * Shows the departures sheet for the stop with [stopRef], as [selectMapStop] does, once the
     * stop list has loaded: a launch to open a stop arrives before it has. Does nothing if the
     * list can't be loaded or the stop isn't in it.
     */
    suspend fun openStop(stopRef: String) {
        val stops = withTimeoutOrNull(OPEN_STOP_TIMEOUT_MS) { _allStops.first { it.isNotEmpty() } } ?: return
        stops.firstOrNull { it.stop_ref == stopRef }?.let { selectMapStop(it) }
    }

    fun clearMapStop() {
        mapStop = null
        mapStopJob?.cancel()
        _mapStopDepartures.value = StopBoard()
    }

    /**
     * Requests the device location (prompting for permission if needed) and lists the nearest
     * stops. With no fix available (permission refused, or desktop) it falls back to showing the
     * stops around Galway city centre so the screen is never empty.
     */
    fun loadNearby() {
        launchSafely {
            nearbyState = NearbyState.Loading
            // Stops may not have loaded at startup (no network then, or the backend was waking up),
            // so this is also the retry. A failure here must not escape the coroutine.
            val stops = try {
                _allStops.value.ifEmpty { repository.getStops().also { _allStops.value = it } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = e.message ?: e::class.simpleName
                nearbyState = NearbyState.Unavailable
                return@launchSafely
            }
            when (val result = locationProvider.currentLocation()) {
                is LocationResult.Available -> {
                    _nearbyStops.value = stops.nearestTo(result.location, NEARBY_STOP_LIMIT)
                    nearbyState = NearbyState.Located(result.location)
                }
                LocationResult.PermissionDenied -> nearbyState = NearbyState.PermissionDenied
                LocationResult.Unavailable -> {
                    _nearbyStops.value = stops.nearestTo(GALWAY_CENTRE, NEARBY_STOP_LIMIT)
                    nearbyState = NearbyState.Unavailable
                }
            }
        }
    }

    fun isFavourite(stopRef: String): Boolean =
        _favourites.value.any { it.stopRef == stopRef }

    /** Shows and stores [updated], and sends it to the account when signed in. */
    private fun saveFavourites(updated: List<FavouriteStop>) {
        _favourites.value = updated
        repository.saveFavouriteStops(updated)
        favouritesSync?.push(updated)
    }

    private suspend fun followAccountPhoto() {
        account.map { it?.photoUrl }.distinctUntilChanged().collectLatest { url ->
            accountPhoto = null
            if (url == null) return@collectLatest
            try {
                accountPhoto = repository.download(url).toImageBitmap()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Their initial is shown instead
                println("GalwayBus: couldn't load the account photo — ${e::class.simpleName}: ${e.message}")
            }
        }
    }

    fun signIn(provider: SignInProvider) = accountAction(AccountError.SIGN_IN) { service ->
        service.signIn(provider).also {
            if (it == AccountResult.DONE) {
                justSignedIn = true
                if (shareUsage) diagnostics?.signedIn()
            }
        }
    }

    /** The stops stay on this device. */
    fun signOut() = accountAction(AccountError.SIGN_OUT) {
        it.signOut()
        AccountResult.DONE
    }

    fun deleteAccount() = accountAction(AccountError.DELETE) { it.deleteAccount() }

    private fun accountAction(error: AccountError, action: suspend (AccountService) -> AccountResult) {
        val service = accounts ?: return
        if (accountBusy) return
        accountBusy = true
        accountError = null
        launchSafely {
            try {
                accountError = when (action(service)) {
                    AccountResult.FAILED -> error
                    AccountResult.OFFLINE -> AccountError.OFFLINE
                    AccountResult.OTHER_PROVIDER -> AccountError.OTHER_PROVIDER
                    AccountResult.DONE, AccountResult.CANCELLED -> null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                println("GalwayBus: account action failed — ${e::class.simpleName}: ${e.message}")
                accountError = error
            } finally {
                accountBusy = false
            }
        }
    }

    /** Adds or removes the given stop from favourites and persists the change. */
    fun toggleFavourite(stop: Stop) {
        val current = _favourites.value
        val updated = if (current.any { it.stopRef == stop.stop_ref }) {
            current.filterNot { it.stopRef == stop.stop_ref }
        } else {
            current + FavouriteStop(stopRef = stop.stop_ref, name = stop.long_name, stopId = stop.stop_id)
        }
        saveFavourites(updated)
        refreshFavouriteDepartures()
    }

    /** Removes the stop with [stopRef] from favourites and persists the change. */
    fun removeFavourite(stopRef: String) {
        val current = _favourites.value
        val updated = current.filterNot { it.stopRef == stopRef }
        if (updated.size != current.size) {
            saveFavourites(updated)
            refreshFavouriteDepartures()
        }
    }

    /** Puts back a favourite just removed, at the [index] it was at. */
    fun restoreFavourite(favourite: FavouriteStop, index: Int) {
        val current = _favourites.value
        if (current.any { it.stopRef == favourite.stopRef }) return
        val updated = current.toMutableList().apply { add(index.coerceAtMost(size), favourite) }
        saveFavourites(updated)
        refreshFavouriteDepartures()
    }

    /** Moves the favourite [stopRef] to where [targetRef] is, and persists the new order. */
    fun moveFavourite(stopRef: String, targetRef: String) {
        val current = _favourites.value
        val from = current.indexOfFirst { it.stopRef == stopRef }
        val to = current.indexOfFirst { it.stopRef == targetRef }
        if (from < 0 || to < 0 || from == to) return
        val updated = current.toMutableList().apply { add(to, removeAt(from)) }
        saveFavourites(updated)
    }

    fun refreshFavouriteDepartures() {
        // A card with only a failure to show goes back to loading, so a retry is seen to start.
        _favouriteDepartures.update { boards -> boards.filterValues { it.departures != null } }
        launchSafely {
            refreshFavouriteDeparturesInternal(showLoading = true)
         }
     }

    private suspend fun refreshFavouriteDeparturesInternal(showLoading: Boolean = false) {
        val favs = _favourites.value
        if (favs.isEmpty()) {
            _favouriteDepartures.value = emptyMap()
            return
        }

        if (showLoading) isLoadingFavourites = true
        try {
            // One request per stop, in flight together rather than one after another: a rider with
            // five favourites was paying five sequential round trips every refresh. Each still
            // publishes as it lands, so the cards fill in individually.
            coroutineScope {
                favs.forEach { fav ->
                    launch {
                        val fetched = fetchDepartures(fav.stopRef)
                        _favouriteDepartures.update { boards ->
                            boards + (fav.stopRef to (boards[fav.stopRef] ?: StopBoard()).after(fetched))
                        }
                    }
                }
            }
        } finally {
            if (showLoading) isLoadingFavourites = false
        }
    }

    private fun startFavouritesPolling() {
        favouritesJob?.cancel()
        favouritesJob = launchSafely {
            while (isActive) {
                delay(autoRefreshIntervalMs)
                refreshFavouriteDeparturesInternal(showLoading = false)
            }
        }
    }

    /**
     * Loads the tracked bus's own geometry once its vehicle appears in the feed. Trips on a route
     * run several shape variants (short workings, diversions), so the direction's line is only a
     * stand-in until the bus tells us which one it is driving.
     */
    fun loadTrackedShape(shapeId: String?) {
        if (shapeId == null || shapeId == loadedTrackedShapeId) return
        trackedShapeJob?.cancel()
        trackedShapeJob = launchSafely {
            val points = repository.getShape(shapeId).toMapPoints()
            // Recorded only once it has actually arrived: marking it up front meant a shape that
            // failed to load (backend waking up, say) was never asked for again.
            if (points.isNotEmpty()) loadedTrackedShapeId = shapeId
            _trackedShape.value = points
        }
    }

    private var loadedTrackedShapeId: String? = null
    private var trackedShapeJob: Job? = null
    private var selectedBusShapeJob: Job? = null

    /**
     * Picks a bus on the route map. Tapping the same one again clears it, so the map goes back to
     * showing the direction as a whole.
     */
    fun selectRouteBus(bus: BusLocation) {
        if (selectedRouteBus?.trip_duid == bus.trip_duid) {
            clearRouteBusSelection()
            return
        }
        selectedRouteBus = bus
        _selectedBusShape.value = emptyList()
        // Cancelled on every new pick, so a slow fetch for a bus the user has already moved on
        // from cannot land afterwards and redraw the map with the wrong trip's line.
        selectedBusShapeJob?.cancel()
        val shapeId = bus.shape_id ?: return
        selectedBusShapeJob = launchSafely { _selectedBusShape.value = repository.getShape(shapeId).toMapPoints() }
    }

    fun clearRouteBusSelection() {
        selectedBusShapeJob?.cancel()
        selectedRouteBus = null
        _selectedBusShape.value = emptyList()
    }

    fun setTrackedDeparture(departure: DepartureTime, stopRef: String) {
        trackedTripId = departure.tripId
        trackedStopRef = stopRef
        trackedDeparture = departure
        selectRouteInternal(departure.timetable_id)
    }

    /**
     * Keeps [trackedDeparture]'s time and delay current until the caller is cancelled
     * (the tracking screen, while it is shown). Without this they stay as they were when tapped,
     * while the map and timeline beside them move on.
     */
    suspend fun keepTrackedDepartureFresh() {
        val tripId = trackedTripId ?: return
        val stopRef = trackedStopRef ?: return
        while (true) {
            // Gone from the board (the bus has left) or fetch failed: keep the last known time.
            val fresh = fetchDepartures(stopRef)?.times?.firstOrNull { it.tripId == tripId }
            val current = trackedDeparture
            if (fresh != null && current?.tripId == tripId && trackedStopRef == stopRef) {
                // A refresh that can't place the vehicle doesn't unlearn which one it is.
                trackedDeparture = fresh.copy(vehicleId = fresh.vehicleId ?: current.vehicleId)
            }
            delay(autoRefreshIntervalMs)
        }
    }

    fun clearTrackedDeparture() {
        trackedTripId = null
        trackedStopRef = null
        trackedShapeJob?.cancel()
        loadedTrackedShapeId = null
        _trackedShape.value = emptyList()
        trackedDeparture = null
    }

    fun selectRoute(routeNum: String) {
        clearTrackedDeparture()
        selectRouteInternal(routeNum)
    }

    private fun selectRouteInternal(routeNum: String) {
        clearRouteBusSelection()
        // The previous route's stop poller has nothing left to write to — its guard stops it
        // updating state but not hitting the network, so leaving it running leaked one 30-second
        // poll per route the user visited.
        stopDeparturesJob?.cancel()
        repository.saveLastViewedRoute(routeNum)
        selectedRouteNum = routeNum
        selectedDirection = 0
        errorMessage = null
        selectedStopRef = null
        _stopDepartures.value = StopBoard()
        _busPositions.value = emptyList()
        launchSafely {
            isLoadingPositions = true
            try {
                _routeStops.value = repository.getStopsForRoute(routeNum)
                _directionHeadsigns.value = repository.getDirectionHeadsigns(routeNum)
                _routeShapes.value = repository.getRouteShapes(routeNum).map { it.toMapPoints() }
                val feed = repository.getBusPositions(routeNum)
                val fetched = feed.forRoute(routeNum)
                _busPositions.value = fetched
                _busFeedStale.value = isMeaningfullyStale(feed.stale, feed.staleSeconds)
                lastUpdatedEpochMs = nowEpochMilliseconds()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = e.message ?: e::class.simpleName
                _busPositions.value = emptyList()
            } finally {
                isLoadingPositions = false
            }
        }
        startAutoRefresh(routeNum)
    }

    fun clearRoute() {
        repository.saveLastViewedRoute(null)
        autoRefreshJob?.cancel()
        stopDeparturesJob?.cancel()
        clearTrackedDeparture()
        selectedRouteNum = null
        selectedStopRef = null
        _stopDepartures.value = StopBoard()
        _busPositions.value = emptyList()
        errorMessage = null
        lastUpdatedEpochMs = null
    }

    fun selectDirection(index: Int) {
        val count = _routeStops.value.size
        if (index in 0 until count && index != selectedDirection) {
            selectedDirection = index
            // The tapped bus and its shape belong to the direction just left; the map's about to
            // show a different set of stops and buses entirely.
            clearRouteBusSelection()
        }
    }

    fun toggleDirection() {
        val count = _routeStops.value.size
        if (count > 1) {
            selectedDirection = (selectedDirection + 1) % count
            clearRouteBusSelection()
        }
    }

    fun selectStop(stopRef: String) {
        if (stopRef == selectedStopRef) {
            selectedStopRef = null
            stopDeparturesJob?.cancel()
            _stopDepartures.value = StopBoard()
            return
         }
        selectedStopRef = stopRef
        _stopDepartures.value = StopBoard()
        startStopDeparturesPolling(stopRef)
    }

    /** Tries the expanded stop's departures again now, rather than at the next refresh. */
    fun retryStopDepartures() {
        val stopRef = selectedStopRef ?: return
        _stopDepartures.value = StopBoard()
        startStopDeparturesPolling(stopRef)
    }

    private fun startStopDeparturesPolling(stopRef: String) {
        stopDeparturesJob?.cancel()
        stopDeparturesJob = launchSafely {
            while (isActive) {
                val fetched = fetchDepartures(stopRef)
                _stopDepartures.update { it.after(fetched) }
                delay(autoRefreshIntervalMs)
            }
        }
    }

    fun refreshPositions() {
        val route = selectedRouteNum ?: return
        launchSafely { refreshInternal(route, force = true) }
    }

    private fun startAutoRefresh(routeNum: String) {
        autoRefreshJob?.cancel()
        autoRefreshJob = launchSafely {
            while (isActive) {
                delay(autoRefreshIntervalMs)
                refreshInternal(routeNum, force = false)
            }
        }
    }

    /** Refreshes positions without clearing the current list. */
    private suspend fun refreshInternal(routeNum: String, force: Boolean) {
        if (isLoadingPositions || isRefreshing) return
        isRefreshing = true
        try {
            val feed = repository.getBusPositions(routeNum, forceRefresh = force)
            val fetched = feed.forRoute(routeNum)
            _busFeedStale.value = isMeaningfullyStale(feed.stale, feed.staleSeconds)
            _busPositions.value = fetched
            // Keep the picked-out bus pointing at its latest position, so its times tick along
            // with the feed rather than freezing at whatever they were when it was tapped.
            selectedRouteBus?.let { selected ->
                fetched.firstOrNull { it.trip_duid == selected.trip_duid }?.let { selectedRouteBus = it }
            }
            lastUpdatedEpochMs = nowEpochMilliseconds()
            errorMessage = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Keep showing the stale list; only surface the error if there's nothing on screen
            _busFeedStale.value = true
            logDebug("route=$routeNum fetch failed: ${e::class.simpleName}: ${e.message}")
            if (_busPositions.value.isEmpty()) {
                errorMessage = e.message ?: e::class.simpleName
            }
        } finally {
            isRefreshing = false
        }
    }

    private companion object {
        const val NEARBY_STOP_LIMIT = 20
        const val OPEN_STOP_TIMEOUT_MS = 15_000L
        /** Diagnostics for the bus feed. Prefixed so it can be grepped out of a device log. */
        fun logDebug(message: String) = println("GalwayBus/BusFeed: $message")
        val GALWAY_CENTRE = UserLocation(53.2743, -9.0488)
    }
}
