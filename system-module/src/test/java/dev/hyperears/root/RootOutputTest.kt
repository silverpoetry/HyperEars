package dev.hyperears.root

import java.io.StringReader
import org.junit.Assert.*
import org.junit.Test

class RootOutputTest {
    @Test
    fun outputNeverNeedsTheWholeStreamInMemory() {
        assertEquals("", StringReader("").readTail(8))
        assertEquals("abcd", StringReader("abcd").readTail(4))
        val tail = StringReader("x".repeat(90_000) + "最后一行").readTail(12)
        assertEquals("[Earlier output omitted]\nxxxxxxxx最后一行", tail)
        assertEquals("[Earlier output omitted]\nABC", StringReader("😀ABC").readTail(4))
    }
}
