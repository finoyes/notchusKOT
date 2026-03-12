package com.notchus.kot.data

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NoteRepository @Inject constructor(
    private val noteDao: NoteDao
) {
    suspend fun insert(note: NoteEntity) = noteDao.insert(note)

    suspend fun insertAll(notes: List<NoteEntity>) = noteDao.insertAll(notes)

    fun getAllNotes(): Flow<List<NoteEntity>> = noteDao.getAll()

    fun getActiveNotes(): Flow<List<NoteEntity>> = noteDao.getActiveNotes()

    suspend fun getRecent(limit: Int): List<NoteEntity> = noteDao.getRecent(limit)

    suspend fun setCompleted(id: String, completed: Boolean) {
        noteDao.setCompleted(id, completed, if (completed) System.currentTimeMillis() else null)
    }

    suspend fun getCompletedCount(since: Long): Int = noteDao.getCompletedCount(since)

    suspend fun getTotalCount(since: Long): Int = noteDao.getTotalCount(since)

    suspend fun getCategoryBreakdown(since: Long): List<CategoryCount> = noteDao.getCategoryBreakdown(since)

    suspend fun getUnsynced(): List<NoteEntity> = noteDao.getUnsynced()

    suspend fun markSynced(ids: List<String>) = noteDao.markSynced(ids)

    suspend fun getById(id: String): NoteEntity? = noteDao.getById(id)
}
