package com.rkbapps.gdealz.db.entity

import androidx.room.Entity

/** A game in one of the user's store libraries. Kept on this device only. */
@Entity(tableName = "owned_games", primaryKeys = ["store", "gameId"])
data class OwnedGame(
    /** Name of a [com.rkbapps.gdealz.connect.ConnectedStore]. */
    val store: String,
    val gameId: String,
    val title: String,
    /** The title reduced to what can be compared between stores. */
    val matchKey: String,
)
