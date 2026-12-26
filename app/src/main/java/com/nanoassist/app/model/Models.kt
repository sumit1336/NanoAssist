package com.nanoassist.app.model

import java.util.UUID

enum class MessageRole {
    USER,
    ASSISTANT
}

enum class BackendOption(val label: String, val description: String) {
    CPU("CPU", "Works on every device, lower GPU memory usage"),
    GPU("GPU (OpenCL)", "Faster replies when device GPU supports OpenCL")
}

data class ModelSpec(
    val id: String,
    val displayName: String,
    val fileName: String,
    val downloadUrl: String,
    val expectedSizeBytes: Long,
    val minRamGb: Int,
    val summary: String
)

data class InstalledModel(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long
)

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(
        val modelId: String,
        val displayName: String,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : DownloadState {
        val progress: Float
            get() = if (totalBytes > 0) (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    }
    data class Importing(val label: String) : DownloadState
    data class Error(val message: String) : DownloadState
}

data class EngineStatus(
    val isLoading: Boolean = false,
    val isReady: Boolean = false,
    val loadedModelName: String? = null,
    val activeBackend: BackendOption = BackendOption.CPU,
    val fallbackNotice: String? = null,
    val error: String? = null
)

data class AppSearchResult(
    val label: String,
    val packageName: String
)

data class ContactSearchResult(
    val name: String,
    val phoneNumber: String
)

data class FileSearchResult(
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val contentUri: String,
    val category: String
)

data class DeviceStatusSnapshot(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val batteryTempCelsius: Float?,
    val freeStorageBytes: Long,
    val totalStorageBytes: Long,
    val availableRamBytes: Long,
    val totalRamBytes: Long,
    val isOnline: Boolean,
    val flashlightAvailable: Boolean,
    val flashlightOn: Boolean
)

enum class SystemSettingTarget(val label: String, val action: String) {
    WIFI("Wi-Fi", android.provider.Settings.ACTION_WIFI_SETTINGS),
    BLUETOOTH("Bluetooth", android.provider.Settings.ACTION_BLUETOOTH_SETTINGS),
    DISPLAY("Display & Brightness", android.provider.Settings.ACTION_DISPLAY_SETTINGS),
    SOUND("Sound", android.provider.Settings.ACTION_SOUND_SETTINGS),
    BATTERY("Battery", android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS),
    STORAGE("Storage", android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
    AIRPLANE("Airplane Mode", android.provider.Settings.ACTION_AIRPLANE_MODE_SETTINGS),
    APPS("Apps", android.provider.Settings.ACTION_APPLICATION_SETTINGS),
    GENERAL("Settings", android.provider.Settings.ACTION_SETTINGS)
}

sealed interface ActionCard {
    data class Flashlight(
        val available: Boolean,
        val isOn: Boolean,
        val sosActive: Boolean,
        val note: String? = null
    ) : ActionCard

    data class Apps(
        val query: String,
        val results: List<AppSearchResult>
    ) : ActionCard

    data class Contacts(
        val query: String,
        val results: List<ContactSearchResult>,
        val needsPermission: Boolean = false
    ) : ActionCard

    data class Files(
        val query: String,
        val results: List<FileSearchResult>,
        val needsPermission: Boolean = false
    ) : ActionCard

    data class WebSearch(
        val query: String,
        val isOnline: Boolean
    ) : ActionCard

    data class DeviceStatus(
        val snapshot: DeviceStatusSnapshot
    ) : ActionCard

    data class SettingShortcut(
        val target: SystemSettingTarget,
        val opened: Boolean
    ) : ActionCard

    data class TimerOrAlarm(
        val label: String,
        val opened: Boolean
    ) : ActionCard
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val isStreaming: Boolean = false,
    val badge: String? = null,
    val cards: List<ActionCard> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
)

data class AssistantUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isGenerating: Boolean = false,
    val flashlightAvailable: Boolean = false,
    val flashlightOn: Boolean = false,
    val sosActive: Boolean = false,
    val engineStatus: EngineStatus = EngineStatus(),
    val installedModels: List<InstalledModel> = emptyList(),
    val selectedModelPath: String? = null,
    val preferredBackend: BackendOption = BackendOption.CPU,
    val hybridInstantActions: Boolean = true,
    val downloadState: DownloadState = DownloadState.Idle,
    val freeStorageBytes: Long = 0L,
    val isOnline: Boolean = false,
    val voiceRepliesEnabled: Boolean = true,
    val isListening: Boolean = false,
    val listeningPartial: String = "",
    val isSpeaking: Boolean = false,
    val voiceOnDeviceOnly: Boolean = false,
    val voiceError: String? = null
)
