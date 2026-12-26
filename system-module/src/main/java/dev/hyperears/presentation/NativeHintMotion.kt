package dev.hyperears.presentation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.os.SystemClock
import dev.hyperears.hook.ModuleLog
import dev.hyperears.motion.MotionClipCache
import dev.hyperears.motion.ClipRequest
import dev.hyperears.settings.HeadsetAppearance
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Only the connected headset notification requests these movies. The host owns playback and grants. */
internal class NativeHintMotion(
    private val context: Context,
    private val resolve: (String) -> Uri?,
) {
    private val published = ConcurrentHashMap<ClipRequest, Map<String, Uri>>()
    private val pending = ConcurrentHashMap.newKeySet<ClipRequest>()
    private val worker = ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS, LinkedBlockingQueue()) { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "HyperEars-motion")
    }
    private val cache by lazy {
        MotionClipCache(File(context.filesDir, "my_internal_files/$FOLDER"), ::evict)
    }
    @Volatile private var retryAfter = 0L

    private fun NativeHeadsetProjection.request() = ClipRequest.from(HeadsetAppearance(artwork, finish), singleBattery)

    fun ready(state: NativeHeadsetProjection): Map<String, Uri> =
        state.request()?.let(published::get).orEmpty()

    fun prepare(state: NativeHeadsetProjection) {
        val request = state.request() ?: return
        if (published.containsKey(request) || SystemClock.elapsedRealtime() < retryAfter ||
            pending.size >= 4 || !pending.add(request)) return
        worker.execute {
            try {
                cache.prepare(request)
                // Publish a split pair in one step. The host helper grants read access to SystemUI.
                published[request] = request.slots.associate { slot ->
                    val file = checkNotNull(cache.lookup(request, slot.hostName))
                    val uri = checkNotNull(resolve("$FOLDER/${file.nameWithoutExtension}"))
                    check(uri.scheme == "content" && uri.lastPathSegment == file.name)
                    slot.hostName to uri
                }
                ModuleLog.debug("NativeHint", "motion ready shape=${request.shape} slots=${request.slots.size}")
            } catch (failure: Throwable) {
                retryAfter = SystemClock.elapsedRealtime() + 60_000
                ModuleLog.warn("NativeHint", "motion unavailable, keeping built-in icons", failure)
            } finally {
                pending.remove(request)
            }
        }
    }

    private fun evict(file: File) {
        for ((request, slots) in published) {
            if (slots.values.none { it.lastPathSegment == file.name }) continue
            published.remove(request)
            slots.values.forEach {
                runCatching { context.revokeUriPermission("com.android.systemui", it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
        }
    }

    private companion object {
        const val FOLDER = "hyperears"
    }
}
