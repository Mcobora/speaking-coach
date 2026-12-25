package com.speakingcoach.drill

data class RetryDrill(
    val parentSessionId: Long,
    val prompt: String,
    val focusCue: String
)
