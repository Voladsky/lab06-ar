package com.example.stickyar.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StickyNoteDao {
    @Query("SELECT * FROM sticky_notes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<StickyNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: StickyNoteEntity)

    @Query("DELETE FROM sticky_notes WHERE id = :id")
    suspend fun deleteById(id: String)
}
