package dev.hyperears.integration

import dev.hyperears.protocol.bose.BoseBmapWireCodec
import dev.hyperears.protocol.bose.BoseProductCatalog
import java.util.Locale

/**
 * Shared Bose BMAP headset behavior.
 *
 * Family detection only reads properties already cached by Android. The private channel then
 * confirms Bose's product ID through BMAP `[0.3]`; names and OUIs never unlock model controls.
 */
open class BoseEarbudAdapter(
    transferredSession: ProtocolSession? = null,
    initialRuntimeState: AdapterRuntimeState = AdapterRuntimeState(),
) : StandardEarbudAdapter(transferredSession, initialRuntimeState) {
    override val id: String = ID
    override val displayName: String get() = definition.displayName
    override val resolution: AdapterResolution = AdapterResolution.FAMILY_MATCH
    override val controlApps: List<ControlAppSpec> = listOf(
        ControlAppCatalog.bose,
        ControlAppCatalog.boseChina,
        ControlAppCatalog.boseConnect,
    )
    override val privateProtocolRequired: Boolean = true
    override val transportReadiness: TransportReadiness =
        TransportReadiness.PROTOCOL_HANDSHAKE
    override val transports: List<EarbudTransportSpec> = listOf(
        RfcommEndpointSpec.Channel(number = 8),
        RfcommEndpointSpec.ServiceUuid(
            uuid = STANDARD_SPP_UUID,
            id = "spp-uuid",
        ),
        RfcommEndpointSpec.ServiceUuid(
            // This is the Apple iAP2 accessory-side service UUID. Bose uses it as one
            // BMAP/RFCOMM endpoint, but other vendors advertise the same service too.
            uuid = IAP2_ACCESSORY_UUID,
            id = "iap2-accessory-rfcomm",
        ),
        RfcommEndpointSpec.Channel(number = 2),
    )
    open val wireConfig: BoseWireConfig? = null

    override fun matches(identity: EarbudIdentity): Boolean = definition.matches(identity)

    override fun createProtocolSession(): ProtocolSession =
        BoseBmapProtocolSession(
            expectedProductId = wireConfig?.productId,
            fallbackFormFactor = formFactor,
        ).also { session -> wireConfig?.let(session::configure) }

    override fun onProductIdentified(productId: Int): HandshakeResult? {
        if (wireConfig?.productId == productId) return null
        val identifiedConfig = BoseBmapModelRegistry.find(productId) ?: return null
        if (!isAdapterEnabled(identifiedConfig.modelId)) return null
        val session = protocolSession as? BoseBmapProtocolSession ?: return null
        val next = BoseRuntimeAdapterFactory.create(
            productId = productId,
            protocolSession = session,
            runtimeState = runtimeState(),
        ) ?: return null
        return selectReplacement(next, AdapterActivation.KEEP_CHANNEL_READY)
    }

    override fun onCapabilitiesIdentified(
        battery: Boolean,
        noiseModes: Set<NoiseMode>,
    ): HandshakeResult? {
        val session = protocolSession as? BoseBmapProtocolSession ?: return null
        val discovered = session.discoveredConfig
            ?: return super.onCapabilitiesIdentified(battery, noiseModes)
        val nextConfig = wireConfig?.copy(noiseControl = discovered.noiseControl) ?: discovered
        if (wireConfig == nextConfig) {
            return super.onCapabilitiesIdentified(battery, noiseModes)
        }
        val next = BoseRuntimeAdapterFactory.create(
            configuration = nextConfig,
            formFactor = formFactor,
            displayName = if (wireConfig == null) {
                BoseCapabilityConfigRegistry.displayName(formFactor, nextConfig)
            } else {
                displayName
            },
            presentationId = miLinkCardPresentationId
                ?: BoseCapabilityConfigRegistry.presentationId(nextConfig),
            protocolSession = session,
            runtimeState = runtimeState(),
        )
        return selectReplacement(next, AdapterActivation.KEEP_CHANNEL_READY)
    }

    companion object {
        const val ID = "bose-bmap-family"
        const val STANDARD_SPP_UUID = "00001101-0000-1000-8000-00805f9b34fb"
        /**
         * Common Apple iAP2 accessory-side UUID used by Bose for a legacy BMAP RFCOMM endpoint.
         * It is transport-only and must never be used as a Bose identity predicate.
         */
        const val IAP2_ACCESSORY_UUID = "00000000-deca-fade-deca-deafdecacaff"

        /** Bluetooth SIG service UUID assigned to Bose Corporation for its BMAP BLE service. */
        const val BOSE_BMAP_BLE_SERVICE_UUID = "0000febe-0000-1000-8000-00805f9b34fb"

        /** @deprecated Use [IAP2_ACCESSORY_UUID]; this UUID is not a Bose identity. */
        @Deprecated("Transport endpoint only; do not use for device identity")
        const val BMAP_UUID = IAP2_ACCESSORY_UUID

        private val BOSE_NAME_MARKERS = setOf(
            "bose",
            "quietcomfort",
            "qc30",
            "qc35",
            "qc45",
            "soundsport",
        )

        /** Bose-owned OUI observed on the locally captured QuietComfort Headphones. */
        private val BOSE_OUIS = setOf("BC:87:FA")

        internal val definition = AdapterDefinition(
            ID, "Bose BMAP headset", AdapterResolution.FAMILY_MATCH, ::BoseEarbudAdapter,
        ) { identity ->
            if (!identity.standardHeadset || identity.nativeSystemEarbud) return@AdapterDefinition false
            val name = identity.normalizedName
            val oui = identity.deviceAddress
                ?.uppercase(Locale.ROOT)
                ?.take(8)
            val hasBoseVendorService = identity.serviceUuids.any { uuid ->
                uuid.equals(BOSE_BMAP_BLE_SERVICE_UUID, ignoreCase = true)
            }
            hasBoseVendorService || BOSE_NAME_MARKERS.any(name::contains) || oui in BOSE_OUIS
        }
    }
}

/** Bose's over-ear family, selected from Android's stable Bluetooth device class. */
open class BoseHeadphonesAdapter(
    transferredSession: ProtocolSession? = null,
    initialRuntimeState: AdapterRuntimeState = AdapterRuntimeState(),
) : BoseEarbudAdapter(transferredSession, initialRuntimeState) {
    override val id: String = ID
    override val displayName: String get() = definition.displayName
    override val formFactor: HeadsetFormFactor = HeadsetFormFactor.HEADPHONES

    override fun matches(identity: EarbudIdentity): Boolean = definition.matches(identity)

    companion object {
        const val ID = "bose-headphones-family"

        // android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES
        const val BLUETOOTH_DEVICE_CLASS_HEADPHONES = 0x0418

        internal val definition = AdapterDefinition(
            ID, "Bose headphones", AdapterResolution.FAMILY_MATCH, ::BoseHeadphonesAdapter,
        ) { identity ->
            BoseEarbudAdapter.definition.matches(identity) &&
                (
                    identity.bluetoothDeviceClass == BLUETOOTH_DEVICE_CLASS_HEADPHONES ||
                        identity.normalizedName.contains("headphones")
                    )
        }
    }
}

/** Wire-level noise-control dialect owned by a concrete Bose adapter. */
sealed interface BoseNoiseControlConfig {
    val supportedModes: Set<NoiseMode>

    data class AudioModes(
        val quietModeIndex: Int = 0,
        val awareModeIndex: Int = 1,
        val additionalAncModeIndices: Set<Int> = emptySet(),
        val fullAwareCnc: Int = 10,
        val modeConfigLayout: BoseBmapWireCodec.ModeConfigLayout? = null,
        val windModeFromConfig: Boolean = false,
        override val supportedModes: Set<NoiseMode>,
    ) : BoseNoiseControlConfig

    data class Anr(
        val offValue: Int = 0,
        val highValue: Int = 1,
        val windValue: Int = 2,
        override val supportedModes: Set<NoiseMode> = setOf(
            NoiseMode.ANC,
            NoiseMode.OFF,
            NoiseMode.WIND,
        ),
    ) : BoseNoiseControlConfig

    data class Cnc(
        val maximumRawLevel: Int = 10,
        override val supportedModes: Set<NoiseMode> = setOf(
            NoiseMode.ANC,
            NoiseMode.OFF,
            NoiseMode.TRANSPARENCY,
        ),
    ) : BoseNoiseControlConfig
}

/**
 * Immutable wire configuration embedded in a Bose adapter.
 *
 * [productId] is present for a concrete model confirmed by `[0.3]`. It is absent only for a
 * family fallback whose wire dialect was established by a successful read-only capability probe.
 */
data class BoseWireConfig(
    val productId: Int?,
    val modelId: String,
    val noiseControl: BoseNoiseControlConfig? = null,
)

/** Common concrete-model behavior for Bose products represented as TWS/in-ear devices. */
abstract class BoseBmapModelAdapter internal constructor(model: BoseModel) : BoseEarbudAdapter() {
    final override val id: String = model.config.modelId
    final override val displayName: String = model.product.displayName
    final override val wireConfig: BoseWireConfig = model.config
    final override val miLinkCardPresentationId = model.miLinkCardPresentationId
    final override val supportedNoiseModes = wireConfig.noiseControl?.supportedModes.orEmpty()
    final override val capabilities: EarbudCapabilities = super.capabilities.copy(
        battery = true,
        noiseControl = supportedNoiseModes.isNotEmpty(),
        windNoiseControl = NoiseMode.WIND in supportedNoiseModes,
    )
    final override val resolution: AdapterResolution = AdapterResolution.PROTOCOL_CONFIRMED

    /** Concrete Bose models are selected by BMAP product ID, never by a mutable display name. */
    final override fun matches(identity: EarbudIdentity): Boolean = false
}

/** Common concrete-model behavior for Bose over-ear products. */
abstract class BoseBmapHeadphonesModelAdapter internal constructor(model: BoseModel) : BoseHeadphonesAdapter() {
    final override val id: String = model.config.modelId
    final override val displayName: String = model.product.displayName
    final override val wireConfig: BoseWireConfig = model.config
    final override val miLinkCardPresentationId = model.miLinkCardPresentationId
    final override val supportedNoiseModes = wireConfig.noiseControl?.supportedModes.orEmpty()
    final override val capabilities: EarbudCapabilities = super.capabilities.copy(
        battery = true,
        noiseControl = supportedNoiseModes.isNotEmpty(),
        windNoiseControl = NoiseMode.WIND in supportedNoiseModes,
    )
    final override val resolution: AdapterResolution = AdapterResolution.PROTOCOL_CONFIRMED

    /** Concrete Bose models are selected by BMAP product ID, never by a mutable display name. */
    final override fun matches(identity: EarbudIdentity): Boolean = false
}

private class BoseConfirmedEarbudAdapter(
    private val configuration: BoseWireConfig,
    override val displayName: String,
    override val miLinkCardPresentationId: MiLinkCardPresentationId?,
    session: BoseBmapProtocolSession,
    runtimeState: AdapterRuntimeState,
) : BoseEarbudAdapter(session, runtimeState) {
    override val id: String = configuration.modelId
    override val wireConfig: BoseWireConfig = configuration
    override val resolution: AdapterResolution = AdapterResolution.PROTOCOL_CONFIRMED
    override val supportedNoiseModes: Set<NoiseMode> =
        configuration.noiseControl?.supportedModes.orEmpty()
    override val capabilities: EarbudCapabilities = super.capabilities.copy(
        battery = true,
        noiseControl = supportedNoiseModes.isNotEmpty(),
        windNoiseControl = NoiseMode.WIND in supportedNoiseModes,
    )
    override fun matches(identity: EarbudIdentity): Boolean = false

    init {
        session.configure(configuration)
    }
}

private class BoseConfirmedHeadphonesAdapter(
    private val configuration: BoseWireConfig,
    override val displayName: String,
    override val miLinkCardPresentationId: MiLinkCardPresentationId?,
    session: BoseBmapProtocolSession,
    runtimeState: AdapterRuntimeState,
) : BoseHeadphonesAdapter(session, runtimeState) {
    override val id: String = configuration.modelId
    override val wireConfig: BoseWireConfig = configuration
    override val resolution: AdapterResolution = AdapterResolution.PROTOCOL_CONFIRMED
    override val supportedNoiseModes: Set<NoiseMode> =
        configuration.noiseControl?.supportedModes.orEmpty()
    override val capabilities: EarbudCapabilities = super.capabilities.copy(
        battery = true,
        noiseControl = supportedNoiseModes.isNotEmpty(),
        windNoiseControl = NoiseMode.WIND in supportedNoiseModes,
    )
    override fun matches(identity: EarbudIdentity): Boolean = false

    init {
        session.configure(configuration)
    }
}

internal object BoseRuntimeAdapterFactory {
    fun create(
        productId: Int,
        protocolSession: BoseBmapProtocolSession,
        runtimeState: AdapterRuntimeState,
    ): EarbudAdapter? {
        val definition = BoseBmapModelRegistry.model(productId) ?: return null
        return create(
            configuration = definition.config,
            formFactor = definition.formFactor,
            displayName = definition.product.displayName,
            presentationId = definition.miLinkCardPresentationId,
            protocolSession = protocolSession,
            runtimeState = runtimeState,
        )
    }

    fun create(
        configuration: BoseWireConfig,
        formFactor: HeadsetFormFactor,
        displayName: String,
        presentationId: MiLinkCardPresentationId?,
        protocolSession: BoseBmapProtocolSession,
        runtimeState: AdapterRuntimeState,
    ): EarbudAdapter = if (formFactor == HeadsetFormFactor.HEADPHONES) {
            BoseConfirmedHeadphonesAdapter(
                configuration,
                displayName,
                presentationId,
                protocolSession,
                runtimeState,
            )
        } else {
            BoseConfirmedEarbudAdapter(
                configuration,
                displayName,
                presentationId,
                protocolSession,
                runtimeState,
            )
        }
}

/** Opaque presentation contracts shared by models with the same native-card semantics. */
object BoseMiLinkPresentationIds {
    val TWO_MODE = MiLinkCardPresentationId("bose-anc-aware-two-mode")
    val WIND_REPLACES_OFF = MiLinkCardPresentationId("bose-wind-replaces-off")
    val WIND_REPLACES_TRANSPARENCY =
        MiLinkCardPresentationId("bose-wind-replaces-transparency")
}
