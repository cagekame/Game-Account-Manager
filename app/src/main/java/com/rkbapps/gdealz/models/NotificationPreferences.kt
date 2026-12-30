package com.rkbapps.gdealz.models

import com.rkbapps.gdealz.network.GiveawayTypes

/**
 * User's notification choices.
 *
 * An empty [platforms] or [types] means "no restriction", not "nothing selected".
 */
data class NotificationPreferences(
    val giveawayEnabled: Boolean = true,
    val platforms: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val quietHoursEnabled: Boolean = false,
    /** Hour of day, 0..23. */
    val quietHoursStart: Int = 22,
    val quietHoursEnd: Int = 8,
) {
    /** The choice made for notifications also holds for the Free tab. */
    val includesDlc: Boolean get() = types.isEmpty() || GiveawayTypes.DLC in types
}
