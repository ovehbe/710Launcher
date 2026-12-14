package com.meowgi.launcher710.util

import com.meowgi.launcher710.ai.AiCall
import com.meowgi.launcher710.ai.AiConfig
import com.meowgi.launcher710.ai.AiEvent
import com.meowgi.launcher710.util.PrintqOutcome.Failed
import com.meowgi.launcher710.util.PrintqOutcome.Printed
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PrintqTidyTest {
    private val original = "  milk \n eggs 🥚  "
    private val provider = "https://ai.example/v1"
    private val aiKey = "private-ai-key"
    private val printer = PrintqConfig("https://printer.example", "private-printer-token")
    private val accepted = TransportResponse(201, "")

    private inner class Fixture {
        val store = MemoryPrintqStore().apply { printqAiTidy = true }
        var baseUrl = "  $provider/// "
        var key: String? = aiKey
        var model = "  test-model  "
        var timeoutMs = 15_000L
        var answer = "X"
        var stream: (AiCall, (AiEvent) -> Unit) -> Unit = { _, emit ->
            emit(AiEvent.Token(answer))
            emit(AiEvent.Done)
        }
        var lookups = 0
        val configs = mutableListOf<AiConfig>()
        val queries = mutableListOf<String>()
        var response: TransportResponse? = accepted
        val keys = mutableListOf<String>()
        val texts = mutableListOf<String>()

        // Use a new pending object every time, as on a process restart.
        fun pending(): PrintqPending {
            val tidy = PrintqTidy(config = {
                lookups++
                PrintqTidy.resolve(baseUrl, key, model)
            }, timeoutMs = timeoutMs)
            tidy.streamer = { config, query, call, emit ->
                configs += config
                queries += query
                stream(call, emit)
            }
            return PrintqPending(store, tidy)
        }

        fun send(text: String = original, printerConfig: PrintqConfig = printer): PrintqOutcome {
            val client = PrintqClient { _, headers, body ->
                val payload = JSONObject(String(body, Charsets.UTF_8)).getString("text")
                val id = headers.getValue("Idempotency-Key")
                // Check the record at the point of dispatch, not just after a lost response.
                assertTrue(store.commitSucceeds)
                assertEquals(text, store.printqPendingText)
                assertEquals(payload, store.printqPendingPayload)
                assertEquals(id, store.printqPendingKey)
                texts += payload
                keys += id
                response ?: throw IOException("${printer.token} ${printer.serverUrl}")
            }
            return client.send(printerConfig, text, pending())
        }

        fun assertCleared() {
            assertNull(store.printqPendingText)
            assertNull(store.printqPendingKey)
            assertNull(store.printqPendingPayload)
            assertFalse(store.printqPendingTidyFailed)
        }
    }

    @Test
    fun offBypassesEvenConfigLookupAndPreservesTheWholeNote() {
        val f = Fixture()
        f.store.printqAiTidy = false
        val reserved = f.pending().keyFor(original)
        val result = f.send() as Printed
        assertEquals(reserved, f.keys.single())
        assertEquals("Sent to printer", result.message)
        assertFalse(result.tidyFailed)
        assertEquals(listOf(original), f.texts)
        assertEquals(0, f.lookups)
        assertTrue(f.queries.isEmpty())
        f.assertCleared()
    }

    @Test
    fun combinesTokensUntilDoneWithTheReceiptPromptAndOriginalInput() {
        val f = Fixture()
        f.stream = { _, emit ->
            emit(AiEvent.Token(" \n- milk"))
            emit(AiEvent.Token("\n- eggs  \n"))
            emit(AiEvent.Done)
        }
        val reserved = f.pending().keyFor(original)
        assertEquals(Printed(null, null), f.send())
        assertEquals(reserved, f.keys.single())
        assertEquals(listOf("- milk\n- eggs"), f.texts)
        assertEquals(listOf(original), f.queries)
        assertEquals(AiConfig(provider, aiKey, "test-model", TIDY_PROMPT), f.configs.single())
        f.assertCleared()
    }

    @Test
    fun rejectsIncompleteFailedBlankOrOversizedAnswersButAcceptsExactly4000() {
        val cases = listOf<(AiCall, (AiEvent) -> Unit) -> Unit>(
            { _, emit -> emit(AiEvent.Token("partial")); emit(AiEvent.Failure("error")) },
            { _, _ -> throw IOException("request failed") },
            { _, emit -> emit(AiEvent.Token("no done")) },
            { _, emit -> emit(AiEvent.Done) },
            { _, emit -> emit(AiEvent.Token("")); emit(AiEvent.Done) },
            { _, emit -> emit(AiEvent.Token(" \t\n ")); emit(AiEvent.Done) },
            { _, emit -> emit(AiEvent.Token("x".repeat(4000))); emit(AiEvent.Token("y")); emit(AiEvent.Done) }
        )
        for ((index, stream) in cases.withIndex()) {
            val f = Fixture()
            f.stream = stream
            val result = f.send() as Printed
            assertTrue("case $index", result.tidyFailed)
            assertEquals("AI tidy failed, printed original", result.message)
            assertEquals(listOf(original), f.texts)
            assertEquals(1, f.queries.size)
            f.assertCleared()
        }
        val f = Fixture()
        f.answer = "x".repeat(4000)
        assertEquals(Printed(null, null), f.send())
        assertEquals(listOf(f.answer), f.texts)
    }

    @Test(timeout = 5_000)
    fun watchdogCancelsStalledStreamAndDoesNotWaitForItToReturn() {
        val f = Fixture()
        f.timeoutMs = 200
        val cancelled = CountDownLatch(1)
        val release = CountDownLatch(1)
        f.stream = { call, emit ->
            emit(AiEvent.Token("partial"))
            while (!call.isCancelled && release.count > 0) Thread.sleep(1)
            if (call.isCancelled) cancelled.countDown()
            release.await(5, TimeUnit.SECONDS)
            emit(AiEvent.Done)
        }
        try {
            assertEquals(Printed(null, null, tidyFailed = true), f.send())
            assertTrue(cancelled.await(2, TimeUnit.SECONDS))
            assertEquals(listOf(original), f.texts)
            f.assertCleared()
        } finally {
            release.countDown()
        }
    }

    @Test
    fun unavailableAiNeverCallsStreamer() {
        for (configure in listOf<Fixture.() -> Unit>(
            { key = null }, { key = "" }, { key = " \t" }, { model = "  " },
            { baseUrl = "" }, { baseUrl = "https://bad host" }, { baseUrl = "ftp://example" }
        )) {
            val f = Fixture().apply(configure)
            assertEquals(Printed(null, null, tidyFailed = true), f.send())
            assertEquals(listOf(original), f.texts)
            assertEquals(1, f.lookups)
            assertTrue(f.queries.isEmpty())
        }
    }

    @Test
    fun retryReusesPayloadAndKeyDespiteChangedToggleOrAnswerThenStartsFresh() {
        val failures = listOf(
            null to PrintqFailure.NO_NETWORK,
            TransportResponse(503, "") to PrintqFailure.SERVER_ERROR,
            TransportResponse(401, "") to PrintqFailure.BAD_TOKEN
        )
        for ((reply, reason) in failures) for (enabled in listOf(false, true)) {
            val f = Fixture()
            f.response = reply
            assertEquals(Failed(reason), f.send())
            val first = f.keys.single()
            assertEquals("X", f.store.printqPendingPayload)
            f.store.printqAiTidy = enabled
            f.answer = "Y"
            f.response = accepted
            assertEquals(Printed(null, null), f.send())
            assertEquals(listOf(first, first), f.keys)
            assertEquals(listOf("X", "X"), f.texts)
            assertEquals(1, f.lookups)
            assertEquals(1, f.queries.size)
            f.assertCleared()
            f.store.printqAiTidy = true
            assertEquals(Printed(null, null), f.send())
            assertNotEquals(first, f.keys.last())
            assertEquals("Y", f.texts.last())
            assertEquals(2, f.queries.size)
        }
    }

    @Test
    fun retryKeepsOriginalAndFailureFlagEvenIfAiNowWorks() {
        for (enabled in listOf(false, true)) {
            val f = Fixture()
            f.store.printqAiTidy = enabled
            f.answer = ""
            f.response = null
            assertEquals(Failed(PrintqFailure.NO_NETWORK), f.send())
            val first = f.keys.single()
            assertEquals(enabled, f.store.printqPendingTidyFailed)
            f.store.printqAiTidy = true
            f.answer = "working"
            f.response = accepted
            assertEquals(Printed(null, null, tidyFailed = enabled), f.send())
            assertEquals(listOf(original, original), f.texts)
            assertEquals(listOf(first, first), f.keys)
            assertEquals(if (enabled) 1 else 0, f.queries.size)
            f.assertCleared()
        }
    }

    @Test
    fun definitiveFailuresClearTheWholeRecord() {
        for ((response, reason) in listOf(
            TransportResponse(409, "") to PrintqFailure.KEY_CONFLICT,
            TransportResponse(400, "") to PrintqFailure.REJECTED,
            TransportResponse(201, """{"status":"failed"}""") to PrintqFailure.JOB_FAILED
        )) {
            val f = Fixture()
            f.response = response
            f.answer = ""
            assertEquals(Failed(reason), f.send())
            f.assertCleared()
            f.answer = "fresh"
            f.response = accepted
            assertEquals(Printed(null, null), f.send())
            assertNotEquals(f.keys.first(), f.keys.last())
            assertEquals(listOf(original, "fresh"), f.texts)
            assertEquals(2, f.queries.size)
        }
    }

    @Test
    fun editedOriginalGetsANewDecisionButInvalidPrinterAndTestPrintBypassAi() {
        val f = Fixture()
        f.response = null
        f.send()
        val first = f.keys.single()
        assertEquals(Failed(PrintqFailure.NOT_CONFIGURED), f.send("edited", PrintqConfig(printer.serverUrl, null)))
        val test = PrintqClient { _, headers, body ->
            assertEquals("test-key", headers.getValue("Idempotency-Key"))
            assertEquals("Launcher710 printq test", JSONObject(String(body)).getString("text"))
            accepted
        }
        assertEquals(Printed(null, null), test.send(printer, "Launcher710 printq test", "test-key"))
        assertEquals(1, f.lookups)
        assertEquals(first, f.store.printqPendingKey)
        assertEquals("X", f.store.printqPendingPayload)
        f.answer = "new answer"
        f.response = accepted
        assertEquals(Printed(null, null), f.send("edited"))
        assertEquals(listOf(original, "edited"), f.queries)
        assertEquals(listOf("X", "new answer"), f.texts)
        assertNotEquals(first, f.keys.last())
    }

    @Test
    fun legacyKeyWithoutPayloadAlwaysMeansOriginal() {
        val f = Fixture()
        f.store.printqPendingText = original
        f.store.printqPendingKey = "earlier-key"
        assertEquals(Printed(null, null), f.send())
        assertEquals(listOf("earlier-key"), f.keys)
        assertEquals(listOf(original), f.texts)
        assertEquals(0, f.lookups)
    }

    @Test
    fun failedCommitNeverPostsEvenIfMemoryAlreadyContainsTheRecord() {
        val f = Fixture()
        f.store.commitSucceeds = false
        repeat(2) { assertEquals(Failed(PrintqFailure.NOT_SAVED), f.send()) }
        assertTrue(f.texts.isEmpty())
        f.store.commitSucceeds = true
        assertEquals(Printed(null, null), f.send())
        assertEquals(listOf("X"), f.texts)
        assertEquals(1, f.queries.size)
    }

    @Test
    fun failuresAndDiagnosticsDoNotDiscloseSecretsOrNoteContent() {
        val privateValues = listOf(aiKey, provider, printer.token, printer.serverUrl, original, TIDY_PROMPT)
        val echo = privateValues.joinToString()
        val f = Fixture()
        f.stream = { _, emit -> emit(AiEvent.Failure(echo)) }
        val printed = f.send() as Printed
        f.stream = { _, _ -> throw IllegalStateException(echo) }
        f.response = null
        val offline = f.send() as Failed
        assertEquals(PrintqFailure.NO_NETWORK, offline.reason)
        val diagnostics = listOf(printed, printed.message, offline, offline.reason.message, printer,
            f.configs.first(), PrintqPending.Request("id", echo))
        for (item in diagnostics) for (value in privateValues) assertFalse(item.toString().contains(value))
    }
}
