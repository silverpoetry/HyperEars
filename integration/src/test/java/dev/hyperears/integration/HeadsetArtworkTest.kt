package dev.hyperears.integration

import org.junit.Assert.*
import org.junit.Test

class HeadsetArtworkTest {
    @Test
    fun everyRegisteredModelInheritsArtworkWithoutOpeningPrivateCapabilities() {
        val adapters = EarbudAdapterRegistry.adapters
        assertTrue(adapters.isNotEmpty())
        adapters.forEach { adapter ->
            val before = adapter.snapshot()
            assertEquals(adapter.artwork, before.artwork)
            assertEquals(adapter.artwork,
                HeadsetArtworkTransport.decode(HeadsetArtworkTransport.encode(before.artwork)))
            assertEquals(before, adapter.snapshot())
        }
    }

    @Test
    fun eachModelHasAnExplicitShapeAndAllDeclarationsReferToTheCatalog() {
        val catalog = EarbudAdapterRegistry.groups.flatMap { it.adapters }
        val models = catalog.filter { it.kind == EarbudAdapterKind.MODEL }.map { it.id }
        val declared = HeadsetShape.byModel.keys
        assertEquals(emptySet<String>(), models.toSet() - declared)
        assertEquals(emptySet<String>(), declared - EarbudAdapterRegistry.adapterIds)
        assertEquals(HeadsetShape.entries.size, HeadsetShape.entries.map { it.artwork.headset }.distinct().size)
        HeadsetShape.entries.forEach { assertEquals(it, HeadsetShape.fromArtwork(it.artwork.headset)) }
    }

    @Test
    fun matchingDoesNotUseNamesAndVisualShapeCannotChangeBatteryTopology() {
        val models = EarbudAdapterRegistry.adapters.associateBy { it.id }
        fun checkShape(id: String, shape: HeadsetShape) {
            val model = models.getValue(id)
            assertEquals(id, shape.artwork, model.snapshot().artwork)
            assertEquals(id, model.formFactor, model.snapshot().formFactor)
        }
        checkShape("samsung-galaxy-buds3", HeadsetShape.OPEN_STEM)
        checkShape("samsung-galaxy-buds3-pro", HeadsetShape.IN_EAR)
        checkShape("sony-linkbuds", HeadsetShape.RING)
        checkShape("sony-linkbuds-s", HeadsetShape.BUD)
        checkShape("bose-quietcontrol-30-4014", HeadsetShape.NECKBAND)
        checkShape("bose-ultra-open-earbuds-4068", HeadsetShape.CLIP)
        checkShape("bose-sport-open-earbuds-403a", HeadsetShape.HOOK)
        checkShape("simgot-onclip-one", HeadsetShape.CLIP)
        checkShape("simgot-fld200", HeadsetShape.IN_EAR)
        checkShape("simgot-eh500", HeadsetShape.OVER_EAR)
        checkShape("simgot-eh500-old", HeadsetShape.OVER_EAR)
        assertEquals(HeadsetShape.IN_EAR, HeadsetShape.forModel(HeadsetFormFactor.TWS, "unknown"))
        assertEquals(HeadsetShape.OVER_EAR, HeadsetShape.forModel(HeadsetFormFactor.HEADPHONES, null))
    }

    @Test
    fun modelOverridesOnlyItsArtworkAndTransportPreservesIt() {
        val custom = HeadsetArtwork(HeadsetArtworkId("headset_example_model"),
            HeadsetArtworkId("headset_example_case"))
        val adapter = object : EarbudAdapter() {
            override val id = "example"
            override val displayName = "Example"
            override val artwork = custom
            override fun matches(identity: EarbudIdentity) = false
        }
        assertEquals(custom, adapter.snapshot().artwork)
        assertEquals(custom, HeadsetArtworkTransport.decode(HeadsetArtworkTransport.encode(custom)))
        assertFalse(adapter.snapshot().capabilities.noiseControl)
    }

    @Test
    fun resourcesCannotReferenceExternalPackagesOrFilesystemPaths() {
        listOf("../secret", "android:drawable/icon", "https://example.com/a.png", "headset_a/b")
            .forEach { assertTrue(runCatching { HeadsetArtworkId(it) }.isFailure) }
        assertNull(HeadsetArtworkTransport.decode("{}"))
    }
}
