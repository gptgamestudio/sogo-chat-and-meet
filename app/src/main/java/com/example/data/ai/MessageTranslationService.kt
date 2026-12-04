package com.example.data.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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

interface MessageTranslationService {
    suspend fun translateMessage(text: String, targetLanguageCode: String): Result<String>
}

class FirebaseAiTranslationService : MessageTranslationService {

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are a precise real-time chat translator. Translate the user's message " +
                        "naturally into the requested target language. Preserve names, emojis, " +
                        "and tone. Output ONLY the translated text with no quotes or preamble."
                )
            }
        )

    private val primaryModel: GenerativeModel by lazy {
        buildModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        buildModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    override suspend fun translateMessage(text: String, targetLanguageCode: String): Result<String> {
        val cleaned = text.trim()
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Cannot translate an empty message."))
        }
        val targetLabel = languageDisplayLabel(targetLanguageCode)
        val prompt = "Target language: $targetLabel\nMessage:\n$cleaned"

        return try {
            val translated = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString().trim()
            }
            if (translated.isBlank()) {
                Result.failure(IllegalStateException("Translation model returned an empty response."))
            } else {
                Result.success(translated)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Message translation timed out across primary and fallback models", e)
            Result.failure(Exception("Translation timed out. Please try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Message translation failed", e)
            Result.failure(
                Exception(
                    e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Translation failed. Check connection and try again.",
                    e
                )
            )
        }
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun languageDisplayLabel(code: String): String = when (code.trim().lowercase()) {
        "fil", "tl", "filipino", "tagalog" -> "Filipino (Tagalog)"
        "es" -> "Spanish"
        "ja" -> "Japanese"
        "ko" -> "Korean"
        "zh" -> "Chinese (Simplified)"
        "fr" -> "French"
        "ar" -> "Arabic"
        "de" -> "German"
        "pt" -> "Portuguese"
        else -> if (code.isBlank()) "English" else code
    }

    companion object {
        private const val TAG = "AiTranslationService"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
