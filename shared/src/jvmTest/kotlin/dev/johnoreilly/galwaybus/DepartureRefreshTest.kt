package dev.johnoreilly.galwaybus

import dev.johnoreilly.galwaybus.model.DepartureTime
import dev.johnoreilly.galwaybus.model.Stop
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Departures on screen follow the backend, and a failed fetch never reads as "nothing due". */
class DepartureRefreshTest {

    @OptIn(ExperimentalCoroutinesApi::class)
    @BeforeTest
    fun setup() = Dispatchers.setMain(Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class)
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val stop = Stop("STOP", "522201", "Ladies Beach", null, "Ladies Beach", 53.26, -9.08)

    /** What /stops/STOP answers with; null is an outage. */
    @Volatile
    private var stopBody: String? = null

    private fun board(trip: String, delaySeconds: Int): String {
        val at = Instant.ofEpochSecond(Instant.now().epochSecond + 300 + delaySeconds)
        return """{"times":[{"display_name":"City","timetable_id":"401","depart_timestamp":"$at",""" +
            """"delaySeconds":$delaySeconds,"tripId":"$trip"}]}"""
    }

    private fun viewModel(): GalwayBusViewModel {
        val engine = MockEngine { request ->
            val body = if (request.url.encodedPath.startsWith("/stops/")) stopBody else """{"bus":{}}"""
            if (body == null) respondError(HttpStatusCode.InternalServerError)
            else respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
        }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            expectSuccess = true
        }
        return GalwayBusViewModel(GalwayBusRepository(client), autoRefreshIntervalMs = 50)
    }

    private suspend fun waitUntil(condition: () -> Boolean) = withTimeout(5_000) { while (!condition()) delay(10) }

    @Test
    fun `the tracked departure picks up a new delay but keeps its bus`() = runBlocking {
        stopBody = board("T1", delaySeconds = 240)
        val viewModel = viewModel()
        viewModel.setTrackedDeparture(DepartureTime("City", "401", null, 0, "T1", vehicleId = "B1"), "STOP")
        val tracking = launch { viewModel.keepTrackedDepartureFresh() }
        waitUntil { viewModel.trackedDeparture?.delaySeconds == 240 }
        assertEquals("B1", viewModel.trackedDeparture?.vehicleId)
        tracking.cancel()
    }

    @Test
    fun `the tracked departure stays put once it is off the board`() = runBlocking {
        stopBody = board("T2", delaySeconds = 60)
        val viewModel = viewModel()
        val tapped = DepartureTime("City", "401", null, 0, "T1")
        viewModel.setTrackedDeparture(tapped, "STOP")
        val tracking = launch { viewModel.keepTrackedDepartureFresh() }
        delay(500)
        assertEquals(tapped, viewModel.trackedDeparture)
        tracking.cancel()
    }

    @Test
    fun `the stop sheet reports a failure, recovers, and keeps its times through the next one`() = runBlocking {
        val viewModel = viewModel()
        viewModel.selectMapStop(stop)
        waitUntil { viewModel.mapStopDepartures.value.failed }
        assertNull(viewModel.mapStopDepartures.value.departures)

        stopBody = board("T1", delaySeconds = 0)
        waitUntil { viewModel.mapStopDepartures.value.departures?.size == 1 }
        assertFalse(viewModel.mapStopDepartures.value.failed)

        stopBody = null
        waitUntil { viewModel.mapStopDepartures.value.failed }
        assertEquals("T1", viewModel.mapStopDepartures.value.departures?.single()?.tripId)
        viewModel.clearMapStop()
    }

    /** [board] during an outage; without [delaySeconds], as when the backend has no live data left. */
    private fun outageBoard(delaySeconds: Int?, staleSeconds: Int?): String {
        val at = Instant.ofEpochSecond(Instant.now().epochSecond + 300)
        return """{"times":[{"display_name":"City","timetable_id":"401","depart_timestamp":"$at",""" +
            """"delaySeconds":$delaySeconds,"tripId":"T1"}],"stale":true,"staleSeconds":$staleSeconds}"""
    }

    @Test
    fun `timetable times are owned up to during an outage, until live ones return`() = runBlocking {
        stopBody = outageBoard(delaySeconds = null, staleSeconds = null)
        val viewModel = viewModel()
        viewModel.selectMapStop(stop)
        waitUntil { viewModel.mapStopDepartures.value.timetableOnly }
        assertEquals(1, viewModel.mapStopDepartures.value.departures?.size)

        stopBody = board("T1", delaySeconds = 60)
        waitUntil { !viewModel.mapStopDepartures.value.timetableOnly }
        viewModel.clearMapStop()
    }

    @Test
    fun `a missed poll, or delays still in hand, are not timetable times`() {
        fun boardFor(delaySeconds: Int?, stale: Boolean, staleSeconds: Long?) = StopBoard().after(
            GalwayBusRepository.StopDepartures(
                listOf(DepartureTime("City", "401", null, delaySeconds, "T1")), stale, staleSeconds
            )
        )
        assertFalse(boardFor(null, stale = false, staleSeconds = null).timetableOnly)
        assertFalse(boardFor(null, stale = true, staleSeconds = 20).timetableOnly)
        assertFalse(boardFor(60, stale = true, staleSeconds = 200).timetableOnly)
        assertFalse(StopBoard().after(GalwayBusRepository.StopDepartures(emptyList(), stale = true)).timetableOnly)
        assertTrue(boardFor(null, stale = true, staleSeconds = 200).timetableOnly)
    }

    @Test
    fun `an empty board is not a failure`() = runBlocking {
        stopBody = """{"times":[]}"""
        val viewModel = viewModel()
        viewModel.selectMapStop(stop)
        waitUntil { viewModel.mapStopDepartures.value.departures != null }
        assertEquals(StopBoard(emptyList(), false, viewModel.mapStopDepartures.value.updatedMs), viewModel.mapStopDepartures.value)
        viewModel.clearMapStop()
    }
}
