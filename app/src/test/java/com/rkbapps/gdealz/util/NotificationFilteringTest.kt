package com.rkbapps.gdealz.util

import com.rkbapps.gdealz.models.FreeDealsFilter
import com.rkbapps.gdealz.models.Giveaway
import com.rkbapps.gdealz.models.NotificationPreferences
import com.rkbapps.gdealz.models.visibleWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import com.rkbapps.gdealz.connect.HiddenGames
import com.rkbapps.gdealz.connect.StoreParsers
import com.rkbapps.gdealz.connect.isHidden
import com.rkbapps.gdealz.connect.isOwned
import com.rkbapps.gdealz.connect.isUsableWith
import com.rkbapps.gdealz.db.entity.OwnedGame
import org.junit.Test

class NotificationFilteringTest {

    private fun giveaway(
        id: Int = 1,
        platforms: String = "PC, Steam",
        type: String = "Game",
        worth: String = "\$29.99",
    ) = Giveaway(
        id = id,
        description = "",
        endDate = "",
        gamerPowerUrl = "",
        image = "",
        instructions = "",
        openGiveaway = "",
        openGiveawayUrl = "",
        platforms = platforms,
        publishedDate = "",
        status = "Active",
        thumbnail = "",
        title = "Test",
        type = type,
        users = 0,
        worth = worth,
    )

    // region quiet hours

    @Test
    fun `non wrapping window is start inclusive and end exclusive`() {
        assertFalse(isWithinQuietHours(9, 17, nowHour = 8))
        assertTrue(isWithinQuietHours(9, 17, nowHour = 9))
        assertTrue(isWithinQuietHours(9, 17, nowHour = 16))
        assertFalse(isWithinQuietHours(9, 17, nowHour = 17))
    }

    @Test
    fun `window wrapping past midnight covers both sides`() {
        assertTrue(isWithinQuietHours(22, 8, nowHour = 23))
        assertTrue(isWithinQuietHours(22, 8, nowHour = 3))
        assertTrue(isWithinQuietHours(22, 8, nowHour = 22))
        assertFalse(isWithinQuietHours(22, 8, nowHour = 9))
        assertFalse(isWithinQuietHours(22, 8, nowHour = 8))
    }

    @Test
    fun `empty window is never quiet`() {
        assertFalse(isWithinQuietHours(8, 8, nowHour = 8))
        assertFalse(isWithinQuietHours(8, 8, nowHour = 20))
    }

    // endregion

    // region DLC in the Free tab

    @Test
    fun `DLC is listed below the games unless turned off`() {
        val dlc = giveaway(type = "DLC")
        val game = giveaway(type = "Game")
        assertEquals(listOf(game, dlc), listOf(dlc, game).visibleWith(FreeDealsFilter()))
        assertEquals(listOf(game), listOf(dlc, game).visibleWith(FreeDealsFilter(showDlc = false)))
        assertEquals(listOf(dlc), listOf(dlc, game).visibleWith(FreeDealsFilter(types = listOf("DLC"))))
    }

    // endregion

    @Test
    fun `DLC is notified unless left out in the settings`() {
        val dlc = giveaway(type = "DLC")
        val prefs = NotificationPreferences()
        assertTrue(prefs.includesDlc)
        assertTrue(dlc.matchesFilter(prefs.platforms, prefs.types))
        val gamesOnly = prefs.copy(types = listOf("Game"))
        assertFalse(gamesOnly.includesDlc)
        assertFalse(dlc.matchesFilter(gamesOnly.platforms, gamesOnly.types))
    }

    // region filter matching

    @Test
    fun `empty selections match everything`() {
        assertTrue(giveaway().matchesFilter(emptyList(), emptyList()))
        assertTrue(giveaway(type = "DLC").matchesFilter(emptyList(), emptyList()))
    }

    @Test
    fun `platform matching is exact, not a substring`() {
        assertTrue(giveaway(platforms = "PC, Steam").matchesFilter(listOf("PC"), emptyList()))
        assertFalse(giveaway(platforms = "PC Game Pass").matchesFilter(listOf("PC"), emptyList()))
    }

    @Test
    fun `type selection excludes other types`() {
        assertTrue(giveaway(type = "Game").matchesFilter(emptyList(), listOf("Game")))
        assertFalse(giveaway(type = "DLC").matchesFilter(emptyList(), listOf("Game")))
    }

    @Test
    fun `both axes must match`() {
        val g = giveaway(platforms = "Epic Games Store", type = "DLC")
        assertFalse(g.matchesFilter(listOf("Steam"), listOf("DLC")))
        assertTrue(g.matchesFilter(listOf("Epic Games Store"), listOf("DLC")))
    }

    // endregion

    // region already owned

    @Test
    fun `an owned game is recognised whichever store gives it away`() {
        val owned = setOf(StoreParsers.matchKey("Alien: Isolation"))
        val offer = giveaway(platforms = "PC, Epic Games Store")
        assertTrue(offer.copy(title = "Alien: Isolation").isOwned(owned))
        assertTrue(offer.copy(title = "Alien: Isolation (Epic Games) Giveaway").isOwned(owned))
        assertFalse(offer.copy(title = "Alien: Isolation - Season Pass").isOwned(owned))
        assertFalse(offer.copy(title = "Alien: Isolation").isOwned(emptySet()))
    }

    // endregion

    @Test
    fun `DLC is offered only to who has its game on the same store`() {
        fun owned(store: String, title: String) = listOf(OwnedGame(store, "1", title, StoreParsers.matchKey(title)))
        val dlc = giveaway(type = "DLC").copy(
            title = "Train Sim World 7: Metrolink Holiday Train Pack (Steam) Giveaway",
            openGiveawayUrl = "https://store.steampowered.com/app/1/",
        )
        assertTrue(dlc.isUsableWith(owned("STEAM", "Train Sim World\u00AE 7")))
        assertFalse(dlc.isUsableWith(owned("EPIC", "Train Sim World 7")))
        assertFalse(dlc.isUsableWith(owned("STEAM", "Train Sim World")))
        assertFalse(dlc.isUsableWith(emptyList()))
        assertTrue(giveaway(type = "Game").isUsableWith(emptyList()))
    }

    @Test
    fun `a hidden game stays hidden on every store, and only that one`() {
        val epic = giveaway().copy(title = "Alien: Isolation")
        val hidden = HiddenGames.decode(HiddenGames.encode(setOf(StoreParsers.matchKey(epic.title), "calico")))
        assertTrue(epic.isHidden(hidden))
        assertTrue(epic.copy(id = 2, title = "Alien: Isolation (Steam) Giveaway").isHidden(hidden))
        assertFalse(epic.copy(title = "Alien: Isolation 2").isHidden(hidden))
        assertFalse(epic.isHidden(HiddenGames.decode("")))
    }

    @Test
    fun `a DLC is matched to its game by title`() {
        assertTrue(StoreParsers.isExtraOf("DAVE THE DIVER - Godzilla Content Pack (Steam) Giveaway", "DAVE THE DIVER"))
        assertTrue(StoreParsers.isExtraOf("Free Rocket League Codes", "Rocket League"))
        assertTrue(StoreParsers.isExtraOf("Control: Bonus Pack", "Control Ultimate Edition"))
        assertTrue(StoreParsers.isExtraOf("Tom Clancy\u2019s Game: Pack", "Tom Clancy's Game"))
        assertFalse(StoreParsers.isExtraOf("EVERSPACE 2 Decal DLC Steam Key Giveaway", "EVERSPACE"))
        assertFalse(StoreParsers.isExtraOf("Portalarium Pack", "Portal"))
        assertFalse(StoreParsers.isExtraOf("Alien: Isolation", "Alien: Isolation"))
    }
}
