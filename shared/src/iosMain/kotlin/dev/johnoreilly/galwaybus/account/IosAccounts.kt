package dev.johnoreilly.galwaybus.account

import dev.johnoreilly.galwaybus.model.FavouriteStop
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * What the Swift side does with the Firebase and Google SDKs, which are only available there.
 * Callbacks rather than coroutines, as Swift can't implement flows. All are made on the main thread.
 */
interface AccountBridge {
    fun currentAccount(): Account?

    /** Calls [onChange] whenever someone signs in or out, for as long as the app runs. */
    fun observeAccount(onChange: (Account?) -> Unit)

    fun signIn(provider: SignInProvider, onResult: (AccountResult) -> Unit)

    /** Returns what went wrong, or null. */
    fun signOut(): String?

    fun deleteAccount(onResult: (AccountResult) -> Unit)

    /** Returns the function that stops it. */
    fun observeFavourites(
        uid: String,
        onChange: (RemoteFavourites) -> Unit,
        onError: (String) -> Unit
    ): () -> Unit

    /** Calls [onDone] once the server has the stops, with what went wrong or null. */
    fun saveFavourites(uid: String, stops: List<FavouriteStop>, onDone: (String?) -> Unit)
}

internal class IosAccounts(private val bridge: AccountBridge) : AccountService {

    private val _account = MutableStateFlow(bridge.currentAccount())
    override val account: StateFlow<Account?> = _account.asStateFlow()

    init {
        bridge.observeAccount { _account.value = it }
    }

    override val providers = listOf(SignInProvider.GOOGLE, SignInProvider.APPLE)

    override suspend fun signIn(provider: SignInProvider): AccountResult = suspendCancellableCoroutine { continuation ->
        bridge.signIn(provider) { continuation.resumeIfActive(it) }
    }

    override suspend fun signOut() {
        bridge.signOut()?.let { error(it) }
    }

    override suspend fun deleteAccount(): AccountResult = suspendCancellableCoroutine { continuation ->
        bridge.deleteAccount { continuation.resumeIfActive(it) }
    }

    override fun favourites(uid: String): Flow<RemoteFavourites> = callbackFlow {
        val stop = bridge.observeFavourites(
            uid = uid,
            onChange = { trySend(it) },
            onError = { close(IllegalStateException(it)) }
        )
        awaitClose { stop() }
    }

    override suspend fun saveFavourites(uid: String, stops: List<FavouriteStop>) =
        suspendCancellableCoroutine { continuation ->
            bridge.saveFavourites(uid, stops) { error ->
                if (error == null) {
                    continuation.resumeIfActive(Unit)
                } else if (continuation.isActive) {
                    continuation.resumeWithException(IllegalStateException(error))
                }
            }
        }

    private fun <T> CancellableContinuation<T>.resumeIfActive(value: T) {
        if (isActive) resume(value)
    }
}
