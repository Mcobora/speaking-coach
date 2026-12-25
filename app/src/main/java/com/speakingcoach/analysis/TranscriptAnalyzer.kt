package com.speakingcoach.analysis

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object TranscriptAnalyzer {

    private val FILLER_PHRASES = listOf(
        "you know", "i mean", "sort of", "kind of",
        "um", "uh", "er", "ah", "like", "basically", "literally", "actually", "so"
    )

    fun analyze(transcript: String, durationMs: Long): SpeechMetrics {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) {
            return SpeechMetrics(
                wordCount = 0,
                durationSeconds = 0,
                wordsPerMinute = 0,
                fillerCounts = emptyMap(),
                totalFillers = 0,
                clarityScore = 0,
                pacingLabel = "No Speech",
                feedbackTips = listOf("Try speaking clearly into the mic for at least 10 seconds.")
            )
        }

        val words = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        val wordCount = words.size
        val durationSeconds = max(1, (durationMs / 1000.0).roundToInt())
        val wpm = ((wordCount.toDouble() / durationSeconds) * 60.0).roundToInt()

        val lower = cleaned.lowercase()
        val fillerCounts = mutableMapOf<String, Int>()
        for (phrase in FILLER_PHRASES) {
            val regex = Regex("\\b${Regex.escape(phrase)}\\b")
            val count = regex.findAll(lower).count()
            if (count > 0) {
                fillerCounts[phrase] = count
            }
        }
        val totalFillers = fillerCounts.values.sum()

        val pacingLabel = when {
            wpm < 110 -> "Slow"
            wpm <= 160 -> "Conversational"
            else -> "Fast"
        }

        var score = 100
        score -= totalFillers * 4
        if (wpm < 110) score -= ((110 - wpm) / 5)
        if (wpm > 160) score -= ((wpm - 160) / 5)
        val clarityScore = min(100, max(0, score))

        val tips = mutableListOf<String>()
        if (totalFillers > 0) {
            val topFiller = fillerCounts.maxByOrNull { it.value }?.key
            tips.add("Pause silently instead of saying \"$topFiller\". Silence sounds confident.")
        }
        when (pacingLabel) {
            "Slow" -> tips.add("Pick up the pace slightly—aim for 120–150 WPM for natural energy.")
            "Fast" -> tips.add("Slow down a bit and pause at the end of sentences so listeners can absorb your points.")
            else -> tips.add("Great conversational pace! Keep breathing steadily between thoughts.")
        }
        if (wordCount < 25) {
            tips.add("Try expanding your answer with one quick example to build fluency.")
        }

        return SpeechMetrics(
            wordCount = wordCount,
            durationSeconds = durationSeconds,
            wordsPerMinute = wpm,
            fillerCounts = fillerCounts,
            totalFillers = totalFillers,
            clarityScore = clarityScore,
            pacingLabel = pacingLabel,
            feedbackTips = tips.take(3)
        )
    }
}
