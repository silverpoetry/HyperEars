package dev.hyperears.motion

import java.io.File
import java.io.RandomAccessFile

/**
 * MediaMuxer writes a seekable MP4. Only our versioned files reach this check, after
 * ClipEncoder has counted the samples and finalized the track. The Bluetooth process
 * cannot rely on the system extractor service. Check the box boundaries locally.
 */
internal fun completeMotionClip(file: File): Boolean {
    if (file.length() !in 24L..512_000L) return false
    return runCatching {
        RandomAccessFile(file, "r").use { input ->
            val length = input.length()
            var offset = 0L
            var movie = false
            var data = false
            while (offset < length) {
                val size = input.readInt().toLong() and 0xffffffffL
                val type = input.readInt()
                if (offset == 0L && type != FTYP) return false
                val bytes = if (size == 1L) input.readLong() else size
                val header = input.filePointer - offset
                if (bytes < header || bytes > length - offset) return false
                if (type == MOOV && bytes > header) movie = true
                if (type == MDAT && bytes > header) data = true
                offset += bytes
                input.seek(offset)
            }
            movie && data
        }
    }.getOrDefault(false)
}

private const val FTYP = 0x66747970
private const val MOOV = 0x6d6f6f76
private const val MDAT = 0x6d646174
