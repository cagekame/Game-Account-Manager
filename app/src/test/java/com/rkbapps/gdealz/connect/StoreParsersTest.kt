package com.rkbapps.gdealz.connect

import com.rkbapps.gdealz.models.Giveaway
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Test

class StoreParsersTest {

    private val now = StoreParsers.parseIsoDate("2026-12-29T12:00:00Z")!!

    private fun steamForm(action: String, appId: Int = 222621) =
        """<form name="add_to_cart_1998885" action="$action" method="POST">
            <input type="hidden" name="snr" value="1_5_9__403">
            <input type="hidden" name="navdata_appid" value="$appId">
            <input type="hidden" name="sessionid" value="abc">
            <input type="hidden" name="subid" value="1998885"></form>"""

    @Test
    fun `steam free licence form is read`() {
        val form = StoreParsers.steamFreeLicenseForm(
            steamForm("https://store.steampowered.com/freelicense/addfreelicense/"), 222621
        )!!
        assertEquals(1998885, form.subId)
        assertEquals("abc", form.fields["sessionid"])
    }

    @Test
    fun `a paid steam package is never claimed`() {
        assertNull(StoreParsers.steamFreeLicenseForm(steamForm("https://store.steampowered.com/cart/"), 222621))
    }

    @Test
    fun `a licence form on another host is refused`() {
        assertNull(StoreParsers.steamFreeLicenseForm(steamForm("https://example.com/freelicense/"), 222621))
    }

    @Test
    fun `another game's form on the same page is refused`() {
        val html = steamForm("https://store.steampowered.com/freelicense/addfreelicense/", appId = 1)
        assertNull(StoreParsers.steamFreeLicenseForm(html, 222621))
    }

    @Test
    fun `steam search keeps only full discounts`() {
        fun row(id: Int, discount: Int) =
            """<a href=\"x\" data-ds-appid=\"$id\" class=\"search_result_row\"><span class=\"title\">Game &amp; $id</span><div data-discount=\"$discount\"></div></a>"""
        val offers = StoreParsers.steamSearch("""{"results_html":"${row(1, 80)}${row(2, 100)}"}""", "Game")
        assertEquals(listOf("Game & 2"), offers.map { it.title })
        assertTrue(offers.single().isFromStore)
    }

    @Test
    fun `steam sign in state`() {
        assertEquals(false, StoreParsers.isSteamSignedIn("g_AccountID = 0;"))
        assertEquals(true, StoreParsers.isSteamSignedIn("g_AccountID = 42;"))
        assertNull(StoreParsers.isSteamSignedIn("<html>"))
    }

    private fun epic(price: Int = 0, end: String = "2026-12-29T16:00:00.000Z", slug: String = "alien-isolation") =
        """{"data":{"Catalog":{"searchStore":{"elements":[{"title":"Alien: Isolation","productSlug":"$slug",
        "price":{"totalPrice":{"discountPrice":$price}},"promotions":{"promotionalOffers":[{"promotionalOffers":[
        {"startDate":"2026-12-28T16:00:00.000Z","endDate":"$end","discountSetting":{"discountPercentage":0}}]}],
        "upcomingPromotionalOffers":[]}}]}}}}"""

    @Test
    fun `epic lists only what is free right now`() {
        assertEquals(
            "https://store.epicgames.com/p/alien-isolation",
            StoreParsers.epicPromotions(epic(), now).single().openGiveawayUrl
        )
        assertTrue(StoreParsers.epicPromotions(epic(price = 1999), now).isEmpty())
        assertTrue(StoreParsers.epicPromotions(epic(end = "2026-12-29T11:00:00.000Z"), now).isEmpty())
        assertTrue(StoreParsers.epicPromotions(epic(slug = "[]"), now).isEmpty())
    }

    @Test
    fun `gog claim answers`() {
        assertEquals(ClaimOutcome.CLAIMED, StoreParsers.gogClaimOutcome(200, "{}"))
        assertEquals(ClaimOutcome.CLAIMED, StoreParsers.gogClaimOutcome(200, ""))
        assertEquals(ClaimOutcome.ALREADY_OWNED, StoreParsers.gogClaimOutcome(200, """{"message":"Already claimed"}"""))
        assertEquals(ClaimOutcome.SIGN_IN_NEEDED, StoreParsers.gogClaimOutcome(401, """{"message":"Unauthorized"}"""))
        assertEquals(ClaimOutcome.NEEDS_USER, StoreParsers.gogClaimOutcome(200, "<html>"))
    }

    @Test
    fun `gog homepage with and without a giveaway`() {
        fun page(sections: String, extra: String = "") =
            """<script id="gogcom-store-state" type="application/json">{"x/v1/pages/2f?a=b":{"body":{"sections":[$sections]}}$extra}</script>"""
        assertNull(StoreParsers.gogGiveaway(page(""), now))
        val running = page(
            """{"sectionType":"GIVEAWAY_SECTION","sectionId":"s1"}""",
            ""","x/sections/s1?a=b":{"body":{"properties":{"endDate":"2027-01-01T00:00:00Z","product":{"slug":"a_game","title":"A Game"}}}}"""
        )
        assertEquals("A Game", StoreParsers.gogGiveaway(running, now)?.title)
        assertThrows(StoreChangedException::class.java) { StoreParsers.gogGiveaway("<html>", now) }
    }

    @Test
    fun `luna offers link to the user's own country site`() {
        val json = """{"data":{"currentUser":{"isSignedIn":true},"games":{"items":[{"id":"i1",
            "assets":{"title":"Unrailed!","externalClaimLink":"https://gaming.amazon.com/unrailed-epic/dp/amzn1.x?ref_=y"},
            "offers":[{"endTime":"2027-01-25T18:00:00Z","offerSelfConnection":{"eligibility":{"offerState":"LIVE","isClaimed":true}}}]}]}}}"""
        val offers = StoreParsers.lunaOffers(json, "luna.amazon.it")
        assertTrue(offers.isSignedIn)
        val giveaway = offers.giveaways.single()
        assertEquals("https://luna.amazon.it/claims/unrailed-epic/dp/amzn1.x", giveaway.openGiveawayUrl)
        assertTrue(giveaway.isClaimed)
        assertNotNull(StoreParsers.lunaCsrfToken("<input type='hidden' name='csrf-key' value='t/k=' />"))
    }

    @Test
    fun `gamerpower copy is dropped but key giveaways stay`() {
        val direct = StoreParsers.epicPromotions(epic(), now)
        fun other(title: String): Giveaway =
            direct.single().copy(id = 609, title = title, platforms = "PC, Epic Games Store")
        assertTrue(StoreParsers.withoutDuplicates(listOf(other("Alien: Isolation (Epic Games) Giveaway")), direct).isEmpty())
        assertEquals(1, StoreParsers.withoutDuplicates(listOf(other("Alien: Isolation Key Giveaway")), direct).size)
        assertEquals(1, StoreParsers.withoutDuplicates(listOf(other("Another Game Giveaway")), direct).size)
    }

    @Test
    fun `store ids are stable and never clash with other notifications`() {
        assertEquals(storeOfferId("steam:1"), storeOfferId("steam:1"))
        assertTrue(listOf("steam:1", "epic:x", "").all { storeOfferId(it) <= -1000 })
    }

    @Test
    fun `a store only owns its own https addresses`() {
        assertTrue(ConnectedStore.STEAM.owns("https://store.steampowered.com/app/1/"))
        assertFalse(ConnectedStore.STEAM.owns("http://store.steampowered.com/app/1/"))
        assertFalse(ConnectedStore.STEAM.owns("https://store.steampowered.com.example.com/"))
        assertFalse(ConnectedStore.EPIC.owns("https://notepicgames.com/"))
    }

    @Test
    fun `an offer is named after the store its link leads to`() {
        assertEquals("Ubisoft", offerStoreName("https://store.ubisoft.com/it/home"))
        assertEquals("Epic Games Store", offerStoreName("https://store.epicgames.com/p/x"))
        assertEquals(null, offerStoreName("https://notubisoft.com/"))
        assertEquals(null, offerStoreName("https://someone.itch.io/game"))
    }

    @Test
    fun `followed links survive being saved`() {
        val links = mapOf(1 to "https://store.epicgames.com/p/x?a=b c", 2 to "https://someone.itch.io/")
        assertEquals(links, FollowedLinks.decode(FollowedLinks.encode(links)))
        assertEquals(emptyMap<Int, String>(), FollowedLinks.decode(""))
        assertEquals(mapOf(3 to "https://a.b/"), FollowedLinks.decode("broken\n3 https://a.b/\n4 "))
    }

    @Test
    fun steamGames_keepsGamesOnly() {
        val games = StoreParsers.steamGames(
            """{"response":{"store_items":[
            {"id":620,"success":1,"name":"Portal 2","appid":620,"type":0},
            {"id":323180,"success":1,"name":"Portal 2 Soundtrack","appid":323180,"type":11},
            {"id":999999999,"success":15,"name":"","appid":0}]}}"""
        )
        assertEquals(listOf("620" to "Portal 2"), games.map { it.gameId to it.title })
        assertThrows(StoreChangedException::class.java) { StoreParsers.steamGames("""{"response":{}}""") }
    }

    @Test
    fun gogLibrary_followsPages() {
        val json = """{"totalPages":2,"products":[{"id":1,"title":"Alien: Isolation"}]}"""
        assertEquals("2", StoreParsers.gogLibrary(json, 1).next)
        assertNull(StoreParsers.gogLibrary(json, 2).next)
    }

    @Test
    fun epicOrders_skipsRefunds_andRejectsTheSignInPage() {
        val page = StoreParsers.epicOrders(
            """{"nextPageToken":"n","orders":[
            {"orderType":"PURCHASE","orderStatus":"COMPLETED","items":[{"description":"Alien: Isolation","offerId":"a"}]},
            {"orderType":"PURCHASE","orderStatus":"REFUNDED","items":[{"description":"Other","offerId":"b"}]}]}"""
        )
        assertEquals(listOf("Alien: Isolation"), page.games.map { it.title })
        assertEquals("n", page.next)
        assertThrows(StoreChangedException::class.java) { StoreParsers.epicOrders("<!DOCTYPE html><html></html>") }
    }

    @Test
    fun matchKey_isTheSameAcrossStores() {
        val key = StoreParsers.matchKey("Alien: Isolation")
        assertEquals(key, StoreParsers.matchKey("Alien: Isolation (Epic Games) Giveaway"))
        assertEquals(key, StoreParsers.matchKey("ALIEN\u2122: ISOLATION (Steam) Key Giveaway"))
        assertNotEquals(key, StoreParsers.matchKey("Alien: Isolation 2"))
    }

    @Test
    fun epicAddOns_areMarkedAsDlc() {
        val addOn = epic().replace("\"productSlug\"", "\"offerType\":\"ADD_ON\",\"productSlug\"")
        assertEquals("DLC", StoreParsers.epicPromotions(addOn, now).single().type)
        assertEquals("Game", StoreParsers.epicPromotions(epic(), now).single().type)
    }

    @Test
    fun signedInUrl_carriesTheWholeEpicOrder() {
        val order = StoreParsers.epicPromotions(
            epic().replace("\"productSlug\"", "\"namespace\":\"ns1\",\"id\":\"of1\",\"productSlug\""), now
        ).single().openGiveaway
        assertTrue(order.contains("offers=1-ns1-of1"))
        val url = ConnectedStore.EPIC.signedInUrl(order)
        assertTrue(ConnectedStore.EPIC.owns(url))
        assertEquals(order, url.toHttpUrl().queryParameter("redirectUrl"))
        assertEquals("https://www.gog.com/x", ConnectedStore.GOG.signedInUrl("https://www.gog.com/x"))
    }

    @Test
    fun epicLogin_alsoOpensTheShopSession() {
        val shop = "https://store.epicgames.com/"
        assertEquals(ConnectedStore.EPIC.signedInUrl(shop).toHttpUrl(), ConnectedStore.EPIC.loginUrl.toHttpUrl())
    }
}
