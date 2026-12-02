package com.max.ai.agent

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.provider.AlarmClock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DeviceActionExecutor(private val context: Context) {

    private var isTorchOn = false
    private val notesPrefs by lazy {
        context.getSharedPreferences("max_ai_notes", Context.MODE_PRIVATE)
    }

    fun tryExecute(query: String): DeviceActionResult {
        val lower = query.lowercase(Locale.getDefault()).trim()

        // 1. Time & Date
        if (lower.contains("time") || lower.contains("koyta baje") || lower.contains("somoy")) {
            val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            return DeviceActionResult(true, "It's $time right now.", "Time")
        }
        if (lower.contains("date") || lower.contains("tarikh") || lower.contains("today")) {
            val date = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())
            return DeviceActionResult(true, "Today is $date.", "Date")
        }

        // 2. Battery status
        if (lower.contains("battery") || lower.contains("charge")) {
            val level = readBatteryPercentage()
            return if (level >= 0) {
                DeviceActionResult(true, "Your battery is at $level percent.", "Battery $level%")
            } else {
                DeviceActionResult(true, "Unable to read battery level.", "Battery")
            }
        }

        // 3. Flashlight / Torch
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("light")) {
            val turnOff = lower.contains("off") || lower.contains("bondho")
            val turnOn = lower.contains("on") || lower.contains("jalau") || lower.contains("chalu")
            val target = when {
                turnOff -> false
                turnOn -> true
                else -> !isTorchOn
            }
            return toggleFlashlight(target)
        }

        // 4. Set Alarm (e.g., "set alarm for 7 30" or "alarm 6")
        if (lower.contains("alarm")) {
            return setQuickAlarm(lower)
        }

        // 5. Save / Read offline quick notes
        if (lower.startsWith("note ") || lower.startsWith("save note ") || lower.contains("remember ")) {
            val noteContent = query
                .replace(Regex("^(save note|note|remember)\\s*:?\\s*", RegexOption.IGNORE_CASE), "")
                .trim()
            if (noteContent.isNotEmpty()) {
                val existing = notesPrefs.getString("notes_list", "").orEmpty()
                val updated = if (existing.isBlank()) noteContent else "$existing\n• $noteContent"
                notesPrefs.edit().putString("notes_list", updated).apply()
                return DeviceActionResult(true, "Saved offline note: $noteContent", "Note Saved")
            }
        }
        if (lower.contains("read notes") || lower.contains("my notes") || lower.contains("show notes")) {
            val saved = notesPrefs.getString("notes_list", "").orEmpty()
            return if (saved.isBlank()) {
                DeviceActionResult(true, "You have no saved offline notes yet.", "Notes")
            } else {
                DeviceActionResult(true, "Here are your offline notes:\n• $saved", "Notes")
            }
        }

        // 6. Open installed app (e.g., "open youtube", "launch whatsapp")
        val openMatch = Regex("^(open|launch|start|kholo)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(lower)
        if (openMatch != null) {
            val targetApp = openMatch.groupValues[2].trim()
            return launchAppByName(targetApp)
        }

        return DeviceActionResult(handled = false)
    }

    private fun readBatteryPercentage(): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return -1
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return -1
        return (level * 100) / scale
    }

    private fun toggleFlashlight(enable: Boolean): DeviceActionResult {
        return runCatching {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return DeviceActionResult(true, "No flash hardware found on this device.", "Flashlight")

            cameraManager.setTorchMode(cameraId, enable)
            isTorchOn = enable
            val statusText = if (enable) "Flashlight turned on." else "Flashlight turned off."
            DeviceActionResult(true, statusText, if (enable) "Torch ON" else "Torch OFF")
        }.getOrElse {
            DeviceActionResult(true, "Could not toggle flashlight: ${it.localizedMessage}", "Torch Error")
        }
    }

    private fun setQuickAlarm(lower: String): DeviceActionResult {
        val numbers = Regex("(\\d{1,2})(?::(\\d{2}))?").find(lower)
        val hour = numbers?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
        val minute = numbers?.groupValues?.getOrNull(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0

        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Max Ai Alarm")
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            val formatted = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
            DeviceActionResult(true, "Opening alarm setup for $formatted.", "Alarm $formatted")
        }.getOrElse {
            DeviceActionResult(true, "Could not open alarm app.", "Alarm")
        }
    }

    private fun launchAppByName(appNameQuery: String): DeviceActionResult {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)

        val matched = apps.firstOrNull { resolveInfo ->
            val label = resolveInfo.loadLabel(pm).toString().lowercase(Locale.getDefault())
            label.contains(appNameQuery) || appNameQuery.contains(label)
        } ?: return DeviceActionResult(
            handled = true,
            reply = "I couldn't find an installed app named $appNameQuery.",
            actionTag = "App Not Found"
        )

        val launchIntent = pm.getLaunchIntentForPackage(matched.activityInfo.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return DeviceActionResult(true, "Unable to launch $appNameQuery.", "Launch Error")

        context.startActivity(launchIntent)
        val label = matched.loadLabel(pm).toString()
        return DeviceActionResult(true, "Opening $label.", "Opened $label")
    }
}
