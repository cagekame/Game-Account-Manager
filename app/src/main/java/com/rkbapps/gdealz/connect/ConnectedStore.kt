package com.rkbapps.gdealz.connect

import androidx.annotation.StringRes
import com.rkbapps.gdealz.R
import com.rkbapps.gdealz.db.entity.OwnedGame
import com.rkbapps.gdealz.models.Giveaway
import com.rkbapps.gdealz.models.isDlc
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * A store the user can sign in to from the app.
 *
 * [claimsDirectly] stores accept a claim as a plain request made with the user's own session. The
 * others end in a page the user has to confirm, so the app only opens it.
 */
enum class ConnectedStore(
    val displayName: String,
    val loginUrl: String,
    /** Host suffixes that belong to the store; used for claim links and for clearing cookies. */
    val domains: List<String>,
    val claimsDirectly: Boolean,
    /** Luna hands its games out on other stores, so it has no list of its own. */
    val hasLibrary: Boolean,
    @param:StringRes val description: Int,
) {
    STEAM(
        displayName = "Steam",
        loginUrl = "https://store.steampowered.com/login/",
        domains = listOf("steampowered.com", "steamcommunity.com"),
        claimsDirectly = true,
        hasLibrary = true,
        description = R.string.store_claims_automatically,
    ),
    GOG(
        displayName = "GOG",
        loginUrl = "https://www.gog.com/en",
        domains = listOf("gog.com"),
        claimsDirectly = true,
        hasLibrary = true,
        description = R.string.store_claims_automatically,
    ),
    LUNA(
        displayName = "Amazon Luna",
        loginUrl = LunaHosts.CLAIMS_URL,
        domains = LunaHosts.AMAZON_DOMAINS,
        claimsDirectly = false,
        hasLibrary = false,
        description = R.string.store_luna_desc,
    ),
    EPIC(
        displayName = "Epic Games Store",
        // With the shop's client id, as in [signedInUrl]: without it only the account's session is
        // opened, and the shop, which has its own, can still refuse the order.
        loginUrl = "https://www.epicgames.com/id/login?noHostRedirect=true" +
            "&redirectUrl=https%3A%2F%2Fstore.epicgames.com%2F&client_id=875a3b57d3a640a6b7f9b4e883463ab4",
        domains = listOf("epicgames.com"),
        claimsDirectly = false,
        hasLibrary = true,
        description = R.string.store_opens_page,
    );

    /**
     * [url] by way of the store's sign-in, for when the store refuses it. Epic's shop keeps a session
     * of its own, renewed there. Epic then asks which account to use, so it is not the way to go first.
     */
    fun signedInUrl(url: String): String = if (this != EPIC) url else
        "https://www.epicgames.com/id/login".toHttpUrl().newBuilder()
            .addQueryParameter("noHostRedirect", "true")
            .addQueryParameter("redirectUrl", url)
            .addQueryParameter("client_id", EPIC_WEB_CLIENT_ID)
            .build().toString()

    fun owns(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        return parsed.isHttps && domains.any { parsed.host.isWithin(it) }
    }

    companion object {
        /** Public id of Epic's own website, the same in every browser. */
        private const val EPIC_WEB_CLIENT_ID = "875a3b57d3a640a6b7f9b4e883463ab4"

        fun ofUrl(url: String): ConnectedStore? = entries.firstOrNull { it.owns(url) }
    }
}

/**
 * Ubisoft gives a game away only now and then, so its offers are announced without a sign-in and
 * claimed in the user's own browser.
 */
object Ubisoft {
    const val NAME = "Ubisoft"
    private val DOMAINS = listOf("ubisoft.com", "ubi.com", "ubisoftconnect.com")

    fun owns(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        return parsed.isHttps && DOMAINS.any { parsed.host.isWithin(it) }
    }
}

private fun String.isWithin(domain: String): Boolean = this == domain || endsWith(".$domain")

/** The name of the store a link leads to, or null when it is not one the app shows. */
fun offerStoreName(url: String): String? =
    ConnectedStore.ofUrl(url)?.displayName ?: Ubisoft.NAME.takeIf { Ubisoft.owns(url) }

object LunaHosts {
    const val HOST = "luna.amazon.com"
    const val CLAIMS_URL = "https://$HOST/claims/home"

    /** Amazon moves each user to the Luna site of their country, where their session lives. */
    val AMAZON_DOMAINS = listOf(
        "amazon.com", "amazon.it", "amazon.fr", "amazon.de", "amazon.es", "amazon.co.uk",
        "amazon.ca", "amazon.nl", "amazon.com.be", "amazon.pl", "amazon.se",
    )

    fun isLuna(host: String): Boolean = AMAZON_DOMAINS.any { host == "luna.$it" }
}

/** Whether the user has this game in any library that was read. [ownedKeys] is [StoreLibrary.ownedKeys]. */
fun Giveaway.isOwned(ownedKeys: Set<String>): Boolean = StoreParsers.matchKey(title) in ownedKeys

/**
 * False only for DLC whose game the user does not have. It has to be on the same store: a DLC does
 * not work with a copy bought elsewhere. [games] is [StoreLibrary.games].
 */
fun Giveaway.isUsableWith(games: List<OwnedGame>): Boolean {
    if (!isDlc) return true
    val store = ConnectedStore.ofUrl(openGiveawayUrl)?.name ?: return false
    return games.any { it.store == store && StoreParsers.isExtraOf(title, it.title) }
}

/** Giveaways read straight from a store have negative ids; GamerPower's own ids are positive. */
val Giveaway.isFromStore: Boolean get() = id < 0

/** The store this giveaway was read from, or null when it came from GamerPower. */
val Giveaway.sourceStore: ConnectedStore?
    get() = if (isFromStore) ConnectedStore.ofUrl(openGiveawayUrl) else null

/**
 * A stable id for a store offer. Kept below -1000 because small negative numbers are already used
 * as notification ids.
 */
fun storeOfferId(key: String): Int = -((key.hashCode() and 0x7fffffff) % 2_000_000_000) - 1000
