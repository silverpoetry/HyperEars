package dev.hyperears.hook

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Binder
import android.os.Looper
import dev.hyperears.bridge.ModuleContract
import dev.hyperears.bridge.ModuleContract.ControllerChannels
import dev.hyperears.integration.ControlAppCatalog
import dev.hyperears.integration.ControlAppSpec
import dev.hyperears.integration.SamsungBuds2ProAdapter
import java.io.InterruptedIOException
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.IdentityHashMap
import java.util.UUID
import java.util.WeakHashMap

/** Installs the smallest possible presence hook in one vendor controller process. */
internal class ControlAppProcessHook(
    private val controlApp: ControlAppSpec,
) : HookContext() {
    @SuppressLint("DiscouragedPrivateApi") // Application.attach is the process-lifecycle hook boundary.
    override fun install() {
        val attach = Application::class.java.getDeclaredMethod(
            "attach",
            Context::class.java,
        ).apply { isAccessible = true }
        hookAfter(attach) {
            val context = args.singleOrNull() as? Context ?: return@hookAfter
            ControlAppProcessPresence.install(context, controlApp)
        }
        if (!SamsungHandoff.isController(controlApp)) return
        // Only observe sockets created for a Galaxy Buds service in a Samsung controller.
        val sockets = SamsungSockets<BluetoothSocket>()
        fun release(socket: BluetoothSocket) {
            sockets.release(socket)?.let { ControlAppProcessPresence.report(controlApp, it) }
        }
        module.hook(BluetoothSocket::class.java.getDeclaredMethod("close")).intercept { chain ->
            val socket = chain.thisObject as BluetoothSocket
            try {
                chain.proceed()
            } finally {
                release(socket)
            }
        }
        module.hook(BluetoothSocket::class.java.getDeclaredMethod("connect")).intercept { chain ->
            val socket = chain.thisObject as BluetoothSocket
            val claim = sockets.begin(socket) ?: return@intercept chain.proceed()
            ControlAppProcessPresence.report(controlApp, claim, wait = true)
            try {
                chain.proceed()
            } catch (failure: Throwable) {
                release(socket)
                throw failure
            }
        }
        // Peer disconnects can end the stream before the controller closes its socket.
        runCatching {
            val read = BluetoothSocket::class.java.getDeclaredMethod(
                "read", ByteArray::class.java, Integer.TYPE, Integer.TYPE,
            )
            module.hook(read).intercept { chain ->
                val socket = chain.thisObject as BluetoothSocket
                try {
                    chain.proceed().also { if (it == -1) release(socket) }
                } catch (failure: IOException) {
                    if (failure !is InterruptedIOException) release(socket)
                    throw failure
                }
            }
        }.onFailure { ModuleLog.debug("ControlAppHook", "socket read unavailable; observing close") }
        for (name in listOf("createRfcommSocketToServiceRecord", "createInsecureRfcommSocketToServiceRecord")) {
            runCatching {
                hookAfter(BluetoothDevice::class.java.getDeclaredMethod(name, UUID::class.java)) {
                    if (SamsungHandoff.isBudsService(args.firstOrNull() as? UUID)) {
                        val socket = result as? BluetoothSocket ?: return@hookAfter
                        runCatching { sockets.track(socket, socket.remoteDevice.address) }
                            .onFailure { ModuleLog.warn("ControlAppHook", "Buds socket identity unavailable", it) }
                    }
                }
            }.onFailure { ModuleLog.warn("ControlAppHook", "cannot observe $name", it) }
        }
    }
}

internal object SamsungHandoff {
    fun isController(app: ControlAppSpec) = app == ControlAppCatalog.galaxyWearable ||
        (app.packageName.startsWith("com.samsung.accessory.") && ControlAppCatalog.find(app.packageName) == app)

    fun isBudsService(uuid: UUID?) = uuid != null && uuid.toString() in setOf(
        SamsungBuds2ProAdapter.BUDS2_PRO_UUID, SamsungBuds2ProAdapter.STANDARD_SPP_UUID,
    )
}

/** Retain only connecting/connected sockets. A failed socket may be retried. */
internal class SamsungSockets<T : Any> {
    private val services = WeakHashMap<T, String>()
    private val active = IdentityHashMap<T, String>()
    private var revision = 0L

    @Synchronized fun track(socket: T, address: String) {
        services[socket] = address.uppercase()
    }

    @Synchronized fun begin(socket: T): ControllerChannels? {
        val address = services[socket] ?: return null
        if (active.containsKey(socket)) return null
        active[socket] = address
        return ControllerChannels(++revision, active.values.toSet())
    }

    @Synchronized fun release(socket: T): ControllerChannels? {
        if (active.remove(socket) == null) return null
        return ControllerChannels(++revision, active.values.toSet())
    }
}

private object ControlAppProcessPresence {
    @Volatile private var latest = ControllerChannels(0, emptySet())
    @Volatile private var application: Context? = null
    private val token = Binder()

    @Volatile
    private var installed = false

    fun install(context: Context, controlApp: ControlAppSpec) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val appContext = context.applicationContext ?: context
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    when (intent?.action) {
                        ModuleContract.ACTION_CONTROL_APP_QUERY -> {
                            announce(appContext, controlApp)
                        }
                    }
                }
            }
            appContext.registerReceiver(
                receiver,
                IntentFilter().apply {
                    addAction(ModuleContract.ACTION_CONTROL_APP_QUERY)
                },
                Context.RECEIVER_EXPORTED,
            )
            application = appContext
            installed = true
            announce(appContext, controlApp)
            ModuleLog.debug(
                "ControlAppHook",
                "presence hook active for ${controlApp.packageName}",
            )
        }
    }

    fun report(app: ControlAppSpec, snapshot: ControllerChannels, wait: Boolean = false) {
        synchronized(this) {
            if (!snapshot.supersedes(latest)) return
            latest = snapshot
        }
        val context = application ?: return
        runCatching {
            announce(context, app, wait && Looper.myLooper() != Looper.getMainLooper())
        }.onFailure { ModuleLog.warn("ControlAppHook", "Samsung handoff unavailable", it) }
    }

    private fun announce(context: Context, controlApp: ControlAppSpec, wait: Boolean = false) {
        val processName = Application.getProcessName()
        val intent = ModuleContract.controlAppRegistration(
            packageName = controlApp.packageName,
            processName = processName,
            token = token,
            channels = if (SamsungHandoff.isController(controlApp)) latest else null,
        ).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        ModuleLog.debug(
            "ControlAppHook",
            "announcing package=${controlApp.packageName} process=$processName " +
                "tokenAlive=${token.isBinderAlive} tokenPresent=" +
                "${with(ModuleContract) { intent.controlAppRegistrationFields().tokenPresent }}",
        )
        runCatching {
            if (wait) {
                // The Bluetooth receiver closes the socket synchronously during registration.
                val done = CountDownLatch(1)
                context.sendOrderedBroadcast(
                    intent, null, ModuleContract.controlAppRegistrationOptions(),
                    object : BroadcastReceiver() {
                        override fun onReceive(context: Context?, intent: Intent?) {
                            done.countDown()
                        }
                    }, null, 0, null, null,
                )
                try {
                    if (!done.await(500, TimeUnit.MILLISECONDS)) {
                        ModuleLog.warn("ControlAppHook", "Samsung handoff timed out")
                    }
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            } else context.sendBroadcast(
                intent,
                null,
                ModuleContract.controlAppRegistrationOptions(),
            )
        }
            .onFailure { ModuleLog.warn("ControlAppHook", "registration broadcast failed", it) }
    }
}
