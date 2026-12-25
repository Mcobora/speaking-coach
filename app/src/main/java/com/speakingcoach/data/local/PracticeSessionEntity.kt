package com.speakingcoach.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "practice_sessions")
data class PracticeSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long = System.currentTimeMillis(),
    val prompt: String,
    val transcript: String,
    val durationSeconds: Int,
    val wordCount: Int,
    val wordsPerMinute: Int,
    val totalFillers: Int,
    val clarityScore: Int,
    val pacingLabel: String,
    val isRetry: Boolean = false,
    val retryOfSessionId: Long? = null
)
