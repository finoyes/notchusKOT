package com.notchus.kot.ai

import kotlinx.serialization.Serializable

@Serializable
data class ClassifiedNote(
    val task: String,
    val category: String,
    val priority: String = "Medium",
    val estimatedMinutes: Int? = null,
    val scheduledTime: String? = null
)

interface AiClassifier {
    suspend fun classify(input: String): List<ClassifiedNote>
}
