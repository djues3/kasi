@file:OptIn(ExperimentalWasmInterop::class)

import kotlin.wasm.unsafe.MemoryAllocator
import kotlin.wasm.unsafe.UnsafeWasmMemoryApi
import kotlin.wasm.unsafe.withScopedMemoryAllocator


@WasmImport("wasi_snapshot_preview1", "fd_read")
private external fun wasiRawFdRead(
    fd: Int, iovs: Int, iovs_len: Int, nread: Int
): Int

// We need it to run WasmEdge with the _initialize function
@WasmExport
fun dummy() {
}

@OptIn(UnsafeWasmMemoryApi::class)
fun main() {
    println("Enter text (Ctrl+D to exit):")

    while (true) {
        val line = readlnOrNull() ?: break
        println("Wasm received: $line")
    }

    println("Goodbye...")
}

private const val STDIN = 0
private const val READ_BUFFER_SIZE = 64
private const val CR: Byte = '\r'.code.toByte()
private const val LF: Byte = '\n'.code.toByte()
private val stdinReader = StdinLineReader

/**
 * The readln implementation is written in the style of the kotlin stdlib (the JVM version).
 * Of course, the algorithm used in the stdlib is significantly more complex than in this code.
 * The Wasm side matches (again, kind of) what is done in the `println` implementation for `kotlin/wasm-wasi`
 */
fun readln(): String = readlnOrNull() ?: throw RuntimeException("EOF")

fun readlnOrNull(): String? = readlnOrNullImpl(stdinReader::readlnOrNull)

// this effectively only exists for testing purposes.
internal inline fun readlnOrNullImpl(readLine: () -> String?): String? = readLine()

@OptIn(UnsafeWasmMemoryApi::class)
internal fun wasiReadChunk(): ByteArray? = withScopedMemoryAllocator { allocator ->
    wasiReadChunkImpl(allocator)
}

@OptIn(UnsafeWasmMemoryApi::class)
internal fun wasiReadChunkImpl(
    allocator: MemoryAllocator,
    bufferSize: Int = READ_BUFFER_SIZE,
): ByteArray? {
    val bufferPtr = allocator.allocate(bufferSize)
    val scatterPtr = allocator.allocate(8)
    val resultPtr = allocator.allocate(4)

    (scatterPtr + 0).storeInt(bufferPtr.address.toInt())
    (scatterPtr + 4).storeInt(bufferSize)

    val ret = wasiRawFdRead(
        fd = STDIN,
        iovs = scatterPtr.address.toInt(),
        iovs_len = 1,
        nread = resultPtr.address.toInt(),
    )

    check(ret == 0) {
        "WASI fd_read failed with errno: $ret"
    }

    val bytesRead = resultPtr.loadInt()
    if (bytesRead == 0) {
        return null
    }

    val chunk = ByteArray(bytesRead)
    for (i in 0 until bytesRead) {
        chunk[i] = (bufferPtr + i).loadByte()
    }
    return chunk
}


internal object StdinLineReader {
    private var buffer = ByteArray(0)

    fun readlnOrNull(): String? = readlnOrNull(::wasiReadChunk)

    internal fun readlnOrNull(readChunk: () -> ByteArray?): String? {
        while (true) {
            val bufferedLine = pollBufferedLine()
            if (bufferedLine != null) {
                return bufferedLine
            }

            val chunk = readChunk() ?: return flushBuffer()
            buffer += chunk
        }
    }

    private fun pollBufferedLine(): String? {
        val splitIdx = buffer.indexOf(LF)
        if (splitIdx < 0) {
            return null
        }

        val lineEndExclusive = if (splitIdx > 0 && buffer[splitIdx - 1] == CR) splitIdx - 1 else splitIdx
        val line = buffer.copyOfRange(0, lineEndExclusive).decodeToString()
        buffer = buffer.copyOfRange(splitIdx + 1, buffer.size)
        return line
    }

    private fun flushBuffer(): String? {
        if (buffer.isEmpty()) {
            return null
        }

        val remainingLine = buffer.decodeToString()
        buffer = ByteArray(0)
        return remainingLine
    }

    internal fun reset() {
        buffer = ByteArray(0)
    }
}