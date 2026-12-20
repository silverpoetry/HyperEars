package dev.hyperears.hook

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent
import dev.hyperears.bridge.BridgeStage
import dev.hyperears.bridge.BroadcastIdentity
import dev.hyperears.bridge.ModuleContract
import dev.hyperears.bridge.ProcessStateStore
import dev.hyperears.integration.EarbudState
import java.util.Locale

/** Session events keep their first timestamp. Only state acceptance is scoped to a revision. */
internal class MiLinkReceipts(private val context: () -> Context?) {
    private data class SessionStages(
        val sessionToken: String,
        val stages: MutableMap<BridgeStage, Long> = mutableMapOf(),
        var stateRevision: Long? = null,
    )

    private val observationLock = Any()
    private val sessionStages = mutableMapOf<String, SessionStages>()
    private val pendingStages = mutableMapOf<String, MutableMap<BridgeStage, Long>>()

    fun remove(address: String) {
        synchronized(observationLock) {
            sessionStages.remove(normalizeAddress(address))
            pendingStages.remove(normalizeAddress(address))
        }
    }

    fun clear() {
        synchronized(observationLock) {
            sessionStages.clear()
            pendingStages.clear()
        }
    }

    private fun normalizeAddress(address: String) = address.uppercase(Locale.ROOT)

    fun publishBridgeRuntimeReceipt(targetPackage: String) {
        val targetContext = context() ?: return
        BroadcastIdentity.send(targetContext,
            ModuleContract.bridgeRuntimeObserved(
                consumerProcess = Application.getProcessName(),
                targetPackage = targetPackage,
            ).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        )
    }

    fun publishCurrentBridgeStatus(targetPackage: String) {
        publishBridgeRuntimeReceipt(targetPackage)
        ProcessStateStore.snapshots().forEach { state ->
            val address = state.address ?: return@forEach
            val token = ProcessStateStore.sessionToken(address) ?: return@forEach
            val stages = synchronized(observationLock) {
                sessionStages[normalizeAddress(address)]
                    ?.takeIf { it.sessionToken == token }
                    ?.let { tracked ->
                        tracked.stages.filterKeys { stage ->
                            stage != BridgeStage.STATE_ACCEPTED || tracked.stateRevision == state.revision
                        }
                    }
                    .orEmpty()
            }
            (stages.keys + BridgeStage.STATE_ACCEPTED).forEach { stage ->
                publishBridgeReceipt(state, token, targetPackage, stage, stages[stage])
            }
        }
    }

    private fun publishBridgeReceipt(
        state: EarbudState,
        sessionToken: String,
        targetPackage: String,
        stage: BridgeStage,
        observedAtMillis: Long?,
    ) {
        val targetContext = context() ?: return
        BroadcastIdentity.send(targetContext,
            ModuleContract.bridgeStateObserved(
                state = state,
                sessionToken = sessionToken,
                consumerProcess = Application.getProcessName(),
                targetPackage = targetPackage,
                stage = stage,
                observedAtMillis = observedAtMillis,
            ).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        )
    }

    fun observeStateAccepted(
        state: EarbudState,
        sessionToken: String,
    ) {
        val address = state.address ?: return
        val key = normalizeAddress(address)
        val (pending, observedAtMillis) = synchronized(observationLock) {
            val tracked = sessionStages[key]
                ?.takeIf { it.sessionToken == sessionToken }
                ?: SessionStages(sessionToken).also { sessionStages[key] = it }
            if (tracked.stateRevision != state.revision) {
                tracked.stateRevision = state.revision
                tracked.stages[BridgeStage.STATE_ACCEPTED] = System.currentTimeMillis()
            }
            pendingStages.remove(key)?.toMap().orEmpty() to tracked.stages[BridgeStage.STATE_ACCEPTED]
        }
        publishBridgeReceipt(
            state,
            sessionToken,
            ModuleContract.MODULE_PACKAGE,
            BridgeStage.STATE_ACCEPTED,
            observedAtMillis,
        )
        pending.forEach { (stage, time) ->
            observeBridgeStage(state, sessionToken, stage, time)
        }
    }

    @SuppressLint("MissingPermission")
    fun recordBridgeStage(
        device: BluetoothDevice,
        stage: BridgeStage,
    ) {
        val address = runCatching { device.address }.getOrNull() ?: return
        recordBridgeStage(address, stage)
    }

    fun recordBridgeStage(
        address: String,
        stage: BridgeStage,
    ) {
        val state = ProcessStateStore.find(address)
        val sessionToken = ProcessStateStore.sessionToken(address)
        if (state == null || sessionToken == null) {
            synchronized(observationLock) {
                pendingStages
                    .getOrPut(normalizeAddress(address)) { mutableMapOf() }
                    .putIfAbsent(stage, System.currentTimeMillis())
            }
            return
        }
        observeBridgeStage(state, sessionToken, stage)
    }

    private fun observeBridgeStage(
        state: EarbudState,
        sessionToken: String,
        stage: BridgeStage,
        observedAtMillis: Long = System.currentTimeMillis(),
    ) {
        val address = state.address ?: return
        val isNew = synchronized(observationLock) {
            val key = normalizeAddress(address)
            val tracked = sessionStages[key]
                ?.takeIf { it.sessionToken == sessionToken }
                ?: SessionStages(sessionToken).also { sessionStages[key] = it }
            tracked.stages.putIfAbsent(stage, observedAtMillis) == null
        }
        if (!isNew) return
        publishBridgeReceipt(
            state,
            sessionToken,
            ModuleContract.MODULE_PACKAGE,
            stage,
            observedAtMillis,
        )
    }
}
