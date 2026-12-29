package com.rkbapps.gdealz.util

import com.rkbapps.gdealz.models.FreeDealsFilter
import com.rkbapps.gdealz.models.Giveaway
import com.rkbapps.gdealz.models.NotificationPreferences
import com.rkbapps.gdealz.models.visibleWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import com.rkbapps.gdealz.connect.StoreParsers
import com.rkbapps.gdealz.connect.isOwned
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
    fun `DLC is hidden until asked for, then listed below the games`() {
        val dlc = giveaway(type = "DLC")
        val game = giveaway(type = "Game")
        assertEquals(listOf(game), listOf(dlc, game).visibleWith(FreeDealsFilter()))
        assertEquals(listOf(game, dlc), listOf(dlc, game).visibleWith(FreeDealsFilter(showDlc = true)))
        assertEquals(listOf(dlc), listOf(dlc, game).visibleWith(FreeDealsFilter(types = listOf("DLC"))))
    }

    // endregion

    @Test
    fun `DLC is notified only when chosen in the settings`() {
        val dlc = giveaway(type = "DLC")
        val prefs = NotificationPreferences()
        assertFalse(dlc.matchesFilter(prefs.platforms, prefs.types))
        assertTrue(giveaway(type = "Game").matchesFilter(prefs.platforms, prefs.types))
        assertTrue(dlc.matchesFilter(prefs.platforms, prefs.types + "DLC"))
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
}
