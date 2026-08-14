package com.mine.toolbox.feature.qr

import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.media.Image
import androidx.activity.compose.setContent
import androidx.camera.core.ImageProxy
import androidx.camera.core.ImmutableImageInfo
import androidx.camera.core.impl.TagBundle
import androidx.camera.view.PreviewView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mine.toolbox.MainActivity
import com.mine.toolbox.feature.qr.domain.QrDecoded
import com.mine.toolbox.feature.qr.domain.QrError
import com.mine.toolbox.feature.qr.domain.QrGenerateRequest
import com.mine.toolbox.feature.qr.domain.QrLuminanceFrame
import com.mine.toolbox.feature.qr.domain.QrMatrix
import com.mine.toolbox.feature.qr.domain.QrProcessor
import com.mine.toolbox.feature.qr.domain.QrResult
import java.nio.ByteBuffer
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QrScannerLifecycleTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val directExecutor = Executor { it.run() }
    private val frameData = QrLuminanceFrame(1, 1, byteArrayOf(1))

    @Test
    fun success_accepts_first_result_and_closes_every_frame_once() {
        val results = mutableListOf<String>()
        val session = QrScannerSession(directExecutor, { QrResult.Success(QrDecoded("first")) }, results::add, {})
        val first = FakeFrame(frameData)
        val duplicate = FakeFrame(frameData)

        session.start()
        session.analyze(first)
        session.analyze(duplicate)

        assertEquals(listOf("first"), results)
        assertEquals(1, first.closeCount)
        assertEquals(1, duplicate.closeCount)
    }

    @Test
    fun no_result_and_exception_are_sanitized_and_close_once() {
        val errors = mutableListOf<QrScannerError>()
        val noResult = FakeFrame(frameData)
        val throwing = FakeFrame(frameData)
        val noResultSession = QrScannerSession(directExecutor, { QrResult.Failure(QrError.DECODING_FAILED) }, {}, errors::add)
        val throwingSession = QrScannerSession(directExecutor, { throw IllegalStateException("secret payload") }, {}, errors::add)

        noResultSession.start()
        noResultSession.analyze(noResult)
        throwingSession.start()
        throwingSession.analyze(throwing)

        assertEquals(1, noResult.closeCount)
        assertEquals(1, throwing.closeCount)
        assertEquals(listOf(QrScannerError.PROCESSING_FAILED), errors)
    }

    @Test
    fun inactive_stop_and_dispose_unbind_and_reject_late_frames() {
        val binder = FakeBinder()
        val session = QrScannerSession(directExecutor, { QrResult.Success(QrDecoded("late")) }, {}, {}, binder)
        val inactive = FakeFrame(frameData)

        session.start()
        assertTrue(session.isAcceptingFrames)
        session.stop()
        session.analyze(inactive)
        session.dispose()

        assertFalse(session.isAcceptingFrames)
        assertEquals(2, binder.unbindCount)
        assertEquals(1, inactive.closeCount)
    }

    @Test
    fun new_active_session_resets_first_result_gate() {
        val results = mutableListOf<String>()
        val session = QrScannerSession(directExecutor, { QrResult.Success(QrDecoded("value")) }, results::add, {})

        session.start()
        session.analyze(FakeFrame(frameData))
        session.stop()
        session.start()
        session.analyze(FakeFrame(frameData))

        assertEquals(listOf("value", "value"), results)
    }

    @Test
    fun frame_queued_by_old_session_is_closed_without_publishing_after_restart() {
        val executor = HoldingExecutor()
        val results = mutableListOf<String>()
        val session = QrScannerSession(executor, { QrResult.Success(QrDecoded("stale")) }, results::add, {})
        val stale = FakeFrame(frameData)

        session.start()
        session.analyze(stale)
        session.stop()
        session.start()
        executor.runPending()

        assertTrue(results.isEmpty())
        assertEquals(1, stale.closeCount)
    }

    @Test
    fun rejected_analysis_is_closed_once_and_reports_sanitized_error() {
        val frame = FakeFrame(frameData)
        val errors = mutableListOf<QrScannerError>()
        val session = QrScannerSession(Executor { throw RejectedExecutionException("secret") }, { QrResult.Failure(QrError.DECODING_FAILED) }, {}, errors::add)

        session.start()
        session.analyze(frame)

        assertEquals(1, frame.closeCount)
        assertEquals(listOf(QrScannerError.PROCESSING_FAILED), errors)
    }

    @Test
    fun readiness_from_a_stopped_binding_is_ignored() {
        val binder = DeferredBinder()
        var readyCount = 0
        val session = QrScannerSession(directExecutor, { QrResult.Failure(QrError.DECODING_FAILED) }, {}, {}, binder)

        session.start { readyCount++ }
        session.stop()
        binder.signalReady()

        assertEquals(0, readyCount)
    }

    @Test
    fun old_decode_exception_and_cancellation_do_not_report_to_new_session() {
        listOf<Throwable>(IllegalStateException("secret"), CancellationException("cancelled")).forEach { failure ->
            val started = CountDownLatch(1)
            val release = CountDownLatch(1)
            val finished = CountDownLatch(1)
            val errors = mutableListOf<QrScannerError>()
            val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
            val session = QrScannerSession(executor, {
                started.countDown()
                release.await(5, TimeUnit.SECONDS)
                throw failure
            }, {}, errors::add)

            session.start()
            session.analyze(FakeFrame(frameData) { finished.countDown() })
            assertTrue(started.await(5, TimeUnit.SECONDS))
            session.stop()
            session.start()
            release.countDown()
            assertTrue(finished.await(5, TimeUnit.SECONDS))

            assertTrue(errors.isEmpty())
            executor.shutdownNow()
        }
    }

    @Test
    fun rejected_executor_from_old_generation_does_not_report_to_new_session() {
        val errors = mutableListOf<QrScannerError>()
        lateinit var session: QrScannerSession
        val executor = Executor {
            session.stop()
            session.start()
            throw RejectedExecutionException("old work")
        }
        session = QrScannerSession(executor, { QrResult.Failure(QrError.DECODING_FAILED) }, {}, errors::add)

        session.start()
        session.analyze(FakeFrame(frameData))

        assertTrue(errors.isEmpty())
    }

    @Test
    fun mounted_view_unbinds_on_active_false() {
        val harness = mountScanner()
        val before = harness.binder.unbindCount

        composeRule.runOnIdle { harness.active.value = false }
        composeRule.waitForIdle()

        assertTrue(harness.binder.unbindCount > before)
    }

    @Test
    fun mounted_view_unbinds_on_lifecycle_stop() {
        val harness = mountScanner()
        val before = harness.binder.unbindCount

        composeRule.runOnIdle { harness.owner.event(Lifecycle.Event.ON_STOP) }

        assertTrue(harness.binder.unbindCount > before)
    }

    @Test
    fun mounted_view_dispose_unbinds_removes_observer_and_shuts_executor() {
        val harness = mountScanner()
        val before = harness.binder.unbindCount

        composeRule.runOnIdle { harness.show.value = false }
        composeRule.waitForIdle()
        val afterDispose = harness.binder.unbindCount
        assertTrue(afterDispose > before)
        assertTrue(harness.executor.isShutdown)

        composeRule.runOnIdle { harness.owner.event(Lifecycle.Event.ON_STOP) }
        assertEquals(afterDispose, harness.binder.unbindCount)
    }

    @Test
    fun mounted_view_closes_underlying_image_once_on_every_analysis_path() {
        val errors = mutableListOf<QrScannerError>()
        val results = mutableListOf<String>()
        val processor = object : QrProcessor {
            override suspend fun generate(request: QrGenerateRequest): QrResult<QrMatrix> = error("unused")
            override suspend fun decode(frame: QrLuminanceFrame): QrResult<QrDecoded> = when (frame.luminance[0].toInt()) {
                1 -> QrResult.Failure(QrError.DECODING_FAILED)
                2 -> throw IllegalStateException("secret")
                else -> QrResult.Success(QrDecoded("ok"))
            }
            override fun safeHttpUri(value: String) = null
        }
        val harness = mountScanner(processor, results::add, errors::add)
        val noResult = FakeImageProxy(1)
        val exception = FakeImageProxy(2)
        val success = FakeImageProxy(3)
        val inactive = FakeImageProxy(4)

        harness.binder.submit(noResult)
        harness.binder.submit(exception)
        harness.binder.submit(success)
        composeRule.runOnIdle { harness.active.value = false }
        harness.binder.submit(inactive)

        assertEquals(1, noResult.closeCount)
        assertEquals(1, exception.closeCount)
        assertEquals(1, success.closeCount)
        assertEquals(1, inactive.closeCount)
        assertEquals(listOf("ok"), results)
        assertEquals(listOf(QrScannerError.PROCESSING_FAILED), errors)
    }

    private class FakeFrame(private val data: QrLuminanceFrame, private val afterClose: () -> Unit = {}) : ScannerFrame {
        var closeCount = 0
        override fun toLuminanceFrame(): QrLuminanceFrame = data
        override fun close() { closeCount++; afterClose() }
    }

    private class FakeBinder : CameraBinder {
        var unbindCount = 0
        override fun bind(analyzer: (ScannerFrame) -> Unit, onReady: () -> Unit, onError: (QrScannerError) -> Unit) = onReady()
        override fun unbind() { unbindCount++ }
    }

    private class HoldingExecutor : Executor {
        private var pending: Runnable? = null
        override fun execute(command: Runnable) { pending = command }
        fun runPending() { pending?.run(); pending = null }
    }

    private class DeferredBinder : CameraBinder {
        private var ready: (() -> Unit)? = null
        override fun bind(analyzer: (ScannerFrame) -> Unit, onReady: () -> Unit, onError: (QrScannerError) -> Unit) { ready = onReady }
        override fun unbind() = Unit
        fun signalReady() = ready?.invoke()
    }

    private fun mountScanner(
        processor: QrProcessor = fixedProcessor(),
        onResult: (String) -> Unit = {},
        onError: (QrScannerError) -> Unit = {},
    ): ScannerHarness {
        val owner = TestOwner()
        composeRule.runOnIdle {
            owner.event(Lifecycle.Event.ON_CREATE)
            owner.event(Lifecycle.Event.ON_START)
        }
        val binder = ComposeBinder()
        val executor = DirectExecutorService()
        val active = mutableStateOf(true)
        val show = mutableStateOf(true)
        val dependencies = QrScannerDependencies(
            previewViewFactory = ::PreviewView,
            executorFactory = { executor },
            binderFactory = { _, _, _, _ -> binder },
        )
        composeRule.activity.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                if (show.value) QrScannerView(active.value, {}, onResult, onError, androidx.compose.ui.Modifier, processor, dependencies)
            }
        }
        composeRule.waitForIdle()
        assertTrue(binder.bindCount > 0)
        return ScannerHarness(owner, binder, executor, active, show)
    }

    private fun fixedProcessor() = object : QrProcessor {
        override suspend fun generate(request: QrGenerateRequest): QrResult<QrMatrix> = error("unused")
        override suspend fun decode(frame: QrLuminanceFrame) = QrResult.Failure(QrError.DECODING_FAILED)
        override fun safeHttpUri(value: String) = null
    }

    private data class ScannerHarness(
        val owner: TestOwner,
        val binder: ComposeBinder,
        val executor: DirectExecutorService,
        val active: androidx.compose.runtime.MutableState<Boolean>,
        val show: androidx.compose.runtime.MutableState<Boolean>,
    )

    private class TestOwner : LifecycleOwner {
        private val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle = registry
        fun event(event: Lifecycle.Event) = registry.handleLifecycleEvent(event)
    }

    private class ComposeBinder : CameraBinder {
        var bindCount = 0
        var unbindCount = 0
        private var analyzer: ((ScannerFrame) -> Unit)? = null
        override fun bind(analyzer: (ScannerFrame) -> Unit, onReady: () -> Unit, onError: (QrScannerError) -> Unit) {
            bindCount++
            this.analyzer = analyzer
            onReady()
        }
        override fun unbind() { unbindCount++ }
        fun submit(image: FakeImageProxy) {
            val frame = ImageProxyFrame(image, QrFrameConverter())
            val target = analyzer
            if (target == null) frame.close() else target(frame)
        }
    }

    private class DirectExecutorService : AbstractExecutorService() {
        private var stopped = false
        override fun shutdown() { stopped = true }
        override fun shutdownNow(): MutableList<Runnable> { stopped = true; return mutableListOf() }
        override fun isShutdown() = stopped
        override fun isTerminated() = stopped
        override fun awaitTermination(timeout: Long, unit: TimeUnit) = stopped
        override fun execute(command: Runnable) {
            if (stopped) throw RejectedExecutionException()
            command.run()
        }
    }

    private class FakeImageProxy(value: Int) : ImageProxy {
        private var crop = Rect(0, 0, 1, 1)
        private val plane = object : ImageProxy.PlaneProxy {
            override fun getRowStride() = 1
            override fun getPixelStride() = 1
            override fun getBuffer(): ByteBuffer = ByteBuffer.wrap(byteArrayOf(value.toByte()))
        }
        var closeCount = 0
        override fun close() { closeCount++ }
        override fun getCropRect() = Rect(crop)
        override fun setCropRect(rect: Rect?) { crop = rect?.let(::Rect) ?: Rect(0, 0, 1, 1) }
        override fun getFormat() = ImageFormat.YUV_420_888
        override fun getHeight() = 1
        override fun getWidth() = 1
        override fun getPlanes() = arrayOf(plane)
        override fun getImageInfo() = ImmutableImageInfo.create(TagBundle.emptyBundle(), 0L, 0, Matrix(), 0)
        override fun getImage(): Image? = null
    }
}
