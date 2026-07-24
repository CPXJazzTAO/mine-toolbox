package com.mine.toolbox.feature.text

import androidx.lifecycle.SavedStateHandle
import com.mine.toolbox.feature.text.domain.TextCategory
import com.mine.toolbox.feature.text.domain.TextError
import com.mine.toolbox.feature.text.domain.TextErrorDetail
import com.mine.toolbox.feature.text.domain.JsonSyntaxReason
import com.mine.toolbox.feature.text.domain.TextOperation
import com.mine.toolbox.feature.text.domain.TextOptions
import com.mine.toolbox.feature.text.domain.TextProcessor
import com.mine.toolbox.feature.text.domain.TextRequest
import com.mine.toolbox.feature.text.domain.TextResult
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.StandardTestDispatcher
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
    fun `latest execution wins when an older blocking processor finishes last`() = runTest {
        val processor = BlockingThenSuccessProcessor()
        val processingDispatcher = ControlledThreadDispatcher()
        var firstDispatchCompleted = false
        try {
            val viewModel = textToolViewModel(processor, processingDispatcher)

            viewModel.updateInput("one")
            viewModel.execute()
            runCurrent()
            processor.firstStarted.await()

            viewModel.updateInput("two")
            viewModel.execute()
            runCurrent()
            processingDispatcher.awaitDispatchCompletion()
            advanceUntilIdle()

            assertEquals("second", viewModel.uiState.value.output)
            assertEquals(ProcessingState.SUCCESS, viewModel.uiState.value.processingState)

            processor.releaseFirst()
            processor.firstReturned.await()
            processingDispatcher.awaitDispatchCompletion()
            firstDispatchCompleted = true
            advanceUntilIdle()

            assertEquals("second", viewModel.uiState.value.output)
        } finally {
            processor.releaseFirst()
            if (processor.firstStarted.isCompleted && !firstDispatchCompleted) {
                processor.firstReturned.await()
                processingDispatcher.awaitDispatchCompletion()
                advanceUntilIdle()
            }
            processingDispatcher.close()
        }
    }

    @Test
    fun `changing operation prevents active blocking request from publishing`() = runTest {
        val processor = BlockingThenSuccessProcessor()
        val processingDispatcher = ControlledThreadDispatcher()
        var firstDispatchCompleted = false
        try {
            val viewModel = textToolViewModel(processor, processingDispatcher)

            viewModel.execute()
            runCurrent()
            processor.firstStarted.await()
            viewModel.selectOperation(TextOperation.UPPERCASE)
            processor.releaseFirst()
            processor.firstReturned.await()
            processingDispatcher.awaitDispatchCompletion()
            firstDispatchCompleted = true
            advanceUntilIdle()

            assertEquals("", viewModel.uiState.value.output)
            assertEquals(ProcessingState.IDLE, viewModel.uiState.value.processingState)
        } finally {
            processor.releaseFirst()
            if (processor.firstStarted.isCompleted && !firstDispatchCompleted) {
                processor.firstReturned.await()
                processingDispatcher.awaitDispatchCompletion()
                advanceUntilIdle()
            }
            processingDispatcher.close()
        }
    }

    @Test
    fun `processor failure is exposed as error state`() = runTest {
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
    fun `processor exception becomes unknown error state`() = runTest {
        val viewModel = textToolViewModel(
            TextProcessor { throw IllegalStateException("processor exploded") },
        )

        viewModel.execute()
        advanceUntilIdle()

        assertEquals(ProcessingState.ERROR, viewModel.uiState.value.processingState)
        assertEquals(TextError.UNKNOWN, viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.errorDetail)
    }

    @Test
    fun `category operation and input restore from saved state`() = runTest {
        val state = SavedStateHandle()
        val firstViewModel = textToolViewModel(RecordingProcessor(), savedStateHandle = state)

        firstViewModel.selectCategory(TextCategory.TEXT)
        firstViewModel.selectOperation(TextOperation.LOWERCASE)
        firstViewModel.updateInput("Restore me")

        val restoredViewModel = textToolViewModel(RecordingProcessor(), savedStateHandle = state)

        assertEquals(TextCategory.TEXT, restoredViewModel.uiState.value.category)
        assertEquals(TextOperation.LOWERCASE, restoredViewModel.uiState.value.operation)
        assertEquals("Restore me", restoredViewModel.uiState.value.input)
    }

    @Test
    fun `small output restores but output above 64 kib is not saved`() = runTest {
        val smallState = SavedStateHandle()
        val smallViewModel = textToolViewModel(
            RecordingProcessor(TextResult.Success("saved")),
            savedStateHandle = smallState,
        )
        smallViewModel.execute()
        advanceUntilIdle()
        assertEquals("saved", textToolViewModel(RecordingProcessor(), savedStateHandle = smallState).uiState.value.output)

        val largeState = SavedStateHandle()
        val largeOutput = "中".repeat(22_000)
        val largeViewModel = textToolViewModel(
            RecordingProcessor(TextResult.Success(largeOutput)),
            savedStateHandle = largeState,
        )
        largeViewModel.execute()
        advanceUntilIdle()

        assertEquals(largeOutput, largeViewModel.uiState.value.output)
        assertEquals("", textToolViewModel(RecordingProcessor(), savedStateHandle = largeState).uiState.value.output)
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
        processingDispatcher: kotlinx.coroutines.CoroutineDispatcher = mainDispatcher,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ) = TextToolViewModel(processor, savedStateHandle, processingDispatcher)

    private class RecordingProcessor(
        private val result: TextResult = TextResult.Success(""),
    ) : TextProcessor {
        var calls = 0
            private set

        override fun process(request: TextRequest): TextResult {
            calls += 1
            return result
        }
    }

    private class BlockingThenSuccessProcessor : TextProcessor {
        val firstStarted = CompletableDeferred<Unit>()
        val firstReturned = CompletableDeferred<Unit>()
        private val releaseFirst = CountDownLatch(1)
        private var callCount = 0

        override fun process(request: TextRequest): TextResult {
            val callNumber = synchronized(this) {
                callCount += 1
                callCount
            }
            return if (callNumber == 1) {
                firstStarted.complete(Unit)
                releaseFirst.await()
                firstReturned.complete(Unit)
                TextResult.Success("first")
            } else {
                TextResult.Success("second")
            }
        }

        fun releaseFirst() {
            releaseFirst.countDown()
        }
    }

    private class ControlledThreadDispatcher : CoroutineDispatcher(), AutoCloseable {
        private val executor = Executors.newFixedThreadPool(2)
        private val completedDispatches = Channel<Unit>(Channel.UNLIMITED)

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            executor.execute {
                try {
                    block.run()
                } finally {
                    completedDispatches.trySend(Unit)
                }
            }
        }

        suspend fun awaitDispatchCompletion() {
            completedDispatches.receive()
        }

        override fun close() {
            executor.shutdownNow()
            completedDispatches.close()
        }
    }
}
