package com.example.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.contracts.SettingsRepository
import com.example.core.model.AssistantSettings
import com.example.core.model.InferencePreference
import com.example.core.model.LanguageMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.kiaraDataStore by preferencesDataStore(name = "kiara_settings")

class SettingsDataStore(context: Context) : SettingsRepository {
    private val appContext = context.applicationContext

    private object Keys {
        val VOICE_OUTPUT_ENABLED = booleanPreferencesKey("voice_output_enabled")
        val AUTO_SPEAK_REPLIES = booleanPreferencesKey("auto_speak_replies")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val INFERENCE_PREFERENCE = stringPreferencesKey("inference_preference")
        val LOCAL_MODEL_LABEL = stringPreferencesKey("local_model_label")
    }

    override val settingsFlow: Flow<AssistantSettings> = appContext.kiaraDataStore.data.map { prefs ->
        val languageName = prefs[Keys.LANGUAGE_MODE] ?: LanguageMode.AUTO.name
        val inferenceName = prefs[Keys.INFERENCE_PREFERENCE] ?: InferencePreference.AUTO_HYBRID.name
        AssistantSettings(
            voiceOutputEnabled = prefs[Keys.VOICE_OUTPUT_ENABLED] ?: true,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: true,
            voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.08f,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            languageMode = enumValues<LanguageMode>().firstOrNull { it.name == languageName }
                ?: LanguageMode.AUTO,
            inferencePreference = enumValues<InferencePreference>().firstOrNull { it.name == inferenceName }
                ?: InferencePreference.AUTO_HYBRID,
            localModelPathLabel = prefs[Keys.LOCAL_MODEL_LABEL] ?: ""
        )
    }

    override suspend fun setVoiceOutputEnabled(enabled: Boolean) {
        appContext.kiaraDataStore.edit { it[Keys.VOICE_OUTPUT_ENABLED] = enabled }
    }

    override suspend fun setAutoSpeakReplies(enabled: Boolean) {
        appContext.kiaraDataStore.edit { it[Keys.AUTO_SPEAK_REPLIES] = enabled }
    }

    override suspend fun setVoicePitch(pitch: Float) {
        appContext.kiaraDataStore.edit { it[Keys.VOICE_PITCH] = pitch.coerceIn(0.7f, 1.4f) }
    }

    override suspend fun setSpeechRate(rate: Float) {
        appContext.kiaraDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.5f) }
    }

    override suspend fun setLanguageMode(mode: LanguageMode) {
        appContext.kiaraDataStore.edit { it[Keys.LANGUAGE_MODE] = mode.name }
    }

    override suspend fun setInferencePreference(preference: InferencePreference) {
        appContext.kiaraDataStore.edit { it[Keys.INFERENCE_PREFERENCE] = preference.name }
    }

    override suspend fun setLocalModelPathLabel(label: String) {
        appContext.kiaraDataStore.edit { it[Keys.LOCAL_MODEL_LABEL] = label }
    }
}
