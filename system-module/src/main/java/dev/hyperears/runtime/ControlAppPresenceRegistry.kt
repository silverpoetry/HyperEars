package dev.hyperears.runtime

import android.content.Context
import android.os.IBinder
import dev.hyperears.bridge.ModuleContract
import dev.hyperears.hook.ModuleLog
import dev.hyperears.integration.ControlAppCatalog
import dev.hyperears.settings.ModuleSettings
import java.io.Closeable

/** Existing processes can predate Bluetooth startup or enabling runtime yield. */
internal class PresenceQueries {
    private var listening = false

    @Synchronized
    fun onSettings(settings: ModuleSettings): Boolean {
        val enabled = settings.yieldToVendorControlApp && !settings.modulePaused
        val query = enabled && !listening
        listening = enabled
        return query
    }
}

/**
 * Tracks hooked vendor-controller processes without polling.
 *
 * Each hooked process contributes a Binder token. A process death invalidates its token through
 * Binder's death notification, so private-channel ownership is released even when the app is
 * force-stopped or crashes. Multiple processes of one controller package are reference-counted.
 */
internal class ControlAppPresenceRegistry(
    private val onChanged: (ControllerPresence) -> Unit,
    private val isUidOwner: (Int, String) -> Boolean,
    private val sendQuery: (String) -> Unit,
) : Closeable {
    constructor(context: Context, onChanged: (ControllerPresence) -> Unit) : this(
        onChanged,
        { uid, name -> runCatching { name in context.packageManager.getPackagesForUid(uid).orEmpty() }.getOrDefault(false) },
        { name -> context.sendBroadcast(ModuleContract.controlAppQuery(name)) },
    )

    private data class Entry(
        val packageName: String,
        val processName: String,
        val token: IBinder,
        val deathRecipient: IBinder.DeathRecipient,
        val channels: ModuleContract.ControllerChannels?,
    )

    private val lock = Any()
    private val entries = linkedMapOf<IBinder, Entry>()
    private var published = ControllerPresence()

    fun register(
        registration: ModuleContract.ControlAppRegistration,
        senderPackage: String?,
        senderUid: Int,
    ): Boolean {
        val packageName = registration.packageName
        if (ControlAppCatalog.find(packageName) == null) {
            ModuleLog.debug(COMPONENT, "ignored registration for unknown package=$packageName")
            return false
        }
        if (!isAuthenticatedSender(senderPackage, senderUid, packageName)) {
            ModuleLog.debug(
                COMPONENT,
                "rejected registration sender=$senderPackage uid=$senderUid " +
                    "package=$packageName",
            )
            return false
        }

        val token = registration.token
        val deathRecipient = IBinder.DeathRecipient {
            remove(token, "process death")
        }
        val old = synchronized(lock) {
            val previous = entries[token]
            if (previous != null && previous.packageName != packageName) return false
            // 同一进程的连接广播可能延迟到达，不能覆盖更新的断开记录。
            if (previous?.channels != null &&
                registration.channels?.supersedes(previous.channels) != true
            ) return true
            entries.remove(token).also {
                entries[token] = Entry(
                    packageName = packageName,
                    processName = registration.processName,
                    token = token,
                    deathRecipient = deathRecipient,
                    channels = registration.channels,
                )
            }
        }
        old?.let { unlink(it) }
        if (runCatching { token.linkToDeath(deathRecipient, 0) }.isFailure) {
            ModuleLog.debug(COMPONENT, "registration token already dead package=$packageName")
            remove(token, "already dead")
            return false
        }
        notifyChanged()
        ModuleLog.debug(
            COMPONENT,
            "registered ${packageName}:${registration.processName} " +
                "revision=${registration.channels?.revision} devices=${registration.channels?.addresses?.size}",
        )
        return true
    }

    fun requestAnnouncements() {
        ModuleLog.debug(COMPONENT) { "requesting controller presence count=${ControlAppCatalog.packageNames.size}" }
        ControlAppCatalog.packageNames.forEach { packageName ->
            runCatching {
                sendQuery(packageName)
            }.onFailure {
                ModuleLog.debug(COMPONENT, "presence query failed for $packageName")
            }
        }
    }

    fun activePackages(): Set<String> = synchronized(lock) {
        entries.values.mapTo(linkedSetOf(), Entry::packageName)
    }

    override fun close() {
        val oldEntries = synchronized(lock) {
            entries.values.toList().also { entries.clear() }
        }
        oldEntries.forEach(::unlink)
        notifyChanged()
    }

    private fun remove(token: IBinder, reason: String) {
        val removed = synchronized(lock) {
            entries.remove(token)
        } ?: return
        unlink(removed)
        notifyChanged()
        ModuleLog.debug(
            COMPONENT,
            "unregistered ${removed.packageName}:${removed.processName} ($reason)",
        )
    }

    private fun unlink(entry: Entry) {
        runCatching { entry.token.unlinkToDeath(entry.deathRecipient, 0) }
    }

    // Binder death and registration may run on different threads. Publish snapshots in order.
    @Synchronized
    private fun notifyChanged() {
        val active = synchronized(lock) {
            ControllerPresence(entries.values.map { it.packageName to it.channels?.addresses }.distinct())
        }
        if (active == published) return
        published = active
        onChanged(active)
    }

    private fun isAuthenticatedSender(
        senderPackage: String?,
        senderUid: Int,
        declaredPackage: String,
    ): Boolean {
        val packageIdentityAvailable = !senderPackage.isNullOrBlank()
        val uidIdentityAvailable = senderUid >= 0
        if (!packageIdentityAvailable && !uidIdentityAvailable) return false
        if (packageIdentityAvailable && senderPackage != declaredPackage) return false
        if (uidIdentityAvailable && !isUidOwner(senderUid, declaredPackage)) return false
        return true
    }

    private companion object {
        const val COMPONENT = "ControlAppPresence"
    }
}

/** 设备地址集合为 null 时按进程判断占用，为空时表示该进程未占用任何设备。 */
internal data class ControllerPresence(private val owners: List<Pair<String, Set<String>?>> = emptyList()) {
    fun packagesFor(address: String): Set<String> = buildSet {
        for ((name, devices) in owners) {
            if (devices == null || address.uppercase() in devices) add(name)
        }
    }
}
