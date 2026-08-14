package com.mine.toolbox.feature.qr

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.mine.toolbox.feature.qr.domain.QrMatrix
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import kotlinx.coroutines.CancellationException

enum class QrExportError { WRITE_FAILED }

sealed interface QrExportResult<out T> {
    data class Success<T>(val value: T) : QrExportResult<T>
    data class Failure(val error: QrExportError) : QrExportResult<Nothing>
}

class QrImageExporter {
    fun writePng(matrix: QrMatrix, output: OutputStream): QrExportResult<Unit> = try {
        output.use { stream ->
            stream.write(PNG_SIGNATURE)
            val header = ByteArrayOutputStream().apply {
                writeInt(OUTPUT_SIZE)
                writeInt(OUTPUT_SIZE)
                write(byteArrayOf(8, 2, 0, 0, 0))
            }.toByteArray()
            stream.writeChunk("IHDR", header)

            val compressed = ByteArrayOutputStream()
            DeflaterOutputStream(compressed).use { deflater ->
                val scale = (OUTPUT_SIZE / matrix.size).coerceAtLeast(1)
                val rendered = matrix.size * scale
                val inset = (OUTPUT_SIZE - rendered) / 2
                val row = ByteArray(1 + OUTPUT_SIZE * 3)
                for (y in 0 until OUTPUT_SIZE) {
                    row[0] = 0
                    for (x in 0 until OUTPUT_SIZE) {
                        val moduleX = (x - inset) / scale
                        val moduleY = (y - inset) / scale
                        val black = x >= inset && y >= inset && x < inset + rendered &&
                            y < inset + rendered && matrix[moduleX, moduleY]
                        val value: Byte = if (black) 0 else 0xff.toByte()
                        val offset = 1 + x * 3
                        row[offset] = value
                        row[offset + 1] = value
                        row[offset + 2] = value
                    }
                    deflater.write(row)
                }
            }
            stream.writeChunk("IDAT", compressed.toByteArray())
            stream.writeChunk("IEND", byteArrayOf())
        }
        QrExportResult.Success(Unit)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        QrExportResult.Failure(QrExportError.WRITE_FAILED)
    }

    fun createShareFile(context: Context, matrix: QrMatrix): QrExportResult<Uri> {
        val directory = File(context.cacheDir, SHARE_DIRECTORY)
        val file = File(directory, SHARE_FILE)
        return try {
            directory.mkdirs()
            directory.listFiles()?.forEach { candidate ->
                if (candidate != file) candidate.delete()
            }
            when (writePng(matrix, file.outputStream())) {
                is QrExportResult.Failure -> {
                    file.delete()
                    QrExportResult.Failure(QrExportError.WRITE_FAILED)
                }
                is QrExportResult.Success -> QrExportResult.Success(
                    FileProvider.getUriForFile(context, "${context.packageName}.qr-files", file),
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            file.delete()
            QrExportResult.Failure(QrExportError.WRITE_FAILED)
        }
    }

    private fun OutputStream.writeChunk(type: String, data: ByteArray) {
        writeInt(data.size)
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        write(typeBytes)
        write(data)
        val crc = CRC32().apply { update(typeBytes); update(data) }.value.toInt()
        writeInt(crc)
    }

    private fun OutputStream.writeInt(value: Int) {
        write(byteArrayOf((value ushr 24).toByte(), (value ushr 16).toByte(), (value ushr 8).toByte(), value.toByte()))
    }

    companion object {
        const val OUTPUT_SIZE = 1024
        private const val SHARE_DIRECTORY = "qr-share"
        private const val SHARE_FILE = "qr-code.png"
        private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
    }
}
