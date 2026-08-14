package com.mine.toolbox.feature.qr.domain

import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.LuminanceSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.startCoroutine

class QrProcessorTest {
    private val processor = DefaultQrProcessor()

    @Test
    fun unicode_round_trips() = runTest {
        val text = "工具箱 🧰\nhttps://example.com/a?q=1"
        val matrix = processor.generate(QrGenerateRequest(text)).getOrThrow()

        assertEquals(text, independentDecode(matrix))
    }

    @Test
    fun counts_code_points_at_boundary() = runTest {
        assertTrue(processor.generate(QrGenerateRequest("a".repeat(2000))) is QrResult.Success)
        assertEquals(
            QrError.INPUT_TOO_LONG,
            (processor.generate(QrGenerateRequest("🧰".repeat(2001))) as QrResult.Failure).error,
        )
        assertEquals(
            QrError.ENCODING_FAILED,
            (processor.generate(QrGenerateRequest("🧰".repeat(2000))) as QrResult.Failure).error,
        )
    }

    @Test
    fun only_complete_http_links_are_openable() {
        assertEquals("https", processor.safeHttpUri("https://例子.测试/a")?.scheme)
        assertEquals(0, processor.safeHttpUri("https://ok.example:0")?.port)
        assertEquals(65_535, processor.safeHttpUri("https://ok.example:65535")?.port)
        listOf(
            "example.com",
            "javascript:alert(1)",
            "https://ok.example\ntext",
            "tel:1",
            "https://user@ok.example",
            "https:///missing-host",
            "https://ok.example:65536",
            "https://ok.example:99999",
        )
            .forEach { assertNull(processor.safeHttpUri(it)) }
    }

    @Test
    fun decode_observes_cancellation_after_zxing_before_publishing_success() = runTest {
        val matrix = processor.generate(QrGenerateRequest("cancel after decode")).getOrThrow()
        val rendered = MatrixLuminanceSource(matrix)
        val frame = QrLuminanceFrame(rendered.width, rendered.height, rendered.matrix)
        val decodeJob = Job()
        val cancellingProcessor = DefaultQrProcessor { decodeJob.cancel() }
        var outcome: Result<QrResult<QrDecoded>>? = null

        cancellingProcessor::decode.startCoroutine(
            frame,
            object : Continuation<QrResult<QrDecoded>> {
                override val context: CoroutineContext = decodeJob

                override fun resumeWith(result: Result<QrResult<QrDecoded>>) {
                    outcome = result
                }
            }
        )

        assertTrue(decodeJob.isCancelled)
        assertTrue(outcome?.exceptionOrNull() is CancellationException)
    }

    private fun independentDecode(matrix: QrMatrix): String {
        val source = MatrixLuminanceSource(matrix)
        return MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source))).text
    }
}

private class MatrixLuminanceSource(
    private val matrix: QrMatrix,
) : LuminanceSource(renderedSize(matrix), renderedSize(matrix)) {
    override fun getRow(y: Int, row: ByteArray?): ByteArray {
        val result = row?.takeIf { it.size >= width } ?: ByteArray(width)
        for (x in 0 until width) {
            result[x] = luminanceAt(x, y)
        }
        return result
    }

    override fun getMatrix(): ByteArray = ByteArray(width * height).also { result ->
        for (y in 0 until height) {
            for (x in 0 until width) {
                result[y * width + x] = luminanceAt(x, y)
            }
        }
    }

    private fun luminanceAt(x: Int, y: Int): Byte {
        val moduleX = x / MODULE_SCALE - QUIET_ZONE_MODULES
        val moduleY = y / MODULE_SCALE - QUIET_ZONE_MODULES
        return if (moduleX in 0 until matrix.size && moduleY in 0 until matrix.size && matrix[moduleX, moduleY]) {
            0
        } else {
            0xFF.toByte()
        }
    }

    private companion object {
        const val MODULE_SCALE = 8
        const val QUIET_ZONE_MODULES = 4

        fun renderedSize(matrix: QrMatrix): Int =
            (matrix.size + QUIET_ZONE_MODULES * 2) * MODULE_SCALE
    }
}
