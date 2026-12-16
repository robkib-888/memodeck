package com.memodeck.flashcards.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DeckDao {
    @Query("SELECT * FROM decks ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<DeckEntity>>

    @Query("SELECT * FROM decks")
    suspend fun getAll(): List<DeckEntity>

    @Query("SELECT * FROM decks WHERE id = :id")
    suspend fun get(id: Long): DeckEntity?

    @Query("SELECT * FROM decks WHERE name = :name AND ((:parentId IS NULL AND parentId IS NULL) OR parentId = :parentId) LIMIT 1")
    suspend fun find(name: String, parentId: Long?): DeckEntity?

    @Insert
    suspend fun insert(deck: DeckEntity): Long

    @Update
    suspend fun update(deck: DeckEntity)

    @Query("DELETE FROM decks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM decks")
    suspend fun clear()
}

@Dao
interface CardDao {
    @Query("SELECT * FROM cards")
    fun observeAll(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards")
    suspend fun all(): List<CardEntity>

    @Query("SELECT * FROM cards WHERE deckId IN (:ids)")
    suspend fun inDecks(ids: List<Long>): List<CardEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(cards: List<CardEntity>): List<Long>

    @Update
    suspend fun update(card: CardEntity)

    @Delete
    suspend fun delete(card: CardEntity)

    @Query("DELETE FROM cards")
    suspend fun clear()
}

@Dao
interface ReviewDao {
    @Insert
    suspend fun insert(log: ReviewLogEntity)

    @Query("SELECT * FROM review_logs")
    fun observeAll(): Flow<List<ReviewLogEntity>>

    @Query("SELECT * FROM review_logs WHERE timestamp >= :since")
    suspend fun since(since: Long): List<ReviewLogEntity>

    @Query("DELETE FROM review_logs")
    suspend fun clear()
}
