package com.nanoassist.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nanoassist.app.NanoAssistApp
import com.nanoassist.app.llm.DeviceToolSet
import com.nanoassist.app.llm.LiteRtEngineManager
import com.nanoassist.app.llm.ModelManager
import com.nanoassist.app.model.ActionCard
import com.nanoassist.app.model.AssistantUiState
import com.nanoassist.app.model.BackendOption
import com.nanoassist.app.model.ChatMessage
import com.nanoassist.app.model.FileSearchResult
import com.nanoassist.app.model.InstalledModel
import com.nanoassist.app.model.MessageRole
import com.nanoassist.app.model.ModelSpec
import com.nanoassist.app.model.SystemSettingTarget
import com.nanoassist.app.router.DeviceActionRouter
import com.nanoassist.app.router.DeviceIntent
import com.nanoassist.app.router.TorchAction
import com.nanoassist.app.voice.VoiceInputController
import com.nanoassist.app.voice.VoiceOutputController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as NanoAssistApp
    private val flashlight = app.flashlightController
    private val search = app.searchController
    private val statusProvider = app.statusProvider
    val modelManager: ModelManager = app.modelManager

    private val prefs = application.getSharedPreferences("nanoassist_prefs", Application.MODE_PRIVATE)
    private var activeAssistantMessageId: String? = null

    private val voiceOutput = VoiceOutputController(application)
    private val voiceInput = VoiceInputController(application) { transcript ->
        sendMessage(transcript)
    }

    private val toolSet = DeviceToolSet(
        flashlightController = flashlight,
        searchController = search,
        statusProvider = statusProvider,
        onCard = { card -> attachCardToActiveMessage(card) }
    )

    private val engineManager = LiteRtEngineManager(application, toolSet)

    private val _uiState = MutableStateFlow(
        AssistantUiState(
            messages = listOf(welcomeMessage()),
            flashlightAvailable = flashlight.state.value.available,
            flashlightOn = flashlight.state.value.isOn,
            sosActive = flashlight.state.value.sosActive,
            preferredBackend = loadPreferredBackend(),
            hybridInstantActions = prefs.getBoolean(KEY_HYBRID_ROUTER, true),
            freeStorageBytes = statusProvider.freeInternalStorageBytes(),
            isOnline = statusProvider.isOnline(),
            voiceRepliesEnabled = prefs.getBoolean(KEY_VOICE_REPLIES, true)
        )
    )
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            flashlight.state.collect { torch ->
                _uiState.update {
                    it.copy(
                        flashlightAvailable = torch.available,
                        flashlightOn = torch.isOn,
                        sosActive = torch.sosActive
                    )
                }
            }
        }
        viewModelScope.launch {
            engineManager.status.collect { engineStatus ->
                _uiState.update { it.copy(engineStatus = engineStatus) }
            }
        }
        viewModelScope.launch {
            modelManager.installedModels.collect { models ->
                _uiState.update { it.copy(installedModels = models) }
            }
        }
        viewModelScope.launch {
            modelManager.downloadState.collect { dl ->
                _uiState.update {
                    it.copy(
                        downloadState = dl,
                        freeStorageBytes = statusProvider.freeInternalStorageBytes(),
                        isOnline = statusProvider.isOnline()
                    )
                }
            }
        }
        viewModelScope.launch {
            voiceInput.state.collect { voice ->
                _uiState.update {
                    it.copy(
                        isListening = voice.listening,
                        listeningPartial = voice.transcriptPreview,
                        voiceOnDeviceOnly = voice.onDeviceEngine,
                        voiceError = voice.errorText
                    )
                }
            }
        }
        viewModelScope.launch {
            voiceOutput.state.collect { speak ->
                _uiState.update { it.copy(isSpeaking = speak.speaking) }
            }
        }

        autoLoadSavedOrFirstModel()
    }

    private fun autoLoadSavedOrFirstModel() {
        val installed = modelManager.refreshInstalledModels()
        val savedPath = prefs.getString(KEY_SELECTED_MODEL_PATH, null)
        val candidate = installed.firstOrNull { it.absolutePath == savedPath } ?: installed.firstOrNull()
        if (candidate != null) {
            selectAndLoadModel(candidate)
        }
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        voiceOutput.stop()
        if (_uiState.value.isListening) {
            voiceInput.cancelListening()
        }
        if (_uiState.value.isGenerating) {
            stopGeneration()
        }

        appendMessage(ChatMessage(role = MessageRole.USER, text = text))
        _uiState.update {
            it.copy(
                isOnline = statusProvider.isOnline(),
                freeStorageBytes = statusProvider.freeInternalStorageBytes()
            )
        }

        // Hybrid fast path: instant offline execution for hardware & search commands
        val shouldTryRouter = _uiState.value.hybridInstantActions || !_uiState.value.engineStatus.isReady
        if (shouldTryRouter) {
            val intent = DeviceActionRouter.parse(text)
            if (intent != null) {
                executeIntent(intent)
                return
            }
        }

        // Otherwise route to the on-device LiteRT-LM model
        if (_uiState.value.engineStatus.isReady) {
            sendToLocalLlm(text)
        } else {
            val isLoading = _uiState.value.engineStatus.isLoading
            val reply = if (isLoading) {
                "Your offline AI model is still loading. Meanwhile, instant commands like \"flash on\", \"search apps\", \"search files\", or \"battery\" work right away."
            } else {
                "No offline LLM model is loaded yet — tap the status pill at the top to download **Qwen 3 0.6B (~585 MB)** or import a `.litertlm` file.\n\n" +
                    "Right now I can still run instant offline commands like:\n" +
                    "• \"turn on flashlight\" / \"SOS\"\n" +
                    "• \"open calculator\" / \"search apps\"\n" +
                    "• \"search contacts mom\"\n" +
                    "• \"search files pdf\"\n" +
                    "• \"battery\" / \"status\""
            }
            appendMessage(
                ChatMessage(
                    role = MessageRole.ASSISTANT,
                    text = reply,
                    badge = "Instant Mode"
                )
            )
        }
    }

    private fun executeIntent(intent: DeviceIntent) {
        when (intent) {
            is DeviceIntent.Flashlight -> handleFlashlight(intent.action)
            is DeviceIntent.SearchApps -> handleAppSearch(intent.query, intent.autoLaunchIfExact)
            is DeviceIntent.SearchContacts -> handleContactSearch(intent.query)
            is DeviceIntent.SearchFiles -> handleFileSearch(intent.query)
            is DeviceIntent.WebSearch -> handleWebSearch(intent.query)
            is DeviceIntent.OpenSetting -> handleOpenSetting(intent.target)
            is DeviceIntent.SetTimer -> handleTimer(intent.totalSeconds, intent.label)
            is DeviceIntent.SetAlarm -> handleAlarm(intent.hour24, intent.minute, intent.label)
            DeviceIntent.DeviceStatus -> handleDeviceStatus()
            DeviceIntent.Help -> appendMessage(
                ChatMessage(
                    role = MessageRole.ASSISTANT,
                    text = HELP_TEXT,
                    badge = "Offline"
                )
            )
        }
    }

    fun handleFlashlight(action: TorchAction) {
        val result = when (action) {
            TorchAction.ON -> flashlight.setFlashlight(true)
            TorchAction.OFF -> flashlight.setFlashlight(false)
            TorchAction.TOGGLE -> flashlight.toggle()
            TorchAction.SOS_ON -> flashlight.startSos()
            TorchAction.SOS_OFF -> flashlight.stopSos()
        }
        val state = flashlight.state.value
        val message = when {
            !state.available -> "This device doesn't report a camera flashlight."
            result.isFailure -> "Could not change flashlight: ${result.exceptionOrNull()?.message ?: "unknown error"}"
            action == TorchAction.SOS_ON -> "SOS strobe started on the flashlight. Tap Stop or say \"stop SOS\" to turn it off."
            action == TorchAction.SOS_OFF -> "SOS strobe stopped."
            state.isOn -> "Flashlight is ON."
            else -> "Flashlight is OFF."
        }
        appendMessage(
            ChatMessage(
                role = MessageRole.ASSISTANT,
                text = message,
                badge = "Hardware • Offline",
                cards = listOf(
                    ActionCard.Flashlight(
                        available = state.available,
                        isOn = state.isOn,
                        sosActive = state.sosActive,
                        note = result.exceptionOrNull()?.message
                    )
                )
            )
        )
    }

    fun toggleFlashlightQuick() {
        val result = flashlight.toggle()
        if (result.isFailure) {
            handleFlashlight(TorchAction.TOGGLE)
        }
    }

    fun toggleSosQuick() {
        if (flashlight.state.value.sosActive) {
            flashlight.stopSos()
        } else {
            val result = flashlight.startSos()
            if (result.isFailure) {
                handleFlashlight(TorchAction.SOS_ON)
            }
        }
    }

    private fun handleAppSearch(query: String, autoLaunchIfExact: Boolean) {
        val results = search.searchApps(query)
        val exactMatch = if (autoLaunchIfExact) {
            results.firstOrNull { it.label.equals(query, ignoreCase = true) }
                ?: results.singleOrNull()
        } else null

        val launchedApp = exactMatch?.takeIf { search.launchApp(it.packageName) }
        val text = when {
            launchedApp != null -> "Opening ${launchedApp.label}."
            results.isEmpty() -> "No installed apps matched \"$query\"."
            query.isEmpty() -> "Found ${results.size} apps on this device:"
            else -> "Found ${results.size} app(s) matching \"$query\":"
        }
        appendMessage(
            ChatMessage(
                role = MessageRole.ASSISTANT,
                text = text,
                badge = "Offline Search",
                cards = if (results.isNotEmpty()) listOf(ActionCard.Apps(query, results)) else emptyList()
            )
        )
    }

    private fun handleContactSearch(query: String) {
        val hasPerm = search.hasContactsPermission()
        if (!hasPerm) {
            appendMessage(
                ChatMessage(
                    role = MessageRole.ASSISTANT,
                    text = "Grant Contacts permission to search your contacts offline.",
                    badge = "Permission Needed",
                    cards = listOf(ActionCard.Contacts(query, emptyList(), needsPermission = true))
                )
            )
            return
        }
        val results = search.searchContacts(query)
        val text = when {
            results.isEmpty() && query.isEmpty() -> "No phone contacts found on this device."
            results.isEmpty() -> "No contacts matched \"$query\"."
            query.isEmpty() -> "Here are your first ${results.size} contacts:"
            else -> "Found ${results.size} contact(s) matching \"$query\":"
        }
        appendMessage(
            ChatMessage(
                role = MessageRole.ASSISTANT,
                text = text,
                badge = "Offline Search",
                cards = listOf(ActionCard.Contacts(query, results, needsPermission = false))
            )
        )
    }

    private fun handleFileSearch(query: String) {
        val hasPerm = search.hasMediaPermission()
        val results = search.searchFiles(query)
        val needsPerm = !hasPerm && results.isEmpty()
        val text = when {
            needsPerm -> "Grant Media/Files permission to search photos, audio, videos, and files stored on this phone."
            results.isEmpty() && query.isEmpty() -> "No recent files found in MediaStore."
            results.isEmpty() -> "No local files matched \"$query\"."
            query.isEmpty() -> "Recent files on this device:"
            else -> "Found ${results.size} local file(s) matching \"$query\":"
        }
        appendMessage(
            ChatMessage(
                role = MessageRole.ASSISTANT,
                text = text,
                badge = "Offline Search",
                cards = listOf(ActionCard.Files(query, results, needsPermission = needsPerm))
            )
        )
    }

    private fun handleWebSearch(query: String) {
        val online = statusProvider.isOnline()
        if (online) {
            search.openWebSearch(query)
        }
        val text = if (online) {
            "Opening web search for \"$query\"."
        } else {
            "You're currently offline, so I can't load live web results for \"$query\". You can launch the search once you're back online."
        }
        appendMessage(
            ChatMessage(
                role = MessageRole.ASSISTANT,
                text = text,
                badge = if (online) "Web" else "Offline",
                cards = listOf(ActionCard.WebSearch(query, online))
            )
        )
    }

    private fun handleOpenSetting(target: SystemSettingTarget) {
        val opened = search.openSystemSetting(target)
        val text = if (opened) {
            "Opening ${target.label} settings."
        } else {
            "Could not open ${target.label} settings on this device."
        }
        appendMessage(
            ChatMessage(
                role = MessageRole.ASSISTANT,
                text = text,
                badge = "System",
                cards = listOf(ActionCard.SettingShortcut(target, opened))
            )
        )
    }

    private fun handleTimer(seconds: Int, label: String) {
        val opened = search.startTimer(seconds, label)
        val human = when {
            seconds >= 3600 && seconds % 3600 == 0 -> "${seconds / 3600} hour(s)"
            seconds >= 60 && seconds % 60 == 0 -> "${seconds / 60} minute(s)"
            else -> "$seconds second(s)"
        }
        val text = if (opened) {
            "Started a $human timer in your Clock app."
        } else {
            "No Clock app accepted the timer intent on this device."
        }
        appendMessage(
            ChatMessage(
                role = MessageRole.ASSISTANT,
                text = text,
                badge = "Clock • Offline",
                cards = listOf(ActionCard.TimerOrAlarm("Timer • $human", opened))
            )
        )
    }

    private fun handleAlarm(hour24: Int, minute: Int, label: String) {
        val opened = search.setAlarm(hour24, minute, label)
        val formatted = String.format("%02d:%02d", hour24, minute)
        val text = if (opened) {
            "Setting an alarm for $formatted in your Clock app."
        } else {
            "No Clock app accepted the alarm intent on this device."
        }
        appendMessage(
            ChatMessage(
                role = MessageRole.ASSISTANT,
                text = text,
                badge = "Clock • Offline",
                cards = listOf(ActionCard.TimerOrAlarm("Alarm • $formatted", opened))
            )
        )
    }

    private fun handleDeviceStatus() {
        val torch = flashlight.state.value
        val snapshot = statusProvider.snapshot(torch.available, torch.isOn)
        val net = if (snapshot.isOnline) "Online" else "Offline"
        val charging = if (snapshot.isCharging) " (charging)" else ""
        val text = "Battery ${snapshot.batteryPercent}%$charging • " +
            "${ModelManager.formatBytes(snapshot.freeStorageBytes)} storage free • $net"
        appendMessage(
            ChatMessage(
                role = MessageRole.ASSISTANT,
                text = text,
                badge = "Hardware • Offline",
                cards = listOf(ActionCard.DeviceStatus(snapshot))
            )
        )
    }

    private fun sendToLocalLlm(prompt: String) {
        val assistantMsg = ChatMessage(
            role = MessageRole.ASSISTANT,
            text = "",
            isStreaming = true,
            badge = "On-Device • ${_uiState.value.engineStatus.activeBackend.label}"
        )
        activeAssistantMessageId = assistantMsg.id
        appendMessage(assistantMsg)
        _uiState.update { it.copy(isGenerating = true) }

        if (_uiState.value.voiceRepliesEnabled) {
            voiceOutput.beginStream()
        }
        engineManager.generateReply(
            prompt = prompt,
            onChunk = { chunk ->
                updateMessage(assistantMsg.id) { msg ->
                    msg.copy(text = msg.text + chunk)
                }
                if (_uiState.value.voiceRepliesEnabled) {
                    voiceOutput.pushStreamChunk(chunk)
                }
            },
            onComplete = {
                updateMessage(assistantMsg.id) { msg ->
                    msg.copy(
                        isStreaming = false,
                        text = msg.text.ifBlank { if (msg.cards.isNotEmpty()) "Done." else "(Empty response)" }
                    )
                }
                if (_uiState.value.voiceRepliesEnabled) {
                    voiceOutput.finishStream()
                }
                activeAssistantMessageId = null
                _uiState.update { it.copy(isGenerating = false) }
            },
            onError = { error ->
                updateMessage(assistantMsg.id) { msg ->
                    msg.copy(
                        isStreaming = false,
                        text = msg.text.ifBlank { "Error: $error" }
                    )
                }
                voiceOutput.stop()
                activeAssistantMessageId = null
                _uiState.update { it.copy(isGenerating = false) }
            }
        )
    }

    fun stopGeneration() {
        engineManager.stopGeneration()
        voiceOutput.stop()
        activeAssistantMessageId?.let { id ->
            updateMessage(id) { it.copy(isStreaming = false) }
        }
        activeAssistantMessageId = null
        _uiState.update { it.copy(isGenerating = false) }
    }

    private fun attachCardToActiveMessage(card: ActionCard) {
        val id = activeAssistantMessageId ?: return
        updateMessage(id) { msg ->
            msg.copy(cards = msg.cards + card)
        }
    }

    fun launchApp(packageName: String) {
        search.launchApp(packageName)
    }

    fun dialContact(phoneNumber: String) {
        search.dialNumber(phoneNumber)
    }

    fun smsContact(phoneNumber: String) {
        search.smsNumber(phoneNumber)
    }

    fun openFile(file: FileSearchResult) {
        search.openFile(file)
    }

    fun openWebSearch(query: String) {
        search.openWebSearch(query)
    }

    fun openSetting(target: SystemSettingTarget) {
        search.openSystemSetting(target)
    }

    fun retryLastContactSearch() {
        val lastQuery = _uiState.value.messages
            .lastOrNull { it.cards.any { c -> c is ActionCard.Contacts } }
            ?.cards?.filterIsInstance<ActionCard.Contacts>()?.firstOrNull()?.query.orEmpty()
        handleContactSearch(lastQuery)
    }

    fun retryLastFileSearch() {
        val lastQuery = _uiState.value.messages
            .lastOrNull { it.cards.any { c -> c is ActionCard.Files } }
            ?.cards?.filterIsInstance<ActionCard.Files>()?.firstOrNull()?.query.orEmpty()
        handleFileSearch(lastQuery)
    }

    fun selectAndLoadModel(model: InstalledModel) {
        prefs.edit().putString(KEY_SELECTED_MODEL_PATH, model.absolutePath).apply()
        _uiState.update { it.copy(selectedModelPath = model.absolutePath) }
        engineManager.loadModel(model.absolutePath, _uiState.value.preferredBackend)
    }

    fun downloadModel(spec: ModelSpec) {
        modelManager.downloadModel(spec) { installed ->
            selectAndLoadModel(installed)
        }
    }

    fun cancelDownload() {
        modelManager.cancelDownload()
    }

    fun importModel(uri: Uri) {
        modelManager.importFromUri(uri) { installed ->
            selectAndLoadModel(installed)
        }
    }

    fun deleteModel(model: InstalledModel) {
        val wasSelected = _uiState.value.selectedModelPath == model.absolutePath
        if (wasSelected) {
            engineManager.unloadModel()
            prefs.edit().remove(KEY_SELECTED_MODEL_PATH).apply()
            _uiState.update { it.copy(selectedModelPath = null) }
        }
        modelManager.deleteModel(model)
        _uiState.update { it.copy(freeStorageBytes = statusProvider.freeInternalStorageBytes()) }
    }

    fun setBackend(option: BackendOption) {
        prefs.edit().putString(KEY_BACKEND, option.name).apply()
        _uiState.update { it.copy(preferredBackend = option) }
        val currentPath = _uiState.value.selectedModelPath ?: return
        engineManager.loadModel(currentPath, option)
    }

    fun setHybridInstantActions(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HYBRID_ROUTER, enabled).apply()
        _uiState.update { it.copy(hybridInstantActions = enabled) }
    }

    fun clearChat() {
        stopGeneration()
        voiceInput.cancelListening()
        voiceOutput.stop()
        engineManager.resetConversation()
        _uiState.update { it.copy(messages = listOf(welcomeMessage())) }
    }

    fun startVoiceInput() {
        voiceOutput.stop()
        if (_uiState.value.isGenerating) {
            stopGeneration()
        }
        voiceInput.beginListening()
    }

    fun stopVoiceInput() {
        voiceInput.endListening()
    }

    fun cancelVoiceInput() {
        voiceInput.cancelListening()
    }

    fun toggleVoiceReplies() {
        val next = !_uiState.value.voiceRepliesEnabled
        prefs.edit().putBoolean(KEY_VOICE_REPLIES, next).apply()
        _uiState.update { it.copy(voiceRepliesEnabled = next) }
        if (!next) {
            voiceOutput.stop()
        }
    }

    fun dismissVoiceError() {
        voiceInput.clearError()
    }

    fun requiredMediaPermissions(): Array<String> = search.requiredMediaPermissions()

    private fun appendMessage(message: ChatMessage) {
        _uiState.update { it.copy(messages = it.messages + message) }
        if (message.role == MessageRole.ASSISTANT &&
            !message.isStreaming &&
            _uiState.value.voiceRepliesEnabled
        ) {
            voiceOutput.speakNow(message.text)
        }
    }

    private fun updateMessage(id: String, transform: (ChatMessage) -> ChatMessage) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    if (msg.id == id) transform(msg) else msg
                }
            )
        }
    }

    private fun loadPreferredBackend(): BackendOption {
        val raw = prefs.getString(KEY_BACKEND, BackendOption.CPU.name)
        return BackendOption.entries.firstOrNull { it.name == raw } ?: BackendOption.CPU
    }

    override fun onCleared() {
        voiceInput.destroy()
        voiceOutput.shutdown()
        engineManager.shutdown()
        super.onCleared()
    }

    companion object {
        private const val KEY_SELECTED_MODEL_PATH = "selected_model_path"
        private const val KEY_BACKEND = "preferred_backend"
        private const val KEY_HYBRID_ROUTER = "hybrid_router"
        private const val KEY_VOICE_REPLIES = "voice_replies_enabled"

        private fun welcomeMessage() = ChatMessage(
            role = MessageRole.ASSISTANT,
            badge = "100% On-Device",
            text = "Hi! I'm NanoAssist — your offline Android assistant.\n\n" +
                "I can control hardware and search your phone right now with zero internet:\n" +
                "• Flashlight: \"flash on\", \"flash off\", \"SOS\"\n" +
                "• Search: \"open calculator\", \"search contacts mom\", \"search files pdf\"\n" +
                "• System: \"battery\", \"wifi settings\", \"set timer 5 minutes\"\n\n" +
                "Tap the status pill above to load Qwen 3 0.6B or Gemma 4 E2B for full offline AI chat."
        )

        private const val HELP_TEXT =
            "Offline commands you can try:\n" +
                "• \"turn on flashlight\" / \"turn off flash\" / \"toggle torch\"\n" +
                "• \"SOS\" / \"stop SOS\"\n" +
                "• \"open camera\" / \"find app notes\" / \"apps\"\n" +
                "• \"search contacts mom\" / \"call dad\"\n" +
                "• \"search files pdf\" / \"recent files\"\n" +
                "• \"battery\" / \"storage\" / \"status\"\n" +
                "• \"wifi settings\" / \"bluetooth settings\" / \"display settings\"\n" +
                "• \"set timer 5 minutes\" / \"set alarm 7:30 am\"\n" +
                "• \"search web kotlin\" (opens browser when online)"
    }
}
