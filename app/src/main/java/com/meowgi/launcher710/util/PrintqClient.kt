package com.meowgi.launcher710.util

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

class PrintqConfig(serverUrl: String, token: String?, printer: String = "") {
    val serverUrl = serverUrl.trim().trimEnd('/')
    val token = token.orEmpty().trim()
    val printer = printer.trim()

    companion object {
        const val DEFAULT_SERVER_URL = "https://print.meowgi.dev"

        fun isValidServerUrl(url: String): Boolean = try {
            val uri = URI(url)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrEmpty() &&
                uri.port in -1..65535 && uri.userInfo == null && uri.query == null && uri.fragment == null
        } catch (_: URISyntaxException) {
            false
        }
    }
}

enum class PrintqFailure(val message: String) {
    NOT_CONFIGURED("Set the printer token in Settings"),
    NOT_SAVED("Couldn't save the pending note"),
    NO_NETWORK("No network"),
    BAD_TOKEN("Bad printer token"),
    KEY_CONFLICT("Note clashed with an earlier one"),
    SERVER_ERROR("Printer server error"),
    REJECTED("Printer rejected the note"),
    JOB_FAILED("Print job failed")
}

sealed class PrintqOutcome {
    data class Printed(val jobId: String?, val status: String?, val tidyFailed: Boolean = false) : PrintqOutcome() {
        val message: String get() = when {
            status == "uncertain" -> "Sent to printer, check the paper"
            tidyFailed -> "AI tidy failed, printed original"
            else -> "Sent to printer"
        }

        // Even a server that echoes request data must not expose it in diagnostics.
        override fun toString() = "Printed"
    }
    data class Failed(val reason: PrintqFailure) : PrintqOutcome()
}

class TransportResponse(val code: Int, val body: String)

fun interface PrintqTransport {
    @Throws(IOException::class)
    fun post(url: String, headers: Map<String, String>, body: ByteArray): TransportResponse
}

private object HttpPrintqTransport : PrintqTransport {
    override fun post(url: String, headers: Map<String, String>, body: ByteArray): TransportResponse {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 8_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            if (code !in 200..299) return TransportResponse(code, "")

            val bytes = ByteArray(64 * 1024)
            var size = 0
            connection.inputStream.use { input ->
                while (size < bytes.size) {
                    val n = input.read(bytes, size, bytes.size - size)
                    if (n <= 0) break
                    size += n
                }
            }
            return TransportResponse(code, String(bytes, 0, size, Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }
}

class PrintqClient(private val transport: PrintqTransport = HttpPrintqTransport) {
    fun send(config: PrintqConfig, text: String, idempotencyKey: String): PrintqOutcome =
        send(config) { PrintqPending.Request(idempotencyKey, text) }

    /** Only prepare a note after printer validation; test prints bypass both AI and the store. */
    fun send(config: PrintqConfig, text: String, pending: PrintqPending): PrintqOutcome =
        send(config) { pending.prepare(text) }.also { pending.finish(it) }

    private fun send(config: PrintqConfig, prepare: () -> PrintqPending.Request?): PrintqOutcome {
        if (!PrintqConfig.isValidServerUrl(config.serverUrl) || config.token.isBlank() ||
            config.token.any { it.code !in 32..126 }) {
            return PrintqOutcome.Failed(PrintqFailure.NOT_CONFIGURED)
        }
        val request = prepare() ?: return PrintqOutcome.Failed(PrintqFailure.NOT_SAVED)
        val url = if (config.printer.isEmpty()) {
            "${config.serverUrl}/print"
        } else {
            val name = URLEncoder.encode(config.printer, "UTF-8").replace("+", "%20")
            "${config.serverUrl}/printers/$name/print"
        }
        val headers = mapOf(
            "Authorization" to "Bearer ${config.token}",
            "Content-Type" to "application/json",
            "Idempotency-Key" to request.key
        )
        val body = JSONObject().put("text", request.payload).toString().toByteArray(Charsets.UTF_8)
        val response = try {
            transport.post(url, headers, body)
        } catch (_: IOException) {
            return PrintqOutcome.Failed(PrintqFailure.NO_NETWORK)
        }
        return when (response.code) {
            in 200..299 -> accepted(response.body, request.tidyFailed)
            401, 403 -> PrintqOutcome.Failed(PrintqFailure.BAD_TOKEN)
            409 -> PrintqOutcome.Failed(PrintqFailure.KEY_CONFLICT)
            in 500..599 -> PrintqOutcome.Failed(PrintqFailure.SERVER_ERROR)
            else -> PrintqOutcome.Failed(PrintqFailure.REJECTED)
        }
    }

    private fun accepted(body: String, tidyFailed: Boolean): PrintqOutcome {
        val job = try {
            JSONObject(body)
        } catch (_: JSONException) {
            null
        }
        val status = job?.opt("status") as? String
        return if (status == "failed" || status == "canceled") {
            PrintqOutcome.Failed(PrintqFailure.JOB_FAILED)
        } else {
            PrintqOutcome.Printed(job?.opt("id") as? String, status, tidyFailed)
        }
    }
}

/** Only the most recent unresolved note is retriable. Never retry automatically. */
class PrintqPending(private val store: Store, private val tidy: PrintqTidy? = null) {
    class Request(val key: String, val payload: String, val tidyFailed: Boolean = false)

    interface Store {
        val printqAiTidy: Boolean
        val printqPendingText: String?
        val printqPendingKey: String?
        val printqPendingPayload: String?
        val printqPendingTidyFailed: Boolean
        fun setPrintqPending(text: String?, request: Request?): Boolean
    }

    /** Reserving a key also fixes its payload; neither may change before a definitive result. */
    fun keyFor(text: String): String? = prepare(text)?.key

    internal fun prepare(original: String): Request? {
        val key = store.printqPendingKey
        val request = if (!key.isNullOrBlank() && store.printqPendingText == original) {
            // Pre-tidy versions stored only the key and always posted the original.
            Request(key, store.printqPendingPayload ?: original, store.printqPendingTidyFailed)
        } else {
            val enabled = store.printqAiTidy
            val formatted = if (enabled) tidy?.format(original) else null
            Request(UUID.randomUUID().toString(), formatted ?: original, enabled && formatted == null)
        }
        // Even a failed SharedPreferences commit can update the in-memory values.
        return request.takeIf { store.setPrintqPending(original, it) }
    }

    fun finish(outcome: PrintqOutcome) {
        if (outcome is PrintqOutcome.Failed) {
            when (outcome.reason) {
                PrintqFailure.NOT_CONFIGURED, PrintqFailure.NOT_SAVED, PrintqFailure.NO_NETWORK,
                PrintqFailure.BAD_TOKEN, PrintqFailure.SERVER_ERROR -> return
                PrintqFailure.KEY_CONFLICT, PrintqFailure.REJECTED, PrintqFailure.JOB_FAILED -> Unit
            }
        }
        store.setPrintqPending(null, null)
    }
}
