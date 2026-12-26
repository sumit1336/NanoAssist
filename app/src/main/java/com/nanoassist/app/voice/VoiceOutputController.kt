package com.nanoassist.app.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

data class VoiceSpeakState(
    val ready: Boolean = false,
    val speaking: Boolean = false
)

class VoiceOutputController(context: Context) {

    private var tts: TextToSpeech? = null
    private var streamBuffer: String = ""
    private val activeUtterances = AtomicInteger(0)

    private val _state = MutableStateFlow(VoiceSpeakState())
    val state: StateFlow<VoiceSpeakState> = _state.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts
                if (engine != null) {
                    val localeResult = engine.setLanguage(Locale.getDefault())
                    if (localeResult == TextToSpeech.LANG_MISSING_DATA ||
                        localeResult == TextToSpeech.LANG_NOT_SUPPORTED
                    ) {
                        engine.setLanguage(Locale.US)
                    }
                    engine.setSpeechRate(1.0f)
                    engine.setOnUtteranceProgressListener(progressListener)
                    _state.value = _state.value.copy(ready = true)
                }
            }
        }
    }

    fun speakNow(text: String) {
        val cleaned = SpeechTextFormatter.cleanForSpeech(text)
        if (cleaned.isEmpty() || !_state.value.ready) return
        streamBuffer = ""
        activeUtterances.set(0)
        enqueue(cleaned, TextToSpeech.QUEUE_FLUSH)
    }

    fun beginStream() {
        streamBuffer = ""
        activeUtterances.set(0)
        tts?.stop()
        _state.value = _state.value.copy(speaking = false)
    }

    fun pushStreamChunk(chunk: String) {
        if (!_state.value.ready) return
        streamBuffer += chunk
        val (readySentences, leftover) = SpeechTextFormatter.splitReadySentences(streamBuffer)
        streamBuffer = leftover
        readySentences.forEach { sentence ->
            val cleaned = SpeechTextFormatter.cleanForSpeech(sentence)
            if (cleaned.isNotEmpty()) {
                enqueue(cleaned, TextToSpeech.QUEUE_ADD)
            }
        }
    }

    fun finishStream() {
        if (!_state.value.ready) return
        val tail = SpeechTextFormatter.cleanForSpeech(streamBuffer)
        streamBuffer = ""
        if (tail.isNotEmpty()) {
            enqueue(tail, TextToSpeech.QUEUE_ADD)
        }
    }

    fun stop() {
        streamBuffer = ""
        activeUtterances.set(0)
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _state.value = _state.value.copy(speaking = false)
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }

    private fun enqueue(text: String, queueMode: Int) {
        val engine = tts ?: return
        val id = UUID.randomUUID().toString()
        engine.speak(text, queueMode, null, id)
    }

    private fun markDone() {
        val remaining = activeUtterances.updateAndGet { (it - 1).coerceAtLeast(0) }
        if (remaining == 0) {
            _state.value = _state.value.copy(speaking = false)
        }
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            activeUtterances.incrementAndGet()
            _state.value = _state.value.copy(speaking = true)
        }

        override fun onDone(utteranceId: String?) {
            markDone()
        }

        @Deprecated("Deprecated in Android API")
        override fun onError(utteranceId: String?) {
            markDone()
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            markDone()
        }
    }
}
