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
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Every free offer on the stores the app shows: read from them, plus what GamerPower knows about them. */
@Singleton
class GiveawayFeed @Inject constructor(
    private val gamePowerApi: GamePowerApi,
    private val stores: StoreClient,
    private val connections: StoreConnections,
    private val dao: GiveawaysDao,
) {

    /** Offers already seen to lead to another site. */
    private val elsewhere: MutableSet<Int> = ConcurrentHashMap.newKeySet()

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
        val fromGamerPower = onlyOnStores(aggregated ?: saved.values.filterNot { it.isFromStore }, saved)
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
    private suspend fun onlyOnStores(giveaways: List<Giveaway>, saved: Map<Int, Giveaway>): List<Giveaway> =
        giveaways
            .filter { offer ->
                offer.id !in elsewhere && offer.type in GiveawayTypes.ALL &&
                    GiveawayPlatformNames.ALL.any { it in offer.platforms || it in offer.title }
            }
            .chunked(LINKS_AT_ONCE)
            .flatMap { group ->
                coroutineScope { group.map { async { withStorePage(it, saved[it.id]) } }.awaitAll() }
            }
            .filterNotNull()

    private suspend fun withStorePage(giveaway: Giveaway, known: Giveaway?): Giveaway? {
        val page = known?.openGiveawayUrl?.takeIf { offerStoreName(it) != null }
            ?: stores.finalAddress(giveaway.openGiveawayUrl)
            // Not reached this time, so it is tried again at the next update.
            ?: return null
        val store = offerStoreName(page)
        if (store == null) {
            elsewhere += giveaway.id
            return null
        }
        // The label may name several stores, or Origin and the like: what counts is where the link leads.
        return giveaway.copy(openGiveaway = page, openGiveawayUrl = page, platforms = store)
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
