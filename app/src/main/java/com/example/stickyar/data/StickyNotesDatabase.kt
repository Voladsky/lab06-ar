package com.example.stickyar.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [StickyNoteEntity::class],
    version = 1,
    exportSchema = false
)
abstract class StickyNotesDatabase : RoomDatabase() {
    abstract fun stickyNoteDao(): StickyNoteDao

    companion object {
        @Volatile private var INSTANCE: StickyNotesDatabase? = null

        fun get(context: Context): StickyNotesDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StickyNotesDatabase::class.java,
                    "sticky_notes.db"
                ).build().also { INSTANCE = it }
            }
    }
}
