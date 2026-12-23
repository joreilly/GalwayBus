package dev.johnoreilly.galwaybus

import dev.johnoreilly.galwaybus.model.DepartureTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * From how far out a departure is shown as a clock time ("18:42") rather than a countdown.
 *
 * A countdown is what you want for the bus you're about to run for; for one an hour away, "1h 12min"
 * is harder to plan with than the time itself, and a clock time is what you compare against the
 * printed timetable at the stop.
 */
internal const val CLOCK_TIME_FROM_MINUTES = 20

/** How a departure's time reads: imminent, a countdown, or a clock time further out. */
internal sealed interface DepartureWhen {
    data object Due : DepartureWhen
    data class Minutes(val minutes: Int) : DepartureWhen
    data class ClockTime(val time: String) : DepartureWhen
    data object Unknown : DepartureWhen
}

/**
 * Whole minutes from [now] until [at], rounded to the nearest minute rather than down. Rounding
 * down made "Due" cover the whole last minute — up to 59 seconds early — and "1 min" anything up
 * to 1m59s. Rounded, "Due" (0 or less) is the last 30 seconds and "1 min" is 30–89 seconds.
 */
internal fun minutesUntil(at: Instant, now: Instant): Int {
    val seconds = (at - now).inWholeSeconds
    // Truncating division, so anything already past stays at 0 or below and still reads as due.
    return ((seconds + 30) / 60).toInt()
}

internal fun departureWhen(departTimestamp: String?, now: Instant, zone: TimeZone): DepartureWhen {
    val at = departTimestamp?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return DepartureWhen.Unknown
    val minutes = minutesUntil(at, now)
    return when {
        minutes <= 0 -> DepartureWhen.Due
        minutes < CLOCK_TIME_FROM_MINUTES -> DepartureWhen.Minutes(minutes)
        else -> {
            val local = at.toLocalDateTime(zone)
            DepartureWhen.ClockTime("${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}")
        }
    }
}

/**
 * Whether this time comes from real-time tracking rather than the timetable alone. The backend sets
 * [DepartureTime.delaySeconds] only when NTA said something about this departure; null means the
 * time is just the schedule, and the list shouldn't present it as though a bus were being tracked.
 */
internal val DepartureTime.isLive: Boolean get() = delaySeconds != null

/** Further ahead of the timetable than this, an "early" figure is taken as wrong. */
private const val MAX_PLAUSIBLE_EARLY_SECONDS = 10 * 60

/**
 * The lateness to show, or null when there's none worth showing: no real-time reading, or one that
 * says the bus is implausibly early. NTA sometimes logs a bus into a later trip than the one it's
 * driving, which comes out as "110 min early" (401 #1265, 2026-12-16). The predicted time can still
 * be right for where the bus is, so the departure stays live; only the comparison with the
 * timetable is dropped. Large *late* figures are left alone, because buses really do run that late.
 */
val DepartureTime.shownDelaySeconds: Int?
    get() = delaySeconds?.takeIf { it >= -MAX_PLAUSIBLE_EARLY_SECONDS }

/** Departures of one route towards one place: the [next] of them, and those after it. */
internal data class RouteDepartures(val next: DepartureTime, val later: List<DepartureTime>)

/**
 * [departures] with one entry per route and destination, soonest first, so a list says "401 Dr.
 * Mannix Road" once with its times rather than once for every bus.
 */
internal fun departuresByRoute(departures: List<DepartureTime>): List<RouteDepartures> =
    departures.groupBy { it.timetable_id to it.display_name }.values
        .map { RouteDepartures(it.first(), it.drop(1)) }
