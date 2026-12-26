package com.nanoassist.app.llm

import com.google.ai.edge.litertlm.Tool
import com.google.ai.edge.litertlm.ToolParam
import com.google.ai.edge.litertlm.ToolSet
import com.nanoassist.app.hardware.DeviceSearchController
import com.nanoassist.app.hardware.DeviceStatusProvider
import com.nanoassist.app.hardware.FlashlightController
import com.nanoassist.app.model.ActionCard
import com.nanoassist.app.model.SystemSettingTarget

/**
 * Exposes on-device hardware & search tools directly to LiteRT-LM models
 * that support function/tool calling (e.g., Gemma 4 E2B / E4B).
 * Any UI cards produced during a turn are collected via [onCard].
 */
class DeviceToolSet(
    private val flashlightController: FlashlightController,
    private val searchController: DeviceSearchController,
    private val statusProvider: DeviceStatusProvider,
    private val onCard: (ActionCard) -> Unit
) : ToolSet {

    @Tool(description = "Turn the device camera flashlight (torch) on, off, toggle, or start/stop SOS blinking.")
    fun controlFlashlight(
        @ToolParam(description = "One of: on, off, toggle, sos_on, sos_off") action: String
    ): Map<String, Any> {
        val normalized = action.trim().lowercase()
        val result = when (normalized) {
            "on" -> flashlightController.setFlashlight(true)
            "off" -> flashlightController.setFlashlight(false)
            "sos_on", "sos" -> flashlightController.startSos()
            "sos_off" -> flashlightController.stopSos()
            else -> flashlightController.toggle()
        }
        val state = flashlightController.state.value
        onCard(
            ActionCard.Flashlight(
                available = state.available,
                isOn = state.isOn,
                sosActive = state.sosActive,
                note = result.exceptionOrNull()?.message
            )
        )
        return mapOf(
            "success" to result.isSuccess,
            "available" to state.available,
            "flashlightOn" to state.isOn,
            "sosActive" to state.sosActive,
            "error" to (result.exceptionOrNull()?.message ?: "")
        )
    }

    @Tool(description = "Search installed Android apps on this phone by name.")
    fun searchApps(
        @ToolParam(description = "App name query to search for, e.g., Calculator or Camera") query: String
    ): Map<String, Any> {
        val results = searchController.searchApps(query)
        onCard(ActionCard.Apps(query = query, results = results))
        return mapOf(
            "count" to results.size,
            "apps" to results.map { it.label }
        )
    }

    @Tool(description = "Search the user's contacts offline by name or phone number.")
    fun searchContacts(
        @ToolParam(description = "Contact name or phone number to search for") query: String
    ): Map<String, Any> {
        val hasPerm = searchController.hasContactsPermission()
        val results = if (hasPerm) searchController.searchContacts(query) else emptyList()
        onCard(ActionCard.Contacts(query = query, results = results, needsPermission = !hasPerm))
        return if (!hasPerm) {
            mapOf("needsPermission" to true, "message" to "Contacts permission is required.")
        } else {
            mapOf(
                "count" to results.size,
                "contacts" to results.map { "${it.name}: ${it.phoneNumber}" }
            )
        }
    }

    @Tool(description = "Search local files, photos, audio, and videos stored on the device.")
    fun searchFiles(
        @ToolParam(description = "Filename keyword to search for, e.g., resume or pdf") query: String
    ): Map<String, Any> {
        val hasPerm = searchController.hasMediaPermission()
        val results = searchController.searchFiles(query)
        onCard(ActionCard.Files(query = query, results = results, needsPermission = !hasPerm && results.isEmpty()))
        return mapOf(
            "count" to results.size,
            "files" to results.map { it.name }
        )
    }

    @Tool(description = "Get current offline device status including battery percentage, storage, RAM, and network connectivity.")
    fun getDeviceStatus(): Map<String, Any> {
        val flash = flashlightController.state.value
        val snap = statusProvider.snapshot(flash.available, flash.isOn)
        onCard(ActionCard.DeviceStatus(snap))
        return mapOf(
            "batteryPercent" to snap.batteryPercent,
            "isCharging" to snap.isCharging,
            "freeStorage" to ModelManager.formatBytes(snap.freeStorageBytes),
            "availableRam" to ModelManager.formatBytes(snap.availableRamBytes),
            "isOnline" to snap.isOnline,
            "flashlightOn" to snap.flashlightOn
        )
    }

    @Tool(description = "Open an Android system settings page such as wifi, bluetooth, display, sound, battery, or storage.")
    fun openSettings(
        @ToolParam(description = "One of: wifi, bluetooth, display, sound, battery, storage, airplane, apps, general") section: String
    ): Map<String, Any> {
        val target = when (section.trim().lowercase()) {
            "wifi", "wi-fi" -> SystemSettingTarget.WIFI
            "bluetooth" -> SystemSettingTarget.BLUETOOTH
            "display", "brightness" -> SystemSettingTarget.DISPLAY
            "sound", "volume" -> SystemSettingTarget.SOUND
            "battery" -> SystemSettingTarget.BATTERY
            "storage" -> SystemSettingTarget.STORAGE
            "airplane" -> SystemSettingTarget.AIRPLANE
            "apps" -> SystemSettingTarget.APPS
            else -> SystemSettingTarget.GENERAL
        }
        val opened = searchController.openSystemSetting(target)
        onCard(ActionCard.SettingShortcut(target = target, opened = opened))
        return mapOf("opened" to opened, "section" to target.label)
    }

    @Tool(description = "Launch a web search in the device browser for online queries.")
    fun searchWeb(
        @ToolParam(description = "Search query string") query: String
    ): Map<String, Any> {
        val online = statusProvider.isOnline()
        if (online) {
            searchController.openWebSearch(query)
        }
        onCard(ActionCard.WebSearch(query = query, isOnline = online))
        return mapOf("isOnline" to online, "query" to query)
    }
}
