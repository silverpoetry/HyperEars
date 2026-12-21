package dev.hyperears.ui.dashboard

import dev.hyperears.bridge.BridgeStage
import dev.hyperears.bridge.BridgeReceipt
import dev.hyperears.diagnostics.SessionEvent
import dev.hyperears.integration.AdapterResolution
import dev.hyperears.integration.AdapterSnapshot
import dev.hyperears.integration.BatteryReading
import dev.hyperears.integration.BatterySource
import dev.hyperears.integration.ControlOwnership
import dev.hyperears.integration.HeadsetFormFactor
import dev.hyperears.integration.NoiseMode
import dev.hyperears.integration.PrivateTransportState
import dev.hyperears.integration.ProtocolHandshakeState
import dev.hyperears.integration.SystemProfileState
import dev.hyperears.integration.TransportKind

/** Both renderers consume this snapshot; device identity never selects a Compose layout. */
data class DeviceSessionUiModel(
    val deviceName: String,
    val address: String,
    val adapterName: String,
    val sessionToken: String,
    val connection: DeviceConnectionUiModel,
    val batteries: List<DeviceBatteryUiModel>,
    val noiseControl: NoiseControlUiModel?,
    val details: List<DashboardInfoField>,
    val miLinkNodes: List<DeviceIntegrationNodeUiModel>,
    val miLinkObservations: List<DeviceObservationUiModel>,
    val sessionHistory: List<SessionEvent>?,
)

data class DashboardInfoField(val label: String, val value: String)

data class DeviceObservationUiModel(
    val kind: DeviceObservationKind,
    val process: String,
    val observedAtMillis: Long?,
) {
    val event: String get() = kind.event
}

enum class DeviceObservationKind(val label: String, val event: String) {
    STATE_RECEIVED("耳机状态", "MiLink 接收耳机状态"),
    DEVICE_INFO_READ("设备信息", "MiLink 查询设备资料"),
    CARD_FEATURES_READ("卡片功能", "MiLink 查询卡片功能"),
    UPDATE_DISPATCHED("卡片更新", "模块发起卡片更新"),
}

data class DeviceIntegrationNodeUiModel(val kind: DeviceObservationKind, val observed: Boolean)

data class DeviceConnectionUiModel(val text: String, val tone: DashboardStatusTone, val compactText: String)

enum class DashboardStatusTone { NORMAL, WAITING, ERROR }

data class DeviceBatteryUiModel(
    val label: String,
    val percent: Int?,
    val charging: Boolean = false,
    val cached: Boolean = false,
) {
    val value: String get() = percent?.let { "$it%" } ?: "—"
}

/** The selection is always a projection of the accepted state, never local UI state. */
data class NoiseControlUiModel(
    val supportedModes: List<NoiseMode>,
    val selectedMode: NoiseMode?,
    val enabled: Boolean,
    val value: String,
) {
    val selectable: Boolean get() = enabled && supportedModes.size > 1
}

object DeviceSessionUiProjector {
    fun project(session: DeviceSessionSnapshot): DeviceSessionUiModel {
        val state = session.state
        val adapter = state.adapter
        val observations = observations(session)
        return DeviceSessionUiModel(
            deviceName = state.deviceName ?: "未命名耳机",
            address = state.address ?: "—",
            adapterName = adapter?.displayName ?: "未解析",
            sessionToken = session.sessionToken,
            connection = connection(session),
            batteries = batteries(session),
            noiseControl = noiseControl(session),
            details = details(session),
            // Dispatching an update is not evidence that MiLink has consumed it.
            miLinkNodes = listOf(
                DeviceObservationKind.STATE_RECEIVED,
                DeviceObservationKind.DEVICE_INFO_READ,
                DeviceObservationKind.CARD_FEATURES_READ,
            ).map { kind -> DeviceIntegrationNodeUiModel(kind, observations.any { it.kind == kind }) },
            miLinkObservations = observations,
            sessionHistory = session.sessionHistory,
        )
    }

    private fun observations(session: DeviceSessionSnapshot): List<DeviceObservationUiModel> =
        session.bridgeReceipts.asSequence()
            .filter {
                it.sessionToken == session.sessionToken &&
                    (it.stage != BridgeStage.STATE_ACCEPTED || it.revision == session.state.revision)
            }
            .distinctBy { it.consumerProcess to it.stage }
            .sortedWith(
                compareByDescending<BridgeReceipt> { it.observedAtMillis }
                    .thenBy { it.consumerProcess }.thenBy { it.stage.ordinal },
            )
            .map {
                DeviceObservationUiModel(
                    kind = when (it.stage) {
                        BridgeStage.STATE_ACCEPTED -> DeviceObservationKind.STATE_RECEIVED
                        BridgeStage.IDENTITY_QUERIED -> DeviceObservationKind.DEVICE_INFO_READ
                        BridgeStage.CAPABILITIES_QUERIED -> DeviceObservationKind.CARD_FEATURES_READ
                        BridgeStage.RUNTIME_NOTIFIED -> DeviceObservationKind.UPDATE_DISPATCHED
                    },
                    process = it.consumerProcess,
                    observedAtMillis = it.observedAtMillis,
                )
            }.toList()

    private fun connection(session: DeviceSessionSnapshot): DeviceConnectionUiModel {
        val lifecycle = session.state.lifecycle
        return when {
            lifecycle.systemProfile == SystemProfileState.DISCONNECTED ->
                DeviceConnectionUiModel("耳机断开连接", DashboardStatusTone.ERROR, "已断开")
            lifecycle.controlOwnership == ControlOwnership.EXTERNAL_APP ->
                DeviceConnectionUiModel("等待 ${lifecycle.externalControlApp?.displayName ?: "厂商 App"} 退出", DashboardStatusTone.WAITING, "退避中")
            !lifecycle.privateTransportRequired ->
                DeviceConnectionUiModel("HyperEars 接管中", DashboardStatusTone.NORMAL, "接管中")
            lifecycle.privateTransport == PrivateTransportState.DORMANT ->
                DeviceConnectionUiModel("耳机控制暂不可用", DashboardStatusTone.WAITING, "暂不可用")
            lifecycle.privateTransport == PrivateTransportState.RECOVERING ->
                DeviceConnectionUiModel("正在恢复耳机控制", DashboardStatusTone.WAITING, "恢复中")
            lifecycle.privateTransport == PrivateTransportState.CONNECTING ->
                DeviceConnectionUiModel("正在准备耳机控制", DashboardStatusTone.WAITING, "连接中")
            lifecycle.privateTransport == PrivateTransportState.IDLE ->
                DeviceConnectionUiModel("等待建立控制连接", DashboardStatusTone.WAITING, "等待连接")
            lifecycle.protocolHandshake == ProtocolHandshakeState.REJECTED ->
                DeviceConnectionUiModel("暂时无法控制耳机", DashboardStatusTone.ERROR, "无法控制")
            lifecycle.protocolHandshake == ProtocolHandshakeState.PENDING ->
                DeviceConnectionUiModel("正在确认耳机功能", DashboardStatusTone.WAITING, "探测中")
            else -> DeviceConnectionUiModel("HyperEars 接管中", DashboardStatusTone.NORMAL, "接管中")
        }
    }

    private fun noiseControl(session: DeviceSessionSnapshot): NoiseControlUiModel? {
        val state = session.state
        val adapter = state.adapter ?: return null
        val lifecycle = state.lifecycle
        if (lifecycle.controlOwnership != ControlOwnership.MODULE) return null
        if (!adapter.capabilities.noiseControl || adapter.supportedNoiseModes.isEmpty()) return null
        val selected = state.noiseMode?.takeIf { it in adapter.supportedNoiseModes }
        val enabled = adapter.noiseControlWritable && lifecycle.operational && (
            !adapter.privateProtocolRequired || lifecycle.privateTransportConnected && lifecycle.protocolReady
        )
        val value = when {
            enabled -> selected?.displayName() ?: "未读取"
            lifecycle.operational && !adapter.noiseControlWritable -> selected?.displayName() ?: "暂不可调"
            lifecycle.systemProfile == SystemProfileState.DISCONNECTED -> "已断开"
            lifecycle.privateTransport == PrivateTransportState.RECOVERING -> "恢复中"
            lifecycle.privateTransport == PrivateTransportState.DORMANT -> "已休眠"
            lifecycle.protocolHandshake == ProtocolHandshakeState.REJECTED -> "不可用"
            lifecycle.privateTransport != PrivateTransportState.CONNECTED -> "连接中"
            else -> "确认中"
        }
        return NoiseControlUiModel(
            supportedModes = adapter.supportedNoiseModes.sortedBy(NoiseMode::controlOrder),
            selectedMode = selected,
            enabled = enabled,
            value = value,
        )
    }

    private fun batteries(session: DeviceSessionSnapshot): List<DeviceBatteryUiModel> = buildList {
        val state = session.state
        val adapter = state.adapter
        val battery = state.batteryForDisplay
        val cachedCase = !state.battery.case.available && state.retainedCasePercent != null
        val caseMetric = battery.case.metric("充电盒", cached = cachedCase)
        val headphones = adapter?.formFactor == HeadsetFormFactor.HEADPHONES
        // Aggregate values may be mirrored into left/right for MiLink. They are still one reading.
        val aggregate = headphones || battery.overall.available ||
            adapter?.batterySource == BatterySource.SYSTEM_AGGREGATE &&
            !battery.left.available && !battery.right.available
        if (aggregate) {
            val reading = battery.overall.takeIf(BatteryReading::available)
                ?: if (headphones) {
                    battery.left.takeIf(BatteryReading::available)
                        ?: battery.right.takeIf(BatteryReading::available)
                        ?: battery.overall
                } else {
                    battery.overall
                }
            add(reading.metric("整机"))
            if (!headphones && battery.case.available) add(caseMetric)
        } else {
            add(battery.left.metric("左耳"))
            add(battery.right.metric("右耳"))
            add(caseMetric)
        }
    }

    private fun details(session: DeviceSessionSnapshot): List<DashboardInfoField> = buildList {
        val state = session.state
        val adapter = state.adapter
        val lifecycle = state.lifecycle
        add(DashboardInfoField("设备名称", state.deviceName ?: "未命名耳机"))
        add(DashboardInfoField("接管状态", connection(session).text))
        add(DashboardInfoField("适配器", adapter?.displayName ?: "未解析"))
        add(DashboardInfoField("Adapter ID", adapter?.id ?: "—"))
        add(DashboardInfoField("蓝牙地址", state.address ?: "—"))
        add(DashboardInfoField("判型依据", adapter?.resolution?.displayName() ?: "尚无 Adapter 快照"))
        add(DashboardInfoField("设备形态", adapter?.formFactor?.displayName() ?: "未知"))
        add(DashboardInfoField("电量来源", adapter?.batterySource?.displayName() ?: "未知"))
        if (!state.battery.case.available && state.retainedCasePercent != null) {
            add(DashboardInfoField("充电盒", "使用本次连接的缓存读数"))
        }
        add(DashboardInfoField("可选模式", when {
            lifecycle.controlOwnership == ControlOwnership.EXTERNAL_APP -> "已退避"
            adapter == null -> "尚未确认"
            !adapter.capabilities.noiseControl || adapter.supportedNoiseModes.isEmpty() -> "本次未开放"
            else -> adapter.supportedNoiseModes.sortedBy(NoiseMode::controlOrder).joinToString(" / ") { it.displayName() }
        }))
        add(DashboardInfoField("系统连接", if (lifecycle.active) "已连接" else "已断开"))
        add(DashboardInfoField("候选通道", adapter?.transportSummary() ?: "未声明"))
        add(DashboardInfoField("通道状态", lifecycle.privateTransport.displayName()))
        add(DashboardInfoField("协议确认", lifecycle.protocolHandshake.displayName()))
        add(DashboardInfoField("控制归属", lifecycle.externalControlApp?.displayName ?: "HyperEars"))
        add(DashboardInfoField("状态修订", state.revision.toString()))
        add(DashboardInfoField("会话令牌", session.sessionToken))
    }
}

private fun BatteryReading.metric(label: String, cached: Boolean = false) = DeviceBatteryUiModel(
    label = label,
    percent = percent,
    charging = available && charging && !cached,
    cached = available && cached,
)

private fun AdapterSnapshot.transportSummary(): String = if (!privateProtocolRequired) {
    "标准 A2DP / HFP"
} else {
    transportKinds.sortedBy(TransportKind::ordinal).joinToString(" / ") { it.name }.ifEmpty { "私有通道" }
}

private fun AdapterResolution.displayName(): String = when (this) {
    AdapterResolution.STANDARD -> "标准蓝牙回退"
    AdapterResolution.EXACT_MATCH -> "精确匹配"
    AdapterResolution.FAMILY_MATCH -> "家族匹配"
    AdapterResolution.PROTOCOL_CONFIRMED -> "协议身份确认"
}

private fun PrivateTransportState.displayName(): String = when (this) {
    PrivateTransportState.NOT_REQUIRED -> "无需建立"
    PrivateTransportState.IDLE -> "等待连接"
    PrivateTransportState.CONNECTING -> "连接中"
    PrivateTransportState.CONNECTED -> "已连接"
    PrivateTransportState.RECOVERING -> "恢复中"
    PrivateTransportState.DORMANT -> "暂时休眠"
}

private fun ProtocolHandshakeState.displayName(): String = when (this) {
    ProtocolHandshakeState.NOT_REQUIRED -> "无需确认"
    ProtocolHandshakeState.PENDING -> "等待响应"
    ProtocolHandshakeState.CONFIRMED -> "已确认"
    ProtocolHandshakeState.REJECTED -> "已拒绝"
}

internal fun NoiseMode.displayName(): String = when (this) {
    NoiseMode.ANC -> "降噪"
    NoiseMode.OFF -> "关闭"
    NoiseMode.TRANSPARENCY -> "通透"
    NoiseMode.WIND -> "抗风噪"
}

private fun NoiseMode.controlOrder(): Int = when (this) {
    NoiseMode.ANC -> 0
    NoiseMode.OFF -> 1
    NoiseMode.TRANSPARENCY -> 2
    NoiseMode.WIND -> 3
}

private fun HeadsetFormFactor.displayName(): String = when (this) {
    HeadsetFormFactor.TWS -> "分体耳机"
    HeadsetFormFactor.HEADPHONES -> "头戴式"
}

private fun BatterySource.displayName(): String = when (this) {
    BatterySource.NONE -> "尚未确认"
    BatterySource.SYSTEM_AGGREGATE -> "Android 整机电量"
    BatterySource.PRIVATE_PROTOCOL -> "私有协议"
}
