package com.mine.toolbox.feature.qr

import com.mine.toolbox.feature.qr.domain.QrDecoded
import com.mine.toolbox.feature.qr.domain.QrError
import com.mine.toolbox.feature.qr.domain.QrGenerateRequest
import com.mine.toolbox.feature.qr.domain.QrLuminanceFrame
import com.mine.toolbox.feature.qr.domain.QrMatrix
import com.mine.toolbox.feature.qr.domain.QrProcessor
import com.mine.toolbox.feature.qr.domain.QrResult
import java.net.URI
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QrToolViewModelTest {
    @Test
    fun `input change invalidates a late result even when processor ignores cancellation`() = runTest {
        val processor = ControlledProcessor(ignoreCancellation = true)
        val viewModel = viewModel(processor)
        viewModel.updateInput("old")
        viewModel.generate()
        runCurrent()

        viewModel.updateInput("new")
        processor.completeSuccess()
        advanceUntilIdle()

        assertEquals("new", viewModel.uiState.value.input)
        assertNull(viewModel.uiState.value.generated)
        assertEquals(GenerationState.IDLE, viewModel.uiState.value.generationState)
    }

    @Test
    fun `input change cooperatively cancels active generation`() = runTest {
        val processor = ControlledProcessor()
        val viewModel = viewModel(processor)
        viewModel.updateInput("old")
        viewModel.generate()
        runCurrent()

        viewModel.updateInput("new")
        advanceUntilIdle()

        assertTrue(processor.cancelled)
    }

    @Test
    fun `two thousand one code points is rejected before processor call`() = runTest {
        val processor = ControlledProcessor()
        val viewModel = viewModel(processor)
        viewModel.updateInput("a".repeat(2_000) + "😀")

        viewModel.generate()

        assertEquals(0, processor.generateCalls)
        assertEquals(QrUiError.INPUT_TOO_LONG, viewModel.uiState.value.error)
        assertEquals(GenerationState.ERROR, viewModel.uiState.value.generationState)
    }

    @Test
    fun `two thousand supplementary code points is within view model limit`() = runTest {
        val processor = ControlledProcessor()
        val viewModel = viewModel(processor)
        viewModel.updateInput("😀".repeat(2_000))

        viewModel.generate()
        runCurrent()

        assertEquals(1, processor.generateCalls)
    }

    @Test
    fun `processor failure retains input and exposes typed error`() = runTest {
        val processor = ControlledProcessor()
        val viewModel = viewModel(processor)
        viewModel.updateInput("keep me")
        viewModel.generate()
        runCurrent()
        processor.complete(QrResult.Failure(QrError.ENCODING_FAILED))
        advanceUntilIdle()

        assertEquals("keep me", viewModel.uiState.value.input)
        assertEquals(QrUiError.ENCODING_FAILED, viewModel.uiState.value.error)
        assertEquals(GenerationState.ERROR, viewModel.uiState.value.generationState)
    }

    @Test
    fun `processor exception retains input and exposes unknown error`() = runTest {
        val processor = ControlledProcessor()
        val viewModel = viewModel(processor)
        viewModel.updateInput("keep me")
        viewModel.generate()
        runCurrent()
        processor.completeExceptionally(IllegalStateException("secret"))
        advanceUntilIdle()

        assertEquals("keep me", viewModel.uiState.value.input)
        assertEquals(QrUiError.UNKNOWN, viewModel.uiState.value.error)
    }

    @Test
    fun `cancel work prevents processor that ignores cancellation from publishing`() = runTest {
        val processor = ControlledProcessor(ignoreCancellation = true)
        val viewModel = viewModel(processor)
        viewModel.updateInput("value")
        viewModel.generate()
        runCurrent()

        viewModel.cancelWork()
        processor.completeSuccess()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.generated)
        assertEquals(GenerationState.IDLE, viewModel.uiState.value.generationState)
    }

    @Test
    fun `input update at completed processor boundary prevents stale publication`() = runTest {
        val processor = ControlledProcessor()
        assertCompletionBoundaryInvalidation(processor) { it.updateInput("new") }
    }

    @Test
    fun `cancel work at completed processor boundary prevents stale publication`() = runTest {
        val processor = ControlledProcessor()
        assertCompletionBoundaryInvalidation(processor) { it.cancelWork() }
    }

    @Test
    fun `scan accepts only first result until continue`() = runTest {
        val viewModel = viewModel(ControlledProcessor())
        viewModel.selectTab(QrTab.SCAN)
        viewModel.startScan(hasPermission = true)
        viewModel.onCameraReady()

        viewModel.onScanResult("first")
        viewModel.onScanResult("second")

        assertEquals("first", viewModel.uiState.value.scanResult?.text)
        assertEquals(ScanState.RESULT, viewModel.uiState.value.scanState)
        assertFalse(viewModel.uiState.value.cameraRequested)

        viewModel.continueScanning()
        assertNull(viewModel.uiState.value.scanResult)
        assertEquals(ScanState.SCANNING, viewModel.uiState.value.scanState)
        assertTrue(viewModel.uiState.value.cameraRequested)
    }

    @Test
    fun `scan result outside scanning is ignored`() = runTest {
        val viewModel = viewModel(ControlledProcessor())
        viewModel.onScanResult("ignored")
        assertNull(viewModel.uiState.value.scanResult)
    }

    @Test
    fun `start scan requests permission only after explicit action`() = runTest {
        val viewModel = viewModel(ControlledProcessor())
        viewModel.selectTab(QrTab.SCAN)
        assertEquals(ScanState.NOT_STARTED, viewModel.uiState.value.scanState)

        viewModel.startScan(hasPermission = false)

        assertEquals(ScanState.REQUESTING_PERMISSION, viewModel.uiState.value.scanState)
        assertFalse(viewModel.uiState.value.cameraRequested)
    }

    @Test
    fun `ordinary and permanent permission denial have distinct retry states`() = runTest {
        val viewModel = viewModel(ControlledProcessor())
        viewModel.selectTab(QrTab.SCAN)
        viewModel.startScan(hasPermission = false)
        viewModel.onPermissionResult(granted = false, permanentlyDenied = false)
        assertEquals(ScanState.PERMISSION_DENIED, viewModel.uiState.value.scanState)
        assertFalse(viewModel.uiState.value.showSettingsAction)

        viewModel.startScan(hasPermission = false)
        viewModel.onPermissionResult(granted = false, permanentlyDenied = true)
        assertEquals(ScanState.PERMISSION_BLOCKED, viewModel.uiState.value.scanState)
        assertTrue(viewModel.uiState.value.showSettingsAction)
    }

    @Test
    fun `late permission grant after returning to generate is ignored`() = runTest {
        val viewModel = viewModel(ControlledProcessor())
        viewModel.selectTab(QrTab.SCAN)
        viewModel.startScan(hasPermission = false)
        viewModel.selectTab(QrTab.GENERATE)

        viewModel.onPermissionResult(granted = true, permanentlyDenied = false)

        assertEquals(QrTab.GENERATE, viewModel.uiState.value.selectedTab)
        assertEquals(ScanState.NOT_STARTED, viewModel.uiState.value.scanState)
        assertFalse(viewModel.uiState.value.cameraRequested)
    }

    @Test
    fun `permission result outside an active request is ignored`() = runTest {
        val viewModel = viewModel(ControlledProcessor())
        viewModel.selectTab(QrTab.SCAN)

        viewModel.onPermissionResult(granted = true, permanentlyDenied = false)

        assertEquals(ScanState.NOT_STARTED, viewModel.uiState.value.scanState)
        assertFalse(viewModel.uiState.value.cameraRequested)
    }

    @Test
    fun `permission grant starts camera and ready begins scanning`() = runTest {
        val viewModel = viewModel(ControlledProcessor())
        viewModel.selectTab(QrTab.SCAN)
        viewModel.startScan(hasPermission = false)

        viewModel.onPermissionResult(granted = true, permanentlyDenied = false)
        assertEquals(ScanState.STARTING_CAMERA, viewModel.uiState.value.scanState)
        assertTrue(viewModel.uiState.value.cameraRequested)

        viewModel.onCameraReady()
        assertEquals(ScanState.SCANNING, viewModel.uiState.value.scanState)
    }

    @Test
    fun `camera error remains retryable`() = runTest {
        val viewModel = viewModel(ControlledProcessor())
        viewModel.selectTab(QrTab.SCAN)
        viewModel.startScan(hasPermission = true)
        viewModel.onCameraError()

        assertEquals(ScanState.CAMERA_ERROR, viewModel.uiState.value.scanState)
        assertFalse(viewModel.uiState.value.cameraRequested)

        viewModel.startScan(hasPermission = true)
        assertEquals(ScanState.STARTING_CAMERA, viewModel.uiState.value.scanState)
        assertTrue(viewModel.uiState.value.cameraRequested)
    }

    @Test
    fun `switching to generate immediately requests camera stop`() = runTest {
        val viewModel = viewModel(ControlledProcessor())
        viewModel.selectTab(QrTab.SCAN)
        viewModel.startScan(hasPermission = true)
        viewModel.onCameraReady()

        viewModel.selectTab(QrTab.GENERATE)

        assertEquals(QrTab.GENERATE, viewModel.uiState.value.selectedTab)
        assertFalse(viewModel.uiState.value.cameraRequested)
        assertEquals(ScanState.NOT_STARTED, viewModel.uiState.value.scanState)
    }

    @Test
    fun `cancel work makes scan session reject a late result`() = runTest {
        val viewModel = viewModel(ControlledProcessor())
        viewModel.selectTab(QrTab.SCAN)
        viewModel.startScan(hasPermission = true)
        viewModel.onCameraReady()

        viewModel.cancelWork()
        viewModel.onScanResult("late")

        assertNull(viewModel.uiState.value.scanResult)
        assertEquals(ScanState.NOT_STARTED, viewModel.uiState.value.scanState)
        assertFalse(viewModel.uiState.value.cameraRequested)
    }

    private fun kotlinx.coroutines.test.TestScope.viewModel(processor: QrProcessor) =
        QrToolViewModel(processor, StandardTestDispatcher(testScheduler))

    private fun assertCompletionBoundaryInvalidation(
        processor: ControlledProcessor,
        invalidate: (QrToolViewModel) -> Unit,
    ) {
        val executor = Executors.newSingleThreadExecutor()
        val dispatcher = executor.asCoroutineDispatcher()
        val validationReached = CountDownLatch(1)
        val releasePublication = CountDownLatch(1)
        val invalidationFinished = CountDownLatch(1)
        val viewModel = QrToolViewModel(processor, dispatcher).apply {
            afterGenerationValidationForTest = {
                validationReached.countDown()
                check(releasePublication.await(5, TimeUnit.SECONDS))
            }
        }
        try {
            viewModel.updateInput("old")
            viewModel.generate()
            processor.completeSuccess()
            assertTrue(validationReached.await(5, TimeUnit.SECONDS))

            val invalidator = Thread {
                invalidate(viewModel)
                invalidationFinished.countDown()
            }.apply { start() }
            waitUntilBlockedOrFinished(invalidator, invalidationFinished)
            releasePublication.countDown()
            invalidator.join(5_000)
            assertFalse(invalidator.isAlive)
            executor.shutdown()
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))

            assertNull(viewModel.uiState.value.generated)
        } finally {
            releasePublication.countDown()
            dispatcher.close()
            executor.shutdownNow()
        }
    }

    private fun waitUntilBlockedOrFinished(thread: Thread, finished: CountDownLatch) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (thread.state != Thread.State.BLOCKED && finished.count != 0L) {
            check(System.nanoTime() < deadline) { "Invalidation neither blocked nor completed" }
            Thread.yield()
        }
    }

    private class ControlledProcessor(
        private val ignoreCancellation: Boolean = false,
    ) : QrProcessor {
        private val result = CompletableDeferred<QrResult<QrMatrix>>()
        var generateCalls = 0
        var cancelled = false

        override suspend fun generate(request: QrGenerateRequest): QrResult<QrMatrix> {
            generateCalls++
            return try {
                result.await()
            } catch (exception: CancellationException) {
                cancelled = true
                if (!ignoreCancellation) throw exception
                withContext(NonCancellable) { result.await() }
            }
        }

        fun complete(value: QrResult<QrMatrix>) = result.complete(value)

        fun completeSuccess() = complete(QrResult.Success(QrMatrix.of(1, booleanArrayOf(true))))

        fun completeExceptionally(exception: Throwable) = result.completeExceptionally(exception)

        override suspend fun decode(frame: QrLuminanceFrame): QrResult<QrDecoded> =
            QrResult.Failure(QrError.DECODING_FAILED)

        override fun safeHttpUri(value: String): URI? = null
    }

}
