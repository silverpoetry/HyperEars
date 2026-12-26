package dev.hyperears.hook

import android.content.ContentProvider
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.CursorWrapper
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import dev.hyperears.bridge.ModuleRuntimeGate
import dev.hyperears.settings.HeadsetAppearance
import org.json.JSONObject
import java.io.File

/** MiLink's DeviceInfo.Icon URI variant, consumed by the device center via the existing query. */
internal object MiLinkDeviceIcon {
    private const val SYSTEM_UI = "com.android.systemui"
    private const val MILINK = "com.milink.service"
    private const val AUTHORITY = "$MILINK.device"
    private const val FILES = "$MILINK.media.fileprovider"
    private const val READ = Intent.FLAG_GRANT_READ_URI_PERMISSION
    private val address = Regex("[0-9A-F]{2}(:[0-9A-F]{2}){5}")

    fun install(hooks: HookContext, icons: () -> Map<String, String>) {
        val query = hooks.findMethod(
            "com.miui.circulate.device.service.DeviceControlProvider", "query",
            Uri::class.java, Array<String>::class.java, String::class.java, Array<String>::class.java, String::class.java,
        )
        hooks.hookAfter(query) {
            val cursor = result as? MatrixCursor ?: return@hookAfter
            val snapshot = icons()
            if (snapshot.isEmpty() || ModuleRuntimeGate.paused || (args[0] as? Uri)?.authority != AUTHORITY) return@hookAfter
            val caller = runCatching { (instance as ContentProvider).callingPackage }.getOrNull()
            if (caller == SYSTEM_UI || caller == MILINK) result = withIcons(cursor, snapshot)
        }
    }

    /** Keep non-headsets, unrelated devices and ambiguous identities exactly as supplied. */
    fun select(type: String?, id: String?, mac: String?, icons: Map<String, String>): String? {
        if (type != "headset" && type != "third_headset") return null
        val primary = id?.uppercase()?.takeIf(address::matches)
        val secondary = mac?.uppercase()?.takeIf(address::matches)
        if (primary != null && secondary != null && primary != secondary) return null
        return icons[primary ?: secondary ?: return null]
    }

    fun withIcons(cursor: MatrixCursor, snapshot: Map<String, String>): Cursor {
        val icon = cursor.getColumnIndex("icon")
        val type = cursor.getColumnIndex("deviceType")
        val id = cursor.getColumnIndex("id")
        val mac = cursor.getColumnIndex("mac")
        if (icon < 0 || type < 0 || id < 0) return cursor

        // CursorWindow reads this wrapper, including across Binder. No database or host object is mutated.
        return object : CursorWrapper(cursor) {
            private var lastRow = -1
            private var lastIcon: String? = null

            private fun replacement(index: Int): String? {
                if (index != icon) return null
                if (cursor.position != lastRow) {
                    lastIcon = select(
                        cursor.getString(type), cursor.getString(id),
                        if (mac >= 0) cursor.getString(mac) else null, snapshot,
                    )
                    lastRow = cursor.position
                }
                return lastIcon
            }

            override fun getString(columnIndex: Int): String? = replacement(columnIndex) ?: super.getString(columnIndex)
            override fun getType(columnIndex: Int): Int =
                if (replacement(columnIndex) != null) Cursor.FIELD_TYPE_STRING else super.getType(columnIndex)
            override fun isNull(columnIndex: Int): Boolean = replacement(columnIndex) == null && super.isNull(columnIndex)
        }
    }

    /** Serial worker only. Files are immutable across color changes and contain no device identifiers. */
    fun publish(context: Context, appearance: HeadsetAppearance, bitmap: Bitmap, keep: Set<String>): String {
        val directory = File(context.cacheDir, "hyperears-icons-v1")
        check(directory.isDirectory || directory.mkdirs())
        val file = File(directory, filename(appearance))
        if (file.length() == 0L) {
            val tmp = File.createTempFile("icon-", ".pending", directory)
            try {
                tmp.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                check(tmp.renameTo(file))
            } finally {
                tmp.delete()
            }
        }
        val uri = FileProvider.getUriForFile(context, FILES, file)
        context.grantUriPermission(SYSTEM_UI, uri, READ)
        file.setLastModified(System.currentTimeMillis())
        directory.listFiles().orEmpty().filter { it != file && it.name !in keep }
            .sortedByDescending(File::lastModified).drop(3).forEach {
                runCatching { context.revokeUriPermission(SYSTEM_UI, FileProvider.getUriForFile(context, FILES, it), READ) }
                it.delete()
            }
        return JSONObject().put("t", 3).put("d", uri.toString()).toString()
    }

    fun filename(appearance: HeadsetAppearance): String =
        "${appearance.artwork.headset.value}-${appearance.finish.storageKey.removePrefix("#")}.png"

    fun notify(context: Context, address: String) {
        context.contentResolver.notifyChange(Uri.withAppendedPath("content://$AUTHORITY/device".toUri(), address), null, 0)
    }
}
