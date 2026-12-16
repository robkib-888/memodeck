package com.memodeck.flashcards.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DeckEntity::class, CardEntity::class, ReviewLogEntity::class],
    version = 1,
    exportSchema = false
)
abstract class MemoDeckDatabase : RoomDatabase() {
    abstract fun deckDao(): DeckDao
    abstract fun cardDao(): CardDao
    abstract fun reviewDao(): ReviewDao

    companion object {
        @Volatile
        private var instance: MemoDeckDatabase? = null

        fun get(context: Context): MemoDeckDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MemoDeckDatabase::class.java,
                    "memodeck.db"
                ).build().also { instance = it }
            }
    }
}
