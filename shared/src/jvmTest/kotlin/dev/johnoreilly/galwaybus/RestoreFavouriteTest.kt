package dev.johnoreilly.galwaybus

import dev.johnoreilly.galwaybus.model.FavouriteStop
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Undoing the removal of a saved stop, and reordering them. */
class RestoreFavouriteTest {

    private val repository = GalwayBusRepository(HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) }) { expectSuccess = true })
    private val a = FavouriteStop("A", "A", "1")
    private val b = FavouriteStop("B", "B", "2")
    private val c = FavouriteStop("C", "C", "3")

    // Preferences are the desktop app's real ones on this machine, so put back what was there.
    private lateinit var saved: List<FavouriteStop>

    @OptIn(ExperimentalCoroutinesApi::class)
    @BeforeTest
    fun setup() {
        Dispatchers.setMain(Dispatchers.Default)
        saved = repository.getFavouriteStops()
        repository.saveFavouriteStops(listOf(a, b, c))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @AfterTest
    fun tearDown() {
        repository.saveFavouriteStops(saved)
        Dispatchers.resetMain()
    }

    @Test
    fun `an undone removal goes back where it was and is saved`() {
        val viewModel = GalwayBusViewModel(repository)
        viewModel.removeFavourite("B")
        assertEquals(listOf(a, c), viewModel.favourites.value)
        viewModel.restoreFavourite(b, 1)
        assertEquals(listOf(a, b, c), viewModel.favourites.value)
        assertEquals(listOf(a, b, c), repository.getFavouriteStops())
    }

    @Test
    fun `restoring copes with a shorter list and with a stop saved again meanwhile`() {
        val viewModel = GalwayBusViewModel(repository)
        listOf("A", "B", "C").forEach(viewModel::removeFavourite)
        viewModel.restoreFavourite(c, 2)
        viewModel.restoreFavourite(c, 0)
        assertEquals(listOf(c), viewModel.favourites.value)
    }

    @Test
    fun `a moved stop takes the target's place, either way, and the order is saved`() {
        val viewModel = GalwayBusViewModel(repository)
        viewModel.moveFavourite("A", "C")
        assertEquals(listOf(b, c, a), viewModel.favourites.value)
        viewModel.moveFavourite("A", "B")
        assertEquals(listOf(a, b, c), viewModel.favourites.value)
        viewModel.moveFavourite("C", "B")
        assertEquals(listOf(a, c, b), repository.getFavouriteStops())
    }

    @Test
    fun `moving a stop that is gone changes nothing`() {
        val viewModel = GalwayBusViewModel(repository)
        viewModel.moveFavourite("gone", "A")
        viewModel.moveFavourite("A", "gone")
        assertEquals(listOf(a, b, c), viewModel.favourites.value)
    }
}
