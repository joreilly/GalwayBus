package dev.johnoreilly.galwaybus

import dev.johnoreilly.galwaybus.model.DepartureTime
import galwaybus.shared.generated.resources.*
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.TimeZone
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.getString
import kotlin.time.Instant

/** A request to be told when the bus running [departure] is [leadMinutes] from the stop. */
@Serializable
data class BusAlert(
    val departure: DepartureTime,
    val stopRef: String,
    val stopName: String,
    val leadMinutes: Int
) {
    /** For handing to the system, which gives it back if it has to restart the app. */
    fun encode(): String = Json.encodeToString(this)

    companion object {
        fun decode(encoded: String): BusAlert? = runCatching { Json.decodeFromString<BusAlert>(encoded) }.getOrNull()
    }
}

/**
 * Follows a bus while the app isn't on screen. Implemented per platform and handed to [App]; the
 * tracking screen offers alerts only where there is one.
 */
interface BusAlerts {
    /** The alert being followed; there is only ever one, as you can only catch one bus. */
    val current: StateFlow<BusAlert?>

    /** Starts [alert], replacing any other. False if notifications aren't allowed. */
    suspend fun start(alert: BusAlert): Boolean

    fun stop()
}

/** Further out than this isn't offered: it would mean polling, and keeping the phone awake, for hours. */
internal const val MAX_ALERT_MINUTES = 60

/** How long before the bus an alert can be set for, when it is [minutesAway]. */
internal fun alertLeadChoices(minutesAway: Int?): List<Int> =
    if (minutesAway == null || minutesAway > MAX_ALERT_MINUTES) emptyList()
    else listOf(2, 5, 10).filter { it < minutesAway }

internal fun DepartureTime.minutesAway(nowMs: Long): Int? =
    depart_timestamp?.let { runCatching { Instant.parse(it) }.getOrNull() }
        ?.let { minutesUntil(it, Instant.fromEpochMilliseconds(nowMs)) }

/** How following a bus stands: what is known of it, and whether there's anything left to follow. */
data class BusAlertState(
    val alert: BusAlert,
    /** Latest reading of the departure; the one the alert was set on until the first fetch. */
    val departure: DepartureTime = alert.departure,
    val updatedMs: Long,
    /** Fetches in a row that worked but no longer listed this bus. */
    val missing: Int = 0,
    val alerted: Boolean = false
) {
    /** Takes in a fetch of the stop's departures; null means it failed, which says nothing about the bus. */
    fun after(times: List<DepartureTime>?, nowMs: Long): BusAlertState {
        if (times == null) return this
        val fresh = times.firstOrNull { it.tripId == departure.tripId } ?: return copy(missing = missing + 1)
        return copy(departure = fresh, updatedMs = nowMs, missing = 0)
    }

    fun minutesAway(nowMs: Long): Int? = departure.minutesAway(nowMs)

    fun shouldAlert(nowMs: Long): Boolean =
        !alerted && minutesAway(nowMs).let { it != null && it <= alert.leadMinutes }

    /** The bus has been: it's past its time, or it dropped off the stop's list when nearly due. */
    fun hasLeft(nowMs: Long): Boolean {
        val minutes = minutesAway(nowMs) ?: return false
        return minutes < 0 || (missing > 0 && minutes <= 1)
    }

    /** It vanished from the list while still some way off, and stayed gone. Worth saying: someone is relying on it. */
    fun isLost(nowMs: Long): Boolean =
        !hasLeft(nowMs) && (missing >= LOST_AFTER_MISSING || minutesAway(nowMs) == null)

    /** Nothing new for long enough that the countdown shouldn't be taken as current. */
    fun isStale(nowMs: Long): Boolean = nowMs - updatedMs > STALE_ALERT_MS

    private companion object {
        const val LOST_AFTER_MISSING = 4
        const val STALE_ALERT_MS = 3 * 60_000L
    }
}

/** Wording for a notification. [short] is for the few characters a status bar chip allows. */
data class BusAlertText(val title: String, val body: String, val short: String)

private fun BusAlert.title() = "${departure.timetable_id} → ${departure.display_name}"

/** The running countdown: "401 → Dr. Mannix Road", "5 min · 2 min late · Spanish Arch". */
suspend fun BusAlertState.countdownText(nowMs: Long, zone: TimeZone = TimeZone.currentSystemDefault()): BusAlertText {
    val countdown = when (val at = departureWhen(departure.depart_timestamp, Instant.fromEpochMilliseconds(nowMs), zone)) {
        DepartureWhen.Due -> getString(Res.string.due)
        is DepartureWhen.Minutes -> getString(Res.string.countdown_min, at.minutes)
        is DepartureWhen.ClockTime -> at.time
        DepartureWhen.Unknown -> getString(Res.string.not_available)
    }
    val delay = departure.shownDelaySeconds
    val status = when {
        isStale(nowMs) -> getString(Res.string.updated, getString(Res.string.time_mins_ago, ((nowMs - updatedMs) / 60_000).toInt()))
        !departure.isLive -> getString(Res.string.timetabled)
        delay == null -> null
        delay > 30 -> getString(Res.string.min_late, (delay + 30) / 60)
        delay < -30 -> getString(Res.string.min_early, (-delay + 30) / 60)
        else -> getString(Res.string.on_time)
    }
    return BusAlertText(alert.title(), listOfNotNull(countdown, status, alert.stopName).joinToString(" · "), countdown)
}

/** The alert itself: "401 is 5 min from Spanish Arch". */
suspend fun BusAlertState.alertText(nowMs: Long): BusAlertText {
    val minutes = minutesAway(nowMs) ?: 0
    val route = departure.timetable_id
    val title = if (minutes <= 0) getString(Res.string.bus_alert_due, route, alert.stopName)
        else getString(Res.string.bus_alert_away, route, minutes, alert.stopName)
    return BusAlertText(title, countdownText(nowMs).let { "${it.title} · ${it.body.substringBeforeLast(" · ")}" }, "")
}

suspend fun BusAlertState.lostText(): BusAlertText =
    BusAlertText(getString(Res.string.bus_alert_lost, departure.timetable_id), getString(Res.string.bus_alert_lost_body), "")

/** Names of the two kinds of notification, as the system's settings list them. */
suspend fun busAlertChannelNames(): Pair<String, String> =
    getString(Res.string.channel_bus_countdown) to getString(Res.string.channel_bus_alerts)

suspend fun stopNotifyingLabel(): String = getString(Res.string.stop_notifying)
