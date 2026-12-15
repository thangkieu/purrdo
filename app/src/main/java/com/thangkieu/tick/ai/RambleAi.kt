package com.thangkieu.tick.ai

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AiStatus { Checking, Ready, Downloadable, Downloading, Unavailable }

/**
 * Gemini Nano through ML Kit's Prompt API. It runs on the phone itself, only on phones that support it,
 * and only while the app is open. Everything else falls back to [RambleParser].
 */
object RambleAi {
    private val model: GenerativeModel by lazy { Generation.getClient() }

    suspend fun status(): AiStatus = try {
        when (model.checkStatus()) {
            FeatureStatus.AVAILABLE -> AiStatus.Ready
            FeatureStatus.DOWNLOADABLE -> AiStatus.Downloadable
            FeatureStatus.DOWNLOADING -> AiStatus.Downloading
            else -> AiStatus.Unavailable
        }
    } catch (e: Throwable) {
        AiStatus.Unavailable
    }

    /** Downloads Gemini Nano. Returns true once it's ready to use. */
    suspend fun download(onBytes: (Long) -> Unit): Boolean {
        var ok = false
        try {
            model.download().collect { s ->
                when (s) {
                    is DownloadStatus.DownloadProgress -> onBytes(s.totalBytesDownloaded)
                    DownloadStatus.DownloadCompleted -> ok = true
                    else -> Unit
                }
            }
        } catch (e: Throwable) {
            return false
        }
        return ok || status() == AiStatus.Ready
    }

    fun prompt(ramble: String, today: LocalDate, listNames: List<String>): String {
        val day = today.format(DateTimeFormatter.ofPattern("EEEE yyyy-MM-dd", Locale.ENGLISH))
        val lists = if (listNames.isEmpty()) "none" else listNames.joinToString(", ")
        return """
            You turn a spoken ramble into a short to-do list.
            Today is $day.
            The user's lists are: $lists.
            Write one task per line in exactly this format, and nothing else:
            title | date | time | list
            Rules:
            - title: short, starts with a verb, keeps the user's own words, no filler words.
            - date: YYYY-MM-DD if the ramble says when, otherwise none.
            - time: HH:MM in 24-hour time if the ramble says a time, otherwise none.
            - list: one of the user's lists if it clearly fits, otherwise none.
            - Only include things the user needs to do.
            - Every separate thing is its own line, even when the ramble has no commas or "and".
              A new time or a new activity starts a new task.
            Example ramble: meet friend at 7pm bible party at 5pm tomorrow buy milk
            Example answer:
            Meet friend | none | 19:00 | none
            Bible party | none | 17:00 | none
            Buy milk | ${today.plusDays(1)} | none | none
            Ramble:
            ""${'"'}${ramble.trim()}""${'"'}
        """.trimIndent()
    }

    /** Asks Gemini Nano for tasks. Returns null if it isn't available or anything goes wrong. */
    suspend fun extract(ramble: String, today: LocalDate, listNames: List<String>): List<Suggestion>? = try {
        val response = model.generateContent(
            generateContentRequest(TextPart(prompt(ramble, today, listNames))) {
                temperature = 0.2f
                topK = 16
            },
        )
        val text = response.candidates.firstOrNull()?.text.orEmpty()
        RambleParser.parseModelLines(text, listNames).ifEmpty { null }
    } catch (e: Throwable) {
        null
    }
}
