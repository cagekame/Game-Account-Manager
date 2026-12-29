package com.rkbapps.gdealz.network

import com.rkbapps.gdealz.connect.ConnectedStore
import com.rkbapps.gdealz.connect.Ubisoft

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
    /** Listed and notified only when the user turns it on, and never claimed by itself. */
    const val DLC = "DLC"

    val DEFAULT = listOf("Game", "Early Access")
    val ALL = DEFAULT + DLC
}

/** The stores offers are shown from, named as in [com.rkbapps.gdealz.models.Giveaway.platforms]. */
object GiveawayPlatformNames {
    val ALL = ConnectedStore.entries.map { it.displayName } + Ubisoft.NAME
}

object GiveawaySortingOptions {
    const val DATE = "date"
    const val VALUE = "value"
    const val POPULARITY = "popularity"

    /*
    date, value, popularity
     */

}
