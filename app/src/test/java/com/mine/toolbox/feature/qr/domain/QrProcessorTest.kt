package com.mine.toolbox.feature.qr.domain

import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.LuminanceSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
        assertTrue(processor.generate(QrGenerateRequest("🧰".repeat(2000))) is QrResult.Success)
        assertEquals(
            QrError.INPUT_TOO_LONG,
            (processor.generate(QrGenerateRequest("🧰".repeat(2001))) as QrResult.Failure).error,
        )
    }

    @Test
    fun only_complete_http_links_are_openable() {
        assertEquals("https", processor.safeHttpUri("https://例子.测试/a")?.scheme)
        listOf(
            "example.com",
            "javascript:alert(1)",
            "https://ok.example\ntext",
            "tel:1",
            "https://user@ok.example",
            "https:///missing-host",
        )
            .forEach { assertNull(processor.safeHttpUri(it)) }
    }

    private fun independentDecode(matrix: QrMatrix): String {
        val source = MatrixLuminanceSource(matrix)
        return MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source))).text
    }
}

private class MatrixLuminanceSource(
    private val matrix: QrMatrix,
) : LuminanceSource(matrix.size, matrix.size) {
    override fun getRow(y: Int, row: ByteArray?): ByteArray {
        val result = row?.takeIf { it.size >= width } ?: ByteArray(width)
        for (x in 0 until width) {
            result[x] = if (matrix[x, y]) 0 else 0xFF.toByte()
        }
        return result
    }

    override fun getMatrix(): ByteArray = ByteArray(width * height).also { result ->
        for (y in 0 until height) {
            for (x in 0 until width) {
                result[y * width + x] = if (matrix[x, y]) 0 else 0xFF.toByte()
            }
        }
    }
}
