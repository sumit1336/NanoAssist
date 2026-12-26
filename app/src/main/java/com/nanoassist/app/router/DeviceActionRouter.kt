package com.nanoassist.app.router

import com.nanoassist.app.model.SystemSettingTarget

/**
 * Pure-Kotlin deterministic intent parser for instant, zero-latency offline
 * device hardware control and local search. Works even before an LLM model is loaded.
 */
sealed interface DeviceIntent {
    data class Flashlight(val action: TorchAction) : DeviceIntent
    data class SearchApps(val query: String, val autoLaunchIfExact: Boolean = false) : DeviceIntent
    data class SearchContacts(val query: String) : DeviceIntent
    data class SearchFiles(val query: String) : DeviceIntent
    data class WebSearch(val query: String) : DeviceIntent
    data class OpenSetting(val target: SystemSettingTarget) : DeviceIntent
    data class SetTimer(val totalSeconds: Int, val label: String) : DeviceIntent
    data class SetAlarm(val hour24: Int, val minute: Int, val label: String) : DeviceIntent
    data object DeviceStatus : DeviceIntent
    data object Help : DeviceIntent
}

enum class TorchAction {
    ON,
    OFF,
    TOGGLE,
    SOS_ON,
    SOS_OFF
}

object DeviceActionRouter {

    private val whitespaceRegex = Regex("\\s+")

    private val timerRegex = Regex(
        """\b(?:set|start|create)?\s*(?:a\s+)?timer\s+(?:for\s+)?(\d+)\s*(h|hr|hrs|hour|hours|m|min|mins|minute|minutes|s|sec|secs|second|seconds)\b""",
        RegexOption.IGNORE_CASE
    )

    private val alarmRegex = Regex(
        """\b(?:set|create)?\s*(?:an\s+)?alarm\s+(?:for\s+|at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b""",
        RegexOption.IGNORE_CASE
    )

    private val webSearchPrefixes = listOf(
        "search the web for ",
        "search web for ",
        "web search for ",
        "search google for ",
        "google ",
        "look up ",
        "search online for ",
        "search web ",
        "web search "
    )

    private val contactPrefixes = listOf(
        "search contacts for ",
        "search contact for ",
        "find contact ",
        "find contacts ",
        "search contacts ",
        "search contact ",
        "phone number for ",
        "phone number of ",
        "number for ",
        "number of ",
        "call ",
        "dial ",
        "contact "
    )

    private val filePrefixes = listOf(
        "search my files for ",
        "search files for ",
        "find file named ",
        "find files named ",
        "find file ",
        "find files ",
        "find photo ",
        "find photos ",
        "find image ",
        "find images ",
        "find video ",
        "find videos ",
        "find song ",
        "find audio ",
        "search files ",
        "search file ",
        "locate file "
    )

    private val appSearchPrefixes = listOf(
        "search apps for ",
        "search app for ",
        "find app ",
        "search apps ",
        "search app ",
        "find application "
    )

    private val appLaunchPrefixes = listOf(
        "open app ",
        "launch app ",
        "open ",
        "launch ",
        "start "
    )

    fun parse(rawInput: String): DeviceIntent? {
        val cleaned = rawInput.trim()
            .trimEnd('.', '!', '?')
            .replace(whitespaceRegex, " ")
        if (cleaned.isEmpty()) return null
        val lower = cleaned.lowercase()

        // 1. Help
        if (lower in setOf("help", "commands", "what can you do", "list commands", "how to use")) {
            return DeviceIntent.Help
        }

        // 2. Flashlight & SOS
        parseFlashlight(lower)?.let { return it }

        // 3. Offline timer & alarm intents
        parseTimer(lower)?.let { return it }
        parseAlarm(lower)?.let { return it }

        // 4. Device status / hardware info
        if (isDeviceStatusQuery(lower)) {
            return DeviceIntent.DeviceStatus
        }

        // 5. Explicit web search
        for (prefix in webSearchPrefixes) {
            if (lower.startsWith(prefix)) {
                val query = cleaned.substring(prefix.length).trim()
                if (query.isNotEmpty()) return DeviceIntent.WebSearch(query)
            }
        }

        // 6. Contacts search
        if (lower in setOf("contacts", "search contacts", "show contacts", "my contacts")) {
            return DeviceIntent.SearchContacts("")
        }
        for (prefix in contactPrefixes) {
            if (lower.startsWith(prefix)) {
                val query = cleaned.substring(prefix.length).trim()
                if (query.isNotEmpty()) return DeviceIntent.SearchContacts(query)
            }
        }

        // 7. Files & media search
        if (lower in setOf("files", "my files", "recent files", "search files", "show files")) {
            return DeviceIntent.SearchFiles("")
        }
        for (prefix in filePrefixes) {
            if (lower.startsWith(prefix)) {
                val query = cleaned.substring(prefix.length).trim()
                if (query.isNotEmpty()) return DeviceIntent.SearchFiles(query)
            }
        }

        // 8. System settings shortcuts
        parseSettingTarget(lower)?.let { return DeviceIntent.OpenSetting(it) }

        // 9. Explicit app search
        if (lower in setOf("apps", "my apps", "search apps", "list apps", "show apps")) {
            return DeviceIntent.SearchApps("")
        }
        for (prefix in appSearchPrefixes) {
            if (lower.startsWith(prefix)) {
                val query = cleaned.substring(prefix.length).trim()
                if (query.isNotEmpty()) return DeviceIntent.SearchApps(query, autoLaunchIfExact = false)
            }
        }

        // 10. Direct app launch (only when short so conversational sentences go to the LLM)
        for (prefix in appLaunchPrefixes) {
            if (lower.startsWith(prefix)) {
                val target = cleaned.substring(prefix.length)
                    .trim()
                    .removePrefix("the ")
                    .removeSuffix(" app")
                    .trim()
                val wordCount = target.split(" ").count { it.isNotBlank() }
                if (target.isNotEmpty() && wordCount in 1..3 &&
                    !target.equals("a", ignoreCase = true) &&
                    !target.equals("up", ignoreCase = true)
                ) {
                    return DeviceIntent.SearchApps(target, autoLaunchIfExact = true)
                }
            }
        }

        // 11. Generic "search <query>" when short falls back to searching local files/apps via Settings? No:
        // keep "search for ..." going to WebSearch only when clearly requested so LLM can answer general questions.
        if (lower.startsWith("search for ")) {
            val query = cleaned.substring("search for ".length).trim()
            if (query.isNotEmpty()) return DeviceIntent.WebSearch(query)
        }

        return null
    }

    private val sosWordRegex = Regex("""\bsos\b""")

    private fun parseFlashlight(lower: String): DeviceIntent.Flashlight? {
        val mentionsSos = sosWordRegex.containsMatchIn(lower) ||
            lower.contains("strobe") ||
            lower.contains("blink flash") ||
            lower.contains("blink torch") ||
            lower.contains("blink light")

        if (mentionsSos) {
            val stopping = lower.contains("stop") || lower.contains("off") || lower.contains("cancel") || lower.contains("disable")
            return DeviceIntent.Flashlight(if (stopping) TorchAction.SOS_OFF else TorchAction.SOS_ON)
        }

        val mentionsTorch = lower.contains("flashlight") ||
            lower.contains("torch") ||
            lower.contains("flash light") ||
            lower == "flash" ||
            lower.startsWith("flash ") ||
            lower.endsWith(" flash") ||
            lower.contains(" flash ") ||
            lower == "turn on the light" ||
            lower == "turn off the light" ||
            lower == "turn on light" ||
            lower == "turn off light" ||
            lower == "light on" ||
            lower == "light off" ||
            lower == "switch on light" ||
            lower == "switch off light"

        if (!mentionsTorch) return null

        // Avoid matching unrelated sentences like "flash cards" or "adobe flash"
        if (lower.contains("flash card") || lower.contains("flashcard") || lower.contains("flash drive") || lower.contains("flash memory")) {
            return null
        }

        val turnOff = lower.contains(" off") || lower.startsWith("off ") ||
            lower.contains("disable") || lower.contains("stop") || lower.contains("close") ||
            lower.contains("shut")
        val turnOn = lower.contains(" on") || lower.startsWith("on ") ||
            lower.contains("enable") || lower.contains("start") || lower.contains("open") ||
            lower.contains("shine") || lower.contains("activate")
        val toggle = lower.contains("toggle") || lower.contains("switch")

        return when {
            turnOff && !turnOn -> DeviceIntent.Flashlight(TorchAction.OFF)
            turnOn && !turnOff -> DeviceIntent.Flashlight(TorchAction.ON)
            toggle || lower in setOf("flash", "flashlight", "torch", "flash light") ->
                DeviceIntent.Flashlight(TorchAction.TOGGLE)
            else -> null
        }
    }

    private fun parseTimer(lower: String): DeviceIntent.SetTimer? {
        val match = timerRegex.find(lower) ?: return null
        val amount = match.groupValues[1].toIntOrNull() ?: return null
        if (amount <= 0) return null
        val unit = match.groupValues[2].lowercase()
        val seconds = when {
            unit.startsWith("h") -> amount * 3600
            unit.startsWith("m") -> amount * 60
            else -> amount
        }
        if (seconds > 86_400) return null
        return DeviceIntent.SetTimer(totalSeconds = seconds, label = "NanoAssist Timer")
    }

    private fun parseAlarm(lower: String): DeviceIntent.SetAlarm? {
        val match = alarmRegex.find(lower) ?: return null
        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        val meridiem = match.groupValues[3].lowercase()
        if (minute !in 0..59) return null
        when (meridiem) {
            "am" -> if (hour == 12) hour = 0 else if (hour !in 1..11) return null
            "pm" -> if (hour in 1..11) hour += 12 else if (hour != 12) return null
            else -> if (hour !in 0..23) return null
        }
        return DeviceIntent.SetAlarm(hour24 = hour, minute = minute, label = "NanoAssist Alarm")
    }

    private fun isDeviceStatusQuery(lower: String): Boolean {
        val exactMatches = setOf(
            "status", "device status", "phone status", "hardware status",
            "battery", "battery level", "battery status", "check battery", "how much battery",
            "storage", "free storage", "how much storage", "check storage",
            "ram", "memory", "free ram", "check ram", "hardware info",
            "am i offline", "am i online", "connection status", "network status"
        )
        if (lower in exactMatches) return true
        return lower.startsWith("what is my battery") ||
            lower.startsWith("what's my battery") ||
            lower.startsWith("how much free storage") ||
            lower.startsWith("how much ram")
    }

    private fun parseSettingTarget(lower: String): SystemSettingTarget? {
        val isSettingCommand = lower.endsWith("settings") ||
            lower.endsWith("setting") ||
            lower.startsWith("open ") ||
            lower.startsWith("show ") ||
            lower in setOf("wifi", "wi-fi", "bluetooth", "airplane mode", "brightness", "display", "settings")
        if (!isSettingCommand) return null

        return when {
            lower.contains("wifi") || lower.contains("wi-fi") -> SystemSettingTarget.WIFI
            lower.contains("bluetooth") -> SystemSettingTarget.BLUETOOTH
            lower.contains("airplane") || lower.contains("flight mode") -> SystemSettingTarget.AIRPLANE
            lower.contains("display") || lower.contains("brightness") -> SystemSettingTarget.DISPLAY
            lower.contains("sound") || lower.contains("volume") -> SystemSettingTarget.SOUND
            lower.contains("battery") -> SystemSettingTarget.BATTERY
            lower.contains("storage") -> SystemSettingTarget.STORAGE
            lower.contains("app settings") || lower.contains("apps settings") -> SystemSettingTarget.APPS
            lower in setOf("settings", "open settings", "device settings", "phone settings") -> SystemSettingTarget.GENERAL
            else -> null
        }
    }
}
