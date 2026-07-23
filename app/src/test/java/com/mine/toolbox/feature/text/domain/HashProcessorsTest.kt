package com.mine.toolbox.feature.text.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class HashProcessorsTest {
    private val processor = DefaultTextProcessor()

    @Test
    fun `hashes utf8 bytes with lowercase hex`() {
        assertOutput(TextOperation.MD5, "abc", "900150983cd24fb0d6963f7d28e17f72")
        assertOutput(TextOperation.SHA1, "abc", "a9993e364706816aba3e25717850c26c9cd0d89d")
        assertOutput(TextOperation.SHA256, "abc", "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        assertOutput(TextOperation.SHA512, "abc", "ddaf35a193617abacc417349ae20413112e6fa4e89a97ea20a9eeee64b55d39a2192992a274fc1a836ba3c23a3feebbd454d4423643ce80e2a9ac94fa54ca49f")
    }

    private fun assertOutput(operation: TextOperation, input: String, expected: String) {
        assertEquals(
            TextResult.Success(expected),
            processor.process(TextRequest(operation, input)),
        )
    }
}
