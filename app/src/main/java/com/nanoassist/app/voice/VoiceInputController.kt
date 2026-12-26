package com.nanoassist.app.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class VoiceListenState(
    val listening: Boolean = false,
    val transcriptPreview: String = "",
    val onDeviceEngine: Boolean = false,
    val errorText: String? = null
)

class VoiceInputController(
    private val context: Context,
    private val onTranscriptReady: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(VoiceListenState())
    val state: StateFlow<VoiceListenState> = _state.asStateFlow()

    fun beginListening() {
        mainHandler.post {
            stopInternal()
            val pair = buildRecognizer()
            if (pair == null) {
                _state.value = VoiceListenState(
                    errorText = "No speech recognition service found on this device."
                )
                return@post
            }
            val (instance, isLocal) = pair
            recognizer = instance
            instance.setRecognitionListener(listener)
            _state.value = VoiceListenState(
                listening = true,
                onDeviceEngine = isLocal
            )

            val listenIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            try {
                instance.startListening(listenIntent)
            } catch (ex: Exception) {
                _state.value = VoiceListenState(
                    onDeviceEngine = isLocal,
                    errorText = ex.message ?: "Unable to start microphone."
                )
                stopInternal()
            }
        }
    }

    fun endListening() {
        mainHandler.post {
            try {
                recognizer?.stopListening()
            } catch (_: Exception) {
                stopInternal()
            }
        }
    }

    fun cancelListening() {
        mainHandler.post {
            stopInternal()
            _state.value = _state.value.copy(listening = false, transcriptPreview = "")
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(errorText = null)
    }

    fun destroy() {
        mainHandler.post { stopInternal() }
    }

    private fun buildRecognizer(): Pair<SpeechRecognizer, Boolean>? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context) to true
        } else if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context) to false
        } else {
            null
        }
    }

    private fun stopInternal() {
        val active = recognizer ?: return
        recognizer = null
        try {
            active.cancel()
        } catch (_: Exception) {
        }
        try {
            active.destroy()
        } catch (_: Exception) {
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _state.value = _state.value.copy(listening = true, errorText = null)
        }

        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _state.value = _state.value.copy(listening = false)
        }

        override fun onError(error: Int) {
            val isLocal = _state.value.onDeviceEngine
            stopInternal()
            val message = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    "Microphone permission is required for voice commands."
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "Offline voice pack missing. Download it in Android Settings -> Languages -> Speech."
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ->
                    "Selected language isn't installed offline. Download it in Speech settings."
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording issue. Check your microphone."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech engine is busy. Try again."
                else -> "Voice input stopped (code $error)."
            }
            _state.value = VoiceListenState(
                listening = false,
                onDeviceEngine = isLocal,
                errorText = message
            )
        }

        override fun onResults(results: Bundle?) {
            val isLocal = _state.value.onDeviceEngine
            val top = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            stopInternal()
            _state.value = VoiceListenState(listening = false, onDeviceEngine = isLocal)
            if (top.isNotEmpty()) {
                onTranscriptReady(top)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val preview = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (preview.isNotBlank()) {
                _state.value = _state.value.copy(transcriptPreview = preview)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
