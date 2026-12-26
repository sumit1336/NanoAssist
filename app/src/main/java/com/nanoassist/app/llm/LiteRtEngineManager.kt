package com.nanoassist.app.llm

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.tool
import com.nanoassist.app.model.BackendOption
import com.nanoassist.app.model.EngineStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.Executors

/**
 * Owns the LiteRT-LM [Engine] and [Conversation] on a single dedicated background thread.
 * Follows the official Android lifecycle mandates:
 * - initialize() runs off the main thread with cacheDir set
 * - Engine is stored only after initialize() succeeds
 * - cancelProcess() completes before close()
 * - Conversation is closed before Engine, each exactly once
 * - Falls back automatically from GPU (OpenCL) to CPU if GPU initialization fails
 */
class LiteRtEngineManager(
    private val context: Context,
    private val toolSet: DeviceToolSet
) {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "litert-lm-owner").apply { isDaemon = true }
    }
    private val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var activeBackend: BackendOption = BackendOption.CPU
    @Volatile
    private var isStreaming: Boolean = false

    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    fun loadModel(modelPath: String, requestedBackend: BackendOption) {
        scope.launch {
            mutex.withLock {
                val modelFile = File(modelPath)
                if (!modelFile.exists() || modelFile.length() == 0L) {
                    _status.value = EngineStatus(error = "Model file not found at $modelPath")
                    return@launch
                }

                // Skip reload if the exact same model and backend are already ready
                if (engine?.engineConfig?.modelPath == modelPath &&
                    activeBackend == requestedBackend &&
                    _status.value.isReady
                ) {
                    return@launch
                }

                releaseLocked()
                _status.value = EngineStatus(
                    isLoading = true,
                    loadedModelName = modelFile.name,
                    activeBackend = requestedBackend
                )

                var fallbackNotice: String? = null
                val initialized = tryInitEngine(modelPath, requestedBackend) ?: run {
                    if (requestedBackend == BackendOption.GPU) {
                        fallbackNotice = "GPU (OpenCL) isn't available on this device — using CPU instead."
                        tryInitEngine(modelPath, BackendOption.CPU)
                    } else null
                }

                if (initialized == null) {
                    _status.value = EngineStatus(
                        error = "Could not load ${modelFile.name}. Make sure it is a valid .litertlm file and enough RAM is free."
                    )
                    return@launch
                }

                val (createdEngine, usedBackend) = initialized
                engine = createdEngine
                activeBackend = usedBackend
                conversation = createNewConversation(createdEngine)

                _status.value = EngineStatus(
                    isLoading = false,
                    isReady = true,
                    loadedModelName = modelFile.name,
                    activeBackend = usedBackend,
                    fallbackNotice = fallbackNotice
                )
            }
        }
    }

    private fun tryInitEngine(modelPath: String, backendOption: BackendOption): Pair<Engine, BackendOption>? {
        val backend = when (backendOption) {
            BackendOption.CPU -> Backend.CPU()
            BackendOption.GPU -> Backend.GPU()
        }
        return try {
            val config = EngineConfig(
                modelPath = modelPath,
                backend = backend,
                cacheDir = context.cacheDir.path
            )
            val candidate = Engine(config)
            candidate.initialize()
            candidate to backendOption
        } catch (_: Throwable) {
            // Do NOT call close() on an Engine whose initialize() threw.
            null
        }
    }

    private fun createNewConversation(loadedEngine: Engine): Conversation {
        val config = ConversationConfig(
            systemInstruction = Contents.of(SYSTEM_INSTRUCTION),
            tools = listOf(tool(toolSet)),
            samplerConfig = SamplerConfig(topK = 16, topP = 0.9, temperature = 0.5)
        )
        return try {
            loadedEngine.createConversation(config)
        } catch (_: Throwable) {
            // Fallback for models without tool-calling templates
            loadedEngine.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(SYSTEM_INSTRUCTION),
                    samplerConfig = SamplerConfig(topK = 16, topP = 0.9, temperature = 0.5)
                )
            )
        }
    }

    fun generateReply(
        prompt: String,
        onChunk: (String) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        scope.launch {
            val activeConversation = conversation
            if (!_status.value.isReady || activeConversation == null) {
                onError("No offline AI model is loaded yet.")
                return@launch
            }
            if (isStreaming) return@launch

            isStreaming = true
            try {
                activeConversation.sendMessageStream(prompt).collect { chunk ->
                    val text = chunk.toString()
                    if (text.isNotEmpty()) {
                        onChunk(text)
                    }
                }
                onComplete()
            } catch (_: CancellationException) {
                onComplete()
            } catch (e: Exception) {
                onError(e.message ?: "Generation stopped unexpectedly.")
            } finally {
                isStreaming = false
            }
        }
    }

    fun stopGeneration() {
        scope.launch {
            if (isStreaming) {
                try {
                    conversation?.cancelProcess()
                } catch (_: Throwable) {
                    // Safe to ignore if already completed
                }
            }
        }
    }

    fun resetConversation() {
        scope.launch {
            mutex.withLock {
                val loaded = engine ?: return@launch
                while (isStreaming) {
                    try {
                        conversation?.cancelProcess()
                    } catch (_: Throwable) {
                        break
                    }
                    delay(80)
                }
                try {
                    conversation?.close()
                } catch (_: Throwable) {
                    // Ignore
                }
                conversation = null
                conversation = createNewConversation(loaded)
            }
        }
    }

    fun unloadModel() {
        scope.launch {
            mutex.withLock {
                releaseLocked()
                _status.value = EngineStatus()
            }
        }
    }

    private suspend fun releaseLocked() {
        _status.update { it.copy(isReady = false, isLoading = false) }
        while (isStreaming) {
            try {
                conversation?.cancelProcess()
            } catch (_: Throwable) {
                break
            }
            delay(80)
        }
        try {
            conversation?.close()
        } catch (_: Throwable) {
            // Safe guard against double close
        }
        conversation = null
        try {
            engine?.close()
        } catch (_: Throwable) {
            // Safe guard against double close
        }
        engine = null
    }

    fun shutdown() {
        scope.launch {
            mutex.withLock {
                releaseLocked()
            }
            executor.shutdown()
        }.invokeOnCompletion {
            scope.cancel()
        }
    }

    companion object {
        private const val SYSTEM_INSTRUCTION =
            "You are NanoAssist, a fast, concise, privacy-first offline AI assistant running directly on an Android phone. " +
                "Keep replies clear and short. When the user asks to control the flashlight, check battery/storage/RAM, " +
                "open settings, or search apps, contacts, files, or the web, use the provided device tools if available."
    }
}
