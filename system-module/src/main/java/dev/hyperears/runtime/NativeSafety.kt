package dev.hyperears.runtime

import dev.hyperears.bridge.ModuleContract
import dev.hyperears.integration.*
import dev.hyperears.settings.ModuleSettingsRuntime

internal object NativeSafety {
    private val publishing = ThreadLocal<Boolean>()
    fun project(update: () -> Unit) {
        val old = publishing.get()
        publishing.set(true)
        try { update() } finally { publishing.set(old) }
    }

    fun decode(value: Int) = when (value) {
        0 -> NoiseMode.OFF
        1 -> NoiseMode.ANC
        2 -> NoiseMode.TRANSPARENCY
        else -> null
    }

    fun enabled() = ModuleSettingsRuntime.current.let { it.allowModeWrites && !it.modulePaused }

    fun matches(token: String, expected: String, revision: Long, current: Long) =
        token.isNotBlank() && token == expected && revision >= 0 && revision == current

    fun senderAllowed(sender: String, request: ControlRequest) =
        if (request === StandardControlRequest.Refresh) sender in ModuleContract.stateConsumerPackages
        else sender == ModuleContract.MILINK_PACKAGE && request is StandardControlRequest.SetNoiseMode &&
            ControlledWritePolicy.permits(request)

    fun forward(current: NoiseMode?, target: NoiseMode) =
        publishing.get() != true && current != null && target != NoiseMode.WIND &&
            current != target && !(current == NoiseMode.WIND && target == NoiseMode.ANC)
}

/** No queued writes. A ticket belongs to exactly one physical channel and one mode selection. */
internal class NativeTransaction(private val audit: (String, String) -> Unit) {
    enum class Stage(val label: String) {
        QUEUED("等待发送"), SENT("已发送"), ACK("等待应答"), READ("等待回读"),
        DONE("回读确认"), FAILED("失败"), TIMEOUT("超时"), CANCELLED("已取消"),
    }

    data class Ticket(val id: Int, val target: NoiseMode, val link: Any)
    private var ticket: Ticket? = null
    private var stage: Stage? = null
    private var expected: Int? = null
    private var error: Int? = null
    private var lastRevision = -1L
    private var count = 0
    private var sent = 0
    private var replies = 0
    private var reports = 0
    private var lastStart = -1000L
    @Volatile var completed = 0L
        private set
    private var lastTier: Int? = null
    private var retired: Any? = null

    @Synchronized fun reserve(link: Any, current: NoiseMode?, target: NoiseMode, now: Long, revision: Long): Ticket? {
        if (revision <= lastRevision || link === retired || ticket != null || count >= 12 || now - lastStart < 900 ||
            !NativeSafety.forward(current, target)) return null
        lastRevision = revision
        lastStart = now
        return Ticket(++count, target, link).also {
            ticket = it
            error = null
            expected = null
            mark(Stage.QUEUED)
        }
    }

    @Synchronized fun authorize(t: Ticket?, link: Any, bytes: ByteArray, enabled: Boolean, tier: Int?) {
        require(link !== retired)
        if (ControlledWritePolicy.isRead(bytes)) {
            require(t == null)
            return
        }
        require(t != null && ticket === t && t.link === link && enabled && stage == Stage.QUEUED && expected == null)
        require(tier != null && bytes.last().toInt() == tier && when (t.target) {
            NoiseMode.ANC -> tier == 1 || tier == 4
            NoiseMode.OFF -> tier == 0
            NoiseMode.TRANSPARENCY -> tier == 2
            NoiseMode.WIND -> false
        })
        expected = tier
    }

    @Synchronized fun sent(t: Ticket) {
        if (ticket !== t || stage != Stage.QUEUED || expected == null) return
        sent++
        mark(Stage.SENT)
        mark(Stage.ACK)
    }

    @Synchronized fun accept(link: Any, model: EndlessSummerAdapter, bytes: ByteArray, route: String?): AdapterIoResult {
        check(link !== retired) { "retired transport" }
        val awaitingAck = model.writeTier != null
        return model.receive(bytes, route).also { io ->
            if (awaitingAck && model.writeTier == null && io.commands.isNotEmpty()) {
                response(link, model.errorCode)
            }
            if (io.acceptedFeatureReports.any { it is NoiseModeFeatureState }) {
                model.confirmedTier?.let { report(link, it) }
            }
            if (io.handshake == HandshakeResult.Rejected) retire(link, Stage.FAILED)
        }
    }

    private fun response(link: Any, code: Int?) {
        if (ticket?.link !== link || stage != Stage.ACK) return
        replies++
        error = code
        mark(Stage.READ, code?.let { "设备错误 $it" }.orEmpty())
    }

    private fun report(link: Any, tier: Int) {
        if (link === retired) return
        lastTier = tier
        reports++
        if (ticket?.link === link && stage == Stage.READ) {
            when {
                error != null -> finish(Stage.FAILED, "设备错误 $error")
                tier != expected -> finish(Stage.FAILED, "回读与目标不符")
                else -> finish(Stage.DONE, "")
            }
        } else audit("SPP 独立回读 · 档位 $tier", counters())
    }

    @Synchronized fun failed(t: Ticket?, cancelled: Boolean) {
        if (t != null && ticket === t) finish(if (cancelled) Stage.CANCELLED else Stage.FAILED, "发送未完成")
    }

    @Synchronized fun retire(link: Any?, terminal: Stage = Stage.CANCELLED) {
        if (link == null) return
        retired = link
        if (ticket?.link === link) finish(terminal, "连接退役")
        lastTier = null
    }

    private fun finish(next: Stage, reason: String) {
        completed++
        mark(next, reason)
        ticket = null
    }

    private fun counters() = "请求/发送/响应/回读 $count/$sent/$replies/$reports · 档位 ${lastTier ?: "—"}"
    private fun mark(next: Stage, reason: String = "") {
        stage = next
        val t = requireNotNull(ticket)
        audit("MiLink #${t.id} ${t.target} · ${next.label} $reason", counters())
    }
}
