package dev.johnoreilly.galwaybus.account

import dev.johnoreilly.galwaybus.model.FavouriteStop
import dev.johnoreilly.galwaybus.readPref
import dev.johnoreilly.galwaybus.writePref
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val PREF_SYNCED_UID = "synced_account"

/** [remote] in its order, then the stops only saved on this device. */
internal fun mergeFavourites(remote: List<FavouriteStop>, local: List<FavouriteStop>): List<FavouriteStop> =
    remote + local.filter { stop -> remote.none { it.stopRef == stop.stopRef } }

/**
 * Keeps this device's saved stops and the signed-in account's the same.
 *
 * The device's copy is still the one the app reads, signed in or not. The first time an account is
 * used here the two lists are merged, so signing in never loses a stop. From then on the whole list
 * is written on each change and the last write wins.
 */
internal class FavouritesSync(
    private val accounts: AccountService,
    private val scope: CoroutineScope,
    private val local: () -> List<FavouriteStop>,
    /** Shows and stores stops that came from the account. */
    private val applyRemote: (List<FavouriteStop>) -> Unit,
    private val readSyncedUid: () -> String? = { readPref(PREF_SYNCED_UID) },
    private val writeSyncedUid: (String) -> Unit = { writePref(PREF_SYNCED_UID, it) },
) {
    /** One signed-in spell; writes still waiting for a signal when it ends don't hold up the next. */
    private class Session(val uid: String) {
        val writes = MutableStateFlow(0)
    }

    private var session: Session? = null

    private val _synced = MutableStateFlow(false)

    /** Whether the server is known to have the same stops as this device. */
    val synced: StateFlow<Boolean> = _synced.asStateFlow()

    /** Follows the account until cancelled. */
    suspend fun run() {
        accounts.account.map { it?.uid }.distinctUntilChanged().collectLatest { uid ->
            session = null
            _synced.value = false
            if (uid == null) {
                // Stops can change while signed out, so signing in again has to merge afresh.
                writeSyncedUid("")
                return@collectLatest
            }
            var retryMs = 5_000L
            while (true) {
                try {
                    follow(Session(uid).also { session = it })
                    return@collectLatest
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    println("GalwayBus: favourites sync failed, retrying in ${retryMs}ms — ${e.message}")
                }
                delay(retryMs)
                retryMs = (retryMs * 2).coerceAtMost(300_000L)
            }
        }
    }

    private suspend fun follow(session: Session) {
        combine(accounts.favourites(session.uid), session.writes, ::Pair).collect { (remote, writes) ->
            _synced.value = remote.fromServer && !remote.hasPendingWrites && writes == 0
            // Until our own changes are confirmed, what we hear may be from before them, and
            // applying it would undo what the user just did.
            if (writes > 0 || remote.hasPendingWrites) return@collect
            if (readSyncedUid() == session.uid) {
                val stops = remote.stops ?: return@collect
                if (stops != local()) applyRemote(stops)
            } else if (remote.fromServer) {
                val merged = mergeFavourites(remote.stops.orEmpty(), local())
                writeSyncedUid(session.uid)
                if (merged != local()) applyRemote(merged)
                if (merged != remote.stops) push(merged)
            }
        }
    }

    /** Sends [stops], just changed on this device, to the account if there is one. */
    fun push(stops: List<FavouriteStop>) {
        val session = session ?: return
        // Not merged yet: the merge will pick this change up.
        if (readSyncedUid() != session.uid) return
        session.writes.update { it + 1 }
        // Undispatched so writes are queued in the order the changes were made.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                accounts.saveFavourites(session.uid, stops)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                println("GalwayBus: couldn't save favourites to the account — ${e.message}")
            } finally {
                session.writes.update { it - 1 }
            }
        }
    }
}
