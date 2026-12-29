package dev.johnoreilly.galwaybus.account

import dev.johnoreilly.galwaybus.model.FavouriteStop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeBridge : AccountBridge {
    var onAccount: (Account?) -> Unit = {}
    var onResult: (AccountResult) -> Unit = {}
    var onFavourites: (RemoteFavourites) -> Unit = {}
    var onFavouritesError: (String) -> Unit = {}
    var onSaved: (String?) -> Unit = {}
    var provider: SignInProvider? = null
    var signOutError: String? = null
    var stopped = false

    override fun currentAccount(): Account? = null
    override fun observeAccount(onChange: (Account?) -> Unit) { onAccount = onChange }
    override fun signIn(provider: SignInProvider, onResult: (AccountResult) -> Unit) { this.provider = provider; this.onResult = onResult }
    override fun signOut(): String? = signOutError
    override fun deleteAccount(onResult: (AccountResult) -> Unit) { this.onResult = onResult }
    override fun observeFavourites(
        uid: String,
        onChange: (RemoteFavourites) -> Unit,
        onError: (String) -> Unit
    ): () -> Unit {
        onFavourites = onChange
        onFavouritesError = onError
        return { stopped = true }
    }
    override fun saveFavourites(uid: String, stops: List<FavouriteStop>, onDone: (String?) -> Unit) { onSaved = onDone }
}

class IosAccountsTest {
    private val bridge = FakeBridge()
    private val accounts = IosAccounts(bridge)

    @Test
    fun accountFollowsSignInAndOut() {
        assertNull(accounts.account.value)
        bridge.onAccount(Account("u1", "a@example.com"))
        assertEquals("u1", accounts.account.value?.uid)
        bridge.onAccount(null)
        assertNull(accounts.account.value)
    }

    @Test
    fun aSecondResultIsIgnored() = runTest {
        var result: AccountResult? = null
        launch { result = accounts.deleteAccount() }
        runCurrent()
        bridge.onResult(AccountResult.OFFLINE)
        bridge.onResult(AccountResult.DONE)
        runCurrent()
        assertEquals(AccountResult.OFFLINE, result)
    }

    @Test
    fun aResultAfterCancellingIsIgnored() = runTest {
        val job = launch { accounts.signIn(SignInProvider.APPLE) }
        runCurrent()
        assertEquals(SignInProvider.APPLE, bridge.provider)
        job.cancel()
        bridge.onResult(AccountResult.DONE)
    }

    @Test
    fun signOutFailureIsThrown() = runTest {
        bridge.signOutError = "keychain"
        assertFailsWith<IllegalStateException> { accounts.signOut() }
    }

    @Test
    fun favouritesStopListeningWhenCancelled() = runTest {
        val job = accounts.favourites("u1").launchIn(this)
        runCurrent()
        assertTrue(!bridge.stopped)
        job.cancel()
        runCurrent()
        assertTrue(bridge.stopped)
    }

    @Test
    fun favouritesErrorFailsTheFlow() = runTest {
        launch { assertFailsWith<IllegalStateException> { accounts.favourites("u1").first() } }
        runCurrent()
        bridge.onFavouritesError("denied")
    }

    @Test
    fun saveWaitsForTheServerAndReportsFailure() = runTest {
        var saved = false
        launch { accounts.saveFavourites("u1", emptyList()); saved = true }
        runCurrent()
        assertTrue(!saved)
        bridge.onSaved(null)
        runCurrent()
        assertTrue(saved)

        launch { assertFailsWith<IllegalStateException> { accounts.saveFavourites("u1", emptyList()) } }
        runCurrent()
        bridge.onSaved("denied")
    }
}
