package com.notchus.kot.ai

import com.notchus.kot.ui.SettingsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ClaudeClassifier @Inject constructor(
    private val settingsManager: SettingsManager
) : AiClassifier {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun classify(input: String): List<ClassifiedNote> = withContext(Dispatchers.IO) {
        val apiKey = settingsManager.getApiKey()
            ?: throw IllegalStateException("Claude API key not configured")

        val systemPrompt = """You are a task classifier. Given a user's raw thought or note, extract structured tasks.
If the input contains multiple distinct tasks or ideas, split them into separate items.
Return a JSON array of objects with these fields:
- "task": the actionable item (string, concise)
- "category": one of "Work", "Personal", "Health", "Finance", "Learning", "Shopping", "Reminder", "Idea"
- "priority": one of "High", "Medium", "Low" based on urgency/importance
- "estimatedMinutes": estimated time to complete in minutes (integer, null if not applicable)
- "scheduledTime": ISO 8601 datetime string if a time is mentioned, null otherwise

Return ONLY the JSON array, no markdown, no explanation."""

        val requestBody = JSONObject().apply {
            put("model", "claude-3-5-haiku-latest")
            put("max_tokens", 1024)
            put("system", systemPrompt)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", input)
                })
            })
        }

        val request = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("content-type", "application/json")
            .post(requestBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string() ?: throw Exception("Empty response from Claude")

        if (!response.isSuccessful) {
            throw Exception("Claude API error ${response.code}: $body")
        }

        val responseJson = JSONObject(body)
        val contentArray = responseJson.getJSONArray("content")
        val textContent = contentArray.getJSONObject(0).getString("text")

        // Extract JSON array from response (handle potential markdown wrapping)
        val jsonStr = textContent.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        json.decodeFromString<List<ClassifiedNote>>(jsonStr)
    }
}
