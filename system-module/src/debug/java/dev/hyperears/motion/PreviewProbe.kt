package dev.hyperears.motion

import android.os.SystemClock
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.settings.HeadsetAppearance
import dev.hyperears.settings.HeadsetFinish
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Standalone check of the shipped encoder and cache. No app component, LSPosed hook, network or exported provider. */
object PreviewProbe {
    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size > 1) { "Expected a directory and [pair:][SHAPE:]PRESET or #RRGGBB" }
        val folder = File(args.first(), "ears-motion")
        val cache = MotionClipCache(folder)
        val serial = Executors.newSingleThreadExecutor()
        try {
            for (arg in args.drop(1)) {
                val color = arg.substringAfterLast(':')
                val shape = arg.removePrefix("pair:").substringBefore(':', "CLIP").let(HeadsetShape::valueOf)
                val finish = requireNotNull(HeadsetFinish.fromStorage(color)) { "Unknown finish $color" }
                val appearance = HeadsetAppearance(shape.artwork, finish)
                val request = checkNotNull(ClipRequest.from(appearance, arg.startsWith("pair:")))
                check(ClipRequest.from(appearance.copy(artwork = HeadsetShape.OVER_EAR.artwork), false) == null)
                val first = request.slots.first().hostName
                val warm = cache.lookup(request, first) != null
                val start = SystemClock.elapsedRealtimeNanos()
                val job = serial.submit { cache.prepare(request) }
                job.get(30, TimeUnit.SECONDS)
                val elapsed = SystemClock.elapsedRealtimeNanos() - start
                val files = request.slots.map { checkNotNull(cache.lookup(request, it.hostName)) }
                check(files.distinct().size == files.size && files.all { it.isFile })
                check(cache.lookup(request, first, "host-model") == null)
                check(cache.lookup(request, "earphone_left_no_inear") == null)
                check(cache.lookup(request, "earphone_right_no_inear") == null)
                for (other in ClipSlot.entries - request.slots.toSet()) {
                    check(cache.lookup(request, other.hostName) == null)
                }
                println("$arg inMemory=$warm ${elapsed / 1e6} ms ${files.sumOf { it.length() }} bytes")
            }
        } finally {
            serial.shutdownNow()
        }
    }
}
