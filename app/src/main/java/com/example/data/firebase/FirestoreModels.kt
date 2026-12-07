package com.example.data.firebase

import androidx.annotation.Keep
import com.example.core.model.AiEngineType
import com.example.core.model.ChatTurn
import com.example.core.model.CompanionMemory
import com.example.core.model.LanguageMode
import com.example.core.model.MemoryCategory
import com.example.core.model.MessageRole
import com.example.core.model.UserCompanionProfile
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val memoryConsent: Boolean = false,
    val preferredLanguage: String = LanguageMode.AUTO.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): UserCompanionProfile = UserCompanionProfile(
        userId = userId.ifBlank { id },
        displayName = displayName,
        memoryConsent = memoryConsent,
        preferredLanguage = enumValues<LanguageMode>().firstOrNull { it.name == preferredLanguage }
            ?: LanguageMode.AUTO
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreMemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val content: String = "",
    val category: String = MemoryCategory.FACT.name,
    val language: String = "en",
    val source: String = "conversation",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): CompanionMemory = CompanionMemory(
        id = id,
        userId = userId,
        content = content,
        category = enumValues<MemoryCategory>().firstOrNull { it.name == category }
            ?: MemoryCategory.FACT,
        language = language,
        source = source,
        updatedAtMillis = (updatedAt ?: createdAt)?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = MessageRole.USER.name,
    val text: String = "",
    val languageTag: String = "en",
    val engineUsed: String = AiEngineType.CLOUD_GEMINI.name,
    val commandSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(): ChatTurn = ChatTurn(
        id = id,
        userId = userId,
        role = enumValues<MessageRole>().firstOrNull { it.name == role } ?: MessageRole.USER,
        text = text,
        languageTag = languageTag,
        engineUsed = enumValues<AiEngineType>().firstOrNull { it.name == engineUsed }
            ?: AiEngineType.CLOUD_GEMINI,
        commandSummary = commandSummary,
        timestampMillis = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}
