package com.rkbapps.gdealz.navigation

import kotlinx.serialization.Serializable


sealed class Routes {

    @Serializable
    data object Main : Routes()

    @Serializable
    data object Splash : Routes()

    @Serializable
    data class Stores(val isFirstRun: Boolean = false) : Routes()

    @Serializable
    data object Library : Routes()

    @Serializable
    data object FreeDeals : Routes()

    @Serializable
    data class FreeGameDetails(val giveawayId: Int) : Routes()

    @Serializable
    data object Settings: Routes()

    @Serializable
    data object NotificationSettings: Routes()
}


