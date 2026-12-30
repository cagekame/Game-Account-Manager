package com.rkbapps.gdealz.connect

import com.rkbapps.gdealz.db.PreferenceManager
import com.rkbapps.gdealz.models.Giveaway
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Games the user does not want to be offered. Kept by title rather than by offer, so a game stays
 * hidden when it comes back later or on another store.
 */
@Singleton
class HiddenGames @Inject constructor(private val preferences: PreferenceManager) {

    private val mutex = Mutex()

    val keys: Flow<Set<String>> =
        preferences.getStringPreference(PreferenceManager.HIDDEN_GAMES).map { decode(it.orEmpty()) }

    suspend fun setHidden(giveaway: Giveaway, hidden: Boolean) = mutex.withLock {
        val key = StoreParsers.matchKey(giveaway.title)
        val current = keys.first()
        preferences.saveStringPreference(PreferenceManager.HIDDEN_GAMES, encode(if (hidden) current + key else current - key))
    }

    companion object {
        /** Keys hold only letters and digits, so a line each is enough. */
        fun encode(keys: Set<String>): String = keys.joinToString("\n")

        fun decode(text: String): Set<String> = text.lines().filter { it.isNotEmpty() }.toSet()
    }
}

/** [hiddenKeys] is [HiddenGames.keys]. */
fun Giveaway.isHidden(hiddenKeys: Set<String>): Boolean = StoreParsers.matchKey(title) in hiddenKeys
