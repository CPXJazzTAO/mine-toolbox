package com.mine.toolbox.feature.qr

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class QrFrameConverterTest {
    private val converter = QrFrameConverter()

    @Test
    fun extracts_luma_with_row_padding() {
        val frame = converter.convert(
            width = 2, height = 2, rowStride = 4, pixelStride = 1,
            bytes = byteArrayOf(1, 2, 9, 9, 3, 4, 9, 9),
        )
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), frame.luminance)
    }

    @Test
    fun extracts_luma_with_pixel_stride_and_crop() {
        val frame = converter.convert(
            width = 4, height = 3, rowStride = 8, pixelStride = 2,
            cropLeft = 1, cropTop = 1, cropRight = 4, cropBottom = 3,
            bytes = byteArrayOf(
                1, 99, 2, 99, 3, 99, 4, 99,
                5, 99, 6, 99, 7, 99, 8, 99,
                9, 99, 10, 99, 11, 99, 12, 99,
            ),
        )
        assertEquals(3, frame.width)
        assertEquals(2, frame.height)
        assertArrayEquals(byteArrayOf(6, 7, 8, 10, 11, 12), frame.luminance)
    }

    @Test
    fun rotates_cropped_luma_clockwise_without_reading_past_buffer() {
        val frame = converter.convert(
            width = 3, height = 2, rowStride = 4, pixelStride = 1,
            cropLeft = 0, cropTop = 0, cropRight = 3, cropBottom = 2,
            rotationDegrees = 90,
            bytes = byteArrayOf(1, 2, 3, 99, 4, 5, 6),
        )
        assertEquals(2, frame.width)
        assertEquals(3, frame.height)
        assertArrayEquals(byteArrayOf(4, 1, 5, 2, 6, 3), frame.luminance)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejects_plane_metadata_that_would_read_past_buffer() {
        converter.convert(
            width = 2, height = 2, rowStride = 4, pixelStride = 2,
            bytes = byteArrayOf(1, 0, 2, 0, 3),
        )
    }
}
