import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WasiTest {
    @Test
    fun stdinLineReaderReadsMultipleLinesAcrossChunks() {
        val chunks = ArrayDeque(listOf("Hel", "lo\nwor", "ld\n").map(String::encodeToByteArray))
        StdinLineReader.reset()

        assertEquals("Hello", StdinLineReader.readlnOrNull { chunks.removeFirstOrNull() })
        assertEquals("world", StdinLineReader.readlnOrNull { chunks.removeFirstOrNull() })
        assertNull(StdinLineReader.readlnOrNull { chunks.removeFirstOrNull() })
    }

    @Test
    fun stdinLineReaderTrimsCrLfAndFlushesLastLineOnEof() {
        val chunks = ArrayDeque(listOf("first\r\nsecond".encodeToByteArray()))
        StdinLineReader.reset()

        assertEquals("first", StdinLineReader.readlnOrNull { chunks.removeFirstOrNull() })
        assertEquals("second", StdinLineReader.readlnOrNull { chunks.removeFirstOrNull() })
        assertNull(StdinLineReader.readlnOrNull { chunks.removeFirstOrNull() })
    }

    @Test
    fun stdinLineReaderReconstructsUtf8CharactersSplitAcrossChunks() {
        val chunks = ArrayDeque(
            listOf(
                byteArrayOf(0xC3.toByte()),
                byteArrayOf(0xA9.toByte(), '\n'.code.toByte()),
            )
        )
        StdinLineReader.reset()

        assertEquals("é", StdinLineReader.readlnOrNull { chunks.removeFirstOrNull() })
        assertNull(StdinLineReader.readlnOrNull { chunks.removeFirstOrNull() })
    }

    @Test
    fun readlnOrNullImplReturnsNullAtEof() {
        assertNull(readlnOrNullImpl { null })
    }
}