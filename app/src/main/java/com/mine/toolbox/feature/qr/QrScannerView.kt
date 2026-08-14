package com.mine.toolbox.feature.qr

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.mine.toolbox.feature.qr.domain.DefaultQrProcessor
import com.mine.toolbox.feature.qr.domain.QrDecoded
import com.mine.toolbox.feature.qr.domain.QrLuminanceFrame
import com.mine.toolbox.feature.qr.domain.QrProcessor
import com.mine.toolbox.feature.qr.domain.QrResult
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException

enum class QrScannerError { CAMERA_UNAVAILABLE, PROCESSING_FAILED }

internal interface ScannerFrame : AutoCloseable {
    fun toLuminanceFrame(): QrLuminanceFrame
}

internal interface CameraBinder {
    fun bind(analyzer: (ScannerFrame) -> Unit, onReady: () -> Unit, onError: (QrScannerError) -> Unit)
    fun unbind()
}

internal class QrScannerSession(
    private val analysisExecutor: Executor,
    private val decode: suspend (QrLuminanceFrame) -> QrResult<QrDecoded>,
    private val onResult: (String) -> Unit,
    private val onError: (QrScannerError) -> Unit,
    private val binder: CameraBinder? = null,
) {
    private val accepting = AtomicBoolean(false)
    private val resultDelivered = AtomicBoolean(false)
    private val sessionGeneration = AtomicLong(0)
    val isAcceptingFrames: Boolean get() = accepting.get()

    fun start(onReady: () -> Unit = {}) {
        val generation = sessionGeneration.incrementAndGet()
        resultDelivered.set(false)
        accepting.set(true)
        binder?.bind(
            ::analyze,
            { if (accepting.get() && generation == sessionGeneration.get()) onReady() },
            { if (accepting.get() && generation == sessionGeneration.get()) onError(it) },
        ) ?: onReady()
    }

    fun analyze(frame: ScannerFrame) {
        if (!accepting.get() || resultDelivered.get()) {
            frame.close()
            return
        }
        val generation = sessionGeneration.get()
        val task = Runnable {
            try {
                if (!accepting.get() || resultDelivered.get() || generation != sessionGeneration.get()) return@Runnable
                when (val result = runBlocking { decode(frame.toLuminanceFrame()) }) {
                    is QrResult.Success -> if (
                        accepting.get() && generation == sessionGeneration.get() &&
                        resultDelivered.compareAndSet(false, true)
                    ) {
                        accepting.set(false)
                        onResult(result.value.text)
                    }
                    is QrResult.Failure -> Unit
                }
            } catch (_: CancellationException) {
                // Cancellation ends only the captured analysis; it is never a camera error.
            } catch (_: Exception) {
                if (accepting.get() && generation == sessionGeneration.get()) {
                    onError(QrScannerError.PROCESSING_FAILED)
                }
            } finally {
                frame.close()
            }
        }
        try {
            analysisExecutor.execute(task)
        } catch (_: Exception) {
            frame.close()
            if (accepting.get() && generation == sessionGeneration.get()) {
                onError(QrScannerError.PROCESSING_FAILED)
            }
        }
    }

    fun stop() {
        sessionGeneration.incrementAndGet()
        accepting.set(false)
        binder?.unbind()
    }

    fun dispose() = stop()
}

class QrFrameConverter {
    fun convert(
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int = 1,
        cropLeft: Int = 0,
        cropTop: Int = 0,
        cropRight: Int = width,
        cropBottom: Int = height,
        rotationDegrees: Int = 0,
        bytes: ByteArray,
    ): QrLuminanceFrame {
        require(width > 0 && height > 0 && rowStride > 0 && pixelStride > 0)
        require(cropLeft in 0 until cropRight && cropRight <= width)
        require(cropTop in 0 until cropBottom && cropBottom <= height)
        require(rotationDegrees in setOf(0, 90, 180, 270))
        val cropWidth = cropRight - cropLeft
        val cropHeight = cropBottom - cropTop
        val source = ByteArray(cropWidth * cropHeight)
        for (y in 0 until cropHeight) {
            for (x in 0 until cropWidth) {
                val index = (cropTop + y) * rowStride + (cropLeft + x) * pixelStride
                require(index in bytes.indices) { "Invalid Y-plane layout" }
                source[y * cropWidth + x] = bytes[index]
            }
        }
        if (rotationDegrees == 0) return QrLuminanceFrame(cropWidth, cropHeight, source)
        val outWidth = if (rotationDegrees == 90 || rotationDegrees == 270) cropHeight else cropWidth
        val outHeight = if (rotationDegrees == 90 || rotationDegrees == 270) cropWidth else cropHeight
        val rotated = ByteArray(source.size)
        for (y in 0 until cropHeight) for (x in 0 until cropWidth) {
            val (outX, outY) = when (rotationDegrees) {
                90 -> cropHeight - 1 - y to x
                180 -> cropWidth - 1 - x to cropHeight - 1 - y
                else -> y to cropWidth - 1 - x
            }
            rotated[outY * outWidth + outX] = source[y * cropWidth + x]
        }
        return QrLuminanceFrame(outWidth, outHeight, rotated)
    }
}

internal class ImageProxyFrame(
    private val image: ImageProxy,
    private val converter: QrFrameConverter,
) : ScannerFrame {
    private val closed = AtomicBoolean(false)
    override fun toLuminanceFrame(): QrLuminanceFrame {
        val plane = image.planes.firstOrNull() ?: error("Missing Y plane")
        val buffer = plane.buffer.duplicate()
        buffer.rewind()
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val crop = image.cropRect
        return converter.convert(
            width = image.width,
            height = image.height,
            rowStride = plane.rowStride,
            pixelStride = plane.pixelStride,
            cropLeft = crop.left,
            cropTop = crop.top,
            cropRight = crop.right,
            cropBottom = crop.bottom,
            rotationDegrees = image.imageInfo.rotationDegrees,
            bytes = bytes,
        )
    }
    override fun close() {
        if (closed.compareAndSet(false, true)) {
            image.close()
        }
    }
}

private class CameraXBinder(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val previewView: PreviewView,
    private val analysisExecutor: Executor,
) : CameraBinder {
    private var provider: ProcessCameraProvider? = null
    private val bindGeneration = AtomicLong(0)
    override fun bind(analyzer: (ScannerFrame) -> Unit, onReady: () -> Unit, onError: (QrScannerError) -> Unit) {
        val generation = bindGeneration.incrementAndGet()
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (generation != bindGeneration.get()) return@addListener
            try {
                val cameraProvider = future.get().also { provider = it }
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { useCase -> useCase.setAnalyzer(analysisExecutor) { analyzer(ImageProxyFrame(it, QrFrameConverter())) } }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                onReady()
            } catch (_: Exception) {
                onError(QrScannerError.CAMERA_UNAVAILABLE)
            }
        }, ContextCompat.getMainExecutor(context))
    }
    override fun unbind() {
        bindGeneration.incrementAndGet()
        provider?.unbindAll()
    }
}

@Composable
fun QrScannerView(
    active: Boolean,
    onReady: () -> Unit,
    onResult: (String) -> Unit,
    onError: (QrScannerError) -> Unit,
    modifier: Modifier = Modifier,
    processor: QrProcessor = remember { DefaultQrProcessor() },
) {
    QrScannerView(active, onReady, onResult, onError, modifier, processor, QrScannerDependencies.Default)
}

internal class QrScannerDependencies(
    val previewViewFactory: (Context) -> PreviewView,
    val executorFactory: () -> ExecutorService,
    val binderFactory: (Context, LifecycleOwner, PreviewView, Executor) -> CameraBinder,
) {
    companion object {
        val Default = QrScannerDependencies(
            previewViewFactory = ::PreviewView,
            executorFactory = { Executors.newSingleThreadExecutor() },
            binderFactory = ::CameraXBinder,
        )
    }
}

@Composable
internal fun QrScannerView(
    active: Boolean,
    onReady: () -> Unit,
    onResult: (String) -> Unit,
    onError: (QrScannerError) -> Unit,
    modifier: Modifier,
    processor: QrProcessor,
    dependencies: QrScannerDependencies,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentReady by rememberUpdatedState(onReady)
    val currentResult by rememberUpdatedState(onResult)
    val currentError by rememberUpdatedState(onError)
    val executor = remember(dependencies) { dependencies.executorFactory() }
    val previewView = remember(context, dependencies) { dependencies.previewViewFactory(context) }
    val binder = remember(context, lifecycleOwner, previewView, dependencies) {
        dependencies.binderFactory(context, lifecycleOwner, previewView, executor)
    }
    val session = remember(processor, binder) {
        QrScannerSession(executor, processor::decode, { currentResult(it) }, { currentError(it) }, binder)
    }

    AndroidView(factory = { previewView }, modifier = modifier)
    DisposableEffect(active, lifecycleOwner, session) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (active) session.start { currentReady() }
                Lifecycle.Event.ON_STOP -> session.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (active && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            session.start { currentReady() }
        } else if (!active) {
            session.stop()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            session.dispose()
        }
    }
    DisposableEffect(executor) {
        onDispose { executor.shutdown() }
    }
}
