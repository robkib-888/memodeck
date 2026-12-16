package com.memodeck.flashcards.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class CardType { BASIC, REVERSED, CLOZE }
enum class CardQueue { NEW, LEARNING, REVIEW, RELEARNING }

@Entity(tableName = "decks", indices = [Index("parentId")])
data class DeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val parentId: Long? = null,
    val modeOverride: String? = null,
    val newLimit: Int = 20,
    val reviewLimit: Int = 200,
    val shuffle: Boolean = false,
    val sessionLimit: Int = 0
)

@Entity(
    tableName = "cards",
    foreignKeys = [ForeignKey(
        entity = DeckEntity::class,
        parentColumns = ["id"],
        childColumns = ["deckId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("deckId"), Index(value = ["deckId", "noteGuid", "ord"], unique = true)]
)
data class CardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deckId: Long,
    val noteGuid: String,
    val ord: Int = 0,
    val type: CardType = CardType.BASIC,
    val front: String,
    val back: String,
    val tags: String = "",
    val queue: CardQueue = CardQueue.NEW,
    val due: Long = 0,
    val interval: Int = 0,
    val ease: Float = 2.5f,
    val reps: Int = 0,
    val lapses: Int = 0,
    val known: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "review_logs",
    foreignKeys = [ForeignKey(
        entity = CardEntity::class,
        parentColumns = ["id"],
        childColumns = ["cardId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("cardId"), Index("timestamp")]
)
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cardId: Long,
    val timestamp: Long,
    val rating: Int,
    val intervalAfter: Int,
    val wasNew: Boolean,
    val mode: String
)
