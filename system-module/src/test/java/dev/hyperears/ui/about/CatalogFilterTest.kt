package dev.hyperears.ui.about

import dev.hyperears.integration.AdapterResolution
import dev.hyperears.integration.EarbudAdapterRegistry
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.integration.InitialProtocolFailureResolution
import dev.hyperears.integration.StandardEarbudAdapter
import dev.hyperears.localization.ChineseLabels
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class CatalogFilterTest {
    @get:Rule val labels = ChineseLabels()

    private fun CatalogFilter.ids(query: String = "") = applyTo(filterSupportBrands(query))
        .flatMap { brand -> brand.entries.map { it.id } }

    @Test
    fun allRegisteredShapesAreDiscoverableWithoutTreatingMixedFamiliesAsSingleShapes() {
        val shapes = DeviceFilter.entries.mapNotNull { it.shape }
        assertEquals(HeadsetShape.entries.toSet(), shapes.toSet())
        assertEquals(shapes.size, shapes.distinct().size)
        for (type in DeviceFilter.entries) assertTrue(type.name, CatalogFilter(type).ids().isNotEmpty())
        assertEquals(listOf("bose-sport-open-earbuds-403a"), CatalogFilter(DeviceFilter.HOOK).ids())
        assertEquals(listOf("bose-ultra-open-earbuds-4068"), CatalogFilter(DeviceFilter.CLIP).ids("Bose"))
        assertTrue(CatalogFilter(DeviceFilter.WIRELESS).ids("QuietControl 30").isEmpty())
        assertTrue("bose-headphones-family" in CatalogFilter(DeviceFilter.MIXED).ids())
    }

    @Test
    fun matchingRequiresAllFeaturesButAcceptsAnyOfTheSelectedBrands() {
        val gaming = CatalogFilter(features = setOf(CatalogFeature.GAME))
        assertTrue("edifier-fitclip-ultra" in gaming.ids())
        val anc = gaming.copy(features = gaming.features.toggle(CatalogFeature.ANC))
        assertEquals(listOf("dailing-t3", "edifier-fitbuds-turbo", "rose-cambrian"), anc.ids())
        assertEquals(listOf("edifier-fitbuds-turbo"), anc.copy(brands = setOf("@edifier", "Bose")).ids())
        assertEquals(listOf("dailing-t3", "rose-cambrian"), anc.copy(evidence = setOf(EvidenceLevel.VERIFIED)).ids())
        assertTrue(anc.copy(type = DeviceFilter.CLIP).ids().isEmpty())
        assertEquals(listOf("sony-wf-c510"), CatalogFilter(features = setOf(CatalogFeature.AMBIENT)).ids("WF-C510"))
        assertTrue(CatalogFilter(features = setOf(CatalogFeature.ANC)).ids("WF-C510").isEmpty())
        assertTrue(CatalogFilter(features = setOf(CatalogFeature.WIND)).ids("Sport Open Earbuds").isEmpty())
        assertTrue(CatalogFilter(features = setOf(CatalogFeature.CASE)).ids("EDIFIER FitBuds Turbo").isEmpty())
        assertEquals(listOf("huawei-freeclip-2"), CatalogFilter(features = setOf(CatalogFeature.CASE)).ids("FreeClip 2"))
    }

    @Test
    fun connectionBehaviorMatchesAllRegisteredAdaptersIncludingInheritedFallbacks() {
        val adapters = EarbudAdapterRegistry.adapters.associateBy { it.id }
        for (entry in supportBrands.flatMap { it.entries }) for (id in entry.adapterIds) {
            val adapter = adapters.getValue(id)
            val fallback = adapter.resolveInitialProtocolFailure()
            val connection = entry.connection
            if (fallback is InitialProtocolFailureResolution.FallbackTo) {
                val expected = if (fallback.adapter.id == StandardEarbudAdapter.ID) Connection.AUTO_STANDARD else Connection.AUTO_BRAND
                assertEquals(id, expected, connection)
                continue
            }
            val kind = when {
                !adapter.privateProtocolRequired -> MatchKind.BASIC
                adapter.resolution == AdapterResolution.PROTOCOL_CONFIRMED || entry.id == "bose-headphones-family" ->
                    MatchKind.REFINE
                adapter.resolution == AdapterResolution.FAMILY_MATCH -> MatchKind.SERIES
                else -> MatchKind.MODEL
            }
            assertEquals(id, kind, connection.kind)
        }
    }

    @Test
    fun eachVisibleSupportChoiceSelectsADistinctSetOfEntries() {
        val options = MatchKind.entries.map { CatalogFilter(kinds = setOf(it)) } +
            EvidenceLevel.filters.map { CatalogFilter(evidence = setOf(it)) }
        val selections = options.map { it.ids().toSet() }
        assertTrue(selections.none { it.isEmpty() })
        assertEquals(options.size, selections.distinct().size)
        assertFalse(EvidenceLevel.STANDARD_FALLBACK in EvidenceLevel.filters)
        assertTrue("standard-bluetooth-headset" in CatalogFilter(kinds = setOf(MatchKind.BASIC)).ids())
    }

    @Test
    fun connectionFiltersRemainIndependentOfTestCoverage() {
        val fallback = CatalogFilter(kinds = setOf(MatchKind.FALLBACK))
        assertTrue("qcy-melobuds-n20" in fallback.ids("回退"))
        assertTrue("rose-earfree-protocol-family" in fallback.ids())
        assertFalse("rose-budsfeel-mk2" in fallback.ids())
        assertTrue("swarmoo-mo3-pro" in fallback.copy(evidence = setOf(EvidenceLevel.VERIFIED)).ids())
        assertTrue("theastro-openpro-s2" in fallback.ids())
        assertFalse("standard-bluetooth-headset" in fallback.ids())
        val bose = CatalogFilter(kinds = setOf(MatchKind.REFINE))
        assertEquals(bose.ids(), bose.ids("精炼"))
        assertEquals(bose.ids(), bose.ids("refinement"))
    }
}
