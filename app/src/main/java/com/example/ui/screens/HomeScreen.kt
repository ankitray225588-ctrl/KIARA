package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.model.AssistantSettings
import com.example.core.model.ChatTurn
import com.example.core.model.CompanionState
import com.example.core.model.InferencePreference
import com.example.core.model.LanguageMode
import com.example.core.model.LocalModelStatus
import com.example.core.model.MessageRole
import com.example.core.model.UserCompanionProfile
import com.example.ui.components.GlowingMicButton
import com.example.ui.components.KiaraAnimatedAvatar
import com.example.ui.components.VoiceWaveform
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.NeonBorder
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonError
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.NeonSuccess
import com.example.ui.theme.StarlightMuted
import com.example.ui.theme.StarlightWhite

@Composable
fun HomeScreen(
    profile: UserCompanionProfile?,
    settings: AssistantSettings,
    companionState: CompanionState,
    audioLevel: Float,
    partialTranscript: String,
    streamingText: String,
    latestKiaraMessage: ChatTurn?,
    isOnline: Boolean,
    localModelStatus: LocalModelStatus,
    statusBanner: String?,
    errorBanner: String?,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onStopSpeaking: () -> Unit,
    onQuickPrompt: (String) -> Unit,
    onCycleLanguage: () -> Unit,
    onEnableMemoryConsent: () -> Unit,
    onOpenChat: () -> Unit,
    onToggleVoiceMute: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoice()
        }
    }

    val handleMicClick = {
        when (companionState) {
            CompanionState.LISTENING -> onStopVoice()
            CompanionState.SPEAKING -> onStopSpeaking()
            else -> {
                val hasPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasPermission) {
                    onStartVoice()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    val usingLocalEngine = settings.inferencePreference == InferencePreference.LOCAL_OFFLINE || !isOnline
    val engineBadgeText = if (usingLocalEngine) {
        if (localModelStatus.aiCoreAvailable) "Offline • AICore" else "Offline • Local Engine"
    } else {
        "Online • Gemini AI"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(NavyVoid, NavySurface.copy(alpha = 0.65f), NavyVoid)
                )
            )
    ) {
        val compactHeight = maxHeight < 680.dp
        val avatarSize = if (compactHeight) 164.dp else 208.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .widthIn(max = 620.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Status Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(id = R.string.kiara_brand_wordmark),
                        style = MaterialTheme.typography.headlineMedium,
                        color = StarlightWhite
                    )
                    val greetingName = profile?.displayName?.substringBefore(" ")?.takeIf { it.isNotBlank() }
                    Text(
                        text = if (greetingName != null) "नमस्ते, $greetingName" else "नमस्ते • Welcome back",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeonCyan
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = NavySurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (usingLocalEngine) NeonPurple.copy(alpha = 0.6f) else NeonSuccess.copy(alpha = 0.6f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (usingLocalEngine) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = if (usingLocalEngine) NeonPurple else NeonSuccess,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = engineBadgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = StarlightWhite
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleVoiceMute,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_mute_toggle")
                    ) {
                        Icon(
                            imageVector = if (settings.voiceOutputEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            contentDescription = "Toggle voice output",
                            tint = if (settings.voiceOutputEnabled) NeonCyan else StarlightMuted
                        )
                    }
                }
            }

            // Consent Prompt Banner if Memory Consent is off
            AnimatedVisibility(visible = profile != null && !profile.memoryConsent) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = NavySurfaceElevated.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = NeonPink,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Allow KIARA to remember your preferences?",
                                style = MaterialTheme.typography.labelLarge,
                                color = StarlightWhite
                            )
                            Text(
                                text = "You control memory consent anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StarlightMuted
                            )
                        }
                        Button(
                            onClick = onEnableMemoryConsent,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonPurple,
                                contentColor = StarlightWhite
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("home_enable_memory_button")
                        ) {
                            Text("Enable", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Error / Status Feedback Banner
            if (errorBanner != null || statusBanner != null) {
                val isError = errorBanner != null
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isError) NeonError.copy(alpha = 0.14f) else NeonCyan.copy(alpha = 0.12f),
                    border = BorderStroke(
                        1.dp,
                        if (isError) NeonError.copy(alpha = 0.6f) else NeonCyan.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDismissBanner() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = errorBanner ?: statusBanner.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) NeonError else NeonCyan,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissBanner) {
                            Text("Dismiss", color = StarlightWhite)
                        }
                    }
                }
            }

            // Animated Avatar Stage
            KiaraAnimatedAvatar(
                state = companionState,
                audioLevel = audioLevel,
                avatarSize = avatarSize,
                showStateBadge = true
            )

            // Live Speech / Response Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = NavySurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, NeonBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val displayCopy = when {
                        companionState == CompanionState.LISTENING && partialTranscript.isNotBlank() ->
                            "\"$partialTranscript\""
                        companionState == CompanionState.LISTENING ->
                            "सुन रही हूँ… Speak in Hindi or English"
                        streamingText.isNotBlank() ->
                            streamingText
                        companionState == CompanionState.THINKING ->
                            "KIARA सोच रही है… Thinking…"
                        latestKiaraMessage != null && latestKiaraMessage.role == MessageRole.KIARA ->
                            latestKiaraMessage.text
                        else ->
                            "नमस्ते! I'm KIARA. Tap the glowing mic to talk with me in Hindi or English, or try a quick command below."
                    }

                    Text(
                        text = displayCopy,
                        style = MaterialTheme.typography.bodyLarge,
                        color = StarlightWhite,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )

                    VoiceWaveform(
                        state = companionState,
                        audioLevel = audioLevel
                    )
                }
            }

            // Glowing Mic & Action Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = NavySurfaceElevated,
                    border = BorderStroke(1.dp, NeonBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { onCycleLanguage() }
                        .testTag("home_language_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = "Switch language",
                            tint = NeonCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = settings.languageMode.shortLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = StarlightWhite
                        )
                    }
                }

                GlowingMicButton(
                    state = companionState,
                    audioLevel = audioLevel,
                    onClick = handleMicClick
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = NavySurfaceElevated,
                    border = BorderStroke(1.dp, NeonBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { onOpenChat() }
                        .testTag("home_open_chat_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = "Open chat",
                            tint = NeonPink,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Chat",
                            style = MaterialTheme.typography.labelLarge,
                            color = StarlightWhite
                        )
                    }
                }
            }

            // Bilingual Quick Prompts & Voice Command Chips
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Quick Prompts & Commands",
                    style = MaterialTheme.typography.labelLarge,
                    color = StarlightMuted
                )
                val quickPrompts = listOf(
                    "नमस्ते किआरा, मेरा दिन कैसा रहे?" to "नमस्ते किआरा, मेरा दिन कैसा रहे?",
                    "Set alarm for 7:00 AM" to "Set alarm for 7:00 AM",
                    "Open YouTube" to "Open YouTube",
                    "Battery status" to "Check my device battery status",
                    "याद रखो मुझे चाय पसंद है" to "याद रखो कि मुझे मसाला चाय पसंद है"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPrompts.forEachIndexed { idx, (label, prompt) ->
                        AssistChip(
                            onClick = { onQuickPrompt(prompt) },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StarlightWhite
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (idx % 2 == 0) NeonCyan else NeonPink,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = NavySurfaceElevated
                            ),
                            border = BorderStroke(1.dp, NeonBorder),
                            modifier = Modifier.testTag("quick_prompt_chip_$idx")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
