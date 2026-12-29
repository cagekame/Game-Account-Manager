package com.rkbapps.gdealz.models

import com.rkbapps.gdealz.network.GiveawayTypes

/**
 * User's notification choices.
 *
 * An empty [platforms] means "no restriction", not "nothing selected". [types] is never empty: DLC
 * has to be chosen, so it cannot be part of an unspoken "everything".
 */
data class NotificationPreferences(
    val giveawayEnabled: Boolean = true,
    val platforms: List<String> = emptyList(),
    val types: List<String> = GiveawayTypes.DEFAULT,
    val quietHoursEnabled: Boolean = false,
    /** Hour of day, 0..23. */
    val quietHoursStart: Int = 22,
    val quietHoursEnd: Int = 8,
)
