package com.nanoassist.app.voice

object SpeechTextFormatter {

    fun cleanForSpeech(input: String): String {
        if (input.isBlank()) return ""
        var text = input
        while (text.contains("```")) {
            val start = text.indexOf("```")
            val end = text.indexOf("```", startIndex = start + 3)
            text = if (end > start) {
                text.substring(0, start) + " code omitted. " + text.substring(end + 3)
            } else {
                text.substring(0, start)
            }
        }
        val cleaned = buildString(text.length) {
            for (ch in text) {
                when (ch) {
                    '*', '_', '`', '~', '#' -> append(' ')
                    '•' -> append(". ")
                    else -> append(ch)
                }
            }
        }
        return cleaned
            .split('\n')
            .map { line -> line.trim().trimStart('-', ' ') }
            .filter { it.isNotEmpty() }
            .joinToString(". ")
            .replace(Regex("\\s+"), " ")
            .replace(":.", ":")
            .replace("..", ".")
            .replace(". .", ".")
            .trim()
    }

    fun splitReadySentences(pending: String): Pair<List<String>, String> {
        val ready = mutableListOf<String>()
        var cursor = 0
        var i = 0
        while (i < pending.length - 1) {
            val c = pending[i]
            val next = pending[i + 1]
            val isBreak = (c == '.' || c == '!' || c == '?' || c == '\n') && next.isWhitespace()
            if (isBreak) {
                val part = pending.substring(cursor, i + 1).trim()
                if (part.length >= 12) {
                    ready.add(part)
                    var nextStart = i + 1
                    while (nextStart < pending.length && pending[nextStart].isWhitespace()) {
                        nextStart++
                    }
                    cursor = nextStart
                }
            }
            i++
        }
        return ready to pending.substring(cursor)
    }
}
