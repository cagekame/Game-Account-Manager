package com.rkbapps.gdealz.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.rkbapps.gdealz.db.entity.OwnedGame
import kotlinx.coroutines.flow.Flow

@Dao
interface OwnedGamesDao {

    @Query("SELECT * FROM owned_games ORDER BY title COLLATE NOCASE")
    fun getAll(): Flow<List<OwnedGame>>

    @Query("SELECT gameId FROM owned_games WHERE store = :store")
    suspend fun getIds(store: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(games: List<OwnedGame>)

    @Query("DELETE FROM owned_games WHERE store = :store")
    suspend fun deleteStore(store: String)

    @Transaction
    suspend fun replaceStore(store: String, games: List<OwnedGame>) {
        deleteStore(store)
        insertAll(games)
    }
}
