package com.notchus.kot.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val category: String = "Uncategorized",
    val priority: String = "Medium",          // High, Medium, Low
    val estimatedMinutes: Int? = null,
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val scheduledTime: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val synced: Boolean = false
)
