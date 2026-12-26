package dev.hyperears.integration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlAppArbitrationTest {
    @Test
    fun dailingControllerBelongsToTheExactModelAndParticipatesInYielding() {
        val adapter = DailingT3Adapter()
        assertEquals(listOf(ControlAppCatalog.dailing), adapter.controlApps)
        assertEquals(ControlAppCatalog.dailing, ControlAppCatalog.find("com.dailing.audio"))
        assertEquals(ControlAppCatalog.dailing,
            ControlAppCatalog.activeOwner(adapter.controlApps, setOf("com.dailing.audio")))
        assertNull(ControlAppCatalog.activeOwner(adapter.controlApps, setOf("com.dailing.audio.clone")))
        assertNull(ControlAppCatalog.activeOwner(StandardEarbudAdapter().controlApps, setOf("com.dailing.audio")))
    }

    @Test
    fun theAstroControllerBelongsOnlyToTheVerifiedBrandVariant() {
        val adapter = TheAstroOpenProS2Adapter()
        assertEquals(listOf(ControlAppCatalog.theAstro), adapter.controlApps)
        assertEquals(ControlAppCatalog.theAstro, ControlAppCatalog.find("com.tytech.theastro.wear"))
        assertEquals(ControlAppCatalog.theAstro,
            ControlAppCatalog.activeOwner(adapter.controlApps, setOf("com.tytech.theastro.wear")))
        assertNull(ControlAppCatalog.activeOwner(adapter.controlApps, setOf("com.tytech.dreamewear")))
        assertTrue(FloS2SportGattAdapter().controlApps.isEmpty())
    }

    @Test
    fun simgotControllerBelongsOnlyToTheExactModelAndParticipatesInYielding() {
        val adapter = SimgotOnClipOneAdapter()
        assertEquals(listOf(ControlAppCatalog.simgotControl), adapter.controlApps)
        assertEquals(ControlAppCatalog.simgotControl, ControlAppCatalog.find("com.simgotcontrol.audio"))
        assertEquals(ControlAppCatalog.simgotControl,
            ControlAppCatalog.activeOwner(adapter.controlApps, setOf("com.simgotcontrol.audio")))
        assertNull(ControlAppCatalog.activeOwner(adapter.controlApps, setOf("com.simgotcontrol.audio.clone")))
        assertNull(ControlAppCatalog.activeOwner(StandardEarbudAdapter().controlApps, setOf("com.simgotcontrol.audio")))
    }

    @Test
    fun adaptersDeclareOnlyTheirVendorControllerApplications() {
        assertEquals(
            listOf(ControlAppCatalog.vivoEarphones),
            VivoTwsAir3ProAdapter().controlApps,
        )
        assertEquals(
            listOf(
                ControlAppCatalog.heyMelody,
                ControlAppCatalog.oplusWirelessEarphones,
                ControlAppCatalog.colorOsWirelessEarphones,
            ),
            OppoEarbudAdapter().controlApps,
        )
        assertEquals(
            listOf(ControlAppCatalog.sonySoundConnect),
            SonyEarbudAdapter().controlApps,
        )
        assertEquals(
            listOf(ControlAppCatalog.technicsAudioConnect),
            TechnicsEarbudAdapter().controlApps,
        )
        assertEquals(
            listOf(ControlAppCatalog.huaweiSmartAudio, ControlAppCatalog.huaweiAiLife),
            HuaweiFreebudsPro3Adapter().controlApps,
        )
        assertEquals(
            listOf(ControlAppCatalog.moondrop),
            MoondropPuddingAdapter().controlApps,
        )
        assertEquals(
            listOf(ControlAppCatalog.galaxyWearable, ControlAppCatalog.galaxyBuds2ProManager,
                ControlAppCatalog.galaxyBudsUnified),
            SamsungBuds2ProAdapter().controlApps,
        )
        assertEquals(
            listOf(ControlAppCatalog.moondrop),
            MoondropMirageAdapter().controlApps,
        )
        assertTrue(StandardEarbudAdapter().controlApps.isEmpty())
    }

    @Test
    fun activeOwnerPreservesAdapterDeclaredPriority() {
        val candidates = OppoEarbudAdapter().controlApps

        assertEquals(
            ControlAppCatalog.heyMelody,
            ControlAppCatalog.activeOwner(
                candidates,
                setOf(
                    ControlAppCatalog.colorOsWirelessEarphones.packageName,
                    ControlAppCatalog.heyMelody.packageName,
                ),
            ),
        )
        assertNull(ControlAppCatalog.activeOwner(candidates, emptySet()))
    }

    @Test
    fun boseFamiliesAndConcreteModelsInheritTheChinaController() {
        val expected = listOf(
            ControlAppCatalog.bose,
            ControlAppCatalog.boseChina,
            ControlAppCatalog.boseConnect,
        )
        val adapters = listOf(BoseEarbudAdapter(), BoseHeadphonesAdapter()) + BoseBmapModelRegistry.adapters
        adapters.forEach { adapter ->
            assertEquals(adapter.id, expected, adapter.controlApps)
            assertEquals(adapter.id, expected, adapter.snapshot().controlApps)
        }
        assertEquals(ControlAppCatalog.boseChina, ControlAppCatalog.find("com.bose.bosemusic.china"))
        assertNull(ControlAppCatalog.find("com.bose.bosemusic.china.clone"))
    }

    @Test
    fun alternateControllersParticipateWithoutChangingExistingPriority() {
        val cases = listOf(
            BoseHeadphonesAdapter().controlApps to ControlAppCatalog.boseChina,
            EdifierEarbudAdapter().controlApps to ControlAppCatalog.edifierConnex,
            QcyStandardGattAdapter().controlApps to ControlAppCatalog.qcyChina,
            QcyMelobudsN20Adapter().controlApps to ControlAppCatalog.qcyAudio,
            HuaweiFreebudsPro3Adapter().controlApps to ControlAppCatalog.huaweiAiLife,
        )
        cases.forEach { (candidates, alternate) ->
            assertEquals(alternate, ControlAppCatalog.find(alternate.packageName))
            assertEquals(alternate, ControlAppCatalog.activeOwner(candidates, setOf(alternate.packageName)))
            assertEquals(
                candidates.first(),
                ControlAppCatalog.activeOwner(
                    candidates,
                    setOf(candidates.first().packageName, alternate.packageName),
                ),
            )
        }
        assertTrue(StandardEarbudAdapter().controlApps.isEmpty())
    }

    @Test
    fun externalOwnerProjectionKeepsIdentityButRemovesPrivateControls() {
        val original = VivoTwsAir3ProAdapter().snapshot()

        val projection = original.standardIntegrationProjection()

        assertEquals(original.id, projection.id)
        assertEquals(original.formFactor, projection.formFactor)
        assertEquals(original.controlApps, projection.controlApps)
        assertFalse(projection.privateProtocolRequired)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, projection.batterySource)
        assertTrue(projection.capabilities.battery)
        assertTrue(projection.capabilities.audioHandoff)
        assertFalse(projection.capabilities.noiseControl)
        assertTrue(projection.supportedNoiseModes.isEmpty())
        assertNull(projection.presentationId)
        assertTrue(projection.transportKinds.isEmpty())
    }

    @Test
    fun externalAppOwnershipRepresentsAReadyStandardIntegrationSession() {
        val owner = ControlAppCatalog.bose
        val state = EarbudState(
            adapter = BoseEarbudAdapter().snapshot().standardIntegrationProjection(),
            lifecycle = DeviceLifecycle(
                systemProfile = SystemProfileState.CONNECTED,
                privateTransport = PrivateTransportState.NOT_REQUIRED,
                protocolHandshake = ProtocolHandshakeState.NOT_REQUIRED,
                controlOwnership = ControlOwnership.EXTERNAL_APP,
                externalControlApp = owner,
            ),
        )

        assertTrue(state.connected)
        assertFalse(state.privateProtocolRequired)
        assertEquals(owner, state.lifecycle.externalControlApp)
    }
}
