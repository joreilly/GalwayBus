package dev.johnoreilly.galwaybus.account

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import dev.johnoreilly.galwaybus.model.FavouriteStop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.lang.ref.WeakReference

/**
 * Google sign-in with Firebase Auth, and saved stops in Firestore: one document per user, which
 * firestore.rules lets only that user read or write.
 */
class FirebaseAccounts private constructor(
    private val appContext: Context,
    private val webClientId: String
) : AccountService {

    private val auth = FirebaseAuth.getInstance()
    // Not the default database, which this Google Cloud project has had in the US since App Engine days.
    private val users = FirebaseFirestore.getInstance("galwaybus-users").collection("users")
    private val credentialManager = CredentialManager.create(appContext)

    /** Google's account picker has to be shown over an activity. */
    private var activity = WeakReference<Activity>(null)

    private val _account = MutableStateFlow(auth.currentUser?.toAccount())
    override val account: StateFlow<Account?> = _account.asStateFlow()

    init {
        auth.addAuthStateListener { _account.value = it.currentUser?.toAccount() }
    }

    /** Always with Google, the only way offered here. */
    override suspend fun signIn(provider: SignInProvider): AccountResult =
        withGoogleCredential { auth.signInWithCredential(it).await() }

    override suspend fun signOut() {
        auth.signOut()
        // So the next sign-in asks which account to use. Being signed out doesn't depend on it.
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't clear the credential state", e)
        }
    }

    override suspend fun deleteAccount(): AccountResult {
        val user = auth.currentUser ?: return AccountResult.FAILED
        // Firebase only deletes a user who signed in recently, so confirm who it is before touching
        // anything: otherwise the stops could be gone and the account still there.
        return withGoogleCredential { credential ->
            user.reauthenticate(credential).await()
            // Offline, Firestore would wait for a signal for ever
            withTimeout(TIMEOUT_MS) { users.document(user.uid).delete().await() }
            user.delete().await()
        }
    }

    private suspend fun withGoogleCredential(block: suspend (AuthCredential) -> Unit): AccountResult {
        val activity = activity.get() ?: return AccountResult.FAILED
        return try {
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
                .build()
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                Log.w(TAG, "Unexpected credential type ${credential.type}")
                return AccountResult.FAILED
            }
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            block(GoogleAuthProvider.getCredential(idToken, null))
            AccountResult.DONE
        } catch (_: GetCredentialCancellationException) {
            AccountResult.CANCELLED
        } catch (e: FirebaseNetworkException) {
            Log.w(TAG, "No connection", e)
            AccountResult.OFFLINE
        } catch (e: TimeoutCancellationException) {
            // A CancellationException, so it would otherwise pass for the user leaving
            Log.w(TAG, "Timed out", e)
            AccountResult.OFFLINE
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Account action failed", e)
            AccountResult.FAILED
        }
    }

    override fun favourites(uid: String): Flow<RemoteFavourites> = callbackFlow {
        // Metadata changes too: that is how we hear that our own writes have reached the server
        val registration = users.document(uid).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                close(error)
            } else if (snapshot != null) {
                trySend(
                    RemoteFavourites(
                        stops = (snapshot.get(FAVOURITES) as? List<*>)?.mapNotNull(::toFavouriteStop),
                        fromServer = !snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites()
                    )
                )
            }
        }
        awaitClose { registration.remove() }
    }

    override suspend fun saveFavourites(uid: String, stops: List<FavouriteStop>) {
        users.document(uid).set(
            mapOf(
                FAVOURITES to stops.map { mapOf("stopRef" to it.stopRef, "name" to it.name, "stopId" to it.stopId) },
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    private fun toFavouriteStop(value: Any?): FavouriteStop? {
        val fields = value as? Map<*, *> ?: return null
        val stopRef = fields["stopRef"] as? String ?: return null
        return FavouriteStop(stopRef, fields["name"] as? String ?: "", fields["stopId"] as? String ?: "")
    }

    private fun FirebaseUser.toAccount() = Account(
        uid = uid,
        email = email,
        name = displayName,
        // Google's default is 96px, which is soft at the size the account sheet shows it
        photoUrl = photoUrl?.toString()?.replace("=s96-c", "=s192-c")
    )

    companion object {
        private const val TAG = "FirebaseAccounts"
        private const val FAVOURITES = "favourites"
        private const val TIMEOUT_MS = 15_000L

        @SuppressLint("StaticFieldLeak") // holds the application context
        private var instance: FirebaseAccounts? = null

        /**
         * The app's accounts, showing any sign-in over [activity]. Null when the app was built
         * without google-services.json, and so has no Firebase project to sign in to.
         */
        @SuppressLint("DiscouragedApi") // the resource doesn't exist in such a build, so R can't be used
        fun get(activity: Activity): AccountService? {
            val accounts = instance ?: run {
                val context = activity.applicationContext
                if (FirebaseApp.getApps(context).isEmpty()) return null
                val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
                if (id == 0) return null
                FirebaseAccounts(context, context.getString(id)).also { instance = it }
            }
            accounts.activity = WeakReference(activity)
            return accounts
        }
    }
}
