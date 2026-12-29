package com.rkbapps.gdealz.connect

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import com.rkbapps.gdealz.R
import com.rkbapps.gdealz.db.dao.GiveawaysDao
import com.rkbapps.gdealz.models.Giveaway
import com.rkbapps.gdealz.worker.claim.ClaimWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GiveawayClaimer @Inject constructor(
    private val stores: StoreClient,
    private val connections: StoreConnections,
    private val dao: GiveawaysDao,
    private val notifier: ClaimNotifier,
    private val library: StoreLibrary,
) {

    private val mutex = Mutex()

    /** Whether one tap is enough, without opening any page. */
    suspend fun canClaimDirectly(giveaway: Giveaway): Boolean {
        val store = giveaway.sourceStore ?: return false
        return store.claimsDirectly && store in connections.current()
    }

    suspend fun willAutoClaim(giveaway: Giveaway): Boolean =
        connections.isAutoClaimEnabled() && canClaimDirectly(giveaway)

    /**
     * Claims every offer that needs no page, once each. New or not does not matter: a store may
     * have been connected after its offer appeared.
     */
    suspend fun autoClaim(giveaways: List<Giveaway>) {
        if (!connections.isAutoClaimEnabled()) return
        val ownedKeys = library.ownedKeys.first()
        giveaways.filter { !it.isClaimed && !it.isOwned(ownedKeys) }.forEach { giveaway ->
            if (canClaimDirectly(giveaway) && giveaway.id !in connections.attemptedClaims()) {
                claim(giveaway)
            }
        }
    }

    /** False when the network failed and the claim is worth another try. */
    suspend fun claim(giveaway: Giveaway): Boolean = mutex.withLock {
        val store = giveaway.sourceStore ?: return@withLock true
        // Another run may have taken it while this one waited.
        if (dao.getGiveawayById(giveaway.id)?.isClaimed == true) return@withLock true

        val outcome = try {
            stores.claim(giveaway)
        } catch (e: CancellationException) {
            throw e
        } catch (_: StoreChangedException) {
            ClaimOutcome.NEEDS_USER
        } catch (_: Exception) {
            return@withLock false
        }
        connections.rememberAttempt(giveaway.id)
        when (outcome) {
            ClaimOutcome.CLAIMED, ClaimOutcome.ALREADY_OWNED -> {
                dao.updateGiveaway(giveaway.copy(isClaimed = true))
                library.refreshAfterClaim(store)
            }
            ClaimOutcome.SIGN_IN_NEEDED -> connections.markSignedOut(store)
            ClaimOutcome.NEEDS_USER -> Unit
        }
        notifier.notifyOutcome(giveaway, store, outcome)
        true
    }

    /** What the claim buttons inside the app do. */
    suspend fun open(context: Context, giveaway: Giveaway) {
        if (canClaimDirectly(giveaway)) {
            ClaimWorker.enqueue(context, giveaway.id)
            Toast.makeText(context, context.getString(R.string.claiming, giveaway.title), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            context.startActivity(claimPageIntent(context, giveaway))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.no_app_to_open_link, Toast.LENGTH_SHORT).show()
        }
    }

    /** Offers saved by an earlier version only know the game's page; that one also works. */
    private suspend fun withOrderLink(giveaway: Giveaway): Giveaway {
        if (giveaway.sourceStore != ConnectedStore.EPIC || giveaway.openGiveaway != giveaway.openGiveawayUrl) return giveaway
        return try {
            withTimeoutOrNull(5_000) { stores.offers(ConnectedStore.EPIC, isConnected = true) }
                ?.firstOrNull { it.id == giveaway.id } ?: giveaway
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            giveaway
        }
    }

    /** The offer's page: inside the app when the user is signed in there, otherwise outside it. */
    suspend fun claimPageIntent(context: Context, giveaway: Giveaway): Intent {
        val connected = connections.current()
        val store = giveaway.sourceStore
        if (store != null && store in connected) {
            return StoreWebActivity.claimIntent(context, store, withOrderLink(giveaway))
        }
        // GamerPower's links lead to the store through its own site. Followed here, so the page
        // opens where the user is signed in and not in the browser, where they are not.
        if (store == null && connected.any { giveaway.platforms.contains(it.displayName, ignoreCase = true) }) {
            val page = stores.finalAddress(giveaway.openGiveawayUrl)
            val owner = page?.let(ConnectedStore::ofUrl)
            if (page != null && owner != null && owner in connected) {
                return StoreWebActivity.claimIntent(
                    context, owner, giveaway.copy(openGiveaway = page, openGiveawayUrl = page)
                )
            }
        }
        return Intent(Intent.ACTION_VIEW, giveaway.openGiveawayUrl.toUri())
    }
}
