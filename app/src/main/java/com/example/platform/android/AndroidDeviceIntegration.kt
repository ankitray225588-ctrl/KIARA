package com.example.platform.android

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.example.core.contracts.DeviceIntegrationPort
import com.example.core.model.CommandExecutionResult
import com.example.core.model.LocalModelStatus
import com.example.core.model.VoiceCommand

class AndroidDeviceIntegration(context: Context) : DeviceIntegrationPort {
    private val appContext = context.applicationContext

    private val knownAppPackages = mapOf(
        "youtube" to "com.google.android.youtube",
        "यूट्यूब" to "com.google.android.youtube",
        "whatsapp" to "com.whatsapp",
        "व्हाट्सएप" to "com.whatsapp",
        "spotify" to "com.spotify.music",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "chrome" to "com.android.chrome",
        "gmail" to "com.google.android.gm",
        "clock" to "com.google.android.deskclock",
        "settings" to "com.android.settings"
    )

    override fun executeCommand(command: VoiceCommand): CommandExecutionResult {
        return when (command) {
            is VoiceCommand.SetAlarm -> launchIntentSafely(
                intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, command.hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, command.minute)
                    putExtra(AlarmClock.EXTRA_MESSAGE, command.label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                },
                successSummary = "Alarm set for %02d:%02d".format(command.hour, command.minute),
                failureSummary = "No clock app available to set alarm"
            )

            is VoiceCommand.SetTimer -> launchIntentSafely(
                intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, command.seconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, command.label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                },
                successSummary = "Timer started for ${command.seconds}s",
                failureSummary = "No clock app available to set timer"
            )

            is VoiceCommand.OpenCamera -> launchIntentSafely(
                intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                successSummary = "Opened Camera",
                failureSummary = "Camera app not available"
            )

            is VoiceCommand.OpenSettings -> {
                val action = when (command.section.lowercase()) {
                    "wifi" -> Settings.ACTION_WIFI_SETTINGS
                    "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                    else -> Settings.ACTION_SETTINGS
                }
                launchIntentSafely(
                    intent = Intent(action),
                    successSummary = "Opened ${command.section} settings",
                    failureSummary = "Unable to open device settings"
                )
            }

            is VoiceCommand.WebSearch -> launchIntentSafely(
                intent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/search?q=${Uri.encode(command.query)}")
                ),
                successSummary = "Searched: ${command.query}",
                failureSummary = "No browser found for web search"
            )

            is VoiceCommand.DialNumber -> launchIntentSafely(
                intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(command.phoneNumber)}")),
                successSummary = "Opened dialer for ${command.phoneNumber}",
                failureSummary = "Dialer app not available"
            )

            is VoiceCommand.OpenApp -> openAppByName(command.appName)

            VoiceCommand.CheckDeviceStatus -> {
                val summary = getDeviceContextSummary()
                CommandExecutionResult(executed = true, summary = summary, feedbackMessage = summary)
            }

            is VoiceCommand.SaveMemory -> CommandExecutionResult(
                executed = true,
                summary = "Memory saved",
                feedbackMessage = command.content
            )

            VoiceCommand.None -> CommandExecutionResult(executed = false, summary = "")
        }
    }

    private fun openAppByName(appName: String): CommandExecutionResult {
        val key = appName.trim().lowercase()
        val packageName = knownAppPackages[key]
            ?: knownAppPackages.entries.firstOrNull { key.contains(it.key) }?.value

        if (packageName != null) {
            val launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                return launchIntentSafely(
                    intent = launchIntent,
                    successSummary = "Opened $appName",
                    failureSummary = "Could not launch $appName"
                )
            }
        }
        return CommandExecutionResult(
            executed = false,
            summary = "$appName not installed on this device",
            feedbackMessage = "I couldn't find $appName installed on this device."
        )
    }

    private fun launchIntentSafely(
        intent: Intent,
        successSummary: String,
        failureSummary: String
    ): CommandExecutionResult {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(appContext.packageManager) != null) {
                appContext.startActivity(intent)
                CommandExecutionResult(executed = true, summary = successSummary)
            } else {
                CommandExecutionResult(executed = false, summary = failureSummary)
            }
        } catch (e: Exception) {
            CommandExecutionResult(executed = false, summary = "$failureSummary (${e.localizedMessage ?: "error"})")
        }
    }

    override fun getDeviceContextSummary(): String {
        val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val batteryPct = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 }
        val isCharging = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            batteryManager?.isCharging ?: false
        } else {
            false
        }
        val batteryText = if (batteryPct != null) {
            if (isCharging) "$batteryPct% (Charging)" else "$batteryPct%"
        } else {
            "Unknown"
        }
        return "Android ${Build.VERSION.RELEASE} • Battery: $batteryText • Device: ${Build.MODEL}"
    }

    override fun detectLocalModelStatus(customModelLabel: String): LocalModelStatus {
        val aiCoreInstalled = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.packageManager.getPackageInfo(
                    "com.google.android.aicore",
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.packageManager.getPackageInfo("com.google.android.aicore", 0)
            }
            true
        } catch (_: Exception) {
            false
        }
        val customAttached = customModelLabel.isNotBlank()
        val summary = when {
            aiCoreInstalled && Build.VERSION.SDK_INT >= 34 -> "Android AICore detected • Offline Assistant Ready"
            customAttached -> "Local model attached ($customModelLabel) • Offline Assistant Ready"
            else -> "Offline Bilingual Assistant Ready (AICore not detected on this device)"
        }
        return LocalModelStatus(
            aiCoreAvailable = aiCoreInstalled && Build.VERSION.SDK_INT >= 34,
            customModelAttached = customAttached,
            customModelLabel = customModelLabel,
            offlineEngineReady = true,
            statusSummary = summary
        )
    }
}
