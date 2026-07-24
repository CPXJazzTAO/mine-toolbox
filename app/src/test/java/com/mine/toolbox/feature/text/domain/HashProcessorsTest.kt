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

    @Test
    fun `hashes unicode with utf8 bytes`() {
        assertOutput(TextOperation.MD5, "你好", "7eca689f0d3389d9dea66ae112e5cfd7")
        assertOutput(TextOperation.SHA1, "你好", "440ee0853ad1e99f962b63e459ef992d7c211722")
        assertOutput(TextOperation.SHA256, "你好", "670d9743542cae3ea7ebe36af56bd53648b0a1126162e78d81a32934a711302e")
        assertOutput(TextOperation.SHA512, "你好", "5232181bc0d9888f5c9746e410b4740eb461706ba5dacfbc93587cecfc8d068bac7737e92870d6745b11a25e9cd78b55f4ffc706f73cfcae5345f1b53fb8f6b5")
    }

    private fun assertOutput(operation: TextOperation, input: String, expected: String) {
        assertEquals(
            TextResult.Success(expected),
            processor.processBlocking(TextRequest(operation, input)),
        )
    }
}
