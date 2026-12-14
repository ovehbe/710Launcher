package com.meowgi.launcher710.util

import com.meowgi.launcher710.ai.AiCall
import com.meowgi.launcher710.ai.AiClient
import com.meowgi.launcher710.ai.AiConfig
import com.meowgi.launcher710.ai.AiConfigResult
import com.meowgi.launcher710.ai.AiEvent
import com.meowgi.launcher710.ai.AiSecrets
import com.meowgi.launcher710.ai.AiSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

internal const val TIDY_PROMPT = "You format notes for a 58 mm receipt printer. Organize and format the user's note " +
    "for a 58 mm receipt: 32 characters per line, plain text only (no markdown, no emoji). Keep every fact and do not " +
    "add anything. Use short lines, and simple '-' bullets where it helps. Return only the formatted note, nothing else."

/** Blocking, IO only. No partial answer or provider error ever goes to the printer. */
class PrintqTidy(
    private val config: () -> AiConfig?,
    private val timeoutMs: Long = 15_000
) {
    constructor(prefs: LauncherPrefs, secrets: AiSecrets) : this({
        resolve(prefs.aiBaseUrl, secrets.apiKey, prefs.aiModel)
    })

    internal var streamer: (AiConfig, String, AiCall, (AiEvent) -> Unit) -> Unit = AiClient::streamChat

    companion object {
        private const val MAX_CHARS = 4_000

        internal fun resolve(baseUrl: String, apiKey: String?, model: String): AiConfig? {
            // Unlike search, printing requires a key and has its own opt-in.
            if (apiKey.isNullOrBlank()) return null
            val result = AiSettings.resolve(
                enabled = true, baseUrl = baseUrl, apiKey = apiKey, hasStoredKey = true,
                model = model, systemPrompt = TIDY_PROMPT
            )
            return (result as? AiConfigResult.Ready)?.config
        }
    }

    fun format(original: String): String? {
        val call = AiCall()
        val result = CompletableFuture<String?>()
        val io = Dispatchers.IO.asExecutor()
        io.execute {
            try {
                val cfg = config() ?: return@execute
                if (result.isDone) return@execute
                val output = StringBuilder()
                streamer(cfg, original, call) { event ->
                    if (result.isDone) return@streamer
                    when (event) {
                        is AiEvent.Token -> if (event.text.length > MAX_CHARS - output.length) {
                            result.complete(null)
                            call.cancel()
                        } else output.append(event.text)
                        AiEvent.Done -> result.complete(output.toString().trim().ifEmpty { null })
                        is AiEvent.Failure -> result.complete(null)
                    }
                }
            } catch (_: Exception) {
                // An unreadable configuration or thrown request is the same as a failed stream.
            } finally {
                result.complete(null) // No Done: discard any partial tokens.
            }
        }
        // The calling IO thread is the watchdog. Don't wait for a blocked read or socket close.
        return try {
            result.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: Exception) {
            result.cancel(false)
            io.execute {
                try {
                    call.cancel()
                } catch (_: Exception) {
                    // A failed disconnect must not surface connection details.
                }
            }
            null
        }
    }
}
