package com.example.data.ai

import com.example.core.model.MemoryCategory
import com.example.core.model.VoiceCommand

data class ParsedModelTags(
    val cleanText: String,
    val command: VoiceCommand,
    val memory: Pair<MemoryCategory, String>?
)

object VoiceCommandParser {

    private val devanagariRegex = Regex("[\\u0900-\\u097F]")
    private val cmdTagRegex = Regex("\\[\\[CMD:([^\\]]+)\\]\\]")
    private val memTagRegex = Regex("\\[\\[MEMORY:([^|\\]]+)\\|([^\\]]+)\\]\\]")

    fun detectLanguageTag(text: String): String {
        val hasDevanagari = devanagariRegex.containsMatchIn(text)
        val hasLatin = text.any { it in 'a'..'z' || it in 'A'..'Z' }
        return when {
            hasDevanagari && hasLatin -> "bilingual"
            hasDevanagari -> "hi"
            else -> "en"
        }
    }

    fun extractModelTags(rawText: String, memoryConsent: Boolean): ParsedModelTags {
        var command: VoiceCommand = VoiceCommand.None
        var memory: Pair<MemoryCategory, String>? = null

        val cmdMatch = cmdTagRegex.find(rawText)
        if (cmdMatch != null) {
            val parts = cmdMatch.groupValues[1].split("|").map { it.trim() }
            command = when (parts.firstOrNull()?.uppercase()) {
                "SET_ALARM" -> {
                    val timeParts = parts.getOrNull(1)?.split(":")
                    val hour = timeParts?.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
                    val minute = timeParts?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                    val label = parts.getOrNull(2)?.ifBlank { "KIARA Alarm" } ?: "KIARA Alarm"
                    VoiceCommand.SetAlarm(hour, minute, label)
                }
                "SET_TIMER" -> {
                    val secs = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 86400) ?: 60
                    val label = parts.getOrNull(2)?.ifBlank { "KIARA Timer" } ?: "KIARA Timer"
                    VoiceCommand.SetTimer(secs, label)
                }
                "OPEN_APP" -> {
                    val app = parts.getOrNull(1).orEmpty()
                    if (app.isNotBlank()) VoiceCommand.OpenApp(app) else VoiceCommand.None
                }
                "WEB_SEARCH" -> {
                    val q = parts.getOrNull(1).orEmpty()
                    if (q.isNotBlank()) VoiceCommand.WebSearch(q) else VoiceCommand.None
                }
                "OPEN_CAMERA" -> VoiceCommand.OpenCamera
                "OPEN_SETTINGS" -> VoiceCommand.OpenSettings(parts.getOrNull(1)?.ifBlank { "general" } ?: "general")
                "DIAL" -> {
                    val phone = parts.getOrNull(1).orEmpty()
                    if (phone.isNotBlank()) VoiceCommand.DialNumber(phone) else VoiceCommand.None
                }
                "DEVICE_STATUS" -> VoiceCommand.CheckDeviceStatus
                else -> VoiceCommand.None
            }
        }

        val memMatch = memTagRegex.find(rawText)
        if (memMatch != null && memoryConsent) {
            val catRaw = memMatch.groupValues[1].trim().uppercase()
            val content = memMatch.groupValues[2].trim().take(500)
            if (content.isNotBlank()) {
                val category = enumValues<MemoryCategory>().firstOrNull { it.name == catRaw }
                    ?: MemoryCategory.FACT
                memory = category to content
            }
        }

        val cleaned = rawText
            .replace(cmdTagRegex, "")
            .replace(memTagRegex, "")
            .trim()

        return ParsedModelTags(cleanText = cleaned, command = command, memory = memory)
    }

    /**
     * Strips any trailing incomplete `[[...` tag during streaming so the UI never flashes raw brackets.
     */
    fun sanitizeStreamingPreview(accumulated: String): String {
        val fullCleaned = accumulated
            .replace(cmdTagRegex, "")
            .replace(memTagRegex, "")
        val openBracketIdx = fullCleaned.indexOf("[[")
        return if (openBracketIdx >= 0) {
            fullCleaned.substring(0, openBracketIdx).trimEnd()
        } else {
            fullCleaned.trimEnd()
        }
    }

    /**
     * Deterministic Hindi + English command matcher used offline or as fallback.
     */
    fun parseDirectCommand(input: String): VoiceCommand {
        val text = input.trim()
        val lower = text.lowercase()

        // 1. Alarm: "set alarm for 7:30 am" / "अलार्म लगाओ 7 बजे" / "alarm 6:15"
        if (lower.contains("alarm") || text.contains("अलार्म")) {
            val timeRegex = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|बजे)?", RegexOption.IGNORE_CASE)
            val match = timeRegex.find(text)
            if (match != null) {
                var hour = match.groupValues[1].toIntOrNull() ?: 7
                val minute = match.groupValues[2].toIntOrNull() ?: 0
                val meridiem = match.groupValues[3].lowercase()
                if (meridiem == "pm" && hour in 1..11) hour += 12
                if (meridiem == "am" && hour == 12) hour = 0
                return VoiceCommand.SetAlarm(hour.coerceIn(0, 23), minute.coerceIn(0, 59), "KIARA Alarm")
            }
        }

        // 2. Timer: "set timer 5 minutes" / "टाइमर लगाओ 30 सेकंड"
        if (lower.contains("timer") || text.contains("टाइमर")) {
            val numRegex = Regex("(\\d+)\\s*(sec|second|seconds|min|minute|minutes|मिनट|सेकंड)?", RegexOption.IGNORE_CASE)
            val match = numRegex.find(text)
            if (match != null) {
                val value = match.groupValues[1].toIntOrNull() ?: 1
                val unit = match.groupValues[2].lowercase()
                val seconds = if (unit.startsWith("min") || unit.contains("मिनट")) value * 60 else value
                return VoiceCommand.SetTimer(seconds.coerceIn(1, 86400), "KIARA Timer")
            }
        }

        // 3. Camera
        if (lower.contains("open camera") || lower.contains("take a photo") || text.contains("कैमरा खोलो")) {
            return VoiceCommand.OpenCamera
        }

        // 4. Settings
        if (lower.contains("wifi settings") || lower.contains("wi-fi settings") || text.contains("वाईफाई सेटिंग")) {
            return VoiceCommand.OpenSettings("wifi")
        }
        if (lower.contains("bluetooth settings") || text.contains("ब्लूटूथ सेटिंग")) {
            return VoiceCommand.OpenSettings("bluetooth")
        }
        if (lower.contains("open settings") || text.contains("सेटिंग खोलो")) {
            return VoiceCommand.OpenSettings("general")
        }

        // 5. Battery / Device status
        if (lower.contains("battery") || lower.contains("device status") || text.contains("बैटरी")) {
            return VoiceCommand.CheckDeviceStatus
        }

        // 6. Open App
        val openAppRegex = Regex("^(?:please\\s+)?(?:open|launch|start)\\s+([a-zA-Z0-9\\s]+)$", RegexOption.IGNORE_CASE)
        openAppRegex.find(text)?.let { match ->
            val appName = match.groupValues[1].trim()
            if (appName.isNotBlank() && !appName.equals("camera", true) && !appName.equals("settings", true)) {
                return VoiceCommand.OpenApp(appName)
            }
        }
        if (text.contains("खोलो")) {
            val appName = text.replace("खोलो", "").replace("कृपया", "").trim()
            if (appName.isNotBlank() && !appName.contains("कैमरा") && !appName.contains("सेटिंग")) {
                return VoiceCommand.OpenApp(appName)
            }
        }

        // 7. Web Search
        val searchRegex = Regex("^(?:search|google|look up)\\s+(?:for\\s+)?(.+)$", RegexOption.IGNORE_CASE)
        searchRegex.find(text)?.let { match ->
            return VoiceCommand.WebSearch(match.groupValues[1].trim())
        }

        // 8. Dial number
        val dialRegex = Regex("^(?:call|dial)\\s+([+\\d\\s-]{5,20})$", RegexOption.IGNORE_CASE)
        dialRegex.find(text)?.let { match ->
            return VoiceCommand.DialNumber(match.groupValues[1].trim())
        }

        // 9. Explicit Save Memory
        val rememberRegex = Regex("^(?:remember(?:\\s+that)?|save memory:?|याद रखो(?:\\s+कि)?)\\s+(.+)$", RegexOption.IGNORE_CASE)
        rememberRegex.find(text)?.let { match ->
            val fact = match.groupValues[1].trim()
            if (fact.isNotBlank()) {
                return VoiceCommand.SaveMemory(fact, MemoryCategory.FACT)
            }
        }

        return VoiceCommand.None
    }
}
