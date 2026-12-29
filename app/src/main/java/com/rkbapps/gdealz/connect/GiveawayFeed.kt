package com.rkbapps.gdealz.connect

import android.util.Log
import com.rkbapps.gdealz.db.dao.GiveawaysDao
import com.rkbapps.gdealz.models.Giveaway
import com.rkbapps.gdealz.network.GiveawayTypes
import com.rkbapps.gdealz.network.api.GamePowerApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import javax.inject.Singleton

/** Every free offer the app knows about: GamerPower plus the stores themselves. */
@Singleton
class GiveawayFeed @Inject constructor(
    private val gamePowerApi: GamePowerApi,
    private val stores: StoreClient,
    private val connections: StoreConnections,
    private val dao: GiveawaysDao,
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
        val fromGamerPower = aggregated ?: saved.values.filterNot { it.isFromStore }
        val all = direct + StoreParsers.withoutDuplicates(fromGamerPower, direct)
        all.filterNot { it.type.equals(GiveawayTypes.DLC, ignoreCase = true) }.map { giveaway ->
            // Stores do not say when an offer started, so the day we first saw it stands.
            val known = saved[giveaway.id]
            if (giveaway.isFromStore && known != null) giveaway.copy(publishedDate = known.publishedDate) else giveaway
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
}
