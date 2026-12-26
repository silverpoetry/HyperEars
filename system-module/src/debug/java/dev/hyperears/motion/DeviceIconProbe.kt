package dev.hyperears.motion

import android.database.Cursor
import android.database.CursorWindow
import android.database.CrossProcessCursorWrapper
import android.database.MatrixCursor
import dev.hyperears.hook.MiLinkDeviceIcon
import org.json.JSONObject

/** Check Android's cross-process cursor path on an emulator without running MiLink or SystemUI. */
object DeviceIconProbe {
    @JvmStatic
    fun main(args: Array<String>) {
        val first = "AB:00:00:00:00:01"
        val second = "AB:00:00:00:00:02"
        val uri = "content://com.milink.service.media.fileprovider/share/hyperears-icons-v1/headset_clip-BLUE.png"
        val icon = JSONObject().put("t", 3).put("d", uri).toString()
        val stock = "original"
        val cursor = MatrixCursor(arrayOf("deviceType", "id", "mac", "icon", "battery"))
        cursor.addRow(arrayOf<Any?>("headset", first, "", null, 83))
        cursor.addRow(arrayOf<Any?>("headset", second, second, stock, 92))
        cursor.addRow(arrayOf<Any?>("speaker", first, first, stock, 39))
        cursor.addRow(arrayOf<Any?>("third_headset", "opaque", first, stock, 55))
        cursor.addRow(arrayOf<Any?>("headset", first, second, stock, 28))
        val wrapper = MiLinkDeviceIcon.withIcons(cursor, mapOf(first to icon))
        wrapper.use {
            CursorWindow("test").use { window ->
                CrossProcessCursorWrapper(it).fillWindow(0, window)
                check(window.numRows == 5 && it.position == -1)
                check(window.getType(0, 3) == Cursor.FIELD_TYPE_STRING && window.getString(0, 3) == icon)
                check(window.getLong(0, 4) == 83L && window.getString(0, 1) == first)
                check(window.getString(3, 3) == icon)
                for (other in listOf(1, 2, 4)) check(window.getString(other, 3) == stock)
                check(cursor.moveToFirst() && cursor.isNull(3))
                check(!it.isNull(3) && it.getString(3) == icon)
            }
        }
        check(cursor.isClosed)
        MatrixCursor(arrayOf("deviceType", "mac", "icon")).use {
            it.addRow(arrayOf("headset", first, stock))
            val projected = MiLinkDeviceIcon.withIcons(it, mapOf(first to icon))
            check(projected.moveToFirst() && projected.getString(2) == icon)
        }
        MatrixCursor(arrayOf("id")).use { check(MiLinkDeviceIcon.withIcons(it, mapOf(first to icon)) === it) }
        println("DeviceIconProbe: mixed rows, null icon, original cursor, partial projections OK")
    }
}
