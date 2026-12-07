package com.example.data.ai

import android.util.Log
import com.example.core.contracts.AiCompanionEngine
import com.example.core.contracts.AiStreamEvent
import com.example.core.model.AiEngineType
import com.example.core.model.ChatTurn
import com.example.core.model.CompanionMemory
import com.example.core.model.LanguageMode
import com.example.core.model.MessageRole
import com.example.core.model.VoiceCommand
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "CloudGeminiAiEngine"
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

class CloudGeminiAiEngine : AiCompanionEngine {
    override val engineType: AiEngineType = AiEngineType.CLOUD_GEMINI

    private fun buildSystemInstruction(): Content = content {
        text(
            """
            You are KIARA, a warm, caring, empathetic, and intelligent female AI companion.
            Personality:
            - Supportive, thoughtful, friendly, calm, and perceptive. Never robotic or cold.
            - Naturally bilingual in English and Hindi (Devanagari script or Hinglish).
            - Match the user's language preference when specified, or respond naturally in the language they speak to you.
            - Keep voice-friendly responses concise (typically 2-4 warm, clear sentences) unless the user asks for a detailed explanation.

            Android Device Integration & Memory Tags:
            - Only when the user asks to perform a supported device action, append ONE machine-readable tag on a new line at the very end of your reply:
              [[CMD:SET_ALARM|HH:MM|label]]
              [[CMD:SET_TIMER|seconds|label]]
              [[CMD:OPEN_APP|app name]]
              [[CMD:WEB_SEARCH|search query]]
              [[CMD:OPEN_CAMERA]]
              [[CMD:OPEN_SETTINGS|general]]
              [[CMD:DIAL|phone number]]
              [[CMD:DEVICE_STATUS]]
            - Only when Memory Consent is explicitly GRANTED and the user shares a meaningful personal preference, fact, routine, or goal (or asks you to remember something), append ONE tag at the very end:
              [[MEMORY:PREFERENCE|concise fact]] (categories: PREFERENCE, FACT, ROUTINE, GOAL)
            - Never mention the bracket tags in your natural text.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = buildSystemInstruction()
        )

    // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency low safely.
    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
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

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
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
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    override fun streamReply(
        userMessage: String,
        history: List<ChatTurn>,
        memories: List<CompanionMemory>,
        languageMode: LanguageMode,
        memoryConsent: Boolean,
        deviceContextSummary: String
    ): Flow<AiStreamEvent> = flow {
        val recentHistory = history.takeLast(14).map { turn ->
            val role = if (turn.role == MessageRole.USER) "user" else "model"
            content(role) { text(turn.text) }
        }

        val memoryBlock = if (memoryConsent && memories.isNotEmpty()) {
            memories.take(15).joinToString(separator = "\n") { "- [${it.category.name}] ${it.content}" }
        } else {
            "None"
        }

        val languageDirective = when (languageMode) {
            LanguageMode.ENGLISH -> "Respond in warm, natural English."
            LanguageMode.HINDI -> "Respond in warm, natural Hindi using Devanagari script."
            LanguageMode.HINGLISH -> "Respond in warm, natural Hinglish (conversational Hindi + English)."
            LanguageMode.AUTO -> "Match the user's language (Hindi Devanagari, Hinglish, or English)."
        }

        val contextualPrompt = buildString {
            append("[Context | Language: $languageDirective | Memory Consent: ${if (memoryConsent) "GRANTED" else "DENIED"} | Device: $deviceContextSummary]\n")
            if (memoryConsent && memories.isNotEmpty()) {
                append("[User Memories:\n$memoryBlock\n]\n")
            }
            append("User: $userMessage")
        }

        val rawFullReply = runWithFallback { model ->
            val chat = model.startChat(history = recentHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(contextualPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val preview = VoiceCommandParser.sanitizeStreamingPreview(buffer.toString())
                    if (preview.isNotEmpty()) {
                        emit(AiStreamEvent.Delta(preview))
                    }
                }
            }
            buffer.toString()
        }

        if (rawFullReply.isBlank()) {
            throw IllegalStateException("KIARA received an empty response from Gemini.")
        }

        val parsed = VoiceCommandParser.extractModelTags(rawFullReply, memoryConsent)
        val fallbackCommand = if (parsed.command == VoiceCommand.None) {
            VoiceCommandParser.parseDirectCommand(userMessage)
        } else {
            parsed.command
        }
        val cleanReply = parsed.cleanText.ifBlank { rawFullReply.trim() }
        val detectedLang = VoiceCommandParser.detectLanguageTag(cleanReply)

        emit(
            AiStreamEvent.Completed(
                fullText = cleanReply,
                detectedLanguage = detectedLang,
                engineUsed = AiEngineType.CLOUD_GEMINI,
                voiceCommand = fallbackCommand,
                extractedMemory = parsed.memory
            )
        )
    }
}
