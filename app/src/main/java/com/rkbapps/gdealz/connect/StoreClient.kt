package com.rkbapps.gdealz.connect

import com.google.gson.Gson
import com.rkbapps.gdealz.db.entity.OwnedGame
import com.rkbapps.gdealz.models.Giveaway
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class ClaimOutcome {
    CLAIMED,
    ALREADY_OWNED,
    /** The session is missing or ran out. */
    SIGN_IN_NEEDED,
    /** The store wants something only the user can do, or answered in a way we do not know. */
    NEEDS_USER,
}

/** Reads offers from the stores and claims them where a plain request is enough. */
@Singleton
class StoreClient @Inject constructor(private val http: StoreHttp, private val gson: Gson) {

    /** True or false when the store says so, null when it cannot be told. */
    suspend fun isSignedIn(store: ConnectedStore): Boolean? = when (store) {
        ConnectedStore.STEAM -> StoreParsers.isSteamSignedIn(steamPage(STEAM_HOME).body)
        ConnectedStore.GOG -> when (http.get(GOG_STATUS, JSON).code) {
            401, 403 -> false
            // 404 only means that no giveaway is running.
            200, 404 -> true
            else -> null
        }
        ConnectedStore.LUNA -> lunaOffers().isSignedIn
        // Reading an order list proves it. Anything else proves nothing.
        ConnectedStore.EPIC -> runCatchingStore { StoreParsers.epicOrders(epicOrdersPage(null)) }?.let { true }
    }

    suspend fun offers(store: ConnectedStore, isConnected: Boolean): List<Giveaway> = when (store) {
        ConnectedStore.STEAM -> steamOffers(isConnected)
        ConnectedStore.GOG -> gogOffers(isConnected)
        // Luna's games need a Prime membership, so they are only shown to who connected it.
        ConnectedStore.LUNA -> if (isConnected) lunaOffers().giveaways else emptyList()
        ConnectedStore.EPIC -> epicOffers()
    }

    /** Where a link ends up, or null when it cannot be followed. */
    suspend fun finalAddress(url: String): String? = withTimeoutOrNull(8_000) {
        try {
            http.get(url).url.toString()
        } catch (_: IOException) {
            null
        }
    }

    /** Everything the user owns there. Throws rather than return part of a library. */
    suspend fun ownedGames(store: ConnectedStore): List<OwnedGame> = when (store) {
        ConnectedStore.STEAM -> steamLibrary()
        ConnectedStore.GOG -> allPages("1") { page ->
            val response = http.get("$GOG_LIBRARY&page=$page", JSON).orThrow("GOG's library")
            StoreParsers.gogLibrary(response.body, page.toInt())
        }
        ConnectedStore.EPIC -> allPages("") { token -> StoreParsers.epicOrders(epicOrdersPage(token)) }
        ConnectedStore.LUNA -> emptyList()
    }

    /** Epic lists the latest orders first, so what is new ends at the first game already known. */
    suspend fun newEpicGames(knownIds: Set<String>): List<OwnedGame> = allPages("") { token ->
        val page = StoreParsers.epicOrders(epicOrdersPage(token))
        if (page.games.any { it.gameId in knownIds }) page.copy(next = null) else page
    }

    private suspend fun allPages(first: String, read: suspend (String) -> LibraryPage): List<OwnedGame> {
        val games = mutableListOf<OwnedGame>()
        val asked = mutableSetOf<String>()
        var next: String? = first
        while (next != null) {
            if (!asked.add(next) || asked.size > MAX_PAGES) throw StoreChangedException("A library has no last page")
            // One page after the other, unhurried, as a person would.
            if (asked.size > 1) delay(300)
            val page = read(next)
            games += page.games
            next = page.next
        }
        return games
    }

    private suspend fun epicOrdersPage(token: String?): String {
        val url = EPIC_ORDERS.toHttpUrl().newBuilder()
            .apply { if (!token.isNullOrEmpty()) addQueryParameter("nextPageToken", token) }.build()
        return http.get(url.toString(), JSON).orThrow("Epic's orders").body
    }

    private suspend fun steamLibrary(): List<OwnedGame> {
        // Signed out, Steam sends empty lists that would read as "owns nothing".
        if (StoreParsers.isSteamSignedIn(steamPage(STEAM_HOME).body) != true) {
            throw StoreChangedException("Steam does not see you as signed in")
        }
        val userData = steamUserData()
        // Every account has at least Steam's own package.
        if (StoreParsers.steamOwnedPackages(userData).isEmpty()) throw StoreChangedException("Steam sent an empty library")
        return StoreParsers.steamOwnedApps(userData).sorted().chunked(STEAM_NAMES_PER_CALL).flatMapIndexed { index, ids ->
            if (index > 0) delay(300)
            val request = mapOf(
                "ids" to ids.map { mapOf("appid" to it) },
                "context" to mapOf("language" to "english", "country_code" to "US"),
            )
            val url = STEAM_CATALOGUE.toHttpUrl().newBuilder().addQueryParameter("input_json", gson.toJson(request)).build()
            StoreParsers.steamGames(http.get(url.toString(), JSON).orThrow("Steam's catalogue").body)
        }
    }

    private suspend fun <T> runCatchingStore(block: suspend () -> T): T? = try {
        block()
    } catch (_: StoreChangedException) {
        null
    }

    /** Throws on a network failure, so the caller can try again later. */
    suspend fun claim(giveaway: Giveaway): ClaimOutcome = when (giveaway.sourceStore) {
        ConnectedStore.STEAM -> claimSteam(giveaway)
        ConnectedStore.GOG -> {
            val response = http.get(GOG_CLAIM, JSON)
            StoreParsers.gogClaimOutcome(response.code, response.body)
        }
        else -> ClaimOutcome.NEEDS_USER
    }

    private suspend fun steamOffers(isConnected: Boolean): List<Giveaway> {
        val offers = STEAM_CATEGORIES.flatMap { (category, type) ->
            val response = http.get("$STEAM_SEARCH&category1=$category").orThrow("Steam search")
            StoreParsers.steamSearch(response.body, type)
        }.distinctBy { it.id }
        if (!isConnected || offers.isEmpty()) return offers
        val owned = runCatching { StoreParsers.steamOwnedApps(steamUserData()) }.getOrDefault(emptySet())
        return offers.map { it.copy(isClaimed = StoreParsers.steamAppId(it.openGiveawayUrl) in owned) }
    }

    private suspend fun gogOffers(isConnected: Boolean): List<Giveaway> {
        val home = http.get(GOG_HOME).orThrow("GOG's homepage")
        val giveaway = StoreParsers.gogGiveaway(home.body) ?: return emptyList()
        if (!isConnected) return listOf(giveaway)
        val status = http.get(GOG_STATUS, JSON)
        val isClaimed = status.isSuccessful &&
            runCatching { StoreParsers.isGogGiveawayClaimed(status.body) }.getOrDefault(false)
        return listOf(giveaway.copy(isClaimed = isClaimed))
    }

    private suspend fun epicOffers(): List<Giveaway> {
        val country = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"
        val response = http.get("$EPIC_PROMOTIONS?country=$country&allowCountries=$country")
        return StoreParsers.epicPromotions(response.orThrow("Epic's promotions").body)
    }

    private suspend fun lunaOffers(): LunaOffers {
        val page = http.get(LunaHosts.CLAIMS_URL).orThrow("Luna's claims page")
        // The token only works on the country site that issued it.
        val host = page.url.host
        if (!LunaHosts.isLuna(host)) throw StoreChangedException("Luna ended up on $host")
        val token = StoreParsers.lunaCsrfToken(page.body) ?: throw StoreChangedException("Luna's page has no token")
        val payload = mapOf(
            "operationName" to "PrimeFreeGames",
            "variables" to mapOf("pageSize" to 999),
            "query" to StoreParsers.LUNA_QUERY,
        )
        val response = http.postJson(
            "https://$host/graphql", gson.toJson(payload),
            mapOf(
                "Origin" to "https://$host",
                "csrf-token" to token,
                "client-id" to "CarboniteApp",
                "prime-gaming-language" to "en-US",
            )
        )
        return StoreParsers.lunaOffers(response.orThrow("Luna's offers").body, host)
    }

    private suspend fun claimSteam(giveaway: Giveaway): ClaimOutcome {
        val appId = StoreParsers.steamAppId(giveaway.openGiveawayUrl) ?: return ClaimOutcome.NEEDS_USER
        val page = steamPage("https://store.steampowered.com/app/$appId/?l=english")
        if (StoreParsers.isSteamSignedIn(page.body) == false) return ClaimOutcome.SIGN_IN_NEEDED
        // Steam asks for a date of birth first; that answer is the user's to give.
        if (page.url.encodedPath.startsWith("/agecheck")) return ClaimOutcome.NEEDS_USER

        if (appId in StoreParsers.steamOwnedApps(steamUserData())) return ClaimOutcome.ALREADY_OWNED
        val form = StoreParsers.steamFreeLicenseForm(page.body, appId) ?: return ClaimOutcome.NEEDS_USER
        http.postForm(
            form.action, form.fields,
            mapOf("Origin" to "https://store.steampowered.com", "Referer" to page.url.toString())
        )
        // Only the library itself counts as proof. It can lag a moment behind a new licence.
        repeat(3) {
            delay(3_000)
            if (form.subId in StoreParsers.steamOwnedPackages(steamUserData())) return ClaimOutcome.CLAIMED
        }
        return ClaimOutcome.NEEDS_USER
    }

    private suspend fun steamUserData(): String =
        http.get("$STEAM_USERDATA?t=${System.currentTimeMillis()}").orThrow("Steam's library").body

    /** Steam's store session is short lived; its sign-in site renews it from the longer one. */
    private suspend fun steamPage(url: String): StoreResponse {
        val page = http.get(url).orThrow("Steam")
        if (StoreParsers.isSteamSignedIn(page.body) != false) return page
        http.get(STEAM_REFRESH)
        return http.get(url).orThrow("Steam")
    }

    private fun StoreResponse.orThrow(what: String): StoreResponse =
        if (isSuccessful) this else throw StoreChangedException("$what answered $code")

    private companion object {
        val JSON = mapOf("Accept" to "application/json")
        const val STEAM_HOME = "https://store.steampowered.com/"
        const val STEAM_SEARCH = "https://store.steampowered.com/search/results/" +
            "?query&start=0&count=50&maxprice=free&specials=1&infinite=1&l=english"
        val STEAM_CATEGORIES = listOf(998 to "Game")
        const val STEAM_USERDATA = "https://store.steampowered.com/dynamicstore/userdata/"
        const val STEAM_REFRESH =
            "https://login.steampowered.com/jwt/refresh?redir=https%3A%2F%2Fstore.steampowered.com%2F"
        const val STEAM_CATALOGUE = "https://api.steampowered.com/IStoreBrowseService/GetItems/v1/"
        const val STEAM_NAMES_PER_CALL = 100
        const val GOG_LIBRARY =
            "https://www.gog.com/account/getFilteredProducts?hiddenFlag=0&mediaType=1&sortBy=title"
        const val EPIC_ORDERS = "https://www.epicgames.com/account/v2/payment/ajaxGetOrderHistory" +
            "?sortDir=DESC&sortBy=DATE&locale=en-US"
        const val MAX_PAGES = 300
        const val GOG_HOME = "https://www.gog.com/en/"
        const val GOG_STATUS = "https://www.gog.com/giveaway/status"
        const val GOG_CLAIM = "https://www.gog.com/giveaway/claim"
        const val EPIC_PROMOTIONS =
            "https://store-site-backend-static-ipv4.ak.epicgames.com/freeGamesPromotions"
    }
}
