package com.notchus.kot.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class CategoryCount(val category: String, val count: Int)

@Dao
interface NoteDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notes: List<NoteEntity>)

    @Query("SELECT * FROM notes ORDER BY createdAt DESC")
    fun getAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE isCompleted = 0 ORDER BY createdAt DESC")
    fun getActiveNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecent(limit: Int): List<NoteEntity>

    @Query("UPDATE notes SET isCompleted = :completed, completedAt = :completedAt WHERE id = :id")
    suspend fun setCompleted(id: String, completed: Boolean, completedAt: Long?)

    @Query("SELECT COUNT(*) FROM notes WHERE isCompleted = 1 AND completedAt >= :since")
    suspend fun getCompletedCount(since: Long): Int

    @Query("SELECT COUNT(*) FROM notes WHERE createdAt >= :since")
    suspend fun getTotalCount(since: Long): Int

    @Query("SELECT category, COUNT(*) as count FROM notes WHERE createdAt >= :since GROUP BY category")
    suspend fun getCategoryBreakdown(since: Long): List<CategoryCount>

    @Query("SELECT * FROM notes WHERE synced = 0")
    suspend fun getUnsynced(): List<NoteEntity>

    @Query("UPDATE notes SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getById(id: String): NoteEntity?
}
