package com.example.core.contracts

import com.example.core.model.AiEngineType
import com.example.core.model.AssistantSettings
import com.example.core.model.ChatTurn
import com.example.core.model.CommandExecutionResult
import com.example.core.model.CompanionMemory
import com.example.core.model.LanguageMode
import com.example.core.model.LocalModelStatus
import com.example.core.model.MemoryCategory
import com.example.core.model.MessageRole
import com.example.core.model.UserCompanionProfile
import com.example.core.model.VoiceCommand
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

sealed interface AiStreamEvent {
    data class Delta(val partialText: String) : AiStreamEvent
    data class Completed(
        val fullText: String,
        val detectedLanguage: String,
        val engineUsed: AiEngineType,
        val voiceCommand: VoiceCommand = VoiceCommand.None,
        val extractedMemory: Pair<MemoryCategory, String>? = null
    ) : AiStreamEvent
}

interface AiCompanionEngine {
    val engineType: AiEngineType
    fun streamReply(
        userMessage: String,
        history: List<ChatTurn>,
        memories: List<CompanionMemory>,
        languageMode: LanguageMode,
        memoryConsent: Boolean,
        deviceContextSummary: String
    ): Flow<AiStreamEvent>
}

interface VoiceSpeechPort {
    val isListening: StateFlow<Boolean>
    val isSpeaking: StateFlow<Boolean>
    val audioLevel: StateFlow<Float>
    val partialTranscript: StateFlow<String>
    val speechRecognitionAvailable: Boolean
    val ttsReady: StateFlow<Boolean>

    fun startListening(
        languageMode: LanguageMode,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    )

    fun stopListening()

    fun speak(
        text: String,
        languageTag: String,
        pitch: Float,
        rate: Float,
        onDone: () -> Unit = {}
    )

    fun stopSpeaking()
    fun release()
}

interface DeviceIntegrationPort {
    fun executeCommand(command: VoiceCommand): CommandExecutionResult
    fun getDeviceContextSummary(): String
    fun detectLocalModelStatus(customModelLabel: String): LocalModelStatus
}

interface CompanionMemoryRepository {
    fun observeProfile(userId: String): Flow<UserCompanionProfile?>
    suspend fun ensureProfileInitialized(userId: String, displayName: String?): Result<Unit>
    suspend fun updateMemoryConsent(userId: String, consent: Boolean): Result<Unit>
    suspend fun updatePreferredLanguage(userId: String, languageMode: LanguageMode): Result<Unit>

    fun observeMemories(userId: String): Flow<List<CompanionMemory>>
    suspend fun addMemory(
        userId: String,
        content: String,
        category: MemoryCategory,
        language: String,
        source: String
    ): Result<Unit>
    suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit>
    suspend fun clearAllMemories(userId: String): Result<Unit>
}

interface CompanionChatRepository {
    fun observeMessages(userId: String): Flow<List<ChatTurn>>
    suspend fun addMessage(
        userId: String,
        role: MessageRole,
        text: String,
        languageTag: String,
        engineUsed: AiEngineType,
        commandSummary: String? = null
    ): Result<Unit>
    suspend fun clearMessages(userId: String): Result<Unit>
}

interface SettingsRepository {
    val settingsFlow: Flow<AssistantSettings>
    suspend fun setVoiceOutputEnabled(enabled: Boolean)
    suspend fun setAutoSpeakReplies(enabled: Boolean)
    suspend fun setVoicePitch(pitch: Float)
    suspend fun setSpeechRate(rate: Float)
    suspend fun setLanguageMode(mode: LanguageMode)
    suspend fun setInferencePreference(preference: com.example.core.model.InferencePreference)
    suspend fun setLocalModelPathLabel(label: String)
}
