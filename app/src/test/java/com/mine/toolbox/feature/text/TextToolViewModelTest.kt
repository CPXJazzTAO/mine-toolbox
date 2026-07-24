package com.mine.toolbox.feature.text

import androidx.lifecycle.SavedStateHandle
import com.mine.toolbox.feature.text.domain.JsonSyntaxReason
import com.mine.toolbox.feature.text.domain.TextCategory
import com.mine.toolbox.feature.text.domain.TextError
import com.mine.toolbox.feature.text.domain.TextErrorDetail
import com.mine.toolbox.feature.text.domain.TextOperation
import com.mine.toolbox.feature.text.domain.TextOptions
import com.mine.toolbox.feature.text.domain.TextProcessor
import com.mine.toolbox.feature.text.domain.TextRequest
import com.mine.toolbox.feature.text.domain.TextResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TextToolViewModelTest {
    private val mainDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `input over two mib is rejected without processor call`() = runTest {
        val processor = RecordingProcessor()
        val viewModel = textToolViewModel(processor)
        val input = "中".repeat(699_051)

        viewModel.updateInput(input)
        viewModel.execute()
        advanceUntilIdle()

        assertEquals(TextError.INPUT_TOO_LARGE, viewModel.uiState.value.error)
        assertEquals(0, processor.calls)
        assertEquals(input, viewModel.uiState.value.input)
        assertEquals(ProcessingState.ERROR, viewModel.uiState.value.processingState)
    }

    @Test
    fun `input at two mib utf8 boundary is processed`() = runTest {
        val processor = RecordingProcessor(TextResult.Success("ok"))
        val viewModel = textToolViewModel(processor)

        viewModel.updateInput("中".repeat(699_050))
        viewModel.execute()
        advanceUntilIdle()

        assertEquals(1, processor.calls)
        assertEquals("ok", viewModel.uiState.value.output)
    }

    @Test
    fun `latest execution wins even when an older processor ignores cancellation`() = runTest {
        val processor = IgnoringCancellationThenSuccessProcessor()
        val viewModel = textToolViewModel(processor)

        viewModel.updateInput("one")
        viewModel.execute()
        runCurrent()
        processor.firstStarted.await()

        viewModel.updateInput("two")
        viewModel.execute()
        runCurrent()
        assertEquals("second", viewModel.uiState.value.output)

        processor.releaseFirst.complete(Unit)
        advanceUntilIdle()

        assertEquals("second", viewModel.uiState.value.output)
        assertEquals(ProcessingState.SUCCESS, viewModel.uiState.value.processingState)
    }

    @Test
    fun `operation change cancels and terminates a cooperative processor`() = runTest {
        val processor = AwaitCancellationProcessor()
        val viewModel = textToolViewModel(processor)

        viewModel.execute()
        runCurrent()
        processor.started.await()

        viewModel.selectOperation(TextOperation.UPPERCASE)
        runCurrent()
        processor.exited.await()

        assertEquals(0, processor.activeCalls)
        assertEquals(TextOperation.UPPERCASE, viewModel.uiState.value.operation)
        assertEquals(ProcessingState.IDLE, viewModel.uiState.value.processingState)
    }

    @Test
    fun `every mutating action cancels and terminates active processing`() = runTest {
        val actions = listOf<Pair<String, (TextToolViewModel) -> Unit>>(
            "input" to { it.updateInput("changed") },
            "options" to { it.updateOptions(TextOptions(ignoreCase = true)) },
            "operation" to { it.selectOperation(TextOperation.UPPERCASE) },
            "use result" to { it.useResultAsInput("rendered prior") },
            "clear input" to { it.clearInput() },
            "clear result" to { it.clearResult() },
            "explicit cancellation" to { it.cancelProcessing() },
        )

        actions.forEach { (label, action) ->
            val processor = SuccessThenAwaitCancellationProcessor()
            val viewModel = textToolViewModel(processor)
            viewModel.execute()
            advanceUntilIdle()
            assertEquals("prior", viewModel.uiState.value.output)

            viewModel.execute()
            runCurrent()
            processor.secondStarted.await()
            action(viewModel)
            runCurrent()
            processor.secondExited.await()

            assertEquals("$label left a processor running", 0, processor.activeCalls)
            assertFalse("$label left processing state active", viewModel.uiState.value.processingState == ProcessingState.PROCESSING)
            if (label == "clear result") {
                assertEquals("", viewModel.uiState.value.output)
            } else {
                assertEquals("prior", viewModel.uiState.value.output)
            }
        }
    }

    @Test
    fun `explicit cancellation is idempotent and preserves the prior stable result`() = runTest {
        val processor = SuccessThenAwaitCancellationProcessor()
        val viewModel = textToolViewModel(processor)
        viewModel.execute()
        advanceUntilIdle()
        viewModel.execute()
        runCurrent()
        processor.secondStarted.await()

        viewModel.cancelProcessing()
        viewModel.cancelProcessing()
        runCurrent()
        processor.secondExited.await()

        assertEquals("prior", viewModel.uiState.value.output)
        assertEquals(ProcessingState.SUCCESS, viewModel.uiState.value.processingState)
    }

    @Test
    fun `processor failure is exposed as typed error state`() = runTest {
        val detail = TextErrorDetail.JsonSyntax(
            offset = 0,
            reason = JsonSyntaxReason.UNEXPECTED_TOKEN,
        )
        val viewModel = textToolViewModel(
            RecordingProcessor(TextResult.Failure(TextError.INVALID_JSON, detail)),
        )

        viewModel.execute()
        advanceUntilIdle()

        assertEquals(ProcessingState.ERROR, viewModel.uiState.value.processingState)
        assertEquals(TextError.INVALID_JSON, viewModel.uiState.value.error)
        assertEquals(detail, viewModel.uiState.value.errorDetail)
        assertEquals("", viewModel.uiState.value.output)
    }

    @Test
    fun `processor exception becomes unknown without leaking its message`() = runTest {
        val viewModel = textToolViewModel(
            TextProcessor { throw IllegalStateException("secret processor message") },
        )

        viewModel.execute()
        advanceUntilIdle()

        assertEquals(ProcessingState.ERROR, viewModel.uiState.value.processingState)
        assertEquals(TextError.UNKNOWN, viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.errorDetail)
    }

    @Test
    fun `safe processing boundary propagates fatal errors`() = runTest {
        val request = TextRequest(TextOperation.UPPERCASE, "text")
        val unknown = processTextSafely(
            TextProcessor { throw IllegalStateException("secret processor message") },
            request,
        )
        assertEquals(TextResult.Failure(TextError.UNKNOWN), unknown)

        var thrown: Throwable? = null
        try {
            processTextSafely(TextProcessor { throw AssertionError("fatal") }, request)
        } catch (error: Throwable) {
            thrown = error
        }
        assertTrue(thrown is AssertionError)
    }

    @Test
    fun `small input operation and every option restore from one stable id snapshot`() = runTest {
        val handle = SavedStateHandle()
        val first = textToolViewModel(RecordingProcessor(), savedStateHandle = handle)
        val options = TextOptions(
            ignoreCase = true,
            multiline = true,
            descending = true,
            caseSensitive = true,
            timezoneId = "Asia/Shanghai",
            regexPattern = "(?<word>\\w+)",
        )

        first.selectOperation(TextOperation.REGEX_MATCH)
        first.updateOptions(options)
        first.updateInput("Restore me")

        val restored = textToolViewModel(RecordingProcessor(), savedStateHandle = handle)
        assertEquals(TextCategory.TEXT, restored.uiState.value.category)
        assertEquals(TextOperation.REGEX_MATCH, restored.uiState.value.operation)
        assertEquals("Restore me", restored.uiState.value.input)
        assertEquals(options, restored.uiState.value.options)
        assertEquals(setOf("text_tool.snapshot.v1"), handle.keys())
        val snapshot = handle.get<Array<String>>("text_tool.snapshot.v1")
        assertTrue(snapshot != null && snapshot.contains(TextOperation.REGEX_MATCH.id))
        assertFalse(snapshot.orEmpty().contains(TextOperation.REGEX_MATCH.name))
    }

    @Test
    fun `input above saved state cap stays live but stale persisted input is removed`() = runTest {
        val handle = SavedStateHandle()
        val first = textToolViewModel(RecordingProcessor(), savedStateHandle = handle)
        first.selectOperation(TextOperation.LOWERCASE)
        first.updateOptions(TextOptions(caseSensitive = true, timezoneId = "UTC"))
        first.updateInput("small")
        first.updateInput("中".repeat(11_000))

        assertEquals("中".repeat(11_000), first.uiState.value.input)
        val restored = textToolViewModel(RecordingProcessor(), savedStateHandle = handle).uiState.value
        assertEquals("", restored.input)
        assertEquals(TextOperation.LOWERCASE, restored.operation)
        assertEquals(TextOptions(caseSensitive = true, timezoneId = "UTC"), restored.options)
    }

    @Test
    fun `result and processing state are discarded atomically on restoration`() = runTest {
        val handle = SavedStateHandle()
        val first = textToolViewModel(
            RecordingProcessor(TextResult.Success("small saved result")),
            savedStateHandle = handle,
        )
        first.updateInput("source")
        first.execute()
        advanceUntilIdle()
        assertEquals("small saved result", first.uiState.value.output)

        val restored = textToolViewModel(RecordingProcessor(), savedStateHandle = handle).uiState.value
        assertEquals("source", restored.input)
        assertEquals("", restored.output)
        assertTrue(restored.metadata.isEmpty())
        assertNull(restored.structuredResult)
        assertEquals(ProcessingState.IDLE, restored.processingState)
    }

    @Test
    fun `legacy or malformed partial keys cannot produce a mixed restored state`() = runTest {
        val legacy = SavedStateHandle(
            mapOf(
                "text_tool.category" to TextCategory.TEXT.name,
                "text_tool.operation" to TextOperation.LOWERCASE.name,
                "text_tool.input" to "legacy",
                "text_tool.output" to "legacy result",
            ),
        )
        val legacyState = textToolViewModel(RecordingProcessor(), savedStateHandle = legacy).uiState.value
        assertEquals(TextToolUiState(), legacyState)

        val malformed = SavedStateHandle(
            mapOf("text_tool.snapshot.v1" to arrayOf("wrong-version", "uppercase")),
        )
        val malformedState = textToolViewModel(RecordingProcessor(), savedStateHandle = malformed).uiState.value
        assertEquals(TextToolUiState(), malformedState)
    }

    @Test
    fun `result can become input and clearing resets only requested fields`() = runTest {
        val viewModel = textToolViewModel(RecordingProcessor(TextResult.Success("converted")))
        viewModel.updateInput("source")
        viewModel.updateOptions(TextOptions(ignoreCase = true))
        viewModel.execute()
        advanceUntilIdle()

        viewModel.useResultAsInput()
        assertEquals("converted", viewModel.uiState.value.input)
        assertEquals("converted", viewModel.uiState.value.output)

        viewModel.clearInput()
        assertEquals("", viewModel.uiState.value.input)
        assertEquals("converted", viewModel.uiState.value.output)
        assertEquals(TextOptions(ignoreCase = true), viewModel.uiState.value.options)

        viewModel.clearResult()
        assertEquals("", viewModel.uiState.value.output)
        assertTrue(viewModel.uiState.value.metadata.isEmpty())
        assertNull(viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.processingState == ProcessingState.PROCESSING)
    }

    private fun textToolViewModel(
        processor: TextProcessor,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ) = TextToolViewModel(processor, savedStateHandle, mainDispatcher)

    private class RecordingProcessor(
        private val result: TextResult = TextResult.Success(""),
    ) : TextProcessor {
        var calls = 0
            private set

        override suspend fun process(request: TextRequest): TextResult {
            calls += 1
            return result
        }
    }

    private class AwaitCancellationProcessor : TextProcessor {
        val started = CompletableDeferred<Unit>()
        val exited = CompletableDeferred<Unit>()
        var activeCalls = 0
            private set

        override suspend fun process(request: TextRequest): TextResult {
            activeCalls += 1
            started.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                activeCalls -= 1
                exited.complete(Unit)
            }
        }
    }

    private class SuccessThenAwaitCancellationProcessor : TextProcessor {
        val secondStarted = CompletableDeferred<Unit>()
        val secondExited = CompletableDeferred<Unit>()
        var activeCalls = 0
            private set
        private var calls = 0

        override suspend fun process(request: TextRequest): TextResult {
            calls += 1
            if (calls == 1) return TextResult.Success("prior")
            activeCalls += 1
            secondStarted.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                activeCalls -= 1
                secondExited.complete(Unit)
            }
        }
    }

    private class IgnoringCancellationThenSuccessProcessor : TextProcessor {
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        private var calls = 0

        override suspend fun process(request: TextRequest): TextResult {
            calls += 1
            return if (calls == 1) {
                firstStarted.complete(Unit)
                withContext(NonCancellable) { releaseFirst.await() }
                TextResult.Success("first")
            } else {
                TextResult.Success("second")
            }
        }
    }
}
