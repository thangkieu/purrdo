package com.thangkieu.tick.ai

import java.time.LocalDate

enum class AiStatus { Checking, Ready, Downloadable, Downloading, Unavailable }

/** A small language model on the device itself, where there is one. Everything else falls back to [RambleParser]. */
expect object RambleAi {
    suspend fun status(): AiStatus

    /** Downloads the model. Returns true once it's ready to use. */
    suspend fun download(onBytes: (Long) -> Unit): Boolean

    /** Asks the model for tasks. Returns null if it isn't available or anything goes wrong. */
    suspend fun extract(ramble: String, today: LocalDate, listNames: List<String>): List<Suggestion>?
}
