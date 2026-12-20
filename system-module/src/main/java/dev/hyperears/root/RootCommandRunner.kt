package dev.hyperears.root

import dev.hyperears.localization.localizedText

import dev.hyperears.bridge.ModuleContract
import dev.hyperears.integration.ControlAppCatalog
import java.io.Reader
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

enum class RootAction(
    private val titleKey: String,
    private val detailKey: String,
    val command: String,
    val verificationCommand: String,
    val verificationSuccess: (String) -> Boolean,
) {

    RESTART_MILINK(
        titleKey = "restart_milink",
        detailKey = "stop_milink_the_system_starts_it_when_the_integrat",
        command = "am force-stop com.milink.service",
        verificationCommand = "pidof com.milink.service || true",
        verificationSuccess = String::isBlank,
    ),
    RESTART_BLUETOOTH(
        titleKey = "restart_bluetooth",
        detailKey = "restart_bluetooth_and_the_system_headset_service_c",
        command = BluetoothRootCommands.restart,
        verificationCommand = "settings get global bluetooth_on",
        verificationSuccess = { it.trim() == "1" },
    ),
    STOP_VENDOR_APPS(
        titleKey = "stop_vendor_apps",
        detailKey = "stop_supported_vendor_apps_and_restore_hyperears_c",
        command = VendorAppRootCommands.stop,
        verificationCommand = VendorAppRootCommands.verifyStopped,
        verificationSuccess = { it.isBlank() },
    ),
    ;

    val title: String get() = localizedText(titleKey)
    val detail: String get() = localizedText(detailKey)
}

/** Reloads both Bluetooth hosts; switching the radio alone can leave an old module process alive. */
internal object BluetoothRootCommands {
    private val hosts = listOf(ModuleContract.BLUETOOTH_PACKAGE, ModuleContract.NATIVE_HEADSET_PACKAGE)
    private val processNames = (hosts + "${ModuleContract.NATIVE_HEADSET_PACKAGE}:ui")
        .joinToString(" ") { "'$it'" }

    val restart: String = buildList {
        add("restart_status=0")
        add("previous_pids=\$(pidof $processNames 2>/dev/null || true)")
        add("svc bluetooth disable || restart_status=1")
        add("sleep 1")
        for (host in hosts) {
            add("if pm path '$host' >/dev/null 2>&1; then am force-stop '$host' || restart_status=1; fi")
        }
        // Always request restoration, including when stopping an optional host failed.
        add("svc bluetooth enable || restart_status=1")
        add("current_pids=\$(pidof $processNames 2>/dev/null || true)")
        add("for old_pid in \$previous_pids; do case \" \$current_pids \" in " +
            "*\" \$old_pid \"*) echo \"Bluetooth host still running: \$old_pid\"; restart_status=1 ;; esac; done")
        add("echo \"Bluetooth host processes: \$previous_pids -> \$current_pids\"")
        add("exit \$restart_status")
    }.joinToString("; ")
}

/** Uses the same trusted package catalog as adapter control ownership and LSPosed scope. */
internal object VendorAppRootCommands {
    private val packages = ControlAppCatalog.packageNames.sorted().joinToString(" ") { packageName ->
        require(packageName.matches(Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")))
        "'$packageName'"
    }
    val stop = "for p in $packages; do am force-stop \"\$p\" >/dev/null 2>&1 || true; done"
    val verifyStopped = "for p in $packages; do pidof \"\$p\" && exit 1; done; exit 0"
}

sealed interface RootActionState {
    data object Idle : RootActionState
    data class Running(val action: RootAction) : RootActionState
    data class Finished(val action: RootAction, val success: Boolean, val detail: String) : RootActionState
}

/** Small, bounded root-command boundary used only from the module's Settings screen. */
internal object RootCommandRunner {
    suspend fun isAvailable(): Boolean = RootShell.execute("id -u").let { result ->
        result.success && result.output.trim() == "0"
    }

    suspend fun run(action: RootAction): RootActionState.Finished {
        val result = RootShell.execute(action.command)
        if (!result.success) {
            return RootActionState.Finished(
                action = action,
                success = false,
                detail = result.describe(localizedText("execute")),
            )
        }
        val verification = RootShell.execute(action.verificationCommand)
        val verified = verification.success && action.verificationSuccess(verification.output)
        return RootActionState.Finished(
            action = action,
            success = verified,
            detail = buildString {
                append(result.describe(localizedText("execute")))
                append('\n')
                append(verification.describe(localizedText("verify")))
            },
        )
    }
}

internal data class RootCommandResult(
    val exitCode: Int?,
    val output: String,
) {
    val success: Boolean
        get() = exitCode == 0

    fun describe(stage: String): String = buildString {
        append(stage)
        append(" exit=")
        append(exitCode?.toString() ?: "timeout")
        if (output.isNotBlank()) {
            append(" · ")
            append(output)
        }
    }
}

/** Shared, bounded root process boundary for settings actions and diagnostics export. */
internal object RootShell {
    suspend fun execute(
        command: String,
        timeoutSeconds: Long = DEFAULT_TIMEOUT_SECONDS,
        maxOutputChars: Int = 64 * 1024,
    ): RootCommandResult = withContext(Dispatchers.IO) {
        runCatching {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val outputReader = async(Dispatchers.IO) {
                process.inputStream.bufferedReader().use { it.readTail(maxOutputChars).trim() }
            }
            val completed = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                outputReader.cancel()
                return@runCatching RootCommandResult(null, localizedText("command_timed_out"))
            }
            RootCommandResult(process.exitValue(), outputReader.await())
        }.getOrElse { error ->
            RootCommandResult(null, error.message.orEmpty())
        }
    }

    private const val DEFAULT_TIMEOUT_SECONDS = 12L
}

/** Drain the pipe while retaining only the newest UTF-16 code units, even for one long line. */
internal fun Reader.readTail(limit: Int): String {
    require(limit > 0)
    val chunk = CharArray(minOf(limit, 8192))
    val blocks = ArrayDeque<String>()
    var size = 0
    var dropped = false
    while (true) {
        val count = read(chunk)
        if (count < 0) break
        if (count == 0) continue
        blocks.addLast(String(chunk, 0, count))
        size += count
        while (size - blocks.first().length >= limit) {
            size -= blocks.removeFirst().length
            dropped = true
        }
    }
    val start = size - minOf(size, limit)
    return buildString {
        if (dropped || start > 0) appendLine("[Earlier output omitted]")
        if (blocks.isEmpty()) return@buildString
        val first = blocks.removeFirst()
        append(first, if (first[start].isLowSurrogate()) start + 1 else start, first.length)
        for (block in blocks) append(block)
    }
}
