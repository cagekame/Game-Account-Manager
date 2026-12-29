package com.rkbapps.gdealz.connect

import com.rkbapps.gdealz.db.PreferenceManager
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where GamerPower's links were found to lead, by giveaway id. Kept on the phone because Android
 * closes the app between two checks, and every link would otherwise be followed again each time.
 */
@Singleton
class FollowedLinks @Inject constructor(private val preferences: PreferenceManager) {

    suspend fun load(): Map<Int, String> =
        decode(preferences.getStringPreference(PreferenceManager.FOLLOWED_LINKS).first().orEmpty())

    suspend fun save(links: Map<Int, String>) =
        preferences.saveStringPreference(PreferenceManager.FOLLOWED_LINKS, encode(links))

    companion object {
        fun encode(links: Map<Int, String>): String =
            links.entries.joinToString("\n") { (id, address) -> "$id $address" }

        fun decode(text: String): Map<Int, String> = text.lines().mapNotNull { line ->
            val id = line.substringBefore(' ').toIntOrNull() ?: return@mapNotNull null
            line.substringAfter(' ', "").takeIf { it.isNotEmpty() }?.let { id to it }
        }.toMap()
    }
}
