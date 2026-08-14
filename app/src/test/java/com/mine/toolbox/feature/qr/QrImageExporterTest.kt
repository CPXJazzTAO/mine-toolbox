package com.mine.toolbox.feature.qr

import com.mine.toolbox.feature.qr.domain.QrGenerateRequest
import com.mine.toolbox.feature.qr.domain.QrLuminanceFrame
import com.mine.toolbox.feature.qr.domain.DefaultQrProcessor
import com.mine.toolbox.feature.qr.domain.getOrThrow
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.imageio.ImageIO
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrImageExporterTest {
    private val exporter = QrImageExporter()

    @Test
    fun png_is_1024_square_opaque_white_and_decodable() = runTest {
        val text = "工具箱 QR https://example.com"
        val matrix = DefaultQrProcessor().generate(QrGenerateRequest(text)).getOrThrow()
        val output = ByteArrayOutputStream()

        assertTrue(exporter.writePng(matrix, output) is QrExportResult.Success)

        val image = ImageIO.read(ByteArrayInputStream(output.toByteArray()))
        assertEquals(1024, image.width)
        assertEquals(1024, image.height)
        assertFalse(image.colorModel.hasAlpha())
        assertEquals(0xFFFFFF, image.getRGB(0, 0) and 0xFFFFFF)
        val luminance = ByteArray(image.width * image.height) { index ->
            val rgb = image.getRGB(index % image.width, index / image.width)
            (((rgb shr 16) and 0xff) * 299 / 1000 +
                ((rgb shr 8) and 0xff) * 587 / 1000 +
                (rgb and 0xff) * 114 / 1000).toByte()
        }
        val decoded = DefaultQrProcessor().decode(
            QrLuminanceFrame(image.width, image.height, luminance),
        ).getOrThrow()
        assertEquals(text, decoded.text)
    }

    @Test
    fun write_failure_is_typed_and_stream_is_closed() = runTest {
        val matrix = DefaultQrProcessor().generate(QrGenerateRequest("failure")).getOrThrow()
        val output = ThrowingOutputStream()

        val result = exporter.writePng(matrix, output)

        assertEquals(QrExportError.WRITE_FAILED, (result as QrExportResult.Failure).error)
        assertTrue(output.closed)
    }

    @Test
    fun cancellation_is_never_converted_to_export_failure() = runTest {
        val matrix = DefaultQrProcessor().generate(QrGenerateRequest("cancel")).getOrThrow()

        org.junit.Assert.assertThrows(CancellationException::class.java) {
            exporter.writePng(matrix, CancellingOutputStream())
        }
    }

    private class ThrowingOutputStream : java.io.OutputStream() {
        var closed = false
        override fun write(b: Int) = throw IOException("expected")
        override fun close() { closed = true }
    }

    private class CancellingOutputStream : java.io.OutputStream() {
        override fun write(b: Int): Unit = throw CancellationException("cancelled")
    }
}
