package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.contracts.AiCompanionEngine
import com.example.core.contracts.AiStreamEvent
import com.example.core.contracts.CompanionChatRepository
import com.example.core.contracts.CompanionMemoryRepository
import com.example.core.contracts.DeviceIntegrationPort
import com.example.core.contracts.SettingsRepository
import com.example.core.contracts.VoiceSpeechPort
import com.example.core.model.AiEngineType
import com.example.core.model.AssistantSettings
import com.example.core.model.ChatTurn
import com.example.core.model.CompanionMemory
import com.example.core.model.CompanionState
import com.example.core.model.InferencePreference
import com.example.core.model.LanguageMode
import com.example.core.model.LocalModelStatus
import com.example.core.model.MemoryCategory
import com.example.core.model.MessageRole
import com.example.core.model.UserCompanionProfile
import com.example.core.model.VoiceCommand
import com.example.data.ai.VoiceCommandParser
import com.example.platform.android.NetworkMonitor
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "KiaraViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class KiaraViewModel(
    private val currentUserId: String,
    private val userDisplayName: String?,
    private val memoryRepository: CompanionMemoryRepository,
    private val chatRepository: CompanionChatRepository,
    private val settingsRepository: SettingsRepository,
    private val cloudEngine: AiCompanionEngine,
    private val localEngine: AiCompanionEngine,
    private val voicePort: VoiceSpeechPort,
    private val devicePort: DeviceIntegrationPort,
    networkMonitor: NetworkMonitor
) : ViewModel() {

    val settings: StateFlow<AssistantSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AssistantSettings())

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), networkMonitor.isCurrentlyOnline())

    val profile: StateFlow<UserCompanionProfile?> = memoryRepository.observeProfile(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing profile", firestoreError ?: error)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val memoriesState: StateFlow<UiState<List<CompanionMemory>>> =
        memoryRepository.observeMemories(currentUserId)
            .map<List<CompanionMemory>, UiState<List<CompanionMemory>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing memories", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load memories."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val messagesState: StateFlow<UiState<List<ChatTurn>>> =
        chatRepository.observeMessages(currentUserId)
            .map<List<ChatTurn>, UiState<List<ChatTurn>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing chat messages", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load conversation."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val audioLevel: StateFlow<Float> = voicePort.audioLevel
    val partialTranscript: StateFlow<String> = voicePort.partialTranscript
    val isListening: StateFlow<Boolean> = voicePort.isListening
    val isSpeaking: StateFlow<Boolean> = voicePort.isSpeaking
    val speechRecognitionAvailable: Boolean = voicePort.speechRecognitionAvailable

    private val _isThinking = MutableStateFlow(false)
    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val companionState: StateFlow<CompanionState> = combine(
        voicePort.isListening,
        _isThinking,
        voicePort.isSpeaking,
        _errorBanner
    ) { listening, thinking, speaking, error ->
        when {
            listening -> CompanionState.LISTENING
            thinking -> CompanionState.THINKING
            speaking -> CompanionState.SPEAKING
            error != null -> CompanionState.ERROR
            else -> CompanionState.IDLE
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CompanionState.IDLE)

    val localModelStatus: StateFlow<LocalModelStatus> = settings
        .map { devicePort.detectLocalModelStatus(it.localModelPathLabel) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            devicePort.detectLocalModelStatus("")
        )

    init {
        viewModelScope.launch {
            memoryRepository.ensureProfileInitialized(currentUserId, userDisplayName)
        }
    }

    fun dismissBanners() {
        _errorBanner.value = null
        _statusBanner.value = null
    }

    fun startVoiceListening() {
        _errorBanner.value = null
        _statusBanner.value = null
        voicePort.startListening(
            languageMode = settings.value.languageMode,
            onResult = { spokenText ->
                sendUserMessage(spokenText, autoTriggeredFromVoice = true)
            },
            onError = { errMsg ->
                _statusBanner.value = errMsg
            }
        )
    }

    fun stopVoiceListening() {
        voicePort.stopListening()
    }

    fun stopSpeaking() {
        voicePort.stopSpeaking()
    }

    fun speakMessage(text: String, languageTag: String) {
        val currentSettings = settings.value
        if (!currentSettings.voiceOutputEnabled) {
            _statusBanner.value = "Voice output is currently muted in Settings."
            return
        }
        voicePort.speak(
            text = text,
            languageTag = languageTag,
            pitch = currentSettings.voicePitch,
            rate = currentSettings.speechRate
        )
    }

    fun sendUserMessage(rawInput: String, autoTriggeredFromVoice: Boolean = false) {
        val cleanInput = rawInput.trim()
        if (cleanInput.isEmpty() || _isThinking.value) return

        _errorBanner.value = null
        _statusBanner.value = null
        voicePort.stopSpeaking()

        viewModelScope.launch {
            _isThinking.value = true
            _streamingText.value = ""

            val currentSettings = settings.value
            val currentProfile = profile.value
            val memoryConsent = currentProfile?.memoryConsent ?: false
            val memories = (memoriesState.value as? UiState.Success)?.data.orEmpty()
            val history = (messagesState.value as? UiState.Success)?.data.orEmpty()
            val inputLangTag = VoiceCommandParser.detectLanguageTag(cleanInput)

            val chooseLocal = when (currentSettings.inferencePreference) {
                InferencePreference.LOCAL_OFFLINE -> true
                InferencePreference.CLOUD_PREFERRED -> !isOnline.value
                InferencePreference.AUTO_HYBRID -> !isOnline.value
            }
            val selectedEngine = if (chooseLocal) localEngine else cloudEngine

            // Save user message first
            chatRepository.addMessage(
                userId = currentUserId,
                role = MessageRole.USER,
                text = cleanInput,
                languageTag = inputLangTag,
                engineUsed = selectedEngine.engineType
            )

            try {
                val deviceContext = devicePort.getDeviceContextSummary()
                var completion: AiStreamEvent.Completed? = null

                selectedEngine.streamReply(
                    userMessage = cleanInput,
                    history = history,
                    memories = memories,
                    languageMode = currentSettings.languageMode,
                    memoryConsent = memoryConsent,
                    deviceContextSummary = deviceContext
                ).collect { event ->
                    when (event) {
                        is AiStreamEvent.Delta -> {
                            _streamingText.value = event.partialText
                        }
                        is AiStreamEvent.Completed -> {
                            completion = event
                        }
                    }
                }

                val completed = completion ?: throw IllegalStateException("No reply received from AI engine.")

                // Execute Android device integration if requested
                var commandSummary: String? = null
                if (completed.voiceCommand != VoiceCommand.None) {
                    if (completed.voiceCommand is VoiceCommand.SaveMemory) {
                        if (memoryConsent) {
                            memoryRepository.addMemory(
                                userId = currentUserId,
                                content = completed.voiceCommand.content,
                                category = completed.voiceCommand.category,
                                language = completed.detectedLanguage,
                                source = "conversation"
                            )
                            commandSummary = "Saved to Memory"
                        }
                    } else {
                        val cmdResult = devicePort.executeCommand(completed.voiceCommand)
                        if (cmdResult.summary.isNotBlank()) {
                            commandSummary = cmdResult.summary
                            _statusBanner.value = cmdResult.summary
                        }
                    }
                }

                // Save model-extracted memory if consent is granted
                val extractedMemory = completed.extractedMemory
                if (extractedMemory != null && memoryConsent) {
                    memoryRepository.addMemory(
                        userId = currentUserId,
                        content = extractedMemory.second,
                        category = extractedMemory.first,
                        language = completed.detectedLanguage,
                        source = "conversation"
                    )
                    if (commandSummary == null) {
                        commandSummary = "Memory remembered"
                    }
                }

                // Persist KIARA's reply
                chatRepository.addMessage(
                    userId = currentUserId,
                    role = MessageRole.KIARA,
                    text = completed.fullText,
                    languageTag = completed.detectedLanguage,
                    engineUsed = completed.engineUsed,
                    commandSummary = commandSummary
                )

                _streamingText.value = ""
                _isThinking.value = false

                // Female voice playback
                if (currentSettings.voiceOutputEnabled &&
                    (currentSettings.autoSpeakReplies || autoTriggeredFromVoice)
                ) {
                    voicePort.speak(
                        text = completed.fullText,
                        languageTag = completed.detectedLanguage,
                        pitch = currentSettings.voicePitch,
                        rate = currentSettings.speechRate
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                _isThinking.value = false
                _streamingText.value = ""
                _errorBanner.value = "KIARA timed out waiting for a response. Please try again or switch to Offline Local mode."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                _isThinking.value = false
                _streamingText.value = ""
                _errorBanner.value = e.localizedMessage ?: "Failed to reach KIARA AI service."
            }
        }
    }

    fun setMemoryConsent(consent: Boolean) {
        viewModelScope.launch {
            val result = memoryRepository.updateMemoryConsent(currentUserId, consent)
            if (result.isFailure) {
                _errorBanner.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Could not update memory consent."
            } else {
                _statusBanner.value = if (consent) {
                    "Conversation memory enabled."
                } else {
                    "Conversation memory paused."
                }
            }
        }
    }

    fun addManualMemory(content: String, category: MemoryCategory, language: String = "bilingual") {
        if (content.isBlank()) return
        viewModelScope.launch {
            val result = memoryRepository.addMemory(
                userId = currentUserId,
                content = content,
                category = category,
                language = language,
                source = "manual"
            )
            if (result.isFailure) {
                _errorBanner.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Failed to save memory."
            } else {
                _statusBanner.value = "Memory saved."
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            val result = memoryRepository.deleteMemory(currentUserId, memoryId)
            if (result.isFailure) {
                _errorBanner.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Failed to delete memory."
            }
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            val result = memoryRepository.clearAllMemories(currentUserId)
            if (result.isFailure) {
                _errorBanner.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Failed to clear memories."
            } else {
                _statusBanner.value = "All memories cleared."
            }
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            val result = chatRepository.clearMessages(currentUserId)
            if (result.isFailure) {
                _errorBanner.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Failed to clear conversation."
            } else {
                _statusBanner.value = "Conversation cleared."
            }
        }
    }

    fun setLanguageMode(mode: LanguageMode) {
        viewModelScope.launch {
            settingsRepository.setLanguageMode(mode)
            memoryRepository.updatePreferredLanguage(currentUserId, mode)
        }
    }

    fun setInferencePreference(preference: InferencePreference) {
        viewModelScope.launch {
            settingsRepository.setInferencePreference(preference)
        }
    }

    fun setVoiceOutputEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) voicePort.stopSpeaking()
            settingsRepository.setVoiceOutputEnabled(enabled)
        }
    }

    fun setAutoSpeakReplies(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoSpeakReplies(enabled)
        }
    }

    fun setVoicePitch(pitch: Float) {
        viewModelScope.launch {
            settingsRepository.setVoicePitch(pitch)
        }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch {
            settingsRepository.setSpeechRate(rate)
        }
    }

    fun attachLocalModelLabel(label: String) {
        viewModelScope.launch {
            settingsRepository.setLocalModelPathLabel(label)
            _statusBanner.value = "Local model reference updated: $label"
        }
    }

    fun testVoice(hindi: Boolean) {
        val sample = if (hindi) {
            "नमस्ते! मैं KIARA हूँ। मैं हमेशा आपकी मदद के लिए तैयार हूँ।"
        } else {
            "Hi! I'm KIARA, your caring AI companion. I'm always here for you."
        }
        val tag = if (hindi) "hi" else "en"
        val current = settings.value
        voicePort.speak(sample, tag, current.voicePitch, current.speechRate)
    }

    override fun onCleared() {
        super.onCleared()
        voicePort.release()
    }
}
