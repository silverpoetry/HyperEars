package dev.hyperears.motion

import android.media.MediaExtractor
import android.media.MediaFormat
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.settings.HeadsetAppearance
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/** Observed slots for showConnectToastForAirPods on Bluetooth extension 17. */
internal enum class ClipSlot(val hostName: String, val side: Float) {
    PAIR("single_battery_head", 0f),
    LEFT("earphone_left_inear", -1f),
    RIGHT("earphone_right_inear", 1f),
}

@ConsistentCopyVisibility
internal data class ClipRequest private constructor(
    val shape: HeadsetShape,
    val rgb: Int,
    val singleBattery: Boolean,
) {
    val key get() = "clip-v3-${shape.name.lowercase()}-${rgb.toString(16).padStart(6, '0')}"
    val slots get() = if (singleBattery) combined else split
    val hasBand get() = shape == HeadsetShape.OVER_EAR || shape == HeadsetShape.NECKBAND

    companion object {
        private val combined = listOf(ClipSlot.PAIR)
        private val split = listOf(ClipSlot.LEFT, ClipSlot.RIGHT)

        fun from(appearance: HeadsetAppearance, singleBattery: Boolean): ClipRequest? {
            val shape = HeadsetShape.fromArtwork(appearance.artwork.headset) ?: return null
            // A single physical band cannot split across two independent ear slots.
            return ClipRequest(shape, appearance.finish.swatch and 0xffffff, singleBattery)
                .takeUnless { !it.singleBattery && it.hasBand }
        }
    }
}

/** Only validated media is published. Both sides of a split pair become available together. */
internal class MotionClipCache(
    private val directory: File,
    private val onEvict: (File) -> Unit = {},
) {
    private val ready = ConcurrentHashMap<ClipRequest, Map<String, File>>()

    /** No waiting, disk or encoding on the connection path. A miss leaves the host result alone. */
    fun lookup(request: ClipRequest, hostName: String, deviceId: String? = null): File? =
        if (deviceId == null) ready[request]?.get(hostName) else null

    /** Run only on a serial background worker. */
    fun prepare(request: ClipRequest) {
        if (ready.containsKey(request)) return
        if (!directory.exists()) check(directory.mkdirs())
        directory.listFiles().orEmpty().filter {
            it.name.startsWith("clip-") && it.extension == "pending"
        }.forEach { it.delete() }
        val files = request.slots.associate { slot ->
            val file = File(directory, "${request.key}-${slot.name.lowercase()}.mp4")
            if (!valid(file)) {
                val tmp = File.createTempFile("clip-", ".pending", directory)
                try {
                    ClipEncoder.encode(tmp, request, slot, EDGE)
                    check(valid(tmp)) { "Incomplete clip" }
                    Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } finally {
                    tmp.delete()
                }
            }
            file.setLastModified(System.currentTimeMillis())
            slot.hostName to file
        }
        ready[request] = files
        trim(request.key)
    }

    private fun trim(currentKey: String) {
        val groups = directory.listFiles().orEmpty().filter {
            it.name.startsWith("clip-v") && it.extension == "mp4"
        }.groupBy { it.name.substringBeforeLast('-') }
        val old = groups.keys.filter { it != currentKey }.sortedByDescending { key ->
            groups.getValue(key).maxOf { it.lastModified() }
        }.drop(CAPACITY - 1)
        for (key in old) {
            ready.keys.filter { it.key == key }.forEach { ready.remove(it) }
            groups.getValue(key).forEach {
                onEvict(it)
                it.delete()
            }
        }
    }

    private fun valid(file: File): Boolean {
        if (!file.isFile || file.length() !in 1..512_000L) return false
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.path)
            val track = extractor.getTrackFormat(0)
            extractor.selectTrack(0)
            var count = 0
            while (extractor.sampleTime >= 0 && count <= ClipEncoder.FRAMES) {
                val expected = count * 1_000_000L / ClipEncoder.FPS
                if (abs(extractor.sampleTime - expected) > 500) return false
                count++
                extractor.advance()
            }
            track.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_VIDEO_AVC &&
                track.getInteger(MediaFormat.KEY_WIDTH) == EDGE && track.getInteger(MediaFormat.KEY_HEIGHT) == EDGE &&
                count == ClipEncoder.FRAMES
        } catch (_: Exception) {
            false
        } finally {
            extractor.release()
        }
    }

    private companion object {
        const val EDGE = 132
        const val CAPACITY = 3
    }
}
