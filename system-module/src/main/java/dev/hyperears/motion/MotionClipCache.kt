package dev.hyperears.motion

import dev.hyperears.settings.HeadsetAppearance
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap

/** Observed slots for showConnectToastForAirPods on Bluetooth extension 17. */
internal enum class ClipSlot(val hostName: String, val side: Float) {
    PAIR("single_battery_head", 0f),
    LEFT("earphone_left_inear", -1f),
    RIGHT("earphone_right_inear", 1f),
}

@ConsistentCopyVisibility
internal data class ClipRequest private constructor(
    val model: HeadsetModel,
    val singleBattery: Boolean,
) {
    val key get() = "clip-v7-${model.shape.name.lowercase()}-${model.finish.storageKey.removePrefix("#").lowercase()}"
    val fps get() = if (model.hasBand) 60 else 30
    val frameCount get() = if (model.hasBand) 61 else 45
    val slots get() = if (singleBattery) combined else split

    companion object {
        private val combined = listOf(ClipSlot.PAIR)
        private val split = listOf(ClipSlot.LEFT, ClipSlot.RIGHT)

        fun from(appearance: HeadsetAppearance, singleBattery: Boolean): ClipRequest? {
            val model = HeadsetModel.from(appearance) ?: return null
            // A single physical band cannot split across two independent ear slots.
            if (!singleBattery && model.hasBand) return null
            return ClipRequest(model, singleBattery)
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
            if (!completeMotionClip(file)) {
                val tmp = File.createTempFile("clip-", ".pending", directory)
                try {
                    ClipEncoder.encode(tmp, request, slot, EDGE)
                    check(completeMotionClip(tmp)) { "Incomplete clip" }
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

    private companion object {
        const val EDGE = 132
        const val CAPACITY = 3
    }
}
