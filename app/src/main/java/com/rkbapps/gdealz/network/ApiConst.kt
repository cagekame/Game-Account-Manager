package com.rkbapps.gdealz.network

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ApiConst {
    const val BASE_URL_GAME_POWER = "https://www.gamerpower.com/api/"

    fun getFormattedDate(
        timestamp: Long?,
        format: String = "MMM dd, yyyy",
        //timeZone: TimeZone = TimeZone.getDefault()
    ): String? {
        Log.d("TAG", "getFormattedDate: $timestamp")
        if (timestamp==null || timestamp <= 0) {
            return null // Return null if timestamp is invalid
        }
        return try {
            val date = Date(timestamp * 1000L)
            val sdf = SimpleDateFormat(format, Locale.getDefault())
            //sdf.timeZone = timeZone
            sdf.format(date)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun getFormattedDate(dateString: String,format:String ="yyyy-MM-dd HH:mm:ss" ): String? {
        return try {
            val inputFormat = SimpleDateFormat(format, Locale.getDefault())
            val date = inputFormat.parse(dateString)
            val outputFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            date?.let { outputFormat.format(it) } // Safely format if date is not null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }




}


object GiveawayPlatforms {
    const val PC = "pc"
    const val STEAM = "steam"
    const val EPIC = "epic-games-store"
    const val UBISOFT = "ubisoft"
    const val GOG = "gog"
    const val ANDROID = "android"
    const val IOS = "ios"
    const val PS4 = "ps4.ps5"
    const val XBOX = "xbox-one.xbox-series-xs.xbox-360"
    /*
*
* eg: pc, steam, epic-games-store, ubisoft, gog, itchio, ps4, ps5, xbox-one, xbox-series-xs,
*  switch, android, ios, vr, battlenet, origin, drm-free, xbox-360
* */
}

/**
 * Content types GamerPower reports on a giveaway.
 *
 * "Other" is deliberately absent: [com.rkbapps.gdealz.db.dao.GiveawaysDao.getGiveawaysByClaimed]
 * filters it out, so notifying about one would deep link to an item the Free tab never lists.
 */
object GiveawayTypes {
    val ALL = listOf("Game", "Early Access")

    /** Never offered: it is of no use without the game it belongs to. */
    const val DLC = "DLC"
}

/**
 * Platform display names as GamerPower returns them inside [com.rkbapps.gdealz.models.Giveaway.platforms].
 *
 * Kept static rather than derived from the cached giveaways: both fetch paths request
 * [GiveawayPlatforms.PC] only, and the table is empty on a fresh install.
 */
object GiveawayPlatformNames {
    val ALL = listOf(
        "PC", "Steam", "Epic Games Store", "GOG", "Ubisoft",
        "Amazon Luna", "Itch.io", "DRM-Free", "Battle.net", "Origin", "VR"
    )
}

object GiveawaySortingOptions {
    const val DATE = "date"
    const val VALUE = "value"
    const val POPULARITY = "popularity"

    /*
    date, value, popularity
     */

}
