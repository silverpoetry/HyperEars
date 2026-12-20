package dev.hyperears.integration

import org.junit.Assert.*
import org.junit.Test

class AdapterSelectionParityTest {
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
