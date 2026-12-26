package com.thangkieu.tick.ai

import java.time.LocalDate

/** No model on a computer: [RambleParser] does the work. */
actual object RambleAi {
    actual suspend fun status(): AiStatus = AiStatus.Unavailable

    actual suspend fun download(onBytes: (Long) -> Unit): Boolean = false

    actual suspend fun extract(ramble: String, today: LocalDate, listNames: List<String>): List<Suggestion>? = null
}
