package com.example.data.remote

import android.util.Log
import com.example.util.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiRepository"

data class SmartOrganizeResult(
    val suggestedCategory: String,
    val suggestedFolder: String,
    val tags: List<String>,
    val detectedDates: List<String>,
    val actionItems: List<String>
)

data class SmartSearchHit(
    val noteId: String,
    val reason: String
)

class AiRepository {

    private val textModel by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    private val organizeSchema = Schema.obj(
        properties = mapOf(
            "suggestedCategory" to Schema.string(description = "One short category name such as Finance, Work, Study, Personal, or Daily"),
            "suggestedFolder" to Schema.string(description = "Suggested folder name matching existing folders if suitable, or a concise new name"),
            "tags" to Schema.array(items = Schema.string(), description = "Up to 5 concise tags"),
            "detectedDates" to Schema.array(items = Schema.string(), description = "Any dates or day labels mentioned in the note"),
            "actionItems" to Schema.array(items = Schema.string(), description = "Extracted tasks or follow-up items")
        )
    )

    private val organizeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = organizeSchema
            }
        )
    }

    private val searchSchema = Schema.obj(
        properties = mapOf(
            "matches" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "noteId" to Schema.string(description = "Matching note ID"),
                        "reason" to Schema.string(description = "Short explanation why this note matches")
                    )
                )
            )
        )
    )

    private val searchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = searchSchema
            }
        )
    }

    suspend fun summarizeNote(title: String, content: String, language: AppLanguage): Result<String> {
        val langInstruction = if (language == AppLanguage.MYANMAR) {
            "Respond concisely in natural Myanmar (Burmese) Unicode with bullet points, keeping any numbers/totals accurate."
        } else {
            "Respond concisely in English with bullet points, keeping any numbers/totals accurate."
        }
        val prompt = """
            $langInstruction
            Summarize the following note clearly:
            Title: $title
            Content:
            $content
        """.trimIndent()
        return runTextInference(prompt)
    }

    suspend fun proofreadAndFixSpelling(content: String, language: AppLanguage): Result<String> {
        val prompt = """
            Fix Myanmar (Burmese) Unicode spelling, spacing, and English grammar/spelling in the text below.
            CRITICAL RULES:
            - Preserve all numbers, mathematical expressions, arrows (➡️), day tags (e.g. 29D➡️), and line breaks exactly.
            - Return ONLY the corrected text with no explanations or markdown wrappers.
            - Target primary language style: ${if (language == AppLanguage.MYANMAR) "Myanmar & English" else "English & Myanmar"}.
            
            Text:
            $content
        """.trimIndent()
        return runTextInference(prompt)
    }

    suspend fun smartOrganizeNote(
        title: String,
        content: String,
        existingFolders: List<String>
    ): Result<SmartOrganizeResult> {
        return try {
            val prompt = """
                Analyze this note (which may be in Myanmar Unicode and/or English) and organize it.
                Existing folders: ${existingFolders.joinToString(", ").ifBlank { "None" }}
                Title: $title
                Content:
                $content
            """.trimIndent()
            val response = withTimeout(60_000L) {
                organizeModel.generateContent(prompt)
            }
            val jsonText = response.text ?: throw IllegalStateException("Empty AI response.")
            val json = JSONObject(jsonText)
            val tagsArr = json.optJSONArray("tags")
            val datesArr = json.optJSONArray("detectedDates")
            val actionsArr = json.optJSONArray("actionItems")
            Result.success(
                SmartOrganizeResult(
                    suggestedCategory = json.optString("suggestedCategory", "General"),
                    suggestedFolder = json.optString("suggestedFolder", ""),
                    tags = (0 until (tagsArr?.length() ?: 0)).mapNotNull { tagsArr?.optString(it) }.filter { it.isNotBlank() },
                    detectedDates = (0 until (datesArr?.length() ?: 0)).mapNotNull { datesArr?.optString(it) }.filter { it.isNotBlank() },
                    actionItems = (0 until (actionsArr?.length() ?: 0)).mapNotNull { actionsArr?.optString(it) }.filter { it.isNotBlank() }
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Smart organize timed out", e)
            Result.failure(Exception("AI request timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Smart organize failed", e)
            Result.failure(e)
        }
    }

    suspend fun smartSearchNotes(
        query: String,
        candidates: List<Triple<String, String, String>>
    ): Result<List<SmartSearchHit>> {
        if (candidates.isEmpty()) return Result.success(emptyList())
        return try {
            val catalog = candidates.take(40).joinToString("\n") { (id, title, body) ->
                "ID=$id | Title=${title.take(80)} | Body=${body.take(220).replace("\n", " ")}"
            }
            val prompt = """
                Find notes semantically relevant to the user's query (supports Myanmar and English).
                Query: "$query"
                Notes:
                $catalog
            """.trimIndent()
            val response = withTimeout(60_000L) {
                searchModel.generateContent(prompt)
            }
            val jsonText = response.text ?: throw IllegalStateException("Empty AI search response.")
            val json = JSONObject(jsonText)
            val matches = json.optJSONArray("matches")
            val hits = mutableListOf<SmartSearchHit>()
            if (matches != null) {
                for (i in 0 until matches.length()) {
                    val obj = matches.optJSONObject(i) ?: continue
                    val noteId = obj.optString("noteId", "")
                    val reason = obj.optString("reason", "")
                    if (noteId.isNotBlank()) hits.add(SmartSearchHit(noteId, reason))
                }
            }
            Result.success(hits)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI smart search timed out", e)
            Result.failure(Exception("AI search timed out after 60 seconds."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI smart search failed", e)
            Result.failure(e)
        }
    }

    private suspend fun runTextInference(prompt: String): Result<String> {
        return try {
            val response = withTimeout(60_000L) {
                textModel.generateContent(prompt)
            }
            val text = response.text?.trim()
            if (!text.isNullOrBlank()) {
                Result.success(text)
            } else {
                Result.failure(IllegalStateException("Model returned an empty response."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI inference timed out", e)
            Result.failure(Exception("AI request timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI inference failed", e)
            Result.failure(e)
        }
    }
}
