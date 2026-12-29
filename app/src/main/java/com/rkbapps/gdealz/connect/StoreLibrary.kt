package com.rkbapps.gdealz.connect

import android.util.Log
import com.rkbapps.gdealz.db.PreferenceManager
import com.rkbapps.gdealz.db.dao.OwnedGamesDao
import com.rkbapps.gdealz.db.entity.OwnedGame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class LibraryState { UNREAD, READING, READ, FAILED }

/**
 * The games the user owns on the connected stores.
 *
 * Read with the user's own session straight from each store and kept in this app's private
 * database, which is never backed up. Disconnecting a store deletes its list.
 */
@Singleton
class StoreLibrary @Inject constructor(
    private val client: StoreClient,
    private val connections: StoreConnections,
    private val dao: OwnedGamesDao,
    private val preferences: PreferenceManager,
) {

    // Outlives the screens: a long library is still being read after the sign-in page closes.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val locks = ConnectedStore.entries.associateWith { Mutex() }
    private val timesLock = Mutex()
    private val lastChecks = ConcurrentHashMap<ConnectedStore, Long>()

    private val _running = MutableStateFlow<Map<ConnectedStore, LibraryState>>(emptyMap())

    /** Why the last read failed. Holds our own words and status codes, never a store's answer. */
    private val _failures = MutableStateFlow<Map<ConnectedStore, String>>(emptyMap())
    val failures = _failures.asStateFlow()

    /** Only stores that are connected and have a library to read. */
    val states: Flow<Map<ConnectedStore, LibraryState>> =
        combine(_running.asStateFlow(), connections.connected, readTimes()) { running, connected, times ->
            connected.filter { it.hasLibrary }.sorted().associateWith {
                running[it] ?: if (it in times) LibraryState.READ else LibraryState.UNREAD
            }
        }

    /** A store whose session ran out shows nothing until the user signs in again. */
    val games: Flow<List<OwnedGame>> = combine(dao.getAll(), connections.connected) { games, connected ->
        val names = connected.map { it.name }.toSet()
        games.filter { it.store in names }
    }

    /** Match keys of every owned game, on whichever store. */
    val ownedKeys: Flow<Set<String>> = games.map { games -> games.map { it.matchKey }.toSet() }

    fun refresh(store: ConnectedStore) {
        scope.launch { read(store) }
    }

    fun refreshAll() {
        scope.launch { connections.current().forEach { launch { read(it) } } }
    }

    /**
     * What the app does on its own whenever it is shown: a game may have been added elsewhere in the
     * meantime. A few minutes apart at most, so switching between apps does not bother the stores.
     */
    fun refreshOld() {
        scope.launch {
            val times = readTimes().first()
            connections.current().filter { it.hasLibrary }.forEach { store ->
                val now = System.currentTimeMillis()
                val isOld = now - (times[store] ?: 0) !in 0..MAX_AGE_MILLIS
                val isChecked = now - (lastChecks[store] ?: 0) in 0..CHECK_INTERVAL_MILLIS
                if (!isChecked) launch { read(store, onlyNew = !isOld) }
            }
        }
    }

    /** Twice, because a store can take a moment to list what was just added. */
    fun refreshAfterClaim(store: ConnectedStore) {
        scope.launch {
            read(store, onlyNew = true)
            delay(RECHECK_MILLIS)
            read(store, onlyNew = true)
        }
    }

    /** False when the store could not be read; the list it had is kept. */
    private suspend fun read(store: ConnectedStore, onlyNew: Boolean = false): Boolean {
        if (!store.hasLibrary) return false
        return locks.getValue(store).withLock {
            if (store !in connections.current()) return@withLock false
            lastChecks[store] = System.currentTimeMillis()
            _running.update { it + (store to LibraryState.READING) }
            try {
                // Only Epic's list is long enough, one order at a time, to be worth a shortcut.
                val known = if (onlyNew && store == ConnectedStore.EPIC && store in readTimes().first()) {
                    dao.getIds(store.name).toSet()
                } else emptySet()
                val games = if (known.isEmpty()) client.ownedGames(store) else client.newEpicGames(known)
                // The user may have disconnected it in the meantime.
                if (store in connections.current()) {
                    if (known.isEmpty()) {
                        dao.replaceStore(store.name, games)
                        saveTime(store, System.currentTimeMillis())
                    } else {
                        dao.insertAll(games)
                    }
                }
                _running.update { it - store }
                _failures.update { it - store }
                true
            } catch (e: CancellationException) {
                _running.update { it - store }
                throw e
            } catch (e: Exception) {
                // The class name only: a message could carry part of a store's answer.
                Log.w("StoreLibrary", "${store.name} could not be read: ${e.javaClass.simpleName}")
                val reason = if (e is StoreChangedException) e.message else null
                _failures.update { it + (store to (reason ?: e.javaClass.simpleName)) }
                _running.update { it + (store to LibraryState.FAILED) }
                false
            }
        }
    }

    /** Call after the store was disconnected, so a read that is still running cannot bring it back. */
    suspend fun forget(store: ConnectedStore) = locks.getValue(store).withLock {
        dao.deleteStore(store.name)
        saveTime(store, null)
        _running.update { it - store }
    }

    private fun readTimes(): Flow<Map<ConnectedStore, Long>> =
        preferences.getStringPreference(PreferenceManager.LIBRARY_READ_TIMES).map { saved ->
            saved.orEmpty().split(',').mapNotNull { entry ->
                val store = ConnectedStore.entries.firstOrNull { it.name == entry.substringBefore(':') }
                val time = entry.substringAfter(':', "").toLongOrNull()
                if (store != null && time != null) store to time else null
            }.toMap()
        }

    private suspend fun saveTime(store: ConnectedStore, time: Long?) = timesLock.withLock {
        val times = readTimes().first() - store + listOfNotNull(time?.let { store to it })
        preferences.saveStringPreference(
            PreferenceManager.LIBRARY_READ_TIMES,
            times.entries.joinToString(",") { "${it.key.name}:${it.value}" }
        )
    }

    private companion object {
        val MAX_AGE_MILLIS = TimeUnit.HOURS.toMillis(12)
        val CHECK_INTERVAL_MILLIS = TimeUnit.MINUTES.toMillis(3)
        const val RECHECK_MILLIS = 20_000L
    }
}
