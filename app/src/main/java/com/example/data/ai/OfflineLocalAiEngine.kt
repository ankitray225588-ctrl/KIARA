package com.example.data.ai

import com.example.core.contracts.AiCompanionEngine
import com.example.core.contracts.AiStreamEvent
import com.example.core.model.AiEngineType
import com.example.core.model.ChatTurn
import com.example.core.model.CompanionMemory
import com.example.core.model.LanguageMode
import com.example.core.model.MemoryCategory
import com.example.core.model.VoiceCommand
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local/offline bilingual engine that runs strictly on-device when offline or when local mode is selected.
 * Handles direct device commands, offline memory recall, time/date/device status, quick math, and caring Hindi/English replies.
 */
class OfflineLocalAiEngine : AiCompanionEngine {
    override val engineType: AiEngineType = AiEngineType.OFFLINE_LOCAL

    override fun streamReply(
        userMessage: String,
        history: List<ChatTurn>,
        memories: List<CompanionMemory>,
        languageMode: LanguageMode,
        memoryConsent: Boolean,
        deviceContextSummary: String
    ): Flow<AiStreamEvent> = flow {
        val command = VoiceCommandParser.parseDirectCommand(userMessage)
        val isHindi = languageMode == LanguageMode.HINDI ||
            VoiceCommandParser.detectLanguageTag(userMessage) != "en"

        val memoryToSave: Pair<MemoryCategory, String>? =
            if (command is VoiceCommand.SaveMemory && memoryConsent) {
                command.category to command.content
            } else {
                null
            }

        val reply = buildOfflineReply(
            input = userMessage,
            command = command,
            memories = memories,
            memoryConsent = memoryConsent,
            isHindi = isHindi,
            deviceContextSummary = deviceContextSummary
        )

        // Emit incremental word chunks for smooth UI feedback
        val words = reply.split(" ")
        val builder = StringBuilder()
        for (i in words.indices) {
            if (i > 0) builder.append(' ')
            builder.append(words[i])
            if (i % 3 == 2 || i == words.lastIndex) {
                emit(AiStreamEvent.Delta(builder.toString()))
                delay(28)
            }
        }

        emit(
            AiStreamEvent.Completed(
                fullText = reply,
                detectedLanguage = VoiceCommandParser.detectLanguageTag(reply),
                engineUsed = AiEngineType.OFFLINE_LOCAL,
                voiceCommand = command,
                extractedMemory = memoryToSave
            )
        )
    }

    private fun buildOfflineReply(
        input: String,
        command: VoiceCommand,
        memories: List<CompanionMemory>,
        memoryConsent: Boolean,
        isHindi: Boolean,
        deviceContextSummary: String
    ): String {
        val lower = input.lowercase().trim()

        when (command) {
            is VoiceCommand.SetAlarm -> return if (isHindi) {
                "जी बिल्कुल! मैंने ${String.format(Locale.getDefault(), "%02d:%02d", command.hour, command.minute)} के लिए अलार्म सेट करने का स्क्रीन खोल दिया है।"
            } else {
                "Of course! I'm opening your clock to set an alarm for ${String.format(Locale.getDefault(), "%02d:%02d", command.hour, command.minute)}."
            }
            is VoiceCommand.SetTimer -> return if (isHindi) {
                "ठीक है, मैं ${command.seconds} सेकंड का टाइमर सेट कर रही हूँ।"
            } else {
                "Got it! Setting a ${command.seconds}-second timer for you right now."
            }
            is VoiceCommand.OpenApp -> return if (isHindi) {
                "मैं अभी ${command.appName} खोलने की कोशिश कर रही हूँ।"
            } else {
                "Opening ${command.appName} for you right away."
            }
            is VoiceCommand.OpenCamera -> return if (isHindi) {
                "मैं आपका कैमरा खोल रही हूँ।"
            } else {
                "Opening your camera now."
            }
            is VoiceCommand.OpenSettings -> return if (isHindi) {
                "मैं डिवाइस सेटिंग्स खोल रही हूँ।"
            } else {
                "Opening your device settings."
            }
            is VoiceCommand.WebSearch -> return if (isHindi) {
                "मैं \"${command.query}\" के लिए वेब सर्च खोल रही हूँ।"
            } else {
                "Opening a web search for \"${command.query}\"."
            }
            is VoiceCommand.DialNumber -> return if (isHindi) {
                "मैं ${command.phoneNumber} डायल करने के लिए डायलर खोल रही हूँ।"
            } else {
                "Opening the dialer for ${command.phoneNumber}."
            }
            is VoiceCommand.CheckDeviceStatus -> return if (isHindi) {
                "आपके डिवाइस की वर्तमान स्थिति: $deviceContextSummary"
            } else {
                "Here is your current device status: $deviceContextSummary"
            }
            is VoiceCommand.SaveMemory -> return if (!memoryConsent) {
                if (isHindi) {
                    "मैं इसे याद रखना चाहूँगी, लेकिन अभी मेमोरी सहमति बंद है। कृपया Memory स्क्रीन से सहमति चालू करें।"
                } else {
                    "I'd love to remember that, but Conversation Memory consent is currently off. You can enable it anytime on the Memory screen."
                }
            } else {
                if (isHindi) {
                    "मैंने यह याद रख लिया है: \"${command.content}\""
                } else {
                    "I've saved that to your memory: \"${command.content}\"."
                }
            }
            VoiceCommand.None -> Unit
        }

        // Time / Date
        if (lower.contains("time") || lower.contains("samay") || input.contains("समय") || input.contains("बजे")) {
            val time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            return if (isHindi) "अभी समय $time हो रहा है।" else "The current time is $time."
        }
        if (lower.contains("date") || lower.contains("today") || input.contains("तारीख") || input.contains("दिन")) {
            val date = SimpleDateFormat("EEEE, MMM d, yyyy", Locale.getDefault()).format(Date())
            return if (isHindi) "आज $date है।" else "Today is $date."
        }

        // Simple math
        val mathMatch = Regex("^\\s*(\\d+(?:\\.\\d+)?)\\s*([+\\-*/x])\\s*(\\d+(?:\\.\\d+)?)\\s*[?]?\\s*$")
            .find(lower.replace("what is", "").replace("calculate", "").trim())
        if (mathMatch != null) {
            val a = mathMatch.groupValues[1].toDoubleOrNull()
            val op = mathMatch.groupValues[2]
            val b = mathMatch.groupValues[3].toDoubleOrNull()
            if (a != null && b != null) {
                val res = when (op) {
                    "+" -> a + b
                    "-" -> a - b
                    "*", "x" -> a * b
                    "/" -> if (b != 0.0) a / b else null
                    else -> null
                }
                if (res != null) {
                    val formatted = if (res % 1.0 == 0.0) res.toLong().toString() else String.format(Locale.US, "%.2f", res)
                    return if (isHindi) "इसका उत्तर $formatted है।" else "The answer is $formatted."
                }
            }
        }

        // Memory recall offline
        if (lower.contains("what do you remember") || lower.contains("my memories") || input.contains("मेमोरी") || input.contains("याद है")) {
            if (!memoryConsent) {
                return if (isHindi) {
                    "मेमोरी सहमति अभी बंद है, इसलिए मैंने कोई बातचीत याद नहीं रखी है।"
                } else {
                    "Memory consent is currently turned off, so I'm not storing personal memories right now."
                }
            }
            if (memories.isEmpty()) {
                return if (isHindi) {
                    "अभी आपकी कोई सहेजी गई मेमोरी नहीं है। आप मुझसे कुछ भी याद रखने को कह सकते हैं।"
                } else {
                    "You don't have any saved memories yet. Tell me something you'd like me to remember!"
                }
            }
            val top = memories.take(3).joinToString("; ") { it.content }
            return if (isHindi) {
                "मुझे आपके बारे में यह याद है: $top।"
            } else {
                "Here are a few things I remember about you: $top."
            }
        }

        // Warm bilingual greetings
        if (lower.contains("hello") || lower.contains("hi") || lower.contains("hey") ||
            lower.contains("namaste") || input.contains("नमस्ते") || input.contains("कैसे हो")
        ) {
            return if (isHindi) {
                "नमस्ते! मैं KIARA हूँ और अभी ऑफलाइन लोकल मोड में आपकी मदद के लिए तैयार हूँ। बताइए, आज मैं आपका दिन कैसे बेहतर बना सकती हूँ?"
            } else {
                "Hi there! I'm KIARA, running in Offline Local mode right now. How can I brighten your day or help with your device?"
            }
        }

        return if (isHindi) {
            "मैं अभी ऑफलाइन लोकल असिस्टेंट मोड में हूँ। मैं समय/तारीख बता सकती हूँ, अलार्म या टाइमर लगा सकती हूँ, ऐप्स खोल सकती हूँ, और आपकी सहेजी हुई मेमोरी याद कर सकती हूँ। गहरी बातचीत के लिए ऑनलाइन मोड पर स्विच करें।"
        } else {
            "I'm currently in Offline Local mode. I can still set alarms or timers, open apps, check battery status, do quick math, and recall your cached memories—or connect online anytime for full Gemini conversations!"
        }
    }
}
