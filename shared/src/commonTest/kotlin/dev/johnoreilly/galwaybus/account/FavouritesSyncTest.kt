package dev.johnoreilly.galwaybus.account

import dev.johnoreilly.galwaybus.model.FavouriteStop
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class FavouritesSyncTest {
    private val a = FavouriteStop("A", "A", "1")
    private val b = FavouriteStop("B", "B", "2")
    private val c = FavouriteStop("C", "C", "3")

    private class FakeAccounts : AccountService {
        override val account = MutableStateFlow<Account?>(null)
        val remote = MutableStateFlow<RemoteFavourites?>(null)
        val saved = mutableListOf<List<FavouriteStop>>()
        var failReads = 0

        /** Set to hold writes up, as when there's no signal. */
        var gate: CompletableDeferred<Unit>? = null

        fun server(vararg stops: FavouriteStop) { remote.value = RemoteFavourites(stops.toList(), true, false) }
        override suspend fun signIn(provider: SignInProvider) = AccountResult.DONE
        override suspend fun signOut() { account.value = null }
        override suspend fun deleteAccount() = AccountResult.DONE
        override fun favourites(uid: String): Flow<RemoteFavourites> =
            remote.filterNotNull().onStart { if (failReads-- > 0) error("denied") }
        override suspend fun saveFavourites(uid: String, stops: List<FavouriteStop>) {
            saved += stops
            gate?.await()
            remote.value = RemoteFavourites(stops, true, false)
        }
    }

    private class Device(scope: TestScope, val accounts: FakeAccounts, var stops: List<FavouriteStop>, var uid: String? = null) {
        val sync = FavouritesSync(accounts, scope.backgroundScope, { stops }, { stops = it }, { uid }, { uid = it })
        init { scope.backgroundScope.launch { sync.run() } }
        fun change(vararg updated: FavouriteStop) { stops = updated.toList(); sync.push(stops) }
    }

    private val user = Account("u1", null)

    @Test
    fun `first sign in merges both lists and saves the result`() = runTest {
        val accounts = FakeAccounts().apply { server(a, b) }
        val device = Device(this, accounts, listOf(c, b))
        runCurrent()
        assertEquals(listOf(c, b), device.stops)
        accounts.account.value = user
        runCurrent()
        assertEquals(listOf(a, b, c), device.stops)
        assertEquals(listOf(listOf(a, b, c)), accounts.saved)
    }

    @Test
    fun `a new account gets the stops on this device`() = runTest {
        val accounts = FakeAccounts().apply { remote.value = RemoteFavourites(null, true, false); account.value = user }
        val device = Device(this, accounts, listOf(a))
        runCurrent()
        assertEquals(listOf(listOf(a)), accounts.saved)
        assertEquals(listOf(a), device.stops)
    }

    @Test
    fun `the cache is not trusted to say an account is empty`() = runTest {
        val accounts = FakeAccounts().apply { remote.value = RemoteFavourites(null, false, false); account.value = user }
        val device = Device(this, accounts, listOf(c))
        runCurrent()
        assertEquals(emptyList(), accounts.saved)
        accounts.server(a)
        runCurrent()
        assertEquals(listOf(a, c), device.stops)
    }

    @Test
    fun `once synced a removal on another device is followed`() = runTest {
        val accounts = FakeAccounts().apply { server(a); account.value = user }
        val device = Device(this, accounts, listOf(a, b), uid = "u1")
        runCurrent()
        assertEquals(listOf(a), device.stops)
        assertEquals(emptyList(), accounts.saved)
    }

    @Test
    fun `older news does not undo a change still being saved`() = runTest {
        val accounts = FakeAccounts().apply { server(a, b); account.value = user }
        val device = Device(this, accounts, listOf(a, b), uid = "u1")
        runCurrent()
        accounts.gate = CompletableDeferred()
        device.change(b)
        accounts.server(a, b, c)
        runCurrent()
        assertEquals(listOf(b), device.stops)
        accounts.gate!!.complete(Unit)
        runCurrent()
        assertEquals(listOf(b), device.stops)
        accounts.server(b, c)
        runCurrent()
        assertEquals(listOf(b, c), device.stops)
    }

    @Test
    fun `a deleted document leaves the stops on this device alone`() = runTest {
        val accounts = FakeAccounts().apply { server(a); account.value = user }
        val device = Device(this, accounts, listOf(a), uid = "u1")
        runCurrent()
        accounts.remote.value = RemoteFavourites(null, true, false)
        runCurrent()
        assertEquals(listOf(a), device.stops)
        assertEquals(emptyList(), accounts.saved)
    }

    @Test
    fun `stops added while signed out survive signing in again`() = runTest {
        val accounts = FakeAccounts().apply { server(a); account.value = user }
        val device = Device(this, accounts, listOf(a), uid = "u1")
        runCurrent()
        accounts.signOut()
        runCurrent()
        device.change(a, b)
        assertEquals(emptyList(), accounts.saved)
        accounts.account.value = user
        runCurrent()
        assertEquals(listOf(a, b), device.stops)
        assertEquals(listOf(listOf(a, b)), accounts.saved)
    }

    @Test
    fun `a write stuck offline does not hold up the next session`() = runTest {
        val accounts = FakeAccounts().apply { server(a); account.value = user }
        val device = Device(this, accounts, listOf(a), uid = "u1")
        runCurrent()
        accounts.gate = CompletableDeferred()
        device.change(a, b)
        accounts.signOut()
        runCurrent()
        accounts.gate = null
        accounts.server(c)
        accounts.account.value = Account("u2", null)
        runCurrent()
        assertEquals(listOf(c, a, b), device.stops)
    }

    @Test
    fun `a failed read is tried again`() = runTest {
        val accounts = FakeAccounts().apply { server(a); failReads = 1; account.value = user }
        val device = Device(this, accounts, emptyList())
        runCurrent()
        assertEquals(emptyList(), device.stops)
        advanceTimeBy(5_001)
        runCurrent()
        assertEquals(listOf(a), device.stops)
    }

    @Test
    fun `synced only while the server is known to have the same stops`() = runTest {
        val accounts = FakeAccounts().apply { server(a) }
        val device = Device(this, accounts, listOf(a), uid = "u1")
        runCurrent()
        assertEquals(false, device.sync.synced.value)
        accounts.account.value = user
        runCurrent()
        assertEquals(true, device.sync.synced.value)
        accounts.gate = CompletableDeferred()
        device.change(a, b)
        runCurrent()
        assertEquals(false, device.sync.synced.value)
        accounts.gate!!.complete(Unit)
        runCurrent()
        assertEquals(true, device.sync.synced.value)
        accounts.remote.value = RemoteFavourites(listOf(a, b), fromServer = false, hasPendingWrites = false)
        runCurrent()
        assertEquals(false, device.sync.synced.value)
        accounts.signOut()
        runCurrent()
        assertEquals(false, device.sync.synced.value)
    }

    @Test
    fun `the initial comes from the name then the email`() {
        assertEquals("S", Account("u", "x@example.com", " siobhan").initial)
        assertEquals("X", Account("u", "x@example.com").initial)
        assertEquals("?", Account("u", null, "").initial)
    }
}
