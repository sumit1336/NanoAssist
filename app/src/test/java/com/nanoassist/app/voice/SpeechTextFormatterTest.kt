package com.nanoassist.app.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechTextFormatterTest {

    @Test
    fun stripsFormattingAndBulletsForSpeech() {
        val cleaned = SpeechTextFormatter.cleanForSpeech("**Hello** `world`\n• Battery 85%\n• Flashlight ON")
        assertEquals("Hello world. Battery 85%. Flashlight ON", cleaned)
    }

    @Test
    fun replacesCodeBlocksWithShortNotice() {
        val input = "Here you go:\n```kotlin\nval x = 1\n```\nAll set."
        val cleaned = SpeechTextFormatter.cleanForSpeech(input)
        assertEquals("Here you go: code omitted. All set.", cleaned)
    }

    @Test
    fun splitsCompletedSentencesFromStreamingTail() {
        val (ready, tail) = SpeechTextFormatter.splitReadySentences(
            "Flashlight is turned on. Battery level is eighty percent! Still typ"
        )
        assertEquals(
            listOf("Flashlight is turned on.", "Battery level is eighty percent!"),
            ready
        )
        assertEquals("Still typ", tail)
    }
}
