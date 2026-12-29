package com.rkbapps.gdealz.connect

import android.util.Log
import com.rkbapps.gdealz.db.dao.GiveawaysDao
import com.rkbapps.gdealz.models.Giveaway
import com.rkbapps.gdealz.network.GiveawayPlatformNames
import com.rkbapps.gdealz.network.GiveawayTypes
import com.rkbapps.gdealz.network.api.GamePowerApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import javax.inject.Singleton

/** Every free offer on the stores the app shows: read from them, plus what GamerPower knows about them. */
@Singleton
class GiveawayFeed @Inject constructor(
    private val gamePowerApi: GamePowerApi,
    private val stores: StoreClient,
    private val connections: StoreConnections,
    private val dao: GiveawaysDao,
    private val followedLinks: FollowedLinks,
) {

    /**
     * Null when no source could be read. A source that fails on its own keeps the offers it had,
     * otherwise they would disappear and come back later looking new.
     */
    suspend fun fetch(): List<Giveaway>? = coroutineScope {
        val connected = connections.current()
        val saved = dao.getAllGiveaways().associateBy { it.id }

        val aggregatedCall = async { attempt("GamerPower") { gamePowerApi.getGiveawayByFilter() } }
        val storeCalls = ConnectedStore.entries.map { store ->
            async { store to attempt(store.name) { stores.offers(store, store in connected) } }
        }
        val aggregated = aggregatedCall.await()
        val byStore = storeCalls.awaitAll()
        if (aggregated == null && byStore.all { it.second == null }) return@coroutineScope null

        val direct = byStore.flatMap { (store, offers) ->
            offers ?: saved.values.filter { it.sourceStore == store }
        }
        val fromGamerPower = if (aggregated != null) onlyOnStores(aggregated) else
            saved.values.filter { !it.isFromStore && offerStoreName(it.openGiveawayUrl) != null }
        val all = direct + StoreParsers.withoutDuplicates(fromGamerPower, direct)
        all.map { giveaway ->
            // Stores do not say when an offer started, so the day we first saw it stands.
            val known = saved[giveaway.id]
            if (giveaway.isFromStore && known != null) giveaway.copy(publishedDate = known.publishedDate) else giveaway
        }
    }

    /**
     * GamerPower also lists keys handed out by other sites and shops the app does not handle. Its
     * labels do not tell them apart, so each link is followed once and only those that end on a
     * store's own page are kept, with that page as their address.
     */
    private suspend fun onlyOnStores(giveaways: List<Giveaway>): List<Giveaway> {
        val candidates = giveaways.filter { offer ->
            offer.type in GiveawayTypes.ALL &&
                GiveawayPlatformNames.ALL.any { it in offer.platforms || it in offer.title }
        }
        val known = followedLinks.load()
        val found = candidates.filter { it.id !in known }
            .chunked(LINKS_AT_ONCE)
            .flatMap { group ->
                coroutineScope {
                    group.map { async { it.id to stores.finalAddress(it.openGiveawayUrl) } }.awaitAll()
                }
            }
            // A link not reached this time is tried again at the next update.
            .mapNotNull { (id, address) -> address?.let { id to it } }
        val current = candidates.map { it.id }.toSet()
        val addresses = known.filterKeys { it in current } + found
        if (addresses != known) followedLinks.save(addresses)

        return candidates.mapNotNull { giveaway ->
            val page = addresses[giveaway.id] ?: return@mapNotNull null
            // The label may name several stores, or Origin and the like: what counts is where the link leads.
            val store = offerStoreName(page) ?: return@mapNotNull null
            giveaway.copy(openGiveaway = page, openGiveawayUrl = page, platforms = store)
        }
    }

    private suspend fun <T> attempt(name: String, block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // The class name only: a message could carry part of a store's answer.
        Log.w("GiveawayFeed", "$name could not be read: ${e.javaClass.simpleName}")
        null
    }

    private companion object {
        const val LINKS_AT_ONCE = 4
    }
}
