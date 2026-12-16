package dev.wristbridge.link

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Largest frame accepted on the bulk channel; a 16 KiB file chunk plus headroom. */
private const val MAX_STREAM_FRAME = 1 shl 20

fun writeFrame(out: OutputStream, frame: Frame) {
    out.write(frame.encode())
    out.flush()
}

/** Blocks until one whole frame has been read. */
fun readFrame(input: InputStream): Frame {
    val header = input.readExactly(5)
    val length = (header[1].toLong() and 0xFF) or ((header[2].toLong() and 0xFF) shl 8) or
        ((header[3].toLong() and 0xFF) shl 16) or ((header[4].toLong() and 0xFF) shl 24)
    if (length > MAX_STREAM_FRAME) throw IOException("frame too large: $length")
    return Frame(header[0].toInt() and 0xFF, input.readExactly(length.toInt()))
}

private fun InputStream.readExactly(n: Int): ByteArray {
    val out = ByteArray(n)
    var read = 0
    while (read < n) {
        val r = read(out, read, n - read)
        if (r < 0) throw EOFException("bulk channel closed")
        read += r
    }
    return out
}
