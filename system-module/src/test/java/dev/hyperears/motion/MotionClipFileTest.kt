package dev.hyperears.motion

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MotionClipFileTest {
    @get:Rule val folder = TemporaryFolder()

    private fun box(type: String, payload: Int = 8, large: Boolean = false): ByteArray =
        ByteArrayOutputStream().apply {
            DataOutputStream(this).use {
                it.writeInt(if (large) 1 else payload + 8)
                it.writeBytes(type)
                if (large) it.writeLong(payload + 16L)
                it.write(ByteArray(payload))
            }
        }.toByteArray()

    private fun complete(bytes: ByteArray) =
        completeMotionClip(folder.newFile().also { it.writeBytes(bytes) })

    private val header = box("ftyp")
    private val track = box("moov")
    private val data = box("mdat", large = true)

    @Test fun recognizesMuxerLayoutAndFastStart() {
        assertTrue(complete(header + box("free", 0) + data + track))
        assertTrue(complete(header + track + box("mdat")))
    }

    @Test fun requiresHeaderMovieAndNonemptyMedia() {
        assertFalse(complete(data + track))
        assertFalse(complete(header + data))
        assertFalse(complete(header + track + box("mdat", 0)))
        assertFalse(complete(header + box("moov", 0) + data))
    }

    @Test fun rejectsShortOrInconsistentBoxes() {
        val clip = header + track + data
        assertFalse(complete(clip.copyOf(clip.size - 1)))
        assertFalse(complete(clip + 0.toByte()))
        assertFalse(complete(clip + ByteArray(8)))
        assertFalse(complete(header + track + data.copyOf(12)))
        assertFalse(complete(clip + box("free", 512_000)))
    }
}
