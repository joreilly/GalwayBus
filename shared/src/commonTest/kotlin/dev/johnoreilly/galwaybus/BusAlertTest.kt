package dev.johnoreilly.galwaybus

import dev.johnoreilly.galwaybus.model.DepartureTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class BusAlertTest {

    private val now = Instant.parse("2026-12-22T20:00:00Z").toEpochMilliseconds()
    private fun min(m: Int) = m * 60_000L
    private fun departure(minutes: Int, trip: String = "T1") =
        DepartureTime("City", "401", Instant.fromEpochMilliseconds(now + min(minutes)).toString(), tripId = trip)

    private fun following(minutes: Int, lead: Int = 5) =
        BusAlertState(BusAlert(departure(minutes), "S", "Stop", lead), updatedMs = now)

    @Test
    fun alertsOnceWhenAsCloseAsAskedFor() {
        val state = following(minutes = 10)
        assertFalse(state.shouldAlert(now + min(4)))
        assertTrue(state.shouldAlert(now + min(5)))
        assertFalse(state.copy(alerted = true).shouldAlert(now + min(6)))
    }

    @Test
    fun aDelayMovesTheAlert() {
        val state = following(minutes = 10).after(listOf(departure(3, "other"), departure(14)), now)
        assertFalse(state.shouldAlert(now + min(5)))
        assertTrue(state.shouldAlert(now + min(9)))
    }

    @Test
    fun failedFetchesKeepCountingDownButGoStale() {
        val state = following(minutes = 10).after(null, now + min(1)).after(null, now + min(2))
        assertEquals(0, state.missing)
        assertTrue(state.shouldAlert(now + min(5)))
        assertFalse(state.isLost(now + min(5)))
        assertTrue(state.isStale(now + min(5)))
    }

    @Test
    fun aBusGoneFromTheListWhenDueHasLeft() {
        val state = following(minutes = 1).after(emptyList(), now)
        assertTrue(state.hasLeft(now))
        assertFalse(state.isLost(now))
    }

    @Test
    fun aBusPastItsTimeHasLeft() {
        val state = following(minutes = 1)
        assertFalse(state.hasLeft(now + min(1)))
        assertTrue(state.hasLeft(now + min(3)))
    }

    @Test
    fun aBusGoneWhileStillFarOffIsLostOnlyIfItStaysGone() {
        var state = following(minutes = 20)
        repeat(3) { state = state.after(emptyList(), now) }
        assertFalse(state.isLost(now))
        assertTrue(state.after(emptyList(), now).isLost(now))
        assertFalse(state.after(listOf(departure(20)), now).after(emptyList(), now).isLost(now))
    }

    @Test
    fun onlyOffersLeadTimesStillAhead() {
        assertEquals(listOf(2, 5, 10), alertLeadChoices(11))
        assertEquals(listOf(2), alertLeadChoices(5))
        assertEquals(emptyList(), alertLeadChoices(2))
        assertEquals(emptyList(), alertLeadChoices(61))
        assertEquals(emptyList(), alertLeadChoices(null))
    }

    @Test
    fun anAlertSurvivesBeingHandedToTheSystemAndBack() {
        val alert = following(minutes = 10).alert
        assertEquals(alert, BusAlert.decode(alert.encode()))
        assertEquals(null, BusAlert.decode("not an alert"))
    }
}
