package com.example.data

import android.util.Log
import com.example.core.AppConfig
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val AI_TAG = "AiDiscoveryRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded",
)

class AiDiscoveryRepository {

    private val discoverySchema = Schema.obj(
        properties = mapOf(
            "interpretedSummary" to Schema.string(description = "One-sentence summary of what the user needs"),
            "category" to Schema.enumeration(
                values = AppConfig.categoryGroups.map { it.title },
                description = "Closest marketplace category group",
            ),
            "subcategory" to Schema.string(description = "Specific service subcategory"),
            "location" to Schema.string(description = "Extracted Nigerian city, district, LGA, or state"),
            "preferredDate" to Schema.string(description = "Preferred date/urgency extracted from request"),
            "requirements" to Schema.string(description = "Extra details or requirements"),
            "suggestedTitle" to Schema.string(description = "Clean short job title"),
            "suggestedBudgetMinNgn" to Schema.integer(description = "Optional rough budget lower bound in NGN (0 if unknown)"),
            "suggestedBudgetMaxNgn" to Schema.integer(description = "Optional rough budget upper bound in NGN (0 if unknown)"),
        ),
        optionalProperties = listOf("preferredDate", "requirements", "suggestedBudgetMinNgn", "suggestedBudgetMaxNgn")
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = discoverySchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = content {
        text(
            "You are the smart service discovery parser for a universal service marketplace across all of Nigeria (all 36 states and FCT Abuja, 774 LGAs). " +
                "Extract structured job request details from the customer's natural language request. " +
                "Categories allowed: ${AppConfig.categoryGroups.joinToString(", ") { it.title }}. " +
                "Subcategories include: ${AppConfig.allSubcategories.joinToString(", ")}. " +
                "Include the exact Nigerian neighborhood, LGA, or state mentioned (e.g. Lekki, Lagos; Wuse II, Abuja; GRA, Port Harcourt; Bodija, Ibadan; Kano Municipal, Kano). " +
                "NEVER invent specific provider names, phone numbers, ratings, or guaranteed prices or availability."
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt,
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt,
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(AI_TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(AI_TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun parseNaturalRequest(query: String, defaultLocation: String): Result<SmartDiscoveryResult> {
        return try {
            val prompt = "User location default: $defaultLocation, Nigeria. Customer request: $query"
            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response. Please try again."))
            }
            val json = JSONObject(rawJson)
            Result.success(
                SmartDiscoveryResult(
                    interpretedSummary = json.optString("interpretedSummary", query),
                    category = json.optString("category", "Home Services"),
                    subcategory = json.optString("subcategory", ""),
                    location = json.optString("location", defaultLocation).ifBlank { defaultLocation },
                    preferredDate = json.optString("preferredDate", "Tomorrow"),
                    requirements = json.optString("requirements", ""),
                    suggestedTitle = json.optString("suggestedTitle", query.take(80)),
                    suggestedBudgetMinNgn = json.optLong("suggestedBudgetMinNgn", 0L).coerceAtLeast(0L),
                    suggestedBudgetMaxNgn = json.optLong("suggestedBudgetMaxNgn", 0L).coerceAtLeast(0L),
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(AI_TAG, "AI discovery timed out", e)
            Result.failure(IllegalStateException("AI discovery timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AI_TAG, "AI discovery failed", e)
            Result.failure(e)
        }
    }
}
