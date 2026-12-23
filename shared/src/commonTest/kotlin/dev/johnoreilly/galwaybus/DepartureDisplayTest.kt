package dev.johnoreilly.galwaybus

import dev.johnoreilly.galwaybus.model.DepartureTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class DepartureDisplayTest {

    private val now = Instant.parse("2026-09-23T17:00:00Z")
    /** Pinned: clock times are rendered in a zone, and CI runs in UTC while a dev Mac does not. */
    private val zone = TimeZone.UTC

    private fun whenIn(offsetSeconds: Long) =
        departureWhen((now + offsetSeconds.seconds).toString(), now, zone)

    @Test
    fun `only the last thirty seconds are due`() {
        assertEquals(DepartureWhen.Due, whenIn(29))
        assertEquals(DepartureWhen.Due, whenIn(-45), "Just gone but still listed reads as due, not negative")
        assertEquals(DepartureWhen.Minutes(1), whenIn(30), "Rounded down, this was already Due at 59s out")
        assertEquals(DepartureWhen.Minutes(1), whenIn(59))
    }

    @Test
    fun `a nearby departure counts down in minutes - rounded to the nearest`() {
        assertEquals(DepartureWhen.Minutes(1), whenIn(89))
        assertEquals(DepartureWhen.Minutes(2), whenIn(90), "1m30s rounds up, not down to 1")
        assertEquals(DepartureWhen.Minutes(19), whenIn(19.minutes.inWholeSeconds + 29))
    }

    @Test
    fun `from twenty minutes out it is a clock time`() {
        assertEquals(DepartureWhen.ClockTime("17:20"), whenIn(20.minutes.inWholeSeconds))
        assertEquals(DepartureWhen.ClockTime("17:19"), whenIn(19.minutes.inWholeSeconds + 30), "Rounds to 20 min, so a clock time")
        assertEquals(DepartureWhen.ClockTime("18:12"), whenIn(72.minutes.inWholeSeconds))
    }

    @Test
    fun `the clock time is the rider's local time`() {
        val dublin = TimeZone.of("Europe/Dublin")
        assertEquals(DepartureWhen.ClockTime("18:42"), departureWhen("2026-09-23T17:42:00Z", now, dublin))
    }

    @Test
    fun `a missing or unreadable time is unknown`() {
        assertEquals(DepartureWhen.Unknown, departureWhen(null, now, zone))
        assertEquals(DepartureWhen.Unknown, departureWhen("soon", now, zone))
    }

    @Test
    fun `only a departure the feed said something about is live`() {
        fun dep(delay: Int?) = DepartureTime(display_name = "City", timetable_id = "401", delaySeconds = delay)
        assertTrue(dep(0).isLive, "On time according to the feed is still live")
        assertTrue(dep(240).isLive)
        assertFalse(dep(null).isLive, "No delay reading means timetable only")
    }

    @Test
    fun `an implausibly early figure is not shown but the departure stays live`() {
        fun dep(delay: Int?) = DepartureTime(display_name = "City", timetable_id = "401", delaySeconds = delay)
        // 401 #1265, 2026-12-16: logged into a trip due to start an hour later.
        assertNull(dep(-6631).shownDelaySeconds)
        assertTrue(dep(-6631).isLive)
        assertNull(dep(-601).shownDelaySeconds)
        assertEquals(-600, dep(-600).shownDelaySeconds)
        assertEquals(2487, dep(2487).shownDelaySeconds, "Buses do run 40 minutes late")
        assertNull(dep(null).shownDelaySeconds)
    }

    @Test
    fun departuresAreGroupedByRouteAndDestinationSoonestFirst() {
        fun dep(route: String, to: String, trip: String) =
            dev.johnoreilly.galwaybus.model.DepartureTime(to, route, tripId = trip)
        val grouped = departuresByRoute(
            listOf(dep("404", "Newcastle", "1"), dep("405", "Rahoon", "2"), dep("404", "Newcastle", "3"), dep("404", "City", "4"))
        )
        assertEquals(listOf("1", "2", "4"), grouped.map { it.next.tripId })
        assertEquals(listOf(listOf("3"), emptyList(), emptyList()), grouped.map { g -> g.later.map { it.tripId } })
        assertEquals(emptyList(), departuresByRoute(emptyList()))
    }
}
