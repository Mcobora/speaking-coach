package com.speakingcoach.analysis

data class SpeechMetrics(
    val wordCount: Int,
    val durationSeconds: Int,
    val wordsPerMinute: Int,
    val fillerCounts: Map<String, Int>,
    val totalFillers: Int,
    val clarityScore: Int,
    val pacingLabel: String,
    val feedbackTips: List<String>
)
