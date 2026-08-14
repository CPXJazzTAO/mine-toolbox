package com.mine.toolbox.feature.qr.domain

data class QrGenerateRequest(
    val text: String,
)

data class QrLuminanceFrame(
    val width: Int,
    val height: Int,
    val luminance: ByteArray,
) {
    init {
        require(width > 0)
        require(height > 0)
        require(luminance.size == width * height)
    }
}

data class QrMatrix private constructor(
    val size: Int,
    private val modules: BooleanArray,
) {
    init {
        require(size > 0)
        require(modules.size == size * size)
    }

    operator fun get(x: Int, y: Int): Boolean {
        require(x in 0 until size)
        require(y in 0 until size)
        return modules[y * size + x]
    }

    fun copyModules(): BooleanArray = modules.copyOf()

    companion object {
        fun of(size: Int, modules: BooleanArray): QrMatrix = QrMatrix(size, modules.copyOf())
    }
}

data class QrDecoded(
    val text: String,
)

sealed interface QrResult<out T> {
    data class Success<T>(val value: T) : QrResult<T>

    data class Failure(val error: QrError) : QrResult<Nothing>
}

enum class QrError {
    INPUT_TOO_LONG,
    ENCODING_FAILED,
    DECODING_FAILED,
}

fun <T> QrResult<T>.getOrThrow(): T = when (this) {
    is QrResult.Success -> value
    is QrResult.Failure -> throw IllegalStateException(error.name)
}
