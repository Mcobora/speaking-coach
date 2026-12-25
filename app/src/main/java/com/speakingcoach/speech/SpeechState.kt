package com.speakingcoach.speech

sealed interface SpeechState {
    data object Idle : SpeechState
    data object Listening : SpeechState
    data class PartialResult(val text: String) : SpeechState
    data class FinalResult(val text: String) : SpeechState
    data class Error(val code: Int, val message: String) : SpeechState
}
