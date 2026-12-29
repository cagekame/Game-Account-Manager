package com.rkbapps.gdealz.connect

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.rkbapps.gdealz.db.entity.OwnedGame
import com.rkbapps.gdealz.models.Giveaway
import com.rkbapps.gdealz.network.GiveawayTypes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Thrown when a store answers in a shape we do not know, so it is never read as "nothing free". */
class StoreChangedException(message: String) : Exception(message)

data class SteamLicenseForm(val action: String, val subId: Int, val fields: Map<String, String>)

/** One page of a library. [next] is what the store wants to be asked for next, null on the last page. */
data class LibraryPage(val games: List<OwnedGame>, val next: String?)

data class LunaOffers(val isSignedIn: Boolean, val giveaways: List<Giveaway>)

/** Pure parsing of store answers. No Android types here, so all of it is unit tested. */
object StoreParsers {

    const val LUNA_QUERY = "query PrimeFreeGames(\$pageSize: Int) { " +
        "currentUser { isSignedIn isAmazonPrime isTwitchPrime } " +
        "games: items(collectionType: FREE_GAMES, pageSize: \$pageSize) { items { " +
        "id isFGWP isDirectEntitlement " +
        "assets { title externalClaimLink cardMedia { defaultMedia { src1x } } } " +
        "offers { id endTime offerSelfConnection { eligibility { offerState isClaimed canClaim missingRequiredAccountLink } } } " +
        "} } }"

    private const val STEAM_FREE_LICENSE_PREFIX = "https://store.steampowered.com/freelicense/"

    /** Games and mods, as Steam numbers them. */
    private val STEAM_GAME_TYPES = setOf(0L, 2L)

    // region Steam

    fun steamSearch(json: String, type: String): List<Giveaway> {
        val html = parseObject(json).string("results_html")
            ?: throw StoreChangedException("Steam search has no results")
        return Regex("""<a\s[^>]*search_result_row.*?</a>""", RegexOption.DOT_MATCHES_ALL).findAll(html)
            .mapNotNull { match ->
                val row = match.value
                if (Regex("""data-discount="(\d+)"""").find(row)?.groupValues?.get(1) != "100") return@mapNotNull null
                val appId = Regex("""data-ds-appid="(\d+)"""").find(row)?.groupValues?.get(1) ?: return@mapNotNull null
                val title = Regex("""class="title">([^<]+)<""").find(row)?.groupValues?.get(1) ?: return@mapNotNull null
                storeGiveaway(
                    key = "steam:$appId",
                    title = title.unescapeHtml().trim(),
                    storeName = "Steam",
                    link = "https://store.steampowered.com/app/$appId/",
                    image = "https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/$appId/header.jpg",
                    type = type,
                )
            }.toList()
    }

    /** Null when the page does not say, which must not be taken for signed out. */
    fun isSteamSignedIn(html: String): Boolean? =
        Regex("""g_AccountID\s*=\s*(\d+)""").find(html)?.groupValues?.get(1)?.let { it != "0" }

    fun steamAppId(url: String): Int? =
        Regex("""/app/(\d+)""").find(url)?.groupValues?.get(1)?.toIntOrNull()

    /**
     * The "Add to Account" form of a free promotion.
     *
     * Only a form that posts to Steam's free-license address is accepted. A paid package posts to
     * the cart instead, so a game that stopped being free can never be ordered from here.
     */
    fun steamFreeLicenseForm(html: String, appId: Int): SteamLicenseForm? =
        Regex("""<form[^>]*name="add_to_cart_(\d+)"[^>]*>(.*?)</form>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(html)
            .mapNotNull { match ->
                val action = Regex("""action="([^"]+)"""").find(match.value.substringBefore('>'))
                    ?.groupValues?.get(1)?.unescapeHtml() ?: return@mapNotNull null
                if (!action.startsWith(STEAM_FREE_LICENSE_PREFIX)) return@mapNotNull null
                val fields = Regex("""<input[^>]*name="([^"]+)"[^>]*value="([^"]*)"""")
                    .findAll(match.groupValues[2])
                    .associate { it.groupValues[1] to it.groupValues[2].unescapeHtml() }
                if (fields["navdata_appid"]?.let { it != appId.toString() } == true) return@mapNotNull null
                val subId = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                SteamLicenseForm(action, subId, fields)
            }.firstOrNull()

    fun steamOwnedApps(json: String): Set<Int> = steamIds(json, "rgOwnedApps")

    fun steamOwnedPackages(json: String): Set<Int> = steamIds(json, "rgOwnedPackages")

    /**
     * The names of owned apps, from Steam's public catalogue. Owned apps also include DLC, demos
     * and soundtracks, which are left out, and apps no longer in the catalogue, which have no name.
     */
    fun steamGames(json: String): List<OwnedGame> {
        val items = parseObject(json).obj("response")?.array("store_items")
            ?: throw StoreChangedException("Steam's catalogue lists no items")
        return items.objects()
            .filter { it.number("type") in STEAM_GAME_TYPES }
            .mapNotNull { ownedGame(ConnectedStore.STEAM, it.number("appid")?.toString(), it.string("name")) }
    }

    private fun steamIds(json: String, key: String): Set<Int> =
        parseObject(json).array(key)?.mapNotNull { runCatching { it.asInt }.getOrNull() }?.toSet()
            ?: throw StoreChangedException("Steam's library answer has no $key")

    // endregion

    private val EPIC_EXTRAS = setOf("DLC", "ADD_ON")

    // region Epic

    fun epicPromotions(json: String, now: Date = Date()): List<Giveaway> {
        val elements = parseObject(json).obj("data")?.obj("Catalog")?.obj("searchStore")?.array("elements")
            ?: throw StoreChangedException("Epic's promotions have no elements")
        return elements.mapNotNull { it.asObjectOrNull() }.mapNotNull { element ->
            val end = element.obj("promotions")?.array("promotionalOffers").objects()
                .flatMap { it.array("promotionalOffers").objects() }
                .firstOrNull { offer ->
                    val start = parseIsoDate(offer.string("startDate")) ?: return@firstOrNull false
                    val end = parseIsoDate(offer.string("endDate")) ?: return@firstOrNull false
                    val left = offer.obj("discountSetting")?.get("discountPercentage")
                    left != null && left.isJsonPrimitive && left.asInt == 0 && !now.before(start) && now.before(end)
                }?.string("endDate") ?: return@mapNotNull null

            val price = element.obj("price")?.obj("totalPrice")?.get("discountPrice")
            if (price == null || !price.isJsonPrimitive || price.asInt != 0) return@mapNotNull null

            val title = element.string("title") ?: return@mapNotNull null
            val slug = epicSlug(element) ?: return@mapNotNull null
            val images = element.array("keyImages").objects()
            val image = listOf("OfferImageWide", "DieselStoreFrontWide", "Thumbnail", "OfferImageTall")
                .firstNotNullOfOrNull { type -> images.firstOrNull { it.string("type") == type }?.string("url") }
            storeGiveaway(
                key = "epic:$slug",
                title = title,
                storeName = "Epic Games Store",
                link = "https://store.epicgames.com/p/$slug",
                claimLink = epicCheckout(element),
                type = if (element.string("offerType") in EPIC_EXTRAS) GiveawayTypes.DLC else "Game",
                image = image.orEmpty(),
                endDate = parseIsoDate(end),
            )
        }
    }

    /**
     * Epic has no page that lists the library, but every game in it, free ones included, is an order.
     * Signed out, Epic answers with its sign-in page, which is not JSON and so counts as a failure.
     */
    fun epicOrders(json: String): LibraryPage {
        val answer = parseObject(json)
        val orders = answer.array("orders") ?: throw StoreChangedException("Epic's answer lists no orders")
        val games = orders.objects()
            .filter { order ->
                val status = order.string("orderStatus").orEmpty()
                (order.string("orderType") ?: "PURCHASE") == "PURCHASE" &&
                    listOf("REFUND", "CANCEL", "FAIL").none { status.contains(it, ignoreCase = true) }
            }
            .flatMap { it.array("items").objects() }
            .mapNotNull { item ->
                val title = item.string("description")
                ownedGame(ConnectedStore.EPIC, item.string("offerId") ?: title, title)
            }
        return LibraryPage(games, answer.string("nextPageToken")?.takeIf { it.isNotEmpty() })
    }

    /** Epic's last step, where only the order is left to confirm. Null when an id is missing or odd. */
    private fun epicCheckout(element: JsonObject): String? {
        val id = Regex("[A-Za-z0-9]+")
        val namespace = element.string("namespace")?.takeIf(id::matches) ?: return null
        val offer = element.string("id")?.takeIf(id::matches) ?: return null
        return "https://store.epicgames.com/purchase" +
            "?highlightColor=0078f2&offers=1-$namespace-$offer&orderId&purchaseToken&showNavigation=true"
    }

    private fun epicSlug(element: JsonObject): String? {
        val mappings = element.obj("catalogNs")?.array("mappings").objects() +
            element.array("offerMappings").objects()
        val slug = mappings.firstOrNull { it.string("pageType") == "productHome" }?.string("pageSlug")
            ?: mappings.firstOrNull()?.string("pageSlug")
            ?: element.string("productSlug")?.removeSuffix("/home")
            ?: element.string("urlSlug")
        // Epic writes "[]" for an offer that has no page yet.
        return slug?.takeIf { Regex("[A-Za-z0-9._/-]+").matches(it) }
    }

    // endregion

    // region GOG

    /** The giveaway shown on GOG's homepage, or null while none is running. */
    fun gogGiveaway(html: String, now: Date = Date()): Giveaway? {
        val stateJson = Regex(
            """<script id="gogcom-store-state" type="application/json">(.*?)</script>""",
            RegexOption.DOT_MATCHES_ALL
        ).find(html)?.groupValues?.get(1) ?: throw StoreChangedException("GOG's homepage has no store state")
        val state = parseObject(stateJson)

        fun body(suffix: Regex): JsonObject? = state.entrySet()
            .firstOrNull { suffix.containsMatchIn(it.key.substringBefore('?')) }
            ?.value.asObjectOrNull()?.obj("body")

        val sections = body(Regex("/v1/pages/[^/]+$"))?.array("sections")
            ?: throw StoreChangedException("GOG's homepage lists no sections")
        val sectionId = sections.objects()
            .firstOrNull { it.string("sectionType") == "GIVEAWAY_SECTION" }?.string("sectionId") ?: return null
        val properties = body(Regex("/sections/${Regex.escape(sectionId)}$"))?.obj("properties")
            ?: throw StoreChangedException("GOG's giveaway section has no data")
        val product = properties.obj("product") ?: return null

        val end = parseIsoDate(properties.string("endDate"))
        if (end != null && !end.after(now)) return null
        val slug = product.string("slug") ?: return null
        return storeGiveaway(
            key = "gog:$slug",
            title = product.string("title") ?: slug.replace('_', ' '),
            storeName = "GOG",
            link = "https://www.gog.com/en/game/$slug",
            image = product.string("coverHorizontal") ?: product.string("image").orEmpty(),
            endDate = end,
        )
    }

    fun isGogGiveawayClaimed(json: String): Boolean = parseObject(json).boolean("isClaimed") == true

    fun gogLibrary(json: String, page: Int): LibraryPage {
        val answer = parseObject(json)
        val products = answer.array("products") ?: throw StoreChangedException("GOG's library lists no products")
        val pages = answer.number("totalPages") ?: throw StoreChangedException("GOG's library has no page count")
        return LibraryPage(
            games = products.objects().mapNotNull {
                ownedGame(ConnectedStore.GOG, it.number("id")?.toString(), it.string("title"))
            },
            next = (page + 1).takeIf { it <= pages }?.toString()
        )
    }

    /** GOG answers a successful claim with an empty object and anything else with a message. */
    fun gogClaimOutcome(code: Int, body: String): ClaimOutcome {
        if (code == 401 || code == 403) return ClaimOutcome.SIGN_IN_NEEDED
        if (code !in 200..299) return ClaimOutcome.NEEDS_USER
        if (body.isBlank()) return ClaimOutcome.CLAIMED
        val answer = runCatching { parseObject(body) }.getOrNull() ?: return ClaimOutcome.NEEDS_USER
        if (answer.size() == 0) return ClaimOutcome.CLAIMED
        val message = answer.string("message").orEmpty()
        return if (message.contains(Regex("already\\s+claimed", RegexOption.IGNORE_CASE))) {
            ClaimOutcome.ALREADY_OWNED
        } else {
            ClaimOutcome.NEEDS_USER
        }
    }

    // endregion

    // region Luna

    fun lunaCsrfToken(html: String): String? =
        Regex("""<input[^>]*name=["']csrf-key["'][^>]*>""").find(html)?.value
            ?.let { Regex("""value=["']([^"']+)["']""").find(it) }?.groupValues?.get(1)?.unescapeHtml()

    fun lunaOffers(json: String, host: String): LunaOffers {
        val data = parseObject(json).obj("data") ?: throw StoreChangedException("Luna's answer has no data")
        val items = data.obj("games")?.array("items") ?: throw StoreChangedException("Luna's answer has no games")
        val giveaways = items.objects().mapNotNull { item ->
            val assets = item.obj("assets") ?: return@mapNotNull null
            val title = assets.string("title")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val offers = item.array("offers").objects()
            val states = offers.mapNotNull { offer ->
                offer.obj("offerSelfConnection")?.obj("eligibility")?.let { offer to it }
            }
            // An item can keep an old offer next to the live one, which is the one that counts.
            val live = states.filter { it.second.string("offerState") == "LIVE" }.ifEmpty { states }
            val end = (live.map { it.first }.ifEmpty { offers }).firstNotNullOfOrNull { it.string("endTime") }
            val link = lunaClaimLink(assets.string("externalClaimLink"), host)
            storeGiveaway(
                key = "luna:${item.string("id") ?: title}",
                title = title,
                storeName = "Amazon Luna",
                link = link,
                image = assets.obj("cardMedia")?.obj("defaultMedia")?.string("src1x").orEmpty(),
                endDate = parseIsoDate(end),
                isClaimed = live.any { it.second.boolean("isClaimed") == true },
            )
        }
        return LunaOffers(data.obj("currentUser")?.boolean("isSignedIn") == true, giveaways)
    }

    /** Amazon still hands out gaming.amazon.com links; the same offer lives under /claims on Luna. */
    private fun lunaClaimLink(external: String?, host: String): String {
        val path = external?.substringAfter("://")?.substringAfter('/', "")?.substringBefore('?')
            ?.removePrefix("claims/")?.trimEnd('/')
        return if (path != null && Regex("[^/]+/dp/[^/]+").matches(path)) {
            "https://$host/claims/$path"
        } else {
            "https://$host/claims/home"
        }
    }

    // endregion

    /**
     * Drops GamerPower's copy of an offer we already read from the store itself. Key giveaways are
     * kept: they are a different offer even when the title matches.
     */
    fun withoutDuplicates(aggregated: List<Giveaway>, direct: List<Giveaway>): List<Giveaway> {
        val known = direct.map { it.platforms.storePart() to it.title.comparable() }.toSet()
        return aggregated.filterNot { giveaway ->
            !giveaway.title.contains(Regex("\\bkeys?\\b", RegexOption.IGNORE_CASE)) &&
                known.any { (store, title) ->
                    giveaway.platforms.contains(store, ignoreCase = true) && giveaway.title.comparable() == title
                }
        }
    }

    /** The same game gets the same key on every store, as long as its title is the same. */
    fun matchKey(title: String): String = title
        .replace(Regex("\\bkeys?\\s+giveaway\\b", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("\\bstandard\\s+edition\\b", RegexOption.IGNORE_CASE), " ")
        .comparable()

    /**
     * Whether [extra] is made for [game]. No source says which game a DLC belongs to, but its title
     * starts with the game's. A number right after it means another game: "Portal 2" is not "Portal".
     */
    fun isExtraOf(extra: String, game: String): Boolean {
        val base = game.replace(EDITION, " ").words()
        val words = extra.words().let { if (it.firstOrNull() == "free" && base.firstOrNull() != "free") it.drop(1) else it }
        return base.isNotEmpty() && words.size > base.size && words.subList(0, base.size) == base &&
            !SEQUEL_NUMBER.matches(words[base.size])
    }

    private val EDITION = Regex(
        "[\\s:-]+(standard|deluxe|ultimate|definitive|complete|gold|enhanced|special|goty|game of the year)(\\s+edition)?\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val SEQUEL_NUMBER = Regex("\\d{1,2}|i{2,3}|iv|vi{0,3}|ix|x")

    private fun String.words(): List<String> = lowercase()
        .replace(Regex("\\([^)]*\\)"), " ")
        .replace(Regex("[\u2122\u00AE\u00A9'\u2019]"), "")
        .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    private fun ownedGame(store: ConnectedStore, id: String?, title: String?): OwnedGame? {
        val name = title?.trim().orEmpty()
        val key = matchKey(name)
        return if (id.isNullOrEmpty() || key.isEmpty()) null else OwnedGame(store.name, id, name, key)
    }

    private fun String.storePart(): String = substringAfter(", ")

    private fun String.comparable(): String = lowercase()
        .replace(Regex("\\([^)]*\\)"), " ")
        .replace(Regex("\\bgiveaway\\b"), " ")
        .replace(Regex("[^\\p{L}\\p{N}]"), "")

    private fun storeGiveaway(
        key: String,
        title: String,
        storeName: String,
        link: String,
        claimLink: String? = null,
        image: String,
        type: String = "Game",
        endDate: Date? = null,
        isClaimed: Boolean = false,
    ) = Giveaway(
        id = storeOfferId(key),
        description = title,
        endDate = endDate?.let(::formatApiDate) ?: "N/A",
        gamerPowerUrl = link,
        image = image,
        instructions = "",
        openGiveaway = claimLink ?: link,
        openGiveawayUrl = link,
        platforms = "PC, $storeName",
        publishedDate = formatApiDate(Date()),
        status = "Active",
        thumbnail = image,
        title = title,
        type = type,
        users = 0,
        worth = "N/A",
        isClaimed = isClaimed,
    )

    /** The app reads every giveaway date as local time in GamerPower's format. */
    private fun formatApiDate(date: Date): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(date)

    /** ISO 8601 in UTC, with or without milliseconds. java.time would need API 26. */
    fun parseIsoDate(value: String?): Date? {
        val seconds = value?.let { Regex("""^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2})(\.\d+)?Z$""").find(it) }
            ?.groupValues?.get(1) ?: return null
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .parse(seconds)
    }

    private fun String.unescapeHtml(): String = this
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&#039;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    private fun parseObject(json: String): JsonObject =
        runCatching { JsonParser.parseString(json) }.getOrNull().asObjectOrNull()
            ?: throw StoreChangedException("Expected a JSON object")

    private fun JsonElement?.asObjectOrNull(): JsonObject? = if (this != null && isJsonObject) asJsonObject else null
    private fun JsonObject.obj(key: String): JsonObject? = get(key).asObjectOrNull()
    private fun JsonObject.array(key: String): JsonArray? = get(key)?.takeIf { it.isJsonArray }?.asJsonArray
    private fun JsonArray?.objects(): List<JsonObject> = this?.mapNotNull { it.asObjectOrNull() }.orEmpty()
    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
    private fun JsonObject.number(key: String): Long? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asLong
    private fun JsonObject.boolean(key: String): Boolean? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean
}
