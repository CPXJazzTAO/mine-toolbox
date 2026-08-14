package com.mine.toolbox.feature.qr

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mine.toolbox.feature.qr.domain.QrDecoded
import com.mine.toolbox.feature.qr.domain.QrError
import com.mine.toolbox.feature.qr.domain.QrLuminanceFrame
import com.mine.toolbox.feature.qr.domain.QrResult
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QrScannerLifecycleTest {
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

    private class FakeFrame(private val data: QrLuminanceFrame) : ScannerFrame {
        var closeCount = 0
        override fun toLuminanceFrame(): QrLuminanceFrame = data
        override fun close() { closeCount++ }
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
}
