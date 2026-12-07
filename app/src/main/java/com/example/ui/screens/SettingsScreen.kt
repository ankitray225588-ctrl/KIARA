package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import com.example.core.model.AssistantSettings
import com.example.core.model.InferencePreference
import com.example.core.model.LanguageMode
import com.example.core.model.LocalModelStatus
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.NeonBorder
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.NeonSuccess
import com.example.ui.theme.NeonWarning
import com.example.ui.theme.StarlightMuted
import com.example.ui.theme.StarlightWhite
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun SettingsScreen(
    settings: AssistantSettings,
    localModelStatus: LocalModelStatus,
    isOnline: Boolean,
    onSetLanguageMode: (LanguageMode) -> Unit,
    onSetInferencePreference: (InferencePreference) -> Unit,
    onSetVoiceOutput: (Boolean) -> Unit,
    onSetAutoSpeak: (Boolean) -> Unit,
    onSetVoicePitch: (Float) -> Unit,
    onSetSpeechRate: (Float) -> Unit,
    onTestVoice: (Boolean) -> Unit,
    onAttachLocalModelLabel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val user = Firebase.auth.currentUser

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
    }

    val localModelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && nameIndex >= 0) cursor.getString(nameIndex) else null
            } ?: uri.lastPathSegment ?: "local-model.bin"
            onAttachLocalModelLabel(fileName)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NavyVoid)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "KIARA Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = StarlightWhite
            )

            // Account & Multi-Device Sync Card
            SettingsCard(
                title = "Account & Cloud Sync",
                icon = Icons.Rounded.DesktopWindows,
                iconTint = NeonCyan
            ) {
                Text(
                    text = user?.displayName?.takeIf { it.isNotBlank() } ?: "Google Account",
                    style = MaterialTheme.typography.titleMedium,
                    color = StarlightWhite
                )
                Text(
                    text = user?.email ?: "Signed in",
                    style = MaterialTheme.typography.bodySmall,
                    color = StarlightMuted
                )
                Text(
                    text = "Profile, memories, and bilingual chat history sync via Cloud Firestore—ready for future Windows desktop companion clients.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StarlightMuted
                )
                OutlinedButton(
                    onClick = { signOutUser(credentialManager, scope) },
                    border = BorderStroke(1.dp, NeonPink.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonPink),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Sign Out")
                }
            }

            // Bilingual Language Card
            SettingsCard(
                title = "Conversation Language",
                icon = Icons.Rounded.Translate,
                iconTint = NeonPurple
            ) {
                LanguageMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSetLanguageMode(mode) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.languageMode == mode,
                            onClick = { onSetLanguageMode(mode) },
                            colors = RadioButtonDefaults.colors(selectedColor = NeonCyan)
                        )
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = StarlightWhite
                        )
                    }
                }
            }

            // Female Voice Interaction Card
            SettingsCard(
                title = "Female Voice Interaction",
                icon = Icons.Rounded.RecordVoiceOver,
                iconTint = NeonPink
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable Voice Replies", color = StarlightWhite, style = MaterialTheme.typography.bodyLarge)
                        Text("Speak KIARA's replies aloud", color = StarlightMuted, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = settings.voiceOutputEnabled,
                        onCheckedChange = onSetVoiceOutput,
                        colors = SwitchDefaults.colors(checkedThumbColor = NavyVoid, checkedTrackColor = NeonCyan)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Speak in Chat", color = StarlightWhite, style = MaterialTheme.typography.bodyLarge)
                        Text("Automatically speak typed chat responses", color = StarlightMuted, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = settings.autoSpeakReplies,
                        onCheckedChange = onSetAutoSpeak,
                        enabled = settings.voiceOutputEnabled,
                        colors = SwitchDefaults.colors(checkedThumbColor = NavyVoid, checkedTrackColor = NeonPink)
                    )
                }

                Text(
                    text = "Voice Pitch: ${"%.2f".format(settings.voicePitch)}x",
                    style = MaterialTheme.typography.labelLarge,
                    color = StarlightWhite
                )
                Slider(
                    value = settings.voicePitch,
                    onValueChange = onSetVoicePitch,
                    valueRange = 0.85f..1.30f,
                    colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan)
                )

                Text(
                    text = "Speech Speed: ${"%.2f".format(settings.speechRate)}x",
                    style = MaterialTheme.typography.labelLarge,
                    color = StarlightWhite
                )
                Slider(
                    value = settings.speechRate,
                    onValueChange = onSetSpeechRate,
                    valueRange = 0.75f..1.35f,
                    colors = SliderDefaults.colors(thumbColor = NeonPink, activeTrackColor = NeonPink)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onTestVoice(false) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavySurfaceElevated, contentColor = NeonCyan),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("test_voice_en_button")
                    ) {
                        Text("Test English")
                    }
                    Button(
                        onClick = { onTestVoice(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavySurfaceElevated, contentColor = NeonPink),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("test_voice_hi_button")
                    ) {
                        Text("Test हिंदी")
                    }
                }
            }

            // AI Engine & Offline Model Support
            SettingsCard(
                title = "AI Engine & Offline Support",
                icon = Icons.Rounded.Memory,
                iconTint = NeonCyan
            ) {
                Text(
                    text = if (isOnline) "Network: Online • Secure Gemini AI Logic Ready" else "Network: Offline • Local Mode Active",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isOnline) NeonSuccess else NeonWarning
                )
                Text(
                    text = localModelStatus.statusSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = StarlightMuted
                )

                InferencePreference.entries.forEach { pref ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSetInferencePreference(pref) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.inferencePreference == pref,
                            onClick = { onSetInferencePreference(pref) },
                            colors = RadioButtonDefaults.colors(selectedColor = NeonCyan)
                        )
                        Column {
                            Text(pref.label, style = MaterialTheme.typography.bodyLarge, color = StarlightWhite)
                            Text(pref.description, style = MaterialTheme.typography.bodySmall, color = StarlightMuted)
                        }
                    }
                }

                OutlinedButton(
                    onClick = { localModelPickerLauncher.launch(arrayOf("*/*")) },
                    border = BorderStroke(1.dp, NeonPurple),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("attach_local_model_button")
                ) {
                    Text(
                        text = if (settings.localModelPathLabel.isBlank()) {
                            "Select Local Model File (Optional)"
                        } else {
                            "Attached: ${settings.localModelPathLabel}"
                        }
                    )
                }
            }

            // Android Permissions & Integration
            SettingsCard(
                title = "Android Permissions & Commands",
                icon = Icons.Rounded.Android,
                iconTint = NeonSuccess
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (hasMicPermission) Icons.Rounded.CheckCircle else Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = if (hasMicPermission) NeonSuccess else NeonWarning
                        )
                        Column {
                            Text("Microphone Access", color = StarlightWhite, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = if (hasMicPermission) "Granted" else "Needed for voice commands",
                                color = StarlightMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    if (!hasMicPermission) {
                        Button(
                            onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = NavyVoid),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("Grant")
                        }
                    }
                }

                Text(
                    text = "Supported Voice Commands:\n• \"Set alarm for 7:00 AM\" / \"अलार्म लगाओ 7 बजे\"\n• \"Set timer 5 minutes\" / \"टाइमर लगाओ 30 सेकंड\"\n• \"Open YouTube / WhatsApp / Camera / Settings\"\n• \"Search ...\" / \"Battery status\" / \"Remember that ...\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = StarlightMuted
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    content: @Composable () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = NavySurface,
        border = BorderStroke(1.dp, NeonBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = StarlightWhite
                )
            }
            content()
        }
    }
}
