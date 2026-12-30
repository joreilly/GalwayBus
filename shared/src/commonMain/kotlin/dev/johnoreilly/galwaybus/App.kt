package dev.johnoreilly.galwaybus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pushpal.jetlime.EventPointType
import com.pushpal.jetlime.ItemsList
import com.pushpal.jetlime.JetLimeColumn
import com.pushpal.jetlime.JetLimeDefaults
import com.pushpal.jetlime.JetLimeEventDefaults
import com.pushpal.jetlime.JetLimeExtendedEvent
import dev.johnoreilly.galwaybus.account.AccountButton
import dev.johnoreilly.galwaybus.account.AccountService
import dev.johnoreilly.galwaybus.account.AccountSheet
import dev.johnoreilly.galwaybus.account.RestoreStopsPrompt
import dev.johnoreilly.galwaybus.location.NearbyStop
import dev.johnoreilly.galwaybus.map.BusMapView
import dev.johnoreilly.galwaybus.map.StopEta
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.johnoreilly.galwaybus.model.BusLocation
import dev.johnoreilly.galwaybus.model.DepartureTime
import dev.johnoreilly.galwaybus.model.Route
import dev.johnoreilly.galwaybus.model.Stop
import dev.johnoreilly.galwaybus.scan.CameraTextScanner
import dev.johnoreilly.galwaybus.scan.isStopScanSupported
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlin.time.Duration.Companion.seconds
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.pluralStringResource
import galwaybus.shared.generated.resources.*
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Whether the app is currently rendering dark — honours the in-app theme override, not just the OS. */
private val LocalDarkTheme = staticCompositionLocalOf { false }

private val GalwayLightColors = lightColorScheme(
    primary = Color(0xFF4f0000),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E2),
    onPrimaryContainer = Color(0xFF3E001D),
    secondary = Color(0xFF77565C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E2),
    onSecondaryContainer = Color(0xFF2C151A),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    surface = Color(0xFFFFFBFB),
    onSurface = Color(0xFF201A1B),
    surfaceVariant = Color(0xFFF4DDDD),
    onSurfaceVariant = Color(0xFF524343),
    outline = Color(0xFF857373),
    outlineVariant = Color(0xFFD8C2C2),
    inversePrimary = Color(0xFFFFB3B4)
)

private val GalwayDarkColors = darkColorScheme(
    primary = Color(0xFFFFB3B4),
    onPrimary = Color(0xFF561D1E),
    primaryContainer = Color(0xFF733333),
    onPrimaryContainer = Color(0xFFFFDAD9),
    secondary = Color(0xFFE6BDC3),
    onSecondary = Color(0xFF44292E),
    secondaryContainer = Color(0xFF5D3F44),
    onSecondaryContainer = Color(0xFFFFD9E2),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    surface = Color(0xFF181213),
    onSurface = Color(0xFFECDFE0),
    surfaceVariant = Color(0xFF524343),
    onSurfaceVariant = Color(0xFFD8C2C2),
    outline = Color(0xFFA08C8C),
    outlineVariant = Color(0xFF524343),
    inversePrimary = Color(0xFF8F4A4B)
)

/**
 * @param extraActions Extra buttons for the main screen's top app bar, ahead of Settings. Android
 *   uses it for "Ask GalwayBus", which needs Android-only APIs.
 * @param stopToOpen The stop_ref of a stop to show the departures of, when the app is launched
 *   for one (on Android, by an assistant through the openStop AppFunction).
 * @param onStopOpened Called once [stopToOpen] has been handled, so it isn't shown again.
 */
@Composable
fun App(
    extraActions: @Composable () -> Unit = {},
    stopToOpen: String? = null,
    onStopOpened: () -> Unit = {},
    /** Lets the tracking screen offer alerts, on platforms that can follow a bus in the background. */
    busAlerts: BusAlerts? = null,
    /** Whether to show the bus being followed, having been opened from its notification. */
    openBusAlert: Boolean = false,
    onBusAlertOpened: () -> Unit = {},
    /** Offers sign-in, on platforms that have it, so saved stops follow the user. */
    accounts: AccountService? = null,
    /** Crash reports and usage statistics, on platforms that have them. */
    diagnostics: Diagnostics? = null,
) {
    val repository = remember { GalwayBusRepository() }
    val viewModel = viewModel { GalwayBusViewModel(repository, accounts = accounts, diagnostics = diagnostics) }
    LaunchedEffect(stopToOpen) {
        if (stopToOpen != null) {
            viewModel.openStop(stopToOpen)
            onStopOpened()
        }
    }
    var showSettings by remember { mutableStateOf(false) }
    val darkTheme = when (viewModel.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) GalwayDarkColors else GalwayLightColors
    ProvideAppLocale(viewModel.appLanguage) {
        CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
            MaterialTheme(colorScheme = colorScheme) {
                GalwayBusApp(
                    viewModel = viewModel,
                    showSettings = showSettings,
                    onOpenSettings = { showSettings = true },
                    onCloseSettings = { showSettings = false },
                    extraActions = extraActions,
                    busAlerts = busAlerts,
                    openBusAlert = openBusAlert,
                    onBusAlertOpened = onBusAlertOpened
                )
            }
        }
    }
}

// Delay-status accents (colorScheme has no green slot). Late reuses colorScheme.error.
@Composable
private fun onTimeGreen(): Color =
    if (LocalDarkTheme.current) Color(0xFF81C784) else Color(0xFF2E7D32)

/**
 * In light mode the app bar carries the brand maroon; in dark mode a maroon-light-pink
 * bar would glare, so it falls back to a tonal surface like most dark UIs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun galwayAppBarColors(): TopAppBarColors =
    if (LocalDarkTheme.current) {
        TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface
        )
    } else {
        TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.onPrimary,
            actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
            navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
        )
    }

private enum class ViewMode(val labelRes: StringResource) {
    STOPS(Res.string.view_stops), MAP(Res.string.view_map)
}

/** @property screenName What usage statistics call it, whatever the language. */
private enum class TopTab(val labelRes: StringResource, val icon: ImageVector, val screenName: String) {
    FAVOURITES(Res.string.tab_favourites, Icons.Filled.Star, "my_stops"),
    ROUTES(Res.string.tab_routes, Icons.AutoMirrored.Filled.List, "routes"),
    NEARBY(Res.string.tab_nearby, Icons.Filled.NearMe, "near_me"),
    SCAN(Res.string.tab_scan, Icons.Filled.QrCodeScanner, "scan"),
    BUSES(Res.string.tab_buses, Icons.Filled.DirectionsBus, "buses")
}

/** Tabs shown in the bottom bar — the camera "Scan" tab only where the platform supports it. */
private val visibleTopTabs: List<TopTab> =
    TopTab.entries.filter { it != TopTab.SCAN || isStopScanSupported }

private enum class Screen {
    MAIN, TRACKING
}

/**
 * The vehicle picked out on the route map: which bus it is, and where it goes next. The map draws
 * its whole path; this answers "when does it get to me" without having to read labels off it.
 */
@Composable
private fun SelectedBusCard(
    bus: BusLocation,
    stops: List<Stop>,
    nowMs: Long,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Keyed on nowMs itself (it ticks every 5s app-wide), not a minute bucket: an already-gone
    // prediction needs to drop promptly, not wait for the next minute boundary to roll around.
    val upcoming = remember(bus, stops, nowMs) {
        upcomingStopsFor(bus, stops, Instant.fromEpochMilliseconds(nowMs))
    }
    // Collapsed by default so the card doesn't eat most of the map: just the next stop, with the
    // rest a tap away. Keyed on the trip so tracking a different bus starts collapsed again.
    var expanded by remember(bus.trip_duid) { mutableStateOf(false) }
    val visibleStops = if (expanded) upcoming else upcoming.take(1)

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                bus.timetable_id?.let { RouteBadge(it, large = false) }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = bus.headsign ?: stringResource(Res.string.track_bus),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    bus.vehicle_id?.let {
                        Text(
                            "🚌 #$it",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (upcoming.size > 1) {
                    IconButton(onClick = { expanded = !expanded }) {
                        Icon(
                            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(
                                if (expanded) Res.string.cd_collapse else Res.string.cd_expand
                            )
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.cd_back))
                }
            }

            if (upcoming.isEmpty()) {
                Text(
                    stringResource(Res.string.not_available),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                visibleStops.forEachIndexed { index, (stop, minutes) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stop.displayName(),
                            style = MaterialTheme.typography.bodyMedium,
                            // The stop it reaches next is the one being waited on.
                            fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = when {
                                minutes == null -> "–"
                                minutes <= 0 -> stringResource(Res.string.due)
                                else -> stringResource(Res.string.countdown_min, minutes)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}

/**
 * How far behind [now] a predicted time must be before it reads as stale rather than merely
 * awaited. Plain latency — a poll cycle up to 60s old plus network and render time — can put a
 * genuinely-still-ahead prediction a little behind "now" by the time it's on screen, especially on
 * closely spaced stops where predicted times are themselves only tens of seconds apart: without
 * this slack, that latency alone flips a stop the bus GPS still calls ahead into looking passed.
 */
private val STALE_PREDICTION_GRACE = 90.seconds

/** Whether [isoTimestamp] is far enough behind [now] to treat as stale — see [STALE_PREDICTION_GRACE]. */
private fun isStaleTimestamp(isoTimestamp: String, now: Instant): Boolean =
    runCatching { Instant.parse(isoTimestamp) < now - STALE_PREDICTION_GRACE }.getOrDefault(false)

/**
 * Predicted departure per stop for the trip being tracked, for labelling the line on the map.
 *
 * The bus only reports the stops still ahead of it, so a stop on the trip with no entry is one it
 * has already passed: those get a muted marker and no time, since there is nothing left to wait
 * for and we have no prediction for them anyway. With no bus in the feed there is nothing to say,
 * and every stop is left plain.
 *
 * A stop can also still be in that ahead-list yet have a predicted time already behind [now] — the
 * feed keeps a stop around for a short grace period after its predicted moment rather than dropping
 * it the instant the bus is due, so it doesn't blink out right as the bus arrives. On closely spaced
 * stops and a bus running meaningfully ahead of schedule, several of those grace windows can overlap
 * at once; showing each one's real (by-then past) clock time reads as stale rather than imminent, so
 * those are muted the same as a fully passed stop instead — but only once [STALE_PREDICTION_GRACE]
 * has genuinely elapsed, not the instant the clock ticks past it.
 *
 * Every stop still ahead of the tracked bus is labelled — [trackedBus] being non-null already
 * means someone tapped or is following this specific bus, so unlike a route browsed with no bus
 * picked out, the far end of its trip is exactly what they're watching for. [labelledAhead] stays
 * around for callers that do want a cap.
 */
internal fun stopEtasFor(
    trackedBus: BusLocation?,
    stops: List<Stop>,
    trackedStopRef: String? = null,
    labelledAhead: Int = Int.MAX_VALUE,
    /** Injectable so "already due" can be asserted without depending on the host's clock. */
    now: Instant = Instant.fromEpochMilliseconds(nowEpochMilliseconds()),
    /** Injectable so the rendered clock string can be asserted without depending on the host's zone. */
    zone: TimeZone = TimeZone.currentSystemDefault()
): Map<String, StopEta> {
    val ahead = trackedBus?.next_stops.orEmpty()
    val aheadRefs = ahead.map { it.stop_ref }.toSet()
    // Ahead-list order is the order the bus reaches them, so the first few are the imminent ones.
    val labelled = ahead.take(labelledAhead).map { it.stop_ref }.toSet() +
        setOfNotNull(trackedStopRef?.takeIf { it in aheadRefs })
    val predicted = ahead.mapNotNull { p -> p.departure_timestamp?.let { p.stop_ref to it } }.toMap()
    return stops.mapNotNull { stop ->
        val timestamp = predicted[stop.stop_ref]?.takeIf { stop.stop_ref in labelled }
        val alreadyDue = timestamp?.let { isStaleTimestamp(it, now) } ?: false
        val label = timestamp?.takeIf { !alreadyDue }?.let { clockLabel(it, zone) }
        when {
            label != null -> stop.stop_ref to StopEta(label, upcoming = true)
            trackedBus != null && (stop.stop_ref !in aheadRefs || alreadyDue) -> stop.stop_ref to StopEta("", upcoming = false)
            else -> null
        }
    }.toMap()
}

/**
 * The next stops a tracked bus is still due at, nearest first — for the floating card on the
 * routes map. A Compose-independent counterpart to [stopEtasFor]'s per-stop clock labels, using
 * the same "already behind [now]" rule so the two agree on which stops are still worth showing:
 * a prediction whose moment has passed is dropped rather than shown as "Due" alongside stops
 * genuinely still ahead — otherwise a bus running ahead of schedule through closely spaced stops
 * can read as arriving everywhere at once.
 */
internal fun upcomingStopsFor(
    bus: BusLocation,
    stops: List<Stop>,
    now: Instant,
    limit: Int = 4
): List<Pair<Stop, Int?>> {
    val namesByRef = stops.associateBy { it.stop_ref }
    return bus.next_stops.orEmpty()
        .mapNotNull { prediction ->
            val stop = namesByRef[prediction.stop_ref] ?: return@mapNotNull null
            val instant = prediction.departure_timestamp?.let { ts -> runCatching { Instant.parse(ts) }.getOrNull() }
            if (instant != null && instant < now - STALE_PREDICTION_GRACE) return@mapNotNull null
            val minutes = instant?.let { minutesUntil(it, now) }
            stop to minutes
        }
        .take(limit)
}

/**
 * An ISO timestamp as a local clock time ("16:52"), for the predicted departure at a stop.
 *
 * Shared by the map labels and the timeline gutter so the two cannot drift apart again: they once
 * disagreed about the same stop, one reading "2′" and the other "22:27". A clock time is also what
 * you compare against a printed timetable, which a countdown is not.
 */
private fun clockLabel(isoTimestamp: String, zone: TimeZone = TimeZone.currentSystemDefault()): String? = try {
    val local = Instant.parse(isoTimestamp).toLocalDateTime(zone)
    "${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}"
} catch (e: Exception) {
    null
}

/**
 * When the (live-adjusted) departure is: "Due", "3 min", or from [CLOCK_TIME_FROM_MINUTES] out a
 * clock time such as "18:42"; "N/A" if unknown.
 */
@Composable
fun DepartureTime.countdownLabel(nowMs: Long): String =
    when (val at = departureWhen(depart_timestamp, Instant.fromEpochMilliseconds(nowMs), TimeZone.currentSystemDefault())) {
        DepartureWhen.Due -> stringResource(Res.string.due)
        is DepartureWhen.Minutes -> stringResource(Res.string.countdown_min, at.minutes)
        is DepartureWhen.ClockTime -> at.time
        DepartureWhen.Unknown -> stringResource(Res.string.not_available)
    }

/** How far off the timetable a live departure is ("3 min late"), or null when it's about on time. */
@Composable
private fun DepartureTime.latenessLabel(): String? {
    val delaySeconds = shownDelaySeconds ?: return null
    return when {
        delaySeconds > 30 -> stringResource(Res.string.min_late, (delaySeconds + 30) / 60)
        delaySeconds < -30 -> stringResource(Res.string.min_early, (-delaySeconds + 30) / 60)
        else -> null
    }
}

/** The stop's name in the current UI language — Irish (from the GTFS Translations feed) where
 *  available and the app is in Irish, otherwise the default name.
 *
 *  Deliberately not delegated to [localizedName], which looks like the same rule but reads a
 *  different source: `currentLanguageTag()` is the platform locale, and on wasmJs it is hard-coded
 *  to "en". Compose's [Locale.current] follows the browser there, so folding the two together
 *  would quietly drop Irish stop names on the web app. [localizedName] exists for callers that
 *  have no composition to read from (iOS map annotations). */
@Composable
internal fun Stop.displayName(): String =
    if (Locale.current.language == "ga") (long_name_ga ?: long_name) else long_name

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun GalwayBusApp(
    viewModel: GalwayBusViewModel,
    showSettings: Boolean = false,
    onOpenSettings: () -> Unit = {},
    onCloseSettings: () -> Unit = {},
    extraActions: @Composable () -> Unit = {},
    busAlerts: BusAlerts? = null,
    openBusAlert: Boolean = false,
    onBusAlertOpened: () -> Unit = {}
) {
    if (showSettings) {
        LaunchedEffect(openBusAlert) { if (openBusAlert) onCloseSettings() }
        SettingsScreen(viewModel = viewModel, onBack = onCloseSettings)
        return
    }
    val routes by viewModel.routes.collectAsStateWithLifecycle()
    val favourites by viewModel.favourites.collectAsStateWithLifecycle()
    val selectedRouteNum = viewModel.selectedRouteNum
    var viewMode by remember { mutableStateOf(ViewMode.MAP) }
    var currentScreen by remember { mutableStateOf(Screen.MAIN) }
    var topTab by remember { mutableStateOf(TopTab.FAVOURITES) }
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val undoLabel = stringResource(Res.string.undo)
    var bottomBarHeightPx by remember { mutableStateOf(0) }
    var showAccount by remember { mutableStateOf(false) }

    if (showAccount) {
        AccountSheet(
            viewModel = viewModel,
            onOpenSettings = { showAccount = false; onOpenSettings() },
            onDismiss = { showAccount = false }
        )
    }

    LaunchedEffect(currentScreen, topTab, viewModel.shareUsage) {
        viewModel.screenShown(if (currentScreen == Screen.TRACKING) "tracking" else topTab.screenName)
    }

    LaunchedEffect(viewModel.justSignedIn) {
        if (!viewModel.justSignedIn) return@LaunchedEffect
        showAccount = false
        // Merging the account's stops is usually quick enough to report together
        val synced = withTimeoutOrNull(4.seconds) { viewModel.favouritesSynced.first { it } } != null
        val count = viewModel.favourites.value.size
        val message = if (synced && count > 0) getPluralString(Res.plurals.signed_in_synced, count, count) else getString(Res.string.signed_in)
        snackbarScope.launch { snackbarHostState.showSnackbar(message) }
        viewModel.signedInShown()
    }

    // Ticker driving the relative "updated Xs ago" / departure countdown labels
    var nowMs by remember { mutableStateOf(nowEpochMilliseconds()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            nowMs = nowEpochMilliseconds()
        }
    }

    val onDepartureClick: (DepartureTime, String) -> Unit = { dep, stopRef ->
        viewModel.setTrackedDeparture(dep, stopRef)
        currentScreen = Screen.TRACKING
    }

    LaunchedEffect(openBusAlert) {
        if (openBusAlert) {
            // Null once the bus has been: then the notification just opens the app.
            busAlerts?.current?.value?.let { onDepartureClick(it.departure, it.stopRef) }
            onBusAlertOpened()
        }
    }

    BoxWithConstraints {
        val compact = maxWidth < 600.dp

        // System back (Android) pops in-app navigation instead of exiting:
        // tracking screen first, then route detail in the compact layout.
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = currentScreen == Screen.TRACKING ||
                    (compact && topTab == TopTab.ROUTES && selectedRouteNum != null),
            onBackCompleted = {
                if (currentScreen == Screen.TRACKING) {
                    currentScreen = Screen.MAIN
                } else {
                    viewModel.clearRoute()
                }
            }
        )

        // Departures sheet for a stop tapped on any map.
        viewModel.mapStop?.let { stop ->
            val sheetDepartures by viewModel.mapStopDepartures.collectAsStateWithLifecycle()
            ModalBottomSheet(onDismissRequest = { viewModel.clearMapStop() }) {
                MapStopSheetContent(
                    stop = stop,
                    board = sheetDepartures,
                    onRetry = { viewModel.retryMapStop() },
                    isFavourite = favourites.any { it.stopRef == stop.stop_ref },
                    nowMs = nowMs,
                    onToggleFavourite = { viewModel.toggleFavourite(stop) },
                    onDepartureClick = { dep ->
                        viewModel.setTrackedDeparture(dep, stop.stop_ref)
                        viewModel.clearMapStop()
                        currentScreen = Screen.TRACKING
                    }
                )
            }
        }

        if (currentScreen == Screen.TRACKING) {
            BusTrackingView(
                viewModel = viewModel,
                nowMs = nowMs,
                busAlerts = busAlerts,
                onBack = { currentScreen = Screen.MAIN }
            )
        } else {
            Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            when (topTab) {
                                TopTab.FAVOURITES -> stringResource(Res.string.tab_favourites)
                                TopTab.NEARBY -> stringResource(Res.string.tab_nearby)
                                TopTab.SCAN -> stringResource(Res.string.title_scan_a_stop)
                                TopTab.BUSES -> stringResource(Res.string.title_all_buses)
                                TopTab.ROUTES ->
                                    if (selectedRouteNum != null) stringResource(Res.string.title_route, selectedRouteNum)
                                    else stringResource(Res.string.app_name)
                            }
                        )
                    },
                    navigationIcon = {
                        if (topTab == TopTab.ROUTES && compact && selectedRouteNum != null) {
                            IconButton(onClick = { viewModel.clearRoute() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.cd_back_to_routes))
                            }
                        }
                    },
                    actions = {
                        if (topTab == TopTab.FAVOURITES && favourites.isNotEmpty()) {
                            IconButton(onClick = { viewModel.refreshFavouriteDepartures() }) {
                                Icon(Icons.Filled.Refresh, contentDescription = stringResource(Res.string.cd_refresh_departures))
                            }
                        }
                        if (topTab == TopTab.NEARBY) {
                            IconButton(onClick = { viewModel.loadNearby() }) {
                                Icon(Icons.Filled.Refresh, contentDescription = stringResource(Res.string.cd_refresh_nearby))
                            }
                        }
                        if (topTab == TopTab.BUSES) {
                            IconButton(onClick = { viewModel.refreshAllBusPositions() }) {
                                Icon(Icons.Filled.Refresh, contentDescription = stringResource(Res.string.cd_refresh_bus_positions))
                            }
                        }
                        if (topTab == TopTab.ROUTES && !compact && selectedRouteNum != null) {
                            ModeSwitcher(
                                viewMode = viewMode,
                                onSelect = { viewMode = it },
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                        extraActions()
                        if (viewModel.accountsSupported) {
                            AccountButton(viewModel, onClick = { viewModel.clearAccountError(); showAccount = true })
                        } else {
                            IconButton(onClick = onOpenSettings) {
                                Icon(Icons.Filled.Settings, contentDescription = stringResource(Res.string.settings))
                            }
                        }
                    },
                    colors = galwayAppBarColors()
                )
            },
            bottomBar = {
                NavigationBar(Modifier.onSizeChanged { bottomBarHeightPx = it.height }) {
                    visibleTopTabs.forEach { tab ->
                        NavigationBarItem(
                            selected = topTab == tab,
                            onClick = {
                                topTab = tab
                                if (tab == TopTab.FAVOURITES) viewModel.refreshFavouriteDepartures()
                                if (tab == TopTab.NEARBY) viewModel.loadNearby()
                            },
                            icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                            label = { Text(stringResource(tab.labelRes)) }
                        )
                    }
                }
            },
            snackbarHost = {
                // Scaffold puts messages just above the bottom bar, which the keyboard covers while
                // searching, so lift them by however much of it rises past the bar.
                SnackbarHost(
                    snackbarHostState,
                    Modifier.windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets(bottom = bottomBarHeightPx)))
                )
            }
        ) { padding ->
            when (topTab) {
                TopTab.FAVOURITES -> FavouritesPanel(
                    viewModel = viewModel,
                    nowMs = nowMs,
                    onBrowseRoutes = { topTab = TopTab.ROUTES },
                    onDepartureClick = onDepartureClick,
                    onShowMessage = { msg, onUndo ->
                        snackbarScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val result = snackbarHostState.showSnackbar(
                                message = msg,
                                actionLabel = if (onUndo != null) undoLabel else null,
                                duration = if (onUndo != null) SnackbarDuration.Long else SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) onUndo?.invoke()
                        }
                    },
                    modifier = Modifier.padding(padding).fillMaxSize()
                )
                TopTab.NEARBY -> NearbyPanel(
                    viewModel = viewModel,
                    modifier = Modifier.padding(padding).fillMaxSize()
                )
                TopTab.SCAN -> ScanStopPanel(
                    viewModel = viewModel,
                    modifier = Modifier.padding(padding).fillMaxSize()
                )
                TopTab.BUSES -> AllBusesPanel(
                    viewModel = viewModel,
                    nowMs = nowMs,
                    modifier = Modifier.padding(padding).fillMaxSize()
                )
                TopTab.ROUTES -> if (compact) {
                    if (selectedRouteNum == null) {
                        RouteListPanel(
                            routes = routes,
                            selectedRouteNum = null,
                            onRouteSelected = {
                                viewModel.selectRoute(it.short_name)
                                viewMode = ViewMode.MAP
                            },
                            modifier = Modifier.padding(padding).fillMaxSize()
                        )
                    } else {
                        Column(Modifier.padding(padding).fillMaxSize()) {
                            ModeSwitcher(
                                viewMode = viewMode,
                                onSelect = { viewMode = it },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                            HorizontalDivider()
                            DetailPane(viewModel, viewMode, nowMs, onDepartureClick, Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                } else {
                    Row(Modifier.padding(padding).fillMaxSize()) {
                        RouteListPanel(
                            routes = routes,
                            selectedRouteNum = selectedRouteNum,
                            onRouteSelected = {
                                viewModel.selectRoute(it.short_name)
                                viewMode = ViewMode.MAP
                            },
                            modifier = Modifier.width(200.dp).fillMaxHeight()
                        )
                        Box(Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                        DetailPane(viewModel, viewMode, nowMs, onDepartureClick, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}
}

@Composable
private fun AllBusesPanel(
    viewModel: GalwayBusViewModel,
    nowMs: Long,
    modifier: Modifier = Modifier
) {
    val busPositions by viewModel.allBusPositions.collectAsStateWithLifecycle()
    val allStops by viewModel.allStops.collectAsStateWithLifecycle()
    val feedStale by viewModel.busFeedStale.collectAsStateWithLifecycle()

    Box(modifier) {
        BusMapView(
            positions = busPositions,
            stops = allStops,
            onStopClick = { viewModel.selectMapStop(it) },
            modifier = Modifier.fillMaxSize()
        )
        if (feedStale) {
            // With no buses to describe, the card below says it instead.
            if (busPositions.isNotEmpty()) NotLiveChip(Modifier.align(Alignment.TopStart).padding(12.dp))
        } else viewModel.allBusesUpdatedMs?.let { updatedMs ->
            Card(
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Text(
                    stringResource(Res.string.updated, timeAgoLabel(updatedMs, nowMs)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        // An empty map has two causes and they need different words: late at night nothing is
        // running, but during an outage the buses are out there and we just cannot see them.
        // Telling an outage "service may not be running" is the app's most confident lie.
        if (busPositions.isEmpty()) {
            Card(
                modifier = Modifier.align(Alignment.Center).padding(32.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!viewModel.hasLoadedAllBuses) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(Res.string.loading_live_buses), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Column {
                            Text(
                                if (feedStale) stringResource(Res.string.live_feed_unavailable)
                                else stringResource(Res.string.no_buses_reporting),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (feedStale) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                if (feedStale) stringResource(Res.string.live_feed_unavailable_detail)
                                else stringResource(Res.string.service_may_not_be_running),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * "Scan a stop" tab (mobile only): a live camera preview that reads the 6-digit code printed on a
 * Galway bus-stop plate and opens that stop's departures. Recognised text is matched to a stop via
 * [GalwayBusViewModel.matchScannedStop]; a hit opens the shared map-stop departures sheet — the same
 * sheet used from the maps — so a scan lands in the identical departures/tracking flow.
 */
@Composable
private fun ScanStopPanel(
    viewModel: GalwayBusViewModel,
    modifier: Modifier = Modifier
) {
    // The stop we last opened the sheet for, so a stop that stays in frame doesn't re-trigger it.
    // Cleared once the sheet is dismissed (mapStop == null) so the same stop can be scanned again.
    var handledStopRef by remember { mutableStateOf<String?>(null) }
    val sheetOpen = viewModel.mapStop != null
    LaunchedEffect(sheetOpen) {
        if (!sheetOpen) handledStopRef = null
    }

    Box(modifier) {
        CameraTextScanner(
            onText = { text ->
                // Ignore frames while the departures sheet is up; resume once it's dismissed.
                if (viewModel.mapStop == null) {
                    val stop = viewModel.matchScannedStop(text)
                    if (stop != null && stop.stop_ref != handledStopRef) {
                        handledStopRef = stop.stop_ref
                        viewModel.selectMapStop(stop)
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        Card(
            modifier = Modifier.align(Alignment.TopCenter).padding(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.QrCodeScanner,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(Res.string.scan_point_camera),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * "Stops near me" tab: a map centred on the user's location with the nearest stops as markers,
 * over a distance-ordered list. Tapping a stop opens the shared map-stop departures sheet.
 * With no device fix (permission refused, or desktop) it degrades to Galway city centre.
 */
@Composable
private fun NearbyPanel(
    viewModel: GalwayBusViewModel,
    modifier: Modifier = Modifier
) {
    val nearby by viewModel.nearbyStops.collectAsStateWithLifecycle()
    val favourites by viewModel.favourites.collectAsStateWithLifecycle()
    val state = viewModel.nearbyState

    LaunchedEffect(Unit) {
        if (state is NearbyState.Idle) viewModel.loadNearby()
    }

    when {
        state is NearbyState.PermissionDenied -> NearbyMessage(
            icon = Icons.Filled.LocationOff,
            title = stringResource(Res.string.location_permission_needed),
            body = stringResource(Res.string.location_permission_body),
            actionLabel = stringResource(Res.string.enable_location),
            onAction = { viewModel.loadNearby() },
            modifier = modifier
        )
        nearby.isEmpty() && (state is NearbyState.Idle || state is NearbyState.Loading) ->
            Column(
                modifier,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(Res.string.finding_stops),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        else -> {
            val userLocation = (state as? NearbyState.Located)?.location
            val list: @Composable (Modifier) -> Unit = { m ->
                NearbyList(
                    nearby = nearby,
                    favouriteRefs = favourites.map { it.stopRef }.toSet(),
                    isFallback = state is NearbyState.Unavailable,
                    onStopClick = { viewModel.selectMapStop(it) },
                    onToggleFavourite = { viewModel.toggleFavourite(it) },
                    modifier = m
                )
            }
            val map: @Composable (Modifier) -> Unit = { m ->
                BusMapView(
                    positions = emptyList(),
                    stops = nearby.map { it.stop },
                    userLocation = userLocation,
                    onStopClick = { viewModel.selectMapStop(it) },
                    modifier = m
                )
            }

            BoxWithConstraints(modifier) {
                if (maxWidth < 600.dp) {
                    Column(Modifier.fillMaxSize()) {
                        map(Modifier.fillMaxWidth().weight(1f))
                        HorizontalDivider()
                        list(Modifier.fillMaxWidth().weight(1f))
                    }
                } else {
                    Row(Modifier.fillMaxSize()) {
                        map(Modifier.fillMaxHeight().weight(1f))
                        Box(Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                        list(Modifier.fillMaxHeight().width(320.dp))
                    }
                }
            }
        }
    }
}

/** Distance-ordered list of nearby stops, each tappable and favouritable. */
@Composable
private fun NearbyList(
    nearby: List<NearbyStop>,
    favouriteRefs: Set<String>,
    isFallback: Boolean,
    onStopClick: (Stop) -> Unit,
    onToggleFavourite: (Stop) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier) {
        item {
            Text(
                if (isFallback) stringResource(Res.string.showing_city_centre)
                else pluralStringResource(Res.plurals.stops_near_you, nearby.size, nearby.size),
                style = MaterialTheme.typography.labelMedium,
                color = if (isFallback) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        items(nearby, key = { it.stop.stop_ref }) { entry ->
            val stop = entry.stop
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onStopClick(stop) }
                    .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Place,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stop.displayName(),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    stop.direction?.let { dir ->
                        Text(
                            stringResource(Res.string.towards, dir),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val routesLabel = stop.routes?.takeIf { it.isNotEmpty() }
                        ?.joinToString(" · ")?.let { " · $it" } ?: ""
                    Text(
                        "${distanceLabel(entry.distanceMeters)} · ${stringResource(Res.string.stop_label, stop.stop_id)}$routesLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val isFavourite = stop.stop_ref in favouriteRefs
                IconButton(onClick = { onToggleFavourite(stop) }) {
                    Icon(
                        if (isFavourite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = if (isFavourite) stringResource(Res.string.cd_remove_favourite) else stringResource(Res.string.cd_add_favourite),
                        tint = if (isFavourite) MaterialTheme.colorScheme.primary
                               else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider()
        }
    }
}

/** Centered icon + message + action, used for the nearby permission/empty states. */
@Composable
private fun NearbyMessage(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        )
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onAction) { Text(actionLabel) }
    }
}

/** Human-readable distance: metres under 1 km, otherwise one decimal of a km. */
@Composable
private fun distanceLabel(meters: Double): String = when {
    meters < 1000 -> stringResource(Res.string.distance_m, meters.roundToInt())
    else -> stringResource(Res.string.distance_km, (meters / 100).roundToInt() / 10.0)
}

/** Contents of the bottom sheet shown when a stop marker is tapped on a map. */
@Composable
private fun MapStopSheetContent(
    stop: Stop,
    board: StopBoard,
    onRetry: () -> Unit,
    isFavourite: Boolean,
    nowMs: Long,
    onToggleFavourite: () -> Unit,
    onDepartureClick: (DepartureTime) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stop.displayName(),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    stringResource(Res.string.stop_label, stop.stop_id),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onToggleFavourite) {
                Icon(
                    if (isFavourite) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = if (isFavourite) stringResource(Res.string.cd_remove_favourite) else stringResource(Res.string.cd_add_favourite),
                    tint = if (isFavourite) MaterialTheme.colorScheme.primary
                           else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        StopDeparturesSection(
            board = board,
            onRetry = onRetry,
            nowMs = nowMs,
            onDepartureClick = onDepartureClick,
            startPadding = 20.dp
        )
    }
}

@Composable
private fun BusTrackingView(
    viewModel: GalwayBusViewModel,
    nowMs: Long,
    busAlerts: BusAlerts?,
    onBack: () -> Unit
) {
    val busPositions by viewModel.busPositions.collectAsStateWithLifecycle()
    val routeStops by viewModel.routeStops.collectAsStateWithLifecycle()
    val trackedTripId = viewModel.trackedTripId
    val trackedStopRef = viewModel.trackedStopRef
    val trackedDeparture = viewModel.trackedDeparture

    LaunchedEffect(trackedTripId, trackedStopRef) { viewModel.keepTrackedDepartureFresh() }

    // Show only the bus for the departure the user tapped, plus the targeted stop. The repository
    // attaches a vehicle only on a trustworthy link (see matchVehicle — it will not guess by
    // headsign), so where it found one that vehicle id is the surer match; the trip id is the
    // fallback. If neither matches, the map shows just the stop with no bus marker.
    val trackedVehicleId = trackedDeparture?.vehicleId
    val displayPositions = busPositions.filter {
        (trackedVehicleId != null && it.vehicle_id == trackedVehicleId) || it.trip_duid == trackedTripId
    }
    // Centering/highlighting keys off trip_duid, so use the matched bus's own trip id.
    val trackedBusTripId = displayPositions.firstOrNull()?.trip_duid ?: trackedTripId

    val trackedStop = routeStops.flatten().filter { it.stop_ref == trackedStopRef }.distinctBy { it.stop_ref }

    Scaffold(
        topBar = {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                title = {
                    // Follows the bar's content colour so it adapts to light/dark bar styles.
                    val barContentColor = LocalContentColor.current
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(Res.string.track_bus))
                            trackedDeparture?.timetable_id?.let { routeNum ->
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    Modifier
                                        .background(
                                            color = barContentColor.copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(4.dp)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .defaultMinSize(minWidth = 28.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = routeNum,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = barContentColor
                                    )
                                }
                            }
                        }
                        trackedDeparture?.display_name?.let { destination ->
                            Text(
                                text = destination,
                                style = MaterialTheme.typography.bodySmall,
                                color = barContentColor.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.cd_back))
                    }
                },
                colors = galwayAppBarColors()
            )
        }
    ) { padding ->
        // The direction the tracked stop belongs to (fall back to the first). Held as an index so
        // the stop list and its geometry are read from the same place, rather than recovering the
        // index later by comparing whole stop lists for equality on every recomposition.
        val directionIndex = routeStops
            .indexOfFirst { dir -> dir.any { it.stop_ref == trackedStopRef } }
            .takeIf { it >= 0 } ?: 0
        val timelineStops = routeStops.getOrNull(directionIndex).orEmpty()

        // The bus knows which shape variant it is driving; until it appears in the feed, its
        // direction's line stands in.
        val trackedBus = displayPositions.firstOrNull()
        LaunchedEffect(trackedBus?.shape_id) { viewModel.loadTrackedShape(trackedBus?.shape_id) }
        val trackedShape by viewModel.trackedShape.collectAsStateWithLifecycle()
        val routeShapes by viewModel.routeShapes.collectAsStateWithLifecycle()
        val directionShape = routeShapes.getOrNull(directionIndex).orEmpty()
        val tripLine = trackedShape.ifEmpty { directionShape }

        // Keyed on nowMs (which ticks every 5s app-wide) as well as the bus, so a prediction whose
        // moment has passed is muted promptly rather than holding its clock label until the next
        // 30-second poll happens to replace the bus object. stopEtasFor reads the clock itself by
        // default, which remember cannot see move — hence passing `now` explicitly.
        val stopEtas = remember(trackedBus, timelineStops, trackedStopRef, nowMs) {
            stopEtasFor(trackedBus, timelineStops, trackedStopRef, now = Instant.fromEpochMilliseconds(nowMs))
        }

        val mapArea: @Composable (Modifier) -> Unit = { m ->
            Box(m) {
                BusMapView(
                    positions = displayPositions,
                    stops = timelineStops,
                    trackedTripId = trackedBusTripId,
                    trackedStopRef = trackedStopRef,
                    polylines = if (tripLine.isEmpty()) emptyList() else listOf(tripLine),
                    stopEtas = stopEtas,
                    modifier = Modifier.fillMaxSize()
                )
                TrackingInfoCard(
                    departure = trackedDeparture,
                    trackedBus = displayPositions.firstOrNull(),
                    stopName = trackedStop.firstOrNull()?.displayName(),
                    nowMs = nowMs,
                    stopRef = trackedStopRef,
                    busAlerts = busAlerts,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                )
            }
        }
        val timeline: @Composable (Modifier) -> Unit = { m ->
            RouteTimeline(
                stops = timelineStops,
                targetStopRef = trackedStopRef,
                trackedBus = displayPositions.firstOrNull(),
                stopEtas = stopEtas,
                modifier = m
            )
        }

        BoxWithConstraints(Modifier.padding(padding).fillMaxSize()) {
            // Too narrow for a side panel → stack the stop list under the map (bottom third).
            if (maxWidth < 600.dp) {
                Column(Modifier.fillMaxSize()) {
                    mapArea(Modifier.fillMaxWidth().weight(2f))
                    if (timelineStops.isNotEmpty()) {
                        HorizontalDivider()
                        timeline(Modifier.fillMaxWidth().weight(1f))
                    }
                }
            } else {
                Row(Modifier.fillMaxSize()) {
                    mapArea(Modifier.fillMaxHeight().weight(1f))
                    if (timelineStops.isNotEmpty()) {
                        Box(Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                        timeline(Modifier.fillMaxHeight().width(300.dp))
                    }
                }
            }
        }
    }
}

/**
 * Vertical journey timeline (JetLime) of the route's stops. Stops the bus has already
 * passed are checked, the stop it's currently nearest gets an animated node, and the
 * user's target stop is highlighted.
 */
@OptIn(ExperimentalComposeApi::class)
@Composable
private fun RouteTimeline(
    stops: List<Stop>,
    targetStopRef: String?,
    trackedBus: BusLocation?,
    /** Per-stop labels from [stopEtasFor] — the same map the map markers beside this list use, so
     *  the two cannot disagree about a stop the way they once did ("2′" here, "22:27" there). */
    stopEtas: Map<String, StopEta>,
    modifier: Modifier = Modifier
) {
    // Where the bus is along the route, for the passed/next markers. Prefers the real-time
    // next_stop_ref but ignores it when it contradicts the vehicle's GPS position (see
    // resolveBusIndex).
    val busIndex = remember(stops, trackedBus) { resolveBusIndex(stops, trackedBus) }
    val targetIndex = remember(stops, targetStopRef) {
        stops.indexOfFirst { it.stop_ref == targetStopRef }
    }

    val checkPainter = rememberVectorPainter(Icons.Filled.Check)
    val targetPainter = rememberVectorPainter(Icons.Filled.Place)
    val primary = MaterialTheme.colorScheme.primary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val passedColor = MaterialTheme.colorScheme.secondary

    val listState = rememberLazyListState()
    // Keep the bus's current position (or the target) centred in the viewport, so
    // the stops just passed and the stops coming up are both visible around it.
    LaunchedEffect(busIndex, targetIndex, stops.size) {
        val focus = if (busIndex >= 0) busIndex else targetIndex
        if (focus < 0) return@LaunchedEffect
        // Wait for the first layout pass so the viewport height is known.
        snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
        val viewport = listState.layoutInfo.viewportSize.height
        val itemHeight = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0
        listState.animateScrollToItem(focus, -(viewport - itemHeight) / 2)
    }

    JetLimeColumn(
        itemsList = ItemsList(stops),
        listState = listState,
        modifier = modifier.padding(start = 4.dp, top = 12.dp, end = 12.dp),
        key = { _, stop -> stop.stop_ref },
        style = JetLimeDefaults.columnStyle(lineBrush = JetLimeDefaults.lineSolidBrush(primary))
    ) { index, stop, position ->
        val hasPassed = busIndex >= 0 && index < busIndex
        val isCurrent = busIndex >= 0 && index == busIndex
        val isTarget = stop.stop_ref == targetStopRef

        // Predicted departure clock time, where the shared ETA map has one for this stop. It is
        // already blank for stops the bus has passed or whose moment has gone by.
        val etaText = stopEtas[stop.stop_ref]?.takeIf { it.upcoming }?.label

        JetLimeExtendedEvent(
            style = JetLimeEventDefaults.eventStyle(
                position = position,
                pointType = when {
                    isTarget -> EventPointType.custom(icon = targetPainter, tint = MaterialTheme.colorScheme.onPrimary)
                    hasPassed -> EventPointType.custom(icon = checkPainter, tint = MaterialTheme.colorScheme.onPrimary)
                    isCurrent -> EventPointType.filled()
                    else -> EventPointType.EMPTY
                },
                pointFillColor = when {
                    isTarget -> primary
                    isCurrent -> primary
                    hasPassed -> passedColor
                    else -> MaterialTheme.colorScheme.surface
                },
                pointColor = if (isTarget || isCurrent) primary else onSurfaceVariant,
                pointStrokeColor = if (isTarget || isCurrent) primary else onSurfaceVariant,
                pointAnimation = if (isCurrent) JetLimeEventDefaults.pointAnimation() else null
            ),
            additionalContentMaxWidth = 52.dp,
            additionalContent = {
                // Predicted departure time, right-aligned against the line. Only for stops the
                // bus hasn't reached yet; passed stops leave the gutter blank. The box is
                // always the full width so every node lines up regardless of gutter text.
                Box(
                    Modifier.width(52.dp).padding(end = 8.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (!hasPassed && etaText != null) {
                        Text(
                            etaText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isTarget || isCurrent) primary else onSurfaceVariant,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                }
            }
        ) {
            Column(Modifier.padding(bottom = 4.dp)) {
                Text(
                    stop.displayName(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (hasPassed) onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (isTarget || isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // "Next stop"/"Your stop" get an emphasised label with the stop id beneath;
                // every other stop just shows its id.
                val label = when {
                    isTarget -> stringResource(Res.string.your_stop)
                    isCurrent -> stringResource(Res.string.next_stop)
                    else -> null
                }
                label?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = primary
                    )
                }
                Text(
                    stop.stop_id,
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurfaceVariant
                )
            }
        }
    }
}

/** Floating summary over the tracking map: ETA to the stop, live delay status, and position freshness. */
@Composable
private fun TrackingInfoCard(
    departure: DepartureTime?,
    trackedBus: BusLocation?,
    stopName: String?,
    nowMs: Long,
    stopRef: String?,
    busAlerts: BusAlerts?,
    modifier: Modifier = Modifier
) {
    departure ?: return

    val delaySeconds = departure.shownDelaySeconds
    val statusText = when {
        delaySeconds == null -> null
        else -> departure.latenessLabel() ?: stringResource(Res.string.on_time)
    }
    val statusColor = when {
        delaySeconds != null && delaySeconds > 30 -> MaterialTheme.colorScheme.error
        else -> onTimeGreen()
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.DirectionsBus,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stopName?.let { stringResource(Res.string.arriving_at, it) } ?: stringResource(Res.string.arriving),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = departure.countdownLabel(nowMs),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (statusText != null) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor
                        )
                    }
                }
                val freshness = trackedBus?.let { timeAgoIsoLabel(it.modified_timestamp, nowMs) }
                val position = when {
                    trackedBus == null -> stringResource(Res.string.bus_not_reporting)
                    freshness.isNullOrEmpty() -> stringResource(Res.string.live_position)
                    else -> stringResource(Res.string.position_updated, freshness)
                }
                Text(
                    text = listOfNotNull(position, trackedBus?.vehicle_id?.let { "🚌 #$it" }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (busAlerts != null && stopRef != null && stopName != null) {
            BusAlertRow(busAlerts, departure, stopRef, stopName, nowMs)
        }
    }
}

/** "Notify me", with a choice of how long before; or, once set for this bus, that and a way to stop. */
@Composable
private fun BusAlertRow(
    busAlerts: BusAlerts,
    departure: DepartureTime,
    stopRef: String,
    stopName: String,
    nowMs: Long
) {
    val current by busAlerts.current.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var choosing by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(false) }
    val active = current?.takeIf { it.departure.tripId == departure.tripId && it.stopRef == stopRef }
    val choices = alertLeadChoices(departure.minutesAway(nowMs))
    if (active == null && (choices.isEmpty() || departure.tripId == null)) return

    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (active != null) {
            Icon(
                Icons.Filled.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                stringResource(Res.string.notifying, active.leadMinutes),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f).padding(start = 8.dp)
            )
            TextButton(onClick = { busAlerts.stop() }) { Text(stringResource(Res.string.stop_notifying)) }
        } else {
            if (blocked) {
                Text(
                    stringResource(Res.string.notifications_blocked),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }
            Box {
                TextButton(onClick = { choosing = true }) {
                    Icon(Icons.Filled.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.notify_me))
                }
                DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                    choices.forEach { minutes ->
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.notify_before, minutes)) },
                            onClick = {
                                choosing = false
                                scope.launch {
                                    blocked = !busAlerts.start(BusAlert(departure, stopRef, stopName, minutes))
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavouritesPanel(
    viewModel: GalwayBusViewModel,
    nowMs: Long,
    onBrowseRoutes: () -> Unit,
    onDepartureClick: (DepartureTime, String) -> Unit,
    /** Shows a message, with an Undo button when given something to undo it with. */
    onShowMessage: (message: String, onUndo: (() -> Unit)?) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val savedMessage = stringResource(Res.string.saved_to_my_stops)
    val removedMessage = stringResource(Res.string.removed_from_my_stops)
    val favourites by viewModel.favourites.collectAsStateWithLifecycle()
    val departuresByStop by viewModel.favouriteDepartures.collectAsStateWithLifecycle()
    val allStops by viewModel.allStops.collectAsStateWithLifecycle()
    // Favourites persist the name captured when starred (English); look the live stop up so the
    // card can show the Irish name in Irish mode.
    val stopsByRef = remember(allStops) { allStops.associateBy { it.stop_ref } }

    var query by remember { mutableStateOf("") }
    val searching = query.trim().length >= 2
    val searchResults = remember(allStops, query) { searchStops(allStops, query) }

    // Goes back where it was: the list is in the order the user built it.
    val removeWithUndo: (String) -> Unit = { stopRef ->
        val index = favourites.indexOfFirst { it.stopRef == stopRef }
        if (index >= 0) {
            val removed = favourites[index]
            viewModel.removeFavourite(stopRef)
            onShowMessage(removedMessage) { viewModel.restoreFavourite(removed, index) }
        }
    }

    LaunchedEffect(Unit) { viewModel.refreshFavouriteDepartures() }

    Column(modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            placeholder = { Text(stringResource(Res.string.search_all_stops), style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = {
                // While a query is present the magnifier becomes a back arrow that exits search
                // (clears the text and drops focus), returning to the My stops list.
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = ""; focusManager.clearFocus() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.cd_exit_search))
                    }
                } else {
                    Icon(Icons.Filled.Search, contentDescription = null)
                }
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.cd_clear_search))
                    }
                }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium,
            shape = RoundedCornerShape(24.dp)
        )

        when {
            searching -> {
                val favouriteRefs = favourites.map { it.stopRef }.toSet()
                StopSearchResults(
                    results = searchResults,
                    favouriteRefs = favouriteRefs,
                    onToggleFavourite = { stop ->
                        if (stop.stop_ref in favouriteRefs) {
                            removeWithUndo(stop.stop_ref)
                        } else {
                            viewModel.toggleFavourite(stop)
                            onShowMessage(savedMessage, null)
                        }
                    },
                    onStopClick = { viewModel.selectMapStop(it) },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
            favourites.isEmpty() -> Column(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Filled.Star,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(Res.string.no_saved_stops),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(Res.string.no_saved_stops_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                Button(onClick = onBrowseRoutes) { Text(stringResource(Res.string.browse_routes)) }
                RestoreStopsPrompt(viewModel)
            }
            else -> PullToRefreshBox(
                isRefreshing = viewModel.isLoadingFavourites,
                onRefresh = { viewModel.refreshFavouriteDepartures() },
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                // Reordering and removing are occasional, so their controls stay out of the way of the
                // times until asked for.
                var editing by rememberSaveable { mutableStateOf(false) }
                NavigationBackHandler(
                    state = rememberNavigationEventState(NavigationEventInfo.None),
                    isBackEnabled = editing,
                    onBackCompleted = { editing = false }
                )
                val listState = rememberLazyListState()
                // Keyed by stop, not index: the line above the cards is a list item too.
                val reorderState = rememberReorderableLazyListState(listState) { from, to ->
                    val target = to.key as? String ?: return@rememberReorderableLazyListState
                    viewModel.moveFavourite(from.key as String, target)
                }
                // Said once here rather than on every card; a card whose own data is old says so.
                val boards = favourites.mapNotNull { departuresByStop[it.stopRef] }
                val updatedMs = boards.mapNotNull { it.updatedMs }.maxOrNull()
                val timetableOnly = boards.filterNot { it.departures.isNullOrEmpty() }
                    .let { withTimes -> withTimes.isNotEmpty() && withTimes.all { it.timetableOnly } }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        val freshness = when {
                            viewModel.isLoadingFavourites -> stringResource(Res.string.updating)
                            timetableOnly -> stringResource(Res.string.timetable_only)
                            updatedMs != null -> stringResource(Res.string.updated, timeAgoLabel(updatedMs, nowMs))
                            else -> ""
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                freshness,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f).padding(start = 4.dp)
                            )
                            TextButton(onClick = { editing = !editing }) {
                                Text(stringResource(if (editing) Res.string.done else Res.string.edit))
                            }
                        }
                    }
                    if (viewModel.askAboutUsage) item { UsagePrompt(viewModel) }
                    itemsIndexed(favourites, key = { _, fav -> fav.stopRef }) { index, fav ->
                        ReorderableItem(
                            reorderState,
                            key = fav.stopRef,
                            // Only while dragging. By default cards also slide when one above them
                            // changes height, so they overlapped as departures loaded.
                            animateItemModifier = if (reorderState.isAnyItemDragging) Modifier.animateItem() else Modifier
                        ) {
                            val stop = stopsByRef[fav.stopRef]
                            val moveUp = favourites.getOrNull(index - 1)?.let { above ->
                                { viewModel.moveFavourite(fav.stopRef, above.stopRef) }
                            }
                            val moveDown = favourites.getOrNull(index + 1)?.let { below ->
                                { viewModel.moveFavourite(fav.stopRef, below.stopRef) }
                            }
                            val name = stop?.displayName() ?: fav.name
                            if (!editing) FavouriteStopCard(
                                name = name,
                                stopId = fav.stopId,
                                direction = stop?.direction,
                                board = departuresByStop[fav.stopRef] ?: StopBoard(),
                                nowMs = nowMs,
                                onRetry = { viewModel.refreshFavouriteDepartures() },
                                isRefreshing = viewModel.isLoadingFavourites,
                                onStopClick = stop?.let { { viewModel.selectMapStop(it) } },
                                onDepartureClick = { onDepartureClick(it, fav.stopRef) }
                            ) else EditStopCard(
                                name = name,
                                stopId = fav.stopId,
                                direction = stop?.direction,
                                onRemove = { removeWithUndo(fav.stopRef) },
                                dragModifier = if (favourites.size > 1) Modifier.draggableHandle() else null,
                                onMoveUp = moveUp,
                                onMoveDown = moveDown
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Search hits across every stop in the network. Tapping one opens its departures (the same sheet a
 * stop on the map opens); its star favourites it directly without opening anything.
 */
@Composable
private fun StopSearchResults(
    results: List<Stop>,
    favouriteRefs: Set<String>,
    onToggleFavourite: (Stop) -> Unit,
    onStopClick: (Stop) -> Unit,
    modifier: Modifier = Modifier
) {
    if (results.isEmpty()) {
        Box(modifier.padding(24.dp), contentAlignment = Alignment.TopCenter) {
            Text(
                stringResource(Res.string.no_stops_match),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    LazyColumn(modifier) {
        items(results, key = { it.stop_ref }) { stop ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onStopClick(stop) }
                    .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Place,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stop.displayName(),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // The destination distinguishes opposite-direction stops that share a name.
                    stop.direction?.let { dir ->
                        Text(
                            stringResource(Res.string.towards, dir),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val routesLabel = stop.routes?.takeIf { it.isNotEmpty() }
                        ?.joinToString(" · ")?.let { " · $it" } ?: ""
                    Text(
                        "${stringResource(Res.string.stop_label, stop.stop_id)}$routesLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val isFavourite = stop.stop_ref in favouriteRefs
                IconButton(onClick = { onToggleFavourite(stop) }) {
                    Icon(
                        if (isFavourite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = if (isFavourite) stringResource(Res.string.cd_remove_favourite) else stringResource(Res.string.cd_add_favourite),
                        tint = if (isFavourite) MaterialTheme.colorScheme.primary
                               else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider()
        }
    }
}

/** Age at which auto-refreshed live data is flagged as stale (refresh cycle is 30s). */
private const val STALE_AFTER_MS = 120_000L

/** Times shown after a route's next bus, on a saved stop's card. */
private const val LATER_TIMES = 2

/** Trailing chevron marking a departure row as tappable (opens bus tracking). */
@Composable
private fun TrackChevron() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = stringResource(Res.string.cd_track_this_bus),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp)
    )
}

/**
 * A saved stop: its name, then a row for each route with the next bus and the times after it.
 * Tapping the name opens all the stop's departures; tapping a row tracks that bus.
 */
@Composable
private fun FavouriteStopCard(
    name: String,
    stopId: String,
    /** Where this stop's buses head. Shown only when there are no departures to say so. */
    direction: String?,
    board: StopBoard,
    nowMs: Long,
    onRetry: () -> Unit,
    isRefreshing: Boolean,
    /** Null until the stop list has loaded. */
    onStopClick: (() -> Unit)?,
    onDepartureClick: (DepartureTime) -> Unit
) {
    val departures = board.departures
    val updatedMs = board.updatedMs
    val stopLabel = stringResource(Res.string.stop_label, stopId)

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = onStopClick != null) { onStopClick?.invoke() }
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stopId,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        // A bare number means nothing read aloud.
                        modifier = Modifier.semantics { contentDescription = stopLabel }
                    )
                }
                // Not while loading: it would come and go as the times arrive.
                if (direction != null && (departures?.isEmpty() ?: board.failed)) {
                    Text(
                        stringResource(Res.string.towards, direction),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            when {
                departures == null && board.failed -> DeparturesFailed(
                    onRetry,
                    Modifier.padding(start = 16.dp, end = 4.dp)
                )
                departures == null -> Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(Res.string.loading_departures),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                departures.isEmpty() -> Text(
                    stringResource(Res.string.no_more_departures),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
                else -> departuresByRoute(departures).forEach { RouteDeparturesRow(it, nowMs, onDepartureClick) }
            }

            // Only once the data is old enough to mislead; otherwise the top of the list says it.
            if (updatedMs != null && !isRefreshing && nowMs - updatedMs > STALE_AFTER_MS) {
                Text(
                    stringResource(Res.string.last_updated_retrying, timeAgoLabel(updatedMs, nowMs)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/** One route at a saved stop: "401 Dr. Mannix Road", "then 20:52, 21:12", and the next bus's time. */
@Composable
private fun RouteDeparturesRow(route: RouteDepartures, nowMs: Long, onDepartureClick: (DepartureTime) -> Unit) {
    val next = route.next
    val later = route.later.take(LATER_TIMES).map { it.countdownLabel(nowMs) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(
                enabled = next.tripId != null,
                onClickLabel = stringResource(Res.string.cd_track_this_bus)
            ) { onDepartureClick(next) }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RouteBadge(next.timetable_id, large = true)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                next.display_name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (later.isNotEmpty()) {
                Text(
                    stringResource(Res.string.then_times, later.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        DepartureTimeText(next, nowMs, MaterialTheme.typography.titleLarge, stacked = true)
    }
}

/** A saved stop while the list is being edited: what it is, a handle to drag it by, and its star. */
@Composable
private fun EditStopCard(
    name: String,
    stopId: String,
    /** Tells apart the two sides of a road; null if unknown. */
    direction: String?,
    onRemove: () -> Unit,
    /** Makes the handle drag the card; null when there's nothing to reorder it with. */
    dragModifier: Modifier?,
    /** The same moves for screen readers, which can't drag; null at that end of the list. */
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dragModifier != null) {
                val upLabel = stringResource(Res.string.move_up)
                val downLabel = stringResource(Res.string.move_down)
                Box(
                    dragModifier.size(48.dp).semantics {
                        customActions = listOfNotNull(
                            onMoveUp?.let { CustomAccessibilityAction(upLabel) { it(); true } },
                            onMoveDown?.let { CustomAccessibilityAction(downLabel) { it(); true } }
                        )
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.DragHandle,
                        contentDescription = stringResource(Res.string.cd_reorder),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(direction?.let { stringResource(Res.string.towards, it) }, stopId).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Filled.Star,
                    contentDescription = stringResource(Res.string.cd_remove_favourite),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * Route number badge against a departure. The `large` (next-bus) badge is filled with the
 * brand maroon to anchor the card; smaller "later" badges use the light container tint. Public
 * so Android's Ask GalwayBus cards match the app's own departure lists.
 */
@Composable
fun RouteBadge(route: String, large: Boolean) {
    val bg = if (large) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
    val fg = if (large) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
    Box(
        Modifier
            .background(bg, RoundedCornerShape(if (large) 6.dp else 4.dp))
            .padding(horizontal = if (large) 8.dp else 5.dp, vertical = if (large) 4.dp else 2.dp)
            .defaultMinSize(minWidth = if (large) 34.dp else 26.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            route,
            style = if (large) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelSmall,
            color = fg
        )
    }
}

@Composable
private fun departureCountdownColor(departure: DepartureTime): Color {
    // Timetable only: muted, so it doesn't read with the confidence of a tracked bus.
    if (!departure.isLive) return MaterialTheme.colorScheme.onSurfaceVariant
    val delaySeconds = departure.shownDelaySeconds ?: 0
    return when {
        delaySeconds > 30 -> MaterialTheme.colorScheme.error
        delaySeconds < -30 -> onTimeGreen()
        else -> MaterialTheme.colorScheme.primary
    }
}

/**
 * A departure's time in a list, with the real-time symbol in front when it's live — so a time
 * worked out from a tracked bus is told apart from one that's only the timetable. Scheduled times
 * go without the symbol and in a muted colour (see [departureCountdownColor]).
 *
 * How late or early it is follows the time ("5 min · 3 min late"), or with [stacked] goes under it.
 */
@Composable
private fun DepartureTimeText(departure: DepartureTime, nowMs: Long, style: TextStyle, stacked: Boolean = false) {
    val color = departureCountdownColor(departure)
    val countdown = departure.countdownLabel(nowMs)
    val lateness = departure.latenessLabel()
    if (stacked && lateness != null) {
        Column(horizontalAlignment = Alignment.End) {
            LiveTimeText(departure.isLive, countdown, style, color)
            Text(lateness, style = MaterialTheme.typography.labelMedium, color = color)
        }
    } else {
        LiveTimeText(departure.isLive, listOfNotNull(countdown, lateness).joinToString(" · "), style, color)
    }
}

@Composable
private fun LiveTimeText(isLive: Boolean, text: String, style: TextStyle, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (isLive) {
            Icon(
                Icons.Filled.RssFeed,
                contentDescription = stringResource(Res.string.live_time),
                tint = color,
                modifier = Modifier.size(with(LocalDensity.current) { style.fontSize.toDp() * 0.8f })
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(text, style = style, color = color)
    }
}

@Composable
private fun ModeSwitcher(
    viewMode: ViewMode,
    onSelect: (ViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    // Rendered both on the maroon app bar and on plain surface; follow the ambient
    // content colour so unselected labels stay readable in both places.
    val contentColor = LocalContentColor.current
    val colors = SegmentedButtonDefaults.colors(
        inactiveContainerColor = Color.Transparent,
        inactiveContentColor = contentColor,
        activeBorderColor = contentColor.copy(alpha = 0.6f),
        inactiveBorderColor = contentColor.copy(alpha = 0.6f)
    )
    SingleChoiceSegmentedButtonRow(modifier) {
        ViewMode.entries.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = viewMode == mode,
                onClick = { onSelect(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, ViewMode.entries.size),
                colors = colors
            ) { Text(stringResource(mode.labelRes)) }
        }
    }
}

@Composable
private fun DetailPane(
    viewModel: GalwayBusViewModel,
    viewMode: ViewMode,
    nowMs: Long,
    onDepartureClick: (DepartureTime, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val busPositions by viewModel.busPositions.collectAsStateWithLifecycle()
    val routeStops by viewModel.routeStops.collectAsStateWithLifecycle()
    val directionHeadsigns by viewModel.directionHeadsigns.collectAsStateWithLifecycle()
    val stopDepartures by viewModel.stopDepartures.collectAsStateWithLifecycle()
    val favourites by viewModel.favourites.collectAsStateWithLifecycle()
    val feedStale by viewModel.busFeedStale.collectAsStateWithLifecycle()
    val selectedRouteNum = viewModel.selectedRouteNum

    if (selectedRouteNum == null) {
        NoRoutePlaceholder(modifier)
        return
    }
    when (viewMode) {
        ViewMode.STOPS -> RouteStopsPanel(
            stops = routeStops.getOrElse(viewModel.selectedDirection) { emptyList() },
            directionCount = routeStops.size,
            selectedDirection = viewModel.selectedDirection,
            directionHeadsigns = directionHeadsigns,
            onSelectDirection = { viewModel.selectDirection(it) },
            selectedStopRef = viewModel.selectedStopRef,
            board = stopDepartures,
            onRetryDepartures = { viewModel.retryStopDepartures() },
            onStopClick = { viewModel.selectStop(it) },
            favouriteRefs = favourites.map { it.stopRef }.toSet(),
            onToggleFavourite = { viewModel.toggleFavourite(it) },
            nowMs = nowMs,
            onDepartureClick = { onDepartureClick(it, viewModel.selectedStopRef ?: "") },
            modifier = modifier
        )
        ViewMode.MAP -> Box(modifier) {
            key(selectedRouteNum) {
                val routeShapes by viewModel.routeShapes.collectAsStateWithLifecycle()
                val selectedBus = viewModel.selectedRouteBus
                val selectedBusShape by viewModel.selectedBusShape.collectAsStateWithLifecycle()

                // Tapping a bus narrows the map to that one trip: its own path (which can be a
                // variant of the direction's) and the times it is predicting, rather than the
                // route in general.
                val line = when {
                    selectedBus != null && selectedBusShape.isNotEmpty() -> listOf(selectedBusShape)
                    else -> routeShapes.getOrNull(viewModel.selectedDirection)
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { listOf(it) }
                        .orEmpty()
                }
                val stopsOnMap = routeStops.getOrElse(viewModel.selectedDirection) { emptyList() }
                    .distinctBy { it.stop_ref }
                val busEtas = remember(selectedBus, stopsOnMap, nowMs) {
                    stopEtasFor(selectedBus, stopsOnMap, now = Instant.fromEpochMilliseconds(nowMs))
                }
                // Placed by the stops each bus is still heading for rather than by headsign
                // string — see busesForDirection. Unresolvable buses are shown, so the map is
                // never emptier than the road.
                val stopRefsByDirection = remember(routeStops) {
                    routeStops.map { dir -> dir.mapTo(mutableSetOf()) { it.stop_ref } }
                }
                val positionsForDirection = remember(busPositions, stopRefsByDirection, directionHeadsigns, viewModel.selectedDirection) {
                    busesForDirection(
                        buses = busPositions,
                        stopRefsByDirection = stopRefsByDirection,
                        headsignsByDirection = directionHeadsigns,
                        direction = viewModel.selectedDirection
                    )
                }

                BusMapView(
                    positions = positionsForDirection,
                    stops = stopsOnMap,
                    trackedTripId = selectedBus?.trip_duid ?: viewModel.trackedTripId,
                    trackedStopRef = viewModel.trackedStopRef,
                    onStopClick = { viewModel.selectMapStop(it) },
                    onBusClick = { viewModel.selectRouteBus(it) },
                    polylines = line,
                    stopEtas = busEtas,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Floated on top of the map rather than each in its own corner or a reserved bar
            // above it, so the map itself keeps as much of the screen as possible.
            Column(
                modifier = Modifier.align(Alignment.TopCenter).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DirectionSwitcher(
                    directionCount = routeStops.size,
                    selectedDirection = viewModel.selectedDirection,
                    directionHeadsigns = directionHeadsigns,
                    onSelectDirection = { viewModel.selectDirection(it) },
                    floating = true
                )
                if (feedStale) NotLiveChip(hasPositions = busPositions.isNotEmpty())
                viewModel.selectedRouteBus?.let { bus ->
                    SelectedBusCard(
                        bus = bus,
                        stops = routeStops.flatten().distinctBy { it.stop_ref },
                        nowMs = nowMs,
                        onDismiss = { viewModel.clearRouteBusSelection() }
                    )
                }
            }
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                viewModel.lastUpdatedEpochMs?.let { updatedMs ->
                    LastUpdatedChip(updatedMs, nowMs, feedStale)
                }
                SmallFloatingActionButton(onClick = { viewModel.refreshPositions() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(Res.string.cd_refresh_positions))
                }
            }
        }
    }
}

/** How long ago the map's bus positions were last fetched, floated by the refresh button. */
@Composable
private fun LastUpdatedChip(updatedMs: Long, nowMs: Long, stale: Boolean, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Text(
            text = if (stale) {
                stringResource(Res.string.last_updated_retrying, timeAgoLabel(updatedMs, nowMs))
            } else {
                stringResource(Res.string.updated, timeAgoLabel(updatedMs, nowMs))
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (stale) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

/**
 * Direction toggle shared by the stops list and the map: destination headsigns where the backend
 * has sent enough of them, else a numbered fallback ("Direction 1"/"Direction 2"). Renders nothing
 * for a single-direction route.
 */
@Composable
private fun DirectionSwitcher(
    directionCount: Int,
    selectedDirection: Int,
    directionHeadsigns: List<String>,
    onSelectDirection: (Int) -> Unit,
    modifier: Modifier = Modifier,
    // The map view floats this over the map itself rather than reserving a full-width row above
    // it, so it needs to size to its content and carry its own surface instead of a bottom divider.
    floating: Boolean = false
) {
    if (directionCount <= 1) return
    val labels = if (directionHeadsigns.size >= directionCount) {
        directionHeadsigns.take(directionCount)
    } else {
        (0 until directionCount).map { stringResource(Res.string.direction_numbered, it + 1) }
    }
    val segmentedRow = @Composable { rowModifier: Modifier ->
        // Headsigns are long enough to ellipsize, so the content fills the button and the
        // selected tick lands hard against the default 12.dp leading padding — right up against
        // the pill's rounded edge. A wider leading inset gives it room; the trailing side keeps
        // the default so the label still runs the full width it has left.
        val contentPadding = SegmentedButtonDefaults.ContentPadding.let { defaults ->
            PaddingValues(
                start = 20.dp,
                top = defaults.calculateTopPadding(),
                end = 12.dp,
                bottom = defaults.calculateBottomPadding()
            )
        }
        SingleChoiceSegmentedButtonRow(rowModifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            labels.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = selectedDirection == index,
                    onClick = { onSelectDirection(index) },
                    shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                    contentPadding = contentPadding
                ) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    if (floating) {
        Card(
            modifier = modifier,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) { segmentedRow(Modifier) }
    } else {
        Column(modifier) {
            segmentedRow(Modifier.fillMaxWidth())
            HorizontalDivider()
        }
    }
}

/**
 * The "these markers are not live" chip, shown on a map whose positions came from the backend's
 * last known data rather than a live fetch. Deliberately a chip and not a dialog: the buses on
 * screen are still the best guess available, so the map stays usable and merely stops claiming
 * to be current. Without [hasPositions] there are none to describe, so it only says why.
 */
@Composable
private fun NotLiveChip(modifier: Modifier = Modifier, hasPositions: Boolean = true) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Text(
            stringResource(if (hasPositions) Res.string.not_live_positions else Res.string.live_feed_unavailable),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

/**
 * Full-screen settings: theme (system/light/dark), UI language (system/English/Gaeilge),
 * what is shared, and the app version. Replaces the old overflow menu + About dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(viewModel: GalwayBusViewModel, onBack: () -> Unit) {
    val platform = remember { getPlatform() }
    var showRestart by remember { mutableStateOf(false) }
    if (showRestart) {
        RestartForLanguageDialog(onDismiss = { showRestart = false })
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.cd_back))
                    }
                },
                colors = galwayAppBarColors()
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                SettingsSectionHeader(stringResource(Res.string.theme))
                SettingsRadioRow(stringResource(Res.string.theme_system), viewModel.themeMode == ThemeMode.SYSTEM) {
                    viewModel.selectThemeMode(ThemeMode.SYSTEM)
                }
                SettingsRadioRow(stringResource(Res.string.theme_light), viewModel.themeMode == ThemeMode.LIGHT) {
                    viewModel.selectThemeMode(ThemeMode.LIGHT)
                }
                SettingsRadioRow(stringResource(Res.string.theme_dark), viewModel.themeMode == ThemeMode.DARK) {
                    viewModel.selectThemeMode(ThemeMode.DARK)
                }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))

                SettingsSectionHeader(stringResource(Res.string.language))
                // Match on the primary subtag so "ga-IE" still reads as Irish; null = follow device.
                val currentLang = viewModel.appLanguage?.substringBefore('-')
                val onPickLanguage: (String?) -> Unit = { tag ->
                    viewModel.selectAppLanguage(tag)
                    if (localeChangeRequiresRestart) showRestart = true
                }
                SettingsRadioRow(stringResource(Res.string.language_system), currentLang == null) { onPickLanguage(null) }
                SettingsRadioRow(stringResource(Res.string.language_english), currentLang == "en") { onPickLanguage("en") }
                SettingsRadioRow(stringResource(Res.string.language_irish), currentLang == "ga") { onPickLanguage("ga") }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))

                SettingsSectionHeader(stringResource(Res.string.privacy))
                if (viewModel.diagnosticsSupported) {
                    SettingsSwitchRow(stringResource(Res.string.share_usage), viewModel.shareUsage, viewModel::chooseUsage)
                }
                val uriHandler = LocalUriHandler.current
                Text(
                    stringResource(Res.string.privacy_policy),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { uriHandler.openUri(PRIVACY_POLICY_URL) }
                        .padding(16.dp)
                )
            }

            Text(
                stringResource(Res.string.version, platform.appVersion.substringBefore(" (")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
        }
    }
}

@Composable
private fun SettingsSectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun SettingsRadioRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SettingsSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * Asks once whether usage statistics can be shared. Among saved stops rather than at launch,
 * so it is only put to people who have started using the app, and never blocks it.
 */
@Composable
private fun UsagePrompt(viewModel: GalwayBusViewModel) {
    val uriHandler = LocalUriHandler.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(Res.string.usage_prompt_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(Res.string.usage_prompt_body), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { uriHandler.openUri(PRIVACY_POLICY_URL) }, contentPadding = PaddingValues(0.dp)) {
                Text(stringResource(Res.string.privacy_policy))
            }
            // Alike, so that neither answer is nudged
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { viewModel.chooseUsage(false) }, Modifier.weight(1f)) { Text(stringResource(Res.string.dont_share)) }
                OutlinedButton(onClick = { viewModel.chooseUsage(true) }, Modifier.weight(1f)) { Text(stringResource(Res.string.share)) }
            }
        }
    }
}

/** Shown on iOS after a language change, where the switch only applies on next launch. */
@Composable
private fun RestartForLanguageDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.restart_to_apply_title)) },
        text = { Text(stringResource(Res.string.restart_to_apply_body)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.ok)) } }
    )
}

@Composable
private fun NoRoutePlaceholder(modifier: Modifier = Modifier) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            stringResource(Res.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(Res.string.select_route),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun RouteListPanel(
    routes: List<Route>,
    selectedRouteNum: String?,
    onRouteSelected: (Route) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier) {
        if (routes.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                }
            }
        }
        items(routes, key = { it.short_name }) { route ->
            RouteListItem(
                route = route,
                selected = route.short_name == selectedRouteNum,
                onClick = { onRouteSelected(route) }
            )
        }
    }
}

@Composable
private fun RouteListItem(route: Route, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .background(
                        color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(4.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 3.dp)
                    .defaultMinSize(minWidth = 30.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = route.short_name,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = route.long_name,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        HorizontalDivider()
    }
}

@Composable
private fun RouteStopsPanel(
    stops: List<Stop>,
    directionCount: Int,
    selectedDirection: Int,
    directionHeadsigns: List<String>,
    onSelectDirection: (Int) -> Unit,
    selectedStopRef: String?,
    board: StopBoard,
    onRetryDepartures: () -> Unit,
    onStopClick: (String) -> Unit,
    favouriteRefs: Set<String>,
    onToggleFavourite: (Stop) -> Unit,
    nowMs: Long,
    onDepartureClick: (DepartureTime) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        DirectionSwitcher(directionCount, selectedDirection, directionHeadsigns, onSelectDirection)
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Text(
                    pluralStringResource(Res.plurals.route_stops_hint, stops.size, stops.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            itemsIndexed(stops, key = { _, s -> s.stop_ref }) { index, stop ->
                val expanded = stop.stop_ref == selectedStopRef
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            if (expanded) MaterialTheme.colorScheme.surfaceContainerHighest
                            else MaterialTheme.colorScheme.surface
                        )
                        .clickable { onStopClick(stop.stop_ref) }
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(28.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(stop.displayName(), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                stop.stop_id,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val isFavourite = stop.stop_ref in favouriteRefs
                        IconButton(onClick = { onToggleFavourite(stop) }) {
                            Icon(
                                if (isFavourite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = if (isFavourite) stringResource(Res.string.cd_remove_favourite) else stringResource(Res.string.cd_add_favourite),
                                tint = if (isFavourite) MaterialTheme.colorScheme.primary
                                       else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(if (expanded) Res.string.cd_collapse else Res.string.cd_expand),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (expanded) {
                        StopDeparturesSection(
                            board = board,
                            onRetry = onRetryDepartures,
                            nowMs = nowMs,
                            onDepartureClick = onDepartureClick
                        )
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

/** Departures couldn't be fetched and there are no earlier ones to show, which isn't "none due". */
@Composable
private fun DeparturesFailed(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.departures_failed),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onRetry) { Text(stringResource(Res.string.retry)) }
    }
}

@Composable
private fun StopDeparturesSection(
    board: StopBoard,
    onRetry: () -> Unit,
    nowMs: Long,
    onDepartureClick: ((DepartureTime) -> Unit)? = null,
    startPadding: Dp = 44.dp
) {
    val departures = board.departures
    Column(Modifier.fillMaxWidth().padding(start = startPadding, end = 16.dp, bottom = 12.dp)) {
        when {
            departures == null && board.failed -> DeparturesFailed(onRetry)
            departures == null -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(Res.string.loading_departures),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            departures.isEmpty() -> {
                Text(
                    stringResource(Res.string.no_more_departures),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> {
                departures.forEach { dep ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = onDepartureClick != null && dep.tripId != null) {
                                if (dep.tripId != null) onDepartureClick?.invoke(dep)
                            }
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .background(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                                .defaultMinSize(minWidth = 26.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                dep.timetable_id,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                dep.display_name,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (dep.vehicleId != null) {
                                Text(
                                    "🚌 #${dep.vehicleId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                        DepartureTimeText(dep, nowMs, MaterialTheme.typography.labelMedium)
                        if (onDepartureClick != null && dep.tripId != null) {
                            Spacer(Modifier.width(4.dp))
                            TrackChevron()
                        }
                    }
                }
            }
        }
        if (board.timetableOnly) {
            Text(
                stringResource(Res.string.timetable_only),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        // Refreshes have been failing long enough for the times above to mislead.
        board.updatedMs?.takeIf { nowMs - it > STALE_AFTER_MS }?.let { updatedMs ->
            Text(
                stringResource(Res.string.last_updated_retrying, timeAgoLabel(updatedMs, nowMs)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun timeAgoIsoLabel(isoTimestamp: String, nowMs: Long): String {
    val thenMs = try {
        Instant.parse(isoTimestamp).toEpochMilliseconds()
    } catch (_: Exception) { return "" }
    return timeAgoLabel(thenMs, nowMs)
}

@Composable
private fun timeAgoLabel(thenMs: Long, nowMs: Long): String {
    val diffSecs = (nowMs - thenMs) / 1000
    return when {
        // Covers slightly-future timestamps from the 10s UI ticker lagging a fresh update
        diffSecs < 10 -> stringResource(Res.string.time_just_now)
        diffSecs < 60 -> stringResource(Res.string.time_secs_ago, diffSecs.toInt())
        diffSecs < 3600 -> stringResource(Res.string.time_mins_ago, (diffSecs / 60).toInt())
        else -> stringResource(Res.string.time_hours_ago, (diffSecs / 3600).toInt())
    }
}

