package com.example.core.model

enum class CompanionState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

enum class LanguageMode(val label: String, val shortLabel: String, val speechLocaleTag: String) {
    AUTO("Auto (EN + हिं)", "Auto", "en-IN"),
    ENGLISH("English", "EN", "en-US"),
    HINDI("हिंदी (Hindi)", "हिं", "hi-IN"),
    HINGLISH("Hinglish", "Hi+En", "en-IN")
}

enum class InferencePreference(val label: String, val description: String) {
    AUTO_HYBRID("Auto Hybrid", "Uses secure Cloud Gemini when online and Offline Local engine when disconnected."),
    CLOUD_PREFERRED("Cloud Gemini", "Prioritizes online Gemini models for richest bilingual reasoning."),
    LOCAL_OFFLINE("Offline Local", "Runs strictly on-device without sending messages to cloud models.")
}

enum class AiEngineType(val label: String) {
    CLOUD_GEMINI("Cloud Gemini"),
    OFFLINE_LOCAL("Offline Local")
}

enum class MessageRole {
    USER,
    KIARA
}

enum class MemoryCategory(val label: String) {
    PREFERENCE("Preference"),
    FACT("Fact"),
    ROUTINE("Routine"),
    GOAL("Goal")
}

data class ChatTurn(
    val id: String = "",
    val userId: String = "",
    val role: MessageRole = MessageRole.USER,
    val text: String = "",
    val languageTag: String = "en",
    val engineUsed: AiEngineType = AiEngineType.CLOUD_GEMINI,
    val commandSummary: String? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class CompanionMemory(
    val id: String = "",
    val userId: String = "",
    val content: String = "",
    val category: MemoryCategory = MemoryCategory.FACT,
    val language: String = "en",
    val source: String = "conversation",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class UserCompanionProfile(
    val userId: String = "",
    val displayName: String = "",
    val memoryConsent: Boolean = false,
    val preferredLanguage: LanguageMode = LanguageMode.AUTO
)

data class AssistantSettings(
    val voiceOutputEnabled: Boolean = true,
    val autoSpeakReplies: Boolean = true,
    val voicePitch: Float = 1.08f,
    val speechRate: Float = 1.0f,
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val inferencePreference: InferencePreference = InferencePreference.AUTO_HYBRID,
    val localModelPathLabel: String = ""
)

data class LocalModelStatus(
    val aiCoreAvailable: Boolean = false,
    val customModelAttached: Boolean = false,
    val customModelLabel: String = "",
    val offlineEngineReady: Boolean = true,
    val statusSummary: String = "Offline Assistant Ready"
)

sealed interface VoiceCommand {
    data class OpenApp(val appName: String) : VoiceCommand
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : VoiceCommand
    data class SetTimer(val seconds: Int, val label: String) : VoiceCommand
    data object OpenCamera : VoiceCommand
    data class OpenSettings(val section: String = "general") : VoiceCommand
    data class WebSearch(val query: String) : VoiceCommand
    data class DialNumber(val phoneNumber: String) : VoiceCommand
    data object CheckDeviceStatus : VoiceCommand
    data class SaveMemory(val content: String, val category: MemoryCategory) : VoiceCommand
    data object None : VoiceCommand
}

data class CommandExecutionResult(
    val executed: Boolean,
    val summary: String,
    val feedbackMessage: String = ""
)
