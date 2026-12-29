package dev.hyperears.ui.about

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

internal fun avatarUrl(id: Long) = "https://avatars.githubusercontent.com/u/$id?s=128&v=4"

@Composable
internal fun DirectoryStyle.Avatar(person: Contribution) {
    val context = LocalContext.current
    val id = person.githubId
    val thumbnail by produceState(Thumbnails.memory.get(id), id) {
        withContext(Dispatchers.IO) {
            Thumbnails.load(context.cacheDir, id) { value = it }
        }
    }
    Box(
        Modifier.size(AvatarSize).clip(CircleShape).background(ink.copy(alpha = 0.06f)),
        contentAlignment = Alignment.Center,
    ) {
        val image = thumbnail
        if (image == null) Label(person.login.take(1).uppercase(), style = title, color = secondary)
        else Image(image.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}

/** Only visible profile rows request a thumbnail. The disk cache also works offline. */
private object Thumbnails {
    private const val LIMIT = 128 * 1024
    private val validity = TimeUnit.DAYS.toMillis(7)
    private val retry = TimeUnit.MINUTES.toMillis(5)
    val memory = LruCache<Long, Bitmap>(12)
    private val retryAfter = LruCache<Long, Long>(48)
    private val locks = Array(4) { Mutex() }

    suspend fun load(directory: File, id: Long, display: (Bitmap) -> Unit) {
        // A given account always uses the same lock, even during overlapping page transitions.
        locks[(id % locks.size).toInt()].withLock {
            val file = File(directory, "avatars/$id")
            val cached = memory.get(id) ?: file.takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) }
            val now = System.currentTimeMillis()
            if (cached != null) {
                memory.put(id, cached)
                display(cached)
                if (now - file.lastModified() in 0 until validity) return
            }
            if ((retryAfter.get(id) ?: 0L) > now) return
            retryAfter.put(id, now + retry)
            try {
                val data = download(id) ?: return
                val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size) ?: return
                memory.put(id, bitmap)
                display(bitmap)
                val target = AtomicFile(file)
                val stream = target.startWrite()
                try {
                    stream.write(data)
                    target.finishWrite(stream)
                } catch (e: IOException) {
                    target.failWrite(stream)
                    throw e
                }
            } catch (_: IOException) {
                // A stale thumbnail stays visible when offline.
            } catch (_: SecurityException) {
                // Network access can be disabled for the application.
            }
        }
    }

    private fun download(id: Long): ByteArray? {
        val request = URL(avatarUrl(id)).openConnection() as HttpURLConnection
        return try {
            request.instanceFollowRedirects = false
            request.connectTimeout = 4000
            request.readTimeout = 5000
            request.setRequestProperty("User-Agent", "HyperEars")
            if (request.responseCode != HttpURLConnection.HTTP_OK || request.contentLength > LIMIT) return null
            request.inputStream.use { it.readNBytes(LIMIT + 1).takeIf { data -> data.size <= LIMIT } }
        } finally {
            request.disconnect()
        }
    }
}
