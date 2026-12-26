package dev.hyperears.runtime

import dev.hyperears.integration.GattPeerSelection
import dev.hyperears.integration.GattScanFilterSpec
import dev.hyperears.integration.GattTransportSpec
import dev.hyperears.integration.QcyCrosskyC50sAdapter
import dev.hyperears.integration.RoseLuliXAdapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionFilterTest {
    @Test
    fun ceramicsXHasTwoIndependentAdvertisementFiltersOnlyOnAndroid15() {
        val spec = RoseLuliXAdapter().transports.single() as GattTransportSpec
        val peer = spec.peerSelection as GattPeerSelection.CompanionDevice
        assertEquals(
            listOf(
                GattScanFilterSpec(deviceName = "CERAMICS X BLE"),
                GattScanFilterSpec(manufacturerId = 0x8418),
            ),
            peer.platformFilters(35),
        )
        assertTrue(peer.platformFilters(34).isEmpty())
        assertTrue(peer.platformFilters(36).isEmpty())
        assertEquals(20_000L, peer.scanTimeoutMs)
    }

    @Test
    fun cachedNamesDoNotRestrictManufacturerScansWithoutAlternatives() {
        val spec = RoseLuliXAdapter().transports.single() as GattTransportSpec
        val peer = (spec.peerSelection as GattPeerSelection.CompanionDevice).copy(
            filter = GattScanFilterSpec(manufacturerId = 0x8418, deviceName = "cached"),
            alternativeFilters = emptyList(),
        )
        val expected = listOf(GattScanFilterSpec(manufacturerId = 0x8418))
        assertEquals(expected, peer.platformFilters(35))
        assertEquals(expected, peer.platformFilters(36))
    }

    @Test
    fun qcyRetainsOneManufacturerFilterAcrossHosts() {
        val spec = QcyCrosskyC50sAdapter().transports.filterIsInstance<GattTransportSpec>()
            .single { it.peerSelection is GattPeerSelection.CompanionDevice }
        val peer = spec.peerSelection as GattPeerSelection.CompanionDevice
        val expected = listOf(GattScanFilterSpec(manufacturerId = 0x521C))
        assertEquals(expected, peer.platformFilters(35))
        assertEquals(expected, peer.platformFilters(36))
    }
}
