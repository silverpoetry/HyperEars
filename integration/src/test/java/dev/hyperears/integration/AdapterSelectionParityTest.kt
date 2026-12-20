package dev.hyperears.integration

import org.junit.Assert.*
import org.junit.Test

class AdapterSelectionParityTest {
    @Test
    fun catalogIdsAreUniqueAndAllPublishedCandidatesStartLocked() {
        val registry = EarbudAdapterRegistry
        val all = registry.adapters
        assertEquals(all.size, all.distinctBy { it.id }.size)
        val probes = registry.probeGroups.flatMap { it.adapters }.map { it.id }.toSet()
        all.filter { it.id in probes && it.privateProtocolRequired }.forEach { candidate ->
            val snapshot = candidate.snapshot()
            assertTrue(candidate.id, candidate.canStartProbe())
            assertEquals(candidate.id, BatterySource.SYSTEM_AGGREGATE, snapshot.batterySource)
            assertEquals(candidate.id, EarbudCapabilities(battery = true, audioHandoff = true), snapshot.capabilities)
            assertTrue(candidate.id, snapshot.supportedNoiseModes.isEmpty())
            assertNull(candidate.id, snapshot.presentationId)
        }
    }

    @Test
    fun onlyPrematurePrivateFeaturesBlockAProbe() {
        fun candidate(source: BatterySource, control: Boolean) = object : StandardEarbudAdapter() {
            override val privateProtocolRequired = true
            override val batterySource = source
            override val capabilities = EarbudCapabilities(noiseControl = control)
        }
        assertFalse(candidate(BatterySource.PRIVATE_PROTOCOL, false).canStartProbe())
        assertFalse(candidate(BatterySource.NONE, true).canStartProbe())
        assertTrue(candidate(BatterySource.NONE, false).canStartProbe())
        assertNotNull(EarbudAdapterRegistry.select(EarbudIdentity("OnePlus Buds 4", true)))
    }

    @Test
    fun metadataSelectionMatchesFreshCandidatesInOriginalOrder() {
        val registry = EarbudAdapterRegistry
        val initial = registry.probeGroups.flatMap { it.adapters }.map { it.id }.toSet()
        val candidates = registry.adapters.filter { it.id in initial }
        val names = candidates.map { it.displayName } + listOf(null, "LE_WH-1000XM4", "OnePlus Buds Pro 2",
            "Galaxy Buds2 Pro (A1B2)", "Unknown", "AirPods Pro", "WH-1000XM4")
        for (name in names) {
            val identity = EarbudIdentity(name, true)
            val first = candidates.firstOrNull { it.matches(identity) }
            for (disabled in listOf(emptySet(), setOfNotNull(first?.id))) {
                val expected = if (PlatformReservedHeadsetPolicy.reserves(identity)) null
                    else candidates.firstOrNull { it.id !in disabled && it.matches(identity) }
                assertEquals(name, expected?.id, registry.select(identity, disabled)?.id)
            }
        }
    }

    @Test
    fun choicesAlwaysCreateIndependentSessions() {
        val choice = requireNotNull(EarbudAdapterRegistry.select(EarbudIdentity("Galaxy Buds2 Pro", true)))
        assertNotSame(choice.create(), choice.create())
        assertNull(EarbudAdapterRegistry.select(EarbudIdentity("AirPods", true), forcedAdapterId = choice.id))
    }
}
