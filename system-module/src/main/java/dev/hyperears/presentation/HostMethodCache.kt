package dev.hyperears.presentation

import android.content.Context
import android.os.Build
import dev.hyperears.BuildConfig
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.lang.reflect.Method
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.CheckedOutputStream
import org.luckypray.dexkit.wrap.DexMethod

internal enum class HostOperation {
    MILINK_SETTINGS, OWNERSHIP, AIRPODS_STATE, LEGACY_HINT, REQUEST_FLAG, DETAIL_NOTIFICATION,
}

/**
 * Positive DEX results in the host's private code cache. One complete group per operation.
 * Readers never wait on a hit. On a cold start only one host process builds a given group.
 */
internal class HostMethodCache(
    private val directory: File,
    private val stamp: String,
    private val loader: ClassLoader,
) {
    var hits = 0
        private set

    fun resolve(
        operation: HostOperation,
        valid: (List<Method>) -> Boolean,
        discover: () -> List<Method>,
    ): List<Method> {
        val file = File(directory, operation.name)
        restore(file, valid)?.let { return it }
        return synchronized(operation) {
            val channel = runCatching {
                if (!directory.isDirectory) directory.mkdirs()
                RandomAccessFile(File(directory, "${operation.name}.lock"), "rw").channel
            }.getOrNull() ?: return@synchronized discover()
            channel.use {
                val lock = runCatching { channel.lock() }.getOrNull() ?: return@use discover()
                lock.use {
                    restore(file, valid) ?: discover().also { methods ->
                        if (methods.size in 1..MAX_METHODS) runCatching { save(file, methods) }
                    }
                }
            }
        }
    }

    private fun restore(file: File, valid: (List<Method>) -> Boolean): List<Method>? = runCatching {
        if (file.length() !in 1..MAX_BYTES) return null
        val crc = CRC32()
        val descriptors = DataInputStream(CheckedInputStream(file.inputStream().buffered(), crc)).use { input ->
            if (input.readUTF() != stamp || input.readUTF() != file.name) return null
            val count = input.readUnsignedByte()
            if (count !in 1..MAX_METHODS) return null
            val entries = List(count) { input.readUTF() }
            val checksum = crc.value
            if (input.readLong() != checksum || input.read() != -1) return null
            entries
        }
        val methods = descriptors.map { descriptor ->
            DexMethod(descriptor).getMethodInstance(loader).apply {
                require(DexMethod(this).toString() == descriptor)
                isAccessible = true
            }
        }
        if (!valid(methods)) return null
        hits++
        methods
    }.getOrNull()

    private fun save(file: File, methods: List<Method>) {
        val temp = File(directory, "${file.name}.tmp")
        try {
            val crc = CRC32()
            DataOutputStream(CheckedOutputStream(temp.outputStream().buffered(), crc)).use { output ->
                output.writeUTF(stamp)
                output.writeUTF(file.name)
                output.writeByte(methods.size)
                methods.forEach { output.writeUTF(DexMethod(it).toString()) }
                output.writeLong(crc.value)
            }
            if (temp.length() <= MAX_BYTES) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            temp.delete()
        }
    }

    companion object {
        // Bump when changing the meaning of a matcher, including between maintenance builds.
        private const val SCHEMA = 1
        private const val MAX_METHODS = 16
        private const val MAX_BYTES = 32_768L

        @Suppress("DEPRECATION")
        fun open(context: Context, loader: ClassLoader): HostMethodCache? = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val apk = File(context.applicationInfo.sourceDir)
            val stamp = listOf(
                SCHEMA, BuildConfig.VERSION_CODE, Build.FINGERPRINT, context.packageName,
                info.longVersionCode, info.lastUpdateTime, apk.path, apk.length(), apk.lastModified(),
            ).joinToString("|")
            HostMethodCache(File(context.codeCacheDir, "hyperears-methods"), stamp, loader)
        }.getOrNull()
    }
}
