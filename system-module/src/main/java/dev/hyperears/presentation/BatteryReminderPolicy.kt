package dev.hyperears.presentation

import dev.hyperears.integration.BatteryReading
import dev.hyperears.integration.EarbudBattery
import dev.hyperears.integration.HeadsetFormFactor
import dev.hyperears.settings.BatteryPresentationSettings

internal enum class BatteryComponent {
    HEADSET, LEFT, RIGHT, CASE;

    fun threshold(settings: BatteryPresentationSettings): Int? =
        if (this == CASE) settings.caseLow.percent else settings.headsetLow.percent
}

/** Only fresh, accepted readings enter this connection's display memory and alert policy. */
internal class BatteryReminderPolicy {
    data class Notice(val levels: Map<BatteryComponent, Int>, val canPost: Boolean)

    private var lastCasePercent: Int? = null
    private val alerted = mutableSetOf<BatteryComponent>()
    private val lowLevels = linkedMapOf<BatteryComponent, Int>()

    fun retainedCasePercent(settings: BatteryPresentationSettings): Int? =
        lastCasePercent.takeIf { settings.retainCase }

    fun observe(
        observations: List<EarbudBattery>,
        form: HeadsetFormFactor,
        settings: BatteryPresentationSettings,
        allowReminders: Boolean = true,
        simulateLowBattery: Boolean = false,
    ): Notice? {
        if (form == HeadsetFormFactor.TWS) {
            observations.forEach { battery ->
                battery.case.percent?.let { lastCasePercent = it }
            }
        }
        if (!settings.remindersEnabled || !allowReminders) return null

        val previous = lowLevels.toMap()
        val newWarnings = mutableSetOf<BatteryComponent>()
        fun update(component: BatteryComponent, reading: BatteryReading) {
            val threshold = component.threshold(settings) ?: return
            val percent = if (simulateLowBattery) {
                when (component) {
                    BatteryComponent.HEADSET, BatteryComponent.LEFT -> reading.percent?.let { 12 }
                    BatteryComponent.RIGHT -> reading.percent?.let { 19 }
                    BatteryComponent.CASE -> 8
                }
            } else reading.percent
            percent ?: return
            if (percent >= threshold + RECOVERY_GAP) alerted.remove(component)
            if ((!simulateLowBattery && reading.charging) || percent > threshold) {
                lowLevels.remove(component)
            } else if (alerted.add(component)) {
                lowLevels[component] = percent
                newWarnings += component
            } else if (component in lowLevels) {
                lowLevels[component] = percent
            }
        }
        observations.forEach { battery ->
            if (form == HeadsetFormFactor.HEADPHONES || battery.overall.available) {
                val overall = battery.overall.takeIf(BatteryReading::available)
                    ?: battery.left.takeIf(BatteryReading::available) ?: battery.right
                // Prefer actual split readings once either has been observed. An Android
                // aggregate remains useful when the adapter only supplies whole-device data.
                if (BatteryComponent.LEFT !in alerted && BatteryComponent.RIGHT !in alerted) {
                    update(BatteryComponent.HEADSET, overall)
                }
            } else if (form == HeadsetFormFactor.TWS && (battery.left.available || battery.right.available)) {
                // A private split report supersedes an earlier aggregate warning for low ears.
                val aggregateWasShown = lowLevels.remove(BatteryComponent.HEADSET) != null
                val aggregateWasNew = newWarnings.remove(BatteryComponent.HEADSET)
                if (alerted.remove(BatteryComponent.HEADSET)) {
                    val threshold = settings.headsetLow.percent
                    fun transfer(component: BatteryComponent, reading: BatteryReading) {
                        val percent = reading.percent ?: return
                        if (threshold == null || percent >= threshold + RECOVERY_GAP) return
                        alerted += component
                        if (aggregateWasShown && !reading.charging && percent <= threshold) {
                            lowLevels[component] = percent
                            if (aggregateWasNew) newWarnings += component
                        }
                    }
                    transfer(BatteryComponent.LEFT, battery.left)
                    transfer(BatteryComponent.RIGHT, battery.right)
                }
                update(BatteryComponent.LEFT, battery.left)
                update(BatteryComponent.RIGHT, battery.right)
            }
            if (form == HeadsetFormFactor.TWS) update(BatteryComponent.CASE, battery.case)
        }
        val canPost = newWarnings.any(lowLevels::containsKey)
        return if (canPost || previous != lowLevels) Notice(lowLevels.toMap(), canPost) else null
    }

    fun configure(settings: BatteryPresentationSettings): Notice? {
        val changed = lowLevels.entries.removeAll { (component, percent) ->
            component.threshold(settings)?.let { percent > it } ?: true
        }
        return if (changed) Notice(lowLevels.toMap(), canPost = false) else null
    }

    fun suppress(): Notice? {
        if (lowLevels.isEmpty()) return null
        lowLevels.clear()
        return Notice(emptyMap(), canPost = false)
    }

    private companion object {
        const val RECOVERY_GAP = 5
    }
}
