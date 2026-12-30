package com.rkbapps.gdealz.models

import com.rkbapps.gdealz.network.GiveawayTypes
import com.rkbapps.gdealz.util.matchesFilter

data class FreeDealsFilter(
    val stores: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val showDlc: Boolean = true,
    /** Lists the games the user hid, and only those, so they can be brought back. */
    val showHidden: Boolean = false,
)

val Giveaway.isDlc: Boolean get() = type.equals(GiveawayTypes.DLC, ignoreCase = true)

/** What the Free tab lists: DLC unless turned off, and always below the games. */
fun List<Giveaway>.visibleWith(filter: FreeDealsFilter): List<Giveaway> =
    filter { it.matchesFilter(filter.stores, filter.types) && (!it.isDlc || filter.showDlc || filter.types.isNotEmpty()) }
        .sortedBy { it.isDlc }
