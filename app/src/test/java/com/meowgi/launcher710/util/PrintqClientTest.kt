package com.meowgi.launcher710.util

import com.meowgi.launcher710.util.PrintqOutcome.Failed
import com.meowgi.launcher710.util.PrintqOutcome.Printed
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import javax.net.ssl.SSLException

internal class MemoryPrintqStore : PrintqPending.Store {
    override var printqAiTidy = false
    override var printqPendingText: String? = null
    override var printqPendingKey: String? = null
    override var printqPendingPayload: String? = null
    override var printqPendingTidyFailed = false
    var commitSucceeds = true

    override fun setPrintqPending(text: String?, request: PrintqPending.Request?): Boolean {
        printqPendingText = text
        printqPendingKey = request?.key
        printqPendingPayload = request?.payload
        printqPendingTidyFailed = request?.tidyFailed ?: false
        return commitSucceeds
    }
}

class PrintqClientTest {
    private val server = "https://print.meowgi.dev"
    private val token = "private-test-token"
    private val config = PrintqConfig(server, token)
    private val key = UUID.randomUUID().toString()

    private class FakeTransport : PrintqTransport {
        val keys = mutableListOf<String>()
        var reply = TransportResponse(201, "")
        var exception: IOException? = null

        override fun post(url: String, headers: Map<String, String>, body: ByteArray): TransportResponse {
            keys += headers.getValue("Idempotency-Key")
            exception?.let { throw it }
            return reply
        }
    }

    private val transport = FakeTransport()
    private val client = PrintqClient(transport)
    private val store = MemoryPrintqStore()
    private val pending = PrintqPending(store)

    @Test
    fun postsToDefaultOrOneEncodedPrinterSegmentWithExactHeaders() {
        val cases = listOf(
            config to "$server/print",
            PrintqConfig(server, token, "   ") to "$server/print",
            PrintqConfig(server, token, "receipt") to "$server/printers/receipt/print",
            PrintqConfig(server, token, "my printer") to "$server/printers/my%20printer/print",
            PrintqConfig(server, token, "x/y+z") to "$server/printers/x%2Fy%2Bz/print",
            PrintqConfig("  $server///  ", token) to "$server/print",
            PrintqConfig(" https://example.org/hub/ ", token, "desk") to "https://example.org/hub/printers/desk/print"
        )
        for ((request, expectedUrl) in cases) {
            var calls = 0
            val client = PrintqClient { url, headers, _ ->
                calls++
                assertEquals(expectedUrl, url)
                assertEquals(mapOf(
                    "Authorization" to "Bearer $token",
                    "Content-Type" to "application/json",
                    "Idempotency-Key" to key
                ), headers)
                TransportResponse(201, "")
            }
            assertEquals(Printed(null, null), client.send(request, "note", key))
            assertEquals(1, calls)
        }
    }

    @Test
    fun postBodyPreservesTheWholeNoteAsUtf8Json() {
        for (text in listOf(
            "Launcher710 printq test", "line1\nline2", "\"quoted\" \\path\\", "Çok güzel İstanbul şğıöü",
            "🖨️", "x".repeat(2_000), "  keep spaces  "
        )) {
            val client = PrintqClient { _, _, body ->
                val json = JSONObject(String(body, Charsets.UTF_8))
                assertEquals(1, json.length())
                assertEquals(text, json.getString("text"))
                TransportResponse(201, "")
            }
            assertEquals(Printed(null, null), client.send(config, text, key))
        }
    }

    @Test
    fun invalidConfigNeverCallsTransportOrReservesAKey() {
        val invalid = listOf("http://x", "ftp://x", "", "https://", "https://bad host")
            .map { PrintqConfig(it, token) } + listOf(null, "", "  \t").map { PrintqConfig(server, it) }
        for (request in invalid) {
            assertEquals(Failed(PrintqFailure.NOT_CONFIGURED), client.send(request, "note", key))
            assertEquals(Failed(PrintqFailure.NOT_CONFIGURED), client.send(request, "note", pending))
            assertNull(store.printqPendingKey)
            assertNull(store.printqPendingText)
        }
        assertEquals(0, transport.keys.size)
    }

    @Test
    fun acceptsAllSuccessfulResponsesExceptExplicitlyUnsuccessfulJobs() {
        val cases = listOf(
            Triple(201, """{"id":"j1","status":"queued"}""", Printed("j1", "queued")),
            Triple(200, """{"id":"j1","status":"queued"}""", Printed("j1", "queued")),
            Triple(201, """{"id":"j2","status":"sent"}""", Printed("j2", "sent")),
            Triple(201, """{"status":"uncertain"}""", Printed(null, "uncertain")),
            Triple(202, """{"status":"sending"}""", Printed(null, "sending")),
            Triple(201, """{"status":"failed"}""", Failed(PrintqFailure.JOB_FAILED)),
            Triple(200, """{"status":"canceled"}""", Failed(PrintqFailure.JOB_FAILED)),
            Triple(201, "", Printed(null, null)),
            Triple(201, "not json", Printed(null, null)),
            Triple(204, "", Printed(null, null)),
            Triple(299, """{"id":null,"status":null}""", Printed(null, null))
        )
        for ((code, body, expected) in cases) {
            transport.reply = TransportResponse(code, body)
            assertEquals("HTTP $code", expected, client.send(config, "note", key))
        }
        assertEquals(List(cases.size) { key }, transport.keys)
    }

    @Test
    fun mapsErrorsByResponseCode() {
        for ((code, reason) in listOf(
            409 to PrintqFailure.KEY_CONFLICT,
            401 to PrintqFailure.BAD_TOKEN, 403 to PrintqFailure.BAD_TOKEN,
            400 to PrintqFailure.REJECTED, 404 to PrintqFailure.REJECTED, 422 to PrintqFailure.REJECTED,
            302 to PrintqFailure.REJECTED, 307 to PrintqFailure.REJECTED,
            500 to PrintqFailure.SERVER_ERROR, 502 to PrintqFailure.SERVER_ERROR, 503 to PrintqFailure.SERVER_ERROR
        )) {
            transport.reply = TransportResponse(code, """{"status":"sent"}""")
            assertEquals("HTTP $code", Failed(reason), client.send(config, "note", key))
        }
    }

    @Test
    fun ioFailuresAreOfflineWithoutAnAutomaticRetry() {
        for (error in listOf(UnknownHostException(), ConnectException(), SocketTimeoutException(),
            SSLException("TLS failure"), IOException())) {
            transport.exception = error
            transport.keys.clear()
            assertEquals(Failed(PrintqFailure.NO_NETWORK), client.send(config, "note", key))
            assertEquals(listOf(key), transport.keys)
        }
    }

    @Test
    fun lostResponseReusesKeyUntilSuccessThenSameTextGetsANewKey() {
        transport.exception = SocketTimeoutException()
        assertEquals(Failed(PrintqFailure.NO_NETWORK), client.send(config, "note A", pending))
        val first = transport.keys.single()
        assertEquals(first, UUID.fromString(first).toString())
        assertEquals("note A", store.printqPendingText)
        assertEquals(first, store.printqPendingKey)

        transport.exception = null
        transport.reply = TransportResponse(200, """{"status":"sent"}""")
        assertEquals(Printed(null, "sent"), client.send(config, "note A", pending))
        assertEquals(listOf(first, first), transport.keys)
        assertNull(store.printqPendingKey)
        assertNull(store.printqPendingText)
        client.send(config, "note A", pending)
        assertNotEquals(first, transport.keys.last())
    }

    @Test
    fun retryableFailuresSurviveRestartButEditedTextGetsANewKey() {
        for (code in listOf(503, 401, 403)) {
            transport.reply = TransportResponse(code, "")
            client.send(config, "note A", pending)
            val first = transport.keys.last()
            val restarted = PrintqPending(store)
            assertEquals(first, restarted.keyFor("note A"))
            client.send(config, "note A", restarted)
            assertEquals(first, transport.keys.last())
            client.send(config, "note B", restarted)
            assertNotEquals(first, transport.keys.last())
        }
    }

    @Test
    fun definitiveFailuresClearBothFieldsAndAllowANewJob() {
        for (response in listOf(TransportResponse(409, ""), TransportResponse(400, ""),
            TransportResponse(201, """{"status":"failed"}"""), TransportResponse(200, """{"status":"canceled"}"""))) {
            transport.reply = response
            client.send(config, "note A", pending)
            val first = transport.keys.last()
            assertNull(store.printqPendingKey)
            assertNull(store.printqPendingText)
            client.send(config, "note A", pending)
            assertNotEquals(first, transport.keys.last())
        }
    }

    @Test
    fun missingConfigurationAndTestPrintDoNotDisturbAPendingNote() {
        transport.reply = TransportResponse(502, "")
        client.send(config, "note A", pending)
        val first = transport.keys.single()
        client.send(PrintqConfig(server, null), "note B", pending)
        transport.reply = TransportResponse(201, "")
        client.send(config, "Launcher710 printq test", key)
        client.send(config, "note A", pending)
        assertEquals(listOf(first, key, first), transport.keys)
    }

    @Test
    fun failureMessagesAndOutcomesNeverExposeCredentialsOrServer() {
        val echo = "$token $server"
        val cases = listOf(
            TransportResponse(401, echo) to "Bad printer token",
            TransportResponse(409, echo) to "Note clashed with an earlier one",
            TransportResponse(503, echo) to "Printer server error",
            TransportResponse(400, echo) to "Printer rejected the note",
            TransportResponse(201, """{"status":"failed","id":"$echo"}""") to "Print job failed"
        )
        val results = cases.map { (reply, message) ->
            transport.reply = reply
            client.send(config, "note", key) to message
        } + listOf(
            client.send(PrintqConfig(server, ""), "note", key) to "Set the printer token in Settings",
            PrintqClient { _, _, _ -> throw IOException(echo) }.send(config, "note", key) to "No network"
        )
        for ((result, message) in results) {
            val failure = result as Failed
            assertEquals(message, failure.reason.message)
            for (value in listOf(failure.toString(), failure.reason.message)) {
                assertFalse(value.contains(token))
                assertFalse(value.contains(server))
            }
        }
        assertFalse(Printed(token, server).toString().contains(token))
        assertFalse(Printed(token, server).toString().contains(server))
    }
}
