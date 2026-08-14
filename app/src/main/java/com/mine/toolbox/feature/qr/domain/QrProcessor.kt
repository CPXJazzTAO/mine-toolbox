package com.mine.toolbox.feature.qr.domain

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.net.IDN
import java.net.URI
import java.util.EnumMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

interface QrProcessor {
    suspend fun generate(request: QrGenerateRequest): QrResult<QrMatrix>

    suspend fun decode(frame: QrLuminanceFrame): QrResult<QrDecoded>

    fun safeHttpUri(value: String): URI?
}

class DefaultQrProcessor internal constructor(
    private val afterDecode: () -> Unit = {},
) : QrProcessor {
    override suspend fun generate(request: QrGenerateRequest): QrResult<QrMatrix> {
        if (request.text.codePointCount(0, request.text.length) > MAX_CODE_POINTS) {
            return QrResult.Failure(QrError.INPUT_TOO_LONG)
        }

        return try {
            currentCoroutineContext().ensureActive()
            val bitMatrix = QRCodeWriter().encode(
                request.text,
                BarcodeFormat.QR_CODE,
                MINIMUM_MATRIX_SIZE,
                MINIMUM_MATRIX_SIZE,
                encodeHints,
            )
            val modules = BooleanArray(bitMatrix.width * bitMatrix.height)
            for (y in 0 until bitMatrix.height) {
                currentCoroutineContext().ensureActive()
                for (x in 0 until bitMatrix.width) {
                    modules[y * bitMatrix.width + x] = bitMatrix[x, y]
                }
            }
            QrResult.Success(QrMatrix.of(bitMatrix.width, modules))
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            QrResult.Failure(QrError.ENCODING_FAILED)
        }
    }

    override suspend fun decode(frame: QrLuminanceFrame): QrResult<QrDecoded> = try {
        currentCoroutineContext().ensureActive()
        val copiedLuminance = ByteArray(frame.luminance.size)
        for (y in 0 until frame.height) {
            currentCoroutineContext().ensureActive()
            frame.luminance.copyInto(
                copiedLuminance,
                destinationOffset = y * frame.width,
                startIndex = y * frame.width,
                endIndex = (y + 1) * frame.width,
            )
        }
        val result = QRCodeReader().decode(
            BinaryBitmap(HybridBinarizer(FrameLuminanceSource(frame.width, frame.height, copiedLuminance))),
            decodeHints,
        )
        afterDecode()
        currentCoroutineContext().ensureActive()
        QrResult.Success(QrDecoded(result.text))
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: Exception) {
        QrResult.Failure(QrError.DECODING_FAILED)
    }

    override fun safeHttpUri(value: String): URI? {
        if (value.any { it.isISOControl() }) return null
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        if (uri.scheme?.lowercase() !in HTTP_SCHEMES || uri.userInfo != null) {
            return null
        }
        if (!uri.host.isNullOrEmpty()) {
            return uri.takeIf { isCanonicalHttpUri(it) }
        }

        val authority = uri.rawAuthority ?: return null
        if ('@' in authority) return null
        val portSeparator = authority.lastIndexOf(':')
        val host = authority.substring(0, portSeparator.takeIf { it > 0 } ?: authority.length)
        val port = if (portSeparator > 0) {
            authority.substring(portSeparator + 1).toIntOrNull() ?: return null
        } else {
            -1
        }
        if (host.isEmpty() || (portSeparator > 0 && port !in 0..65_535)) return null
        val asciiHost = runCatching { IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES) }.getOrNull() ?: return null
        return runCatching {
            URI(uri.scheme.lowercase(), null, asciiHost, port, uri.path, uri.query, uri.fragment)
        }.getOrNull()?.takeIf { isCanonicalHttpUri(it) }
    }

    private fun isCanonicalHttpUri(uri: URI): Boolean =
        uri.scheme?.lowercase() in HTTP_SCHEMES &&
            !uri.host.isNullOrEmpty() &&
            uri.userInfo == null &&
            uri.port in VALID_PORT_RANGE &&
            uri.isAbsolute

    private class FrameLuminanceSource(
        width: Int,
        height: Int,
        private val luminance: ByteArray,
    ) : LuminanceSource(width, height) {

        override fun getRow(y: Int, row: ByteArray?): ByteArray {
            val result = row?.takeIf { it.size >= width } ?: ByteArray(width)
            luminance.copyInto(
                result,
                destinationOffset = 0,
                startIndex = y * width,
                endIndex = (y + 1) * width,
            )
            return result
        }

        override fun getMatrix(): ByteArray = luminance.copyOf()
    }

    private companion object {
        const val MAX_CODE_POINTS = 2_000
        const val MINIMUM_MATRIX_SIZE = 1
        val HTTP_SCHEMES = setOf("http", "https")
        val VALID_PORT_RANGE = -1..65_535
        val encodeHints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java).apply {
            put(EncodeHintType.CHARACTER_SET, "UTF-8")
            put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M)
            put(EncodeHintType.MARGIN, 4)
        }
        val decodeHints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
            put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
            put(DecodeHintType.CHARACTER_SET, "UTF-8")
        }
    }
}
