package com.notchus.kot.ai

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On-device AI classifier using rule-based classification as a reliable fallback.
 * Can be extended to use Gemini Nano via Google AI Edge SDK or
 * MediaPipe LLM Inference with Gemma 2B when those APIs stabilize.
 */
@Singleton
class OnDeviceClassifier @Inject constructor(
    @ApplicationContext private val context: Context
) : AiClassifier {

    private val json = Json { ignoreUnknownKeys = true }

    private val categoryKeywords = mapOf(
        "Work" to listOf("meeting", "deadline", "project", "email", "report", "presentation", "client", "office", "boss", "colleague"),
        "Personal" to listOf("family", "friend", "birthday", "party", "vacation", "travel", "home", "clean", "cook"),
        "Health" to listOf("gym", "workout", "doctor", "medicine", "exercise", "run", "walk", "diet", "sleep", "health"),
        "Finance" to listOf("pay", "bill", "bank", "money", "budget", "invest", "tax", "salary", "rent", "insurance"),
        "Learning" to listOf("study", "read", "book", "course", "learn", "tutorial", "practice", "research", "class"),
        "Shopping" to listOf("buy", "shop", "order", "grocery", "store", "amazon", "cart", "price", "sale"),
        "Reminder" to listOf("remember", "remind", "don't forget", "pickup", "call", "appointment"),
        "Idea" to listOf("idea", "think", "maybe", "what if", "could", "concept", "brainstorm", "imagine")
    )

    override suspend fun classify(input: String): List<ClassifiedNote> = withContext(Dispatchers.Default) {
        try {
            classifyWithRules(input)
        } catch (e: Exception) {
            Log.e("OnDeviceClassifier", "Classification failed", e)
            listOf(ClassifiedNote(task = input.trim(), category = "Uncategorized"))
        }
    }

    private val highPriorityKeywords = listOf(
        "urgent", "asap", "immediately", "critical", "important", "deadline", "now", "emergency", "today"
    )
    private val lowPriorityKeywords = listOf(
        "someday", "eventually", "maybe", "later", "whenever", "no rush", "low priority"
    )

    private fun classifyWithRules(input: String): List<ClassifiedNote> {
        val lower = input.lowercase()

        // Split on common delimiters for multi-task inputs
        val tasks = input.split(Regex("[.;\\n]+"))
            .map { it.trim() }
            .filter { it.length > 2 }

        if (tasks.isEmpty()) {
            return listOf(ClassifiedNote(
                task = input.trim(),
                category = classifyCategory(lower),
                priority = estimatePriority(lower),
                estimatedMinutes = estimateMinutes(lower)
            ))
        }

        return tasks.map { task ->
            val taskLower = task.lowercase()
            ClassifiedNote(
                task = task,
                category = classifyCategory(taskLower),
                priority = estimatePriority(taskLower),
                estimatedMinutes = estimateMinutes(taskLower),
                scheduledTime = extractTime(task)
            )
        }
    }

    private fun estimatePriority(text: String): String {
        if (highPriorityKeywords.any { text.contains(it) }) return "High"
        if (lowPriorityKeywords.any { text.contains(it) }) return "Low"
        return "Medium"
    }

    private fun estimateMinutes(text: String): Int? {
        // Try to extract explicit time mentions like "30 min", "1 hour", "2h"
        val minPattern = Regex("(\\d+)\\s*(?:min|minutes|mins)", RegexOption.IGNORE_CASE)
        minPattern.find(text)?.let { return it.groupValues[1].toIntOrNull() }
        val hourPattern = Regex("(\\d+)\\s*(?:h|hr|hrs|hour|hours)", RegexOption.IGNORE_CASE)
        hourPattern.find(text)?.let { return (it.groupValues[1].toIntOrNull() ?: 1) * 60 }
        // Heuristic: short tasks ~5 min, longer descriptions ~15 min
        return if (text.length < 30) 5 else 15
    }

    private fun classifyCategory(text: String): String {
        val scores = categoryKeywords.mapValues { (_, keywords) ->
            keywords.count { keyword -> text.contains(keyword) }
        }
        return scores.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: "Uncategorized"
    }

    private fun extractTime(text: String): String? {
        // Basic time pattern detection
        val timePatterns = listOf(
            Regex("(?:at|by|before|around)\\s+(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm|AM|PM))", RegexOption.IGNORE_CASE),
            Regex("(tomorrow|tonight|this evening|this morning|next week)", RegexOption.IGNORE_CASE)
        )
        for (pattern in timePatterns) {
            val match = pattern.find(text)
            if (match != null) return match.groupValues[1]
        }
        return null
    }
}
