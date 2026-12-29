package com.rkbapps.gdealz.models

import com.rkbapps.gdealz.network.GiveawayTypes
import com.rkbapps.gdealz.util.matchesFilter

data class FreeDealsFilter(
    val stores: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    /** Off unless asked for: the list is first of all about free games. */
    val showDlc: Boolean = false,
)

val Giveaway.isDlc: Boolean get() = type.equals(GiveawayTypes.DLC, ignoreCase = true)

/** What the Free tab lists: DLC only when asked for, and always below the games. */
fun List<Giveaway>.visibleWith(filter: FreeDealsFilter): List<Giveaway> =
    filter { it.matchesFilter(filter.stores, filter.types) && (!it.isDlc || filter.showDlc || filter.types.isNotEmpty()) }
        .sortedBy { it.isDlc }
