package dev.hyperears.presentation

import dev.hyperears.integration.BatteryReading
import dev.hyperears.integration.EarbudBattery
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.HeadsetFormFactor
import dev.hyperears.integration.MiLinkStateCodec
import dev.hyperears.settings.BatteryPresentationSettings
import dev.hyperears.settings.BatteryReminderThreshold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryReminderPolicyTest {
    private val settings = BatteryPresentationSettings(
        retainCase = true,
        headsetLow = BatteryReminderThreshold.TWENTY,
        caseLow = BatteryReminderThreshold.TEN,
    )

    @Test
    fun retainsZeroForDisplayWithoutInventingChargingOrASecondObservation() {
        val session = BatteryReminderPolicy()
        val first = session.observe(
            listOf(EarbudBattery(case = BatteryReading(0, true))), HeadsetFormFactor.TWS, settings,
        )
        assertNull(first)
        assertNull(session.observe(listOf(EarbudBattery()), HeadsetFormFactor.TWS, settings))
        val display = EarbudState(retainedCasePercent = session.retainedCasePercent(settings))
        assertNull(display.battery.case.percent)
        assertEquals(BatteryReading(0, false), display.batteryForDisplay.case)
        assertEquals(listOf(0, -1, -1, 0, 0, 0), MiLinkStateCodec.batteryLevels(display))
        assertNull(BatteryReminderPolicy().retainedCasePercent(settings))
        assertNull(session.retainedCasePercent(settings.copy(retainCase = false)))
    }

    @Test
    fun enablingRetentionUsesTheLastValidReadingFromTheCurrentConnection() {
        val session = BatteryReminderPolicy()
        val off = BatteryPresentationSettings()
        val on = off.copy(retainCase = true)

        assertNull(session.observe(
            listOf(EarbudBattery(case = BatteryReading(64, false))), HeadsetFormFactor.TWS, off,
        ))
        assertNull(session.observe(listOf(EarbudBattery()), HeadsetFormFactor.TWS, off))
        assertNull(session.retainedCasePercent(off))
        assertNull(session.configure(on))
        assertEquals(64, session.retainedCasePercent(on))
        assertNull(session.retainedCasePercent(off))
        assertNull(BatteryReminderPolicy().retainedCasePercent(on))
    }

    @Test
    fun usesFreshReadingsAndRearmsOnlyAfterHysteresis() {
        val session = BatteryReminderPolicy()
        fun observe(level: Int?) = session.observe(
            listOf(EarbudBattery(case = BatteryReading(level, false))), HeadsetFormFactor.TWS, settings,
        )
        assertNull(observe(null))
        assertTrue(observe(10)!!.canPost)
        assertNull(observe(10))
        assertFalse(observe(8)!!.canPost)
        assertEquals(emptyMap<BatteryComponent, Int>(), observe(13)!!.levels)
        assertNull(observe(9))
        assertNull(observe(15))
        assertTrue(observe(0)!!.canPost)
        assertTrue(session.suppress()!!.levels.isEmpty())
        assertNull(observe(7))
    }

    @Test
    fun aggregateUpgradesToComponentDisplayWithoutRepeatingTheEarWarning() {
        val session = BatteryReminderPolicy()
        val aggregate = session.observe(
            listOf(EarbudBattery.fromSystemAggregate(18)), HeadsetFormFactor.TWS, settings,
        )!!
        assertEquals(mapOf(BatteryComponent.HEADSET to 18), aggregate.levels)
        val split = session.observe(
            listOf(EarbudBattery(left = BatteryReading(17, false), right = BatteryReading(42, false))),
            HeadsetFormFactor.TWS, settings,
        )!!
        assertEquals(mapOf(BatteryComponent.LEFT to 17), split.levels)
        assertFalse(split.canPost)
        val case = session.observe(
            listOf(EarbudBattery(case = BatteryReading(10, false))), HeadsetFormFactor.TWS, settings,
        )!!
        assertEquals(mapOf(BatteryComponent.LEFT to 17, BatteryComponent.CASE to 10), case.levels)
        assertTrue(case.canPost)
    }

    @Test
    fun permissionDenialDoesNotConsumeTheFirstEligibleReading() {
        val session = BatteryReminderPolicy()
        val reading = listOf(EarbudBattery(case = BatteryReading(8, false)))
        assertNull(session.observe(reading, HeadsetFormFactor.TWS, settings, allowReminders = false))
        assertEquals(8, session.retainedCasePercent(settings))
        assertTrue(session.observe(reading, HeadsetFormFactor.TWS, settings)!!.canPost)
    }
}
