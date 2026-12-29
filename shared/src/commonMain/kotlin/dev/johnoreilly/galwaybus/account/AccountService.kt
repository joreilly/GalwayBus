package dev.johnoreilly.galwaybus.account

import dev.johnoreilly.galwaybus.model.FavouriteStop
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Whose account the user signs in with. */
enum class SignInProvider { GOOGLE, APPLE }

/** The signed-in user. */
data class Account(
    val uid: String,
    val email: String?,
    val name: String? = null,
    val photoUrl: String? = null,
    /** Who has to confirm it is them before the account is deleted. */
    val provider: SignInProvider = SignInProvider.GOOGLE
) {
    /** Stands in for the photo. */
    val initial: String
        get() = (name?.trim()?.firstOrNull() ?: email?.firstOrNull())?.uppercase() ?: "?"
}

enum class AccountResult {
    DONE, CANCELLED, OFFLINE, FAILED,
    /** The email address already belongs to an account made with the other provider. */
    OTHER_PROVIDER
}

/** What last went wrong with the account, for the message shown. */
enum class AccountError { OFFLINE, SIGN_IN, SIGN_OUT, DELETE, OTHER_PROVIDER }

/** The account's saved stops as last heard from the server, or from its on-device cache. */
data class RemoteFavourites(
    /** Null when nothing has been saved to the account. */
    val stops: List<FavouriteStop>?,
    /** False when read from the on-device cache, which can't say what the account really holds. */
    val fromServer: Boolean,
    /** Includes changes made on this device that the server hasn't confirmed. */
    val hasPendingWrites: Boolean
)

/**
 * Optional sign-in, so saved stops follow the user between devices. Implemented per platform and
 * handed to [dev.johnoreilly.galwaybus.App]; an account is offered only where there is one.
 */
interface AccountService {
    val account: StateFlow<Account?>

    /** The ways to sign in on this platform, in the order to offer them. */
    val providers: List<SignInProvider> get() = listOf(SignInProvider.GOOGLE)

    suspend fun signIn(provider: SignInProvider): AccountResult

    suspend fun signOut()

    /** Deletes the account and everything saved to it, after the user confirms who they are. */
    suspend fun deleteAccount(): AccountResult

    /** The stops saved to [uid]'s account, and every later change. Fails if they can't be read. */
    fun favourites(uid: String): Flow<RemoteFavourites>

    /** Replaces the stops saved to [uid]'s account; returns once the server has them. */
    suspend fun saveFavourites(uid: String, stops: List<FavouriteStop>)
}
