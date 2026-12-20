package dev.hyperears.integration

import dev.hyperears.protocol.bose.BoseBmapWireCodec
import dev.hyperears.protocol.bose.BoseProductCatalog

/** Metadata for BMAP products. A response, not the Bluetooth name, selects one. */
internal class BoseModel(
    val formFactor: HeadsetFormFactor,
    create: (BoseModel) -> EarbudAdapter,
    id: String,
    val product: BoseProductCatalog.Product,
    noiseControl: BoseNoiseControlConfig? = null,
    val miLinkCardPresentationId: MiLinkCardPresentationId? = null,
) {
    val config = BoseWireConfig(product.productId, id, noiseControl)
    val definition = AdapterDefinition(id, product.displayName, AdapterResolution.PROTOCOL_CONFIRMED,
        factory = { create(this) }, matches = { false })
}

/** QuietComfort 35 (`wolfcastle`, product `0x400C`). */
private val quietComfort35 = BoseModel(
    formFactor = HeadsetFormFactor.HEADPHONES,
    create = { BoseQuietComfort35Adapter() },
    id = "bose-quietcomfort-35-400c",
    product = BoseProductCatalog.QUIETCOMFORT_35,
    noiseControl = BoseNoiseControlConfig.Anr(),
    miLinkCardPresentationId = BoseMiLinkPresentationIds.WIND_REPLACES_TRANSPARENCY,
)

class BoseQuietComfort35Adapter : BoseBmapHeadphonesModelAdapter(quietComfort35)

/** QuietComfort 35 II (`baywolf`, product `0x4020`). */
private val quietComfort35II = BoseModel(
    formFactor = HeadsetFormFactor.HEADPHONES,
    create = { BoseQuietComfort35IIAdapter() },
    id = "bose-quietcomfort-35-ii-4020",
    product = BoseProductCatalog.QUIETCOMFORT_35_II,
    noiseControl = BoseNoiseControlConfig.Anr(),
    miLinkCardPresentationId = BoseMiLinkPresentationIds.WIND_REPLACES_TRANSPARENCY,
)

class BoseQuietComfort35IIAdapter : BoseBmapHeadphonesModelAdapter(quietComfort35II)

/** Noise Cancelling Headphones 700 (`goodyear`, product `0x4024`). */
private val noiseCancellingHeadphones700 = BoseModel(
    formFactor = HeadsetFormFactor.HEADPHONES,
    create = { BoseNoiseCancellingHeadphones700Adapter() },
    id = "bose-nc-headphones-700-4024",
    product = BoseProductCatalog.NC_HEADPHONES_700,
    noiseControl = BoseNoiseControlConfig.Cnc(),
)

class BoseNoiseCancellingHeadphones700Adapter : BoseBmapHeadphonesModelAdapter(noiseCancellingHeadphones700)

/** QuietComfort 45 (`duran`, product `0x4039`). */
private val quietComfort45 = BoseModel(
    formFactor = HeadsetFormFactor.HEADPHONES,
    create = { BoseQuietComfort45Adapter() },
    id = "bose-quietcomfort-45-4039",
    product = BoseProductCatalog.QUIETCOMFORT_45,
    noiseControl = twoModeAudioModes(),
    miLinkCardPresentationId = BoseMiLinkPresentationIds.TWO_MODE,
)

class BoseQuietComfort45Adapter : BoseBmapHeadphonesModelAdapter(quietComfort45)

/** QuietComfort Ultra Headphones (`lonestarr`, product `0x4066`). */
private val quietComfortUltraHeadphones = BoseModel(
    formFactor = HeadsetFormFactor.HEADPHONES,
    create = { BoseQuietComfortUltraHeadphonesAdapter() },
    id = "bose-quietcomfort-ultra-headphones-4066",
    product = BoseProductCatalog.QUIETCOMFORT_ULTRA_HEADPHONES,
    noiseControl = twoModeAudioModes(additionalAncModeIndices = setOf(2, 3)),
    miLinkCardPresentationId = BoseMiLinkPresentationIds.TWO_MODE,
)

class BoseQuietComfortUltraHeadphonesAdapter : BoseBmapHeadphonesModelAdapter(quietComfortUltraHeadphones)

/** QuietComfort Headphones (`prince`, product `0x4075`), locally verified. */
private val quietComfortHeadphones = BoseModel(
    formFactor = HeadsetFormFactor.HEADPHONES,
    create = { BoseQuietComfortHeadphonesAdapter() },
    id = "bose-quietcomfort-headphones-4075",
    product = BoseProductCatalog.QUIETCOMFORT_HEADPHONES,
    noiseControl = BoseNoiseControlConfig.AudioModes(
        quietModeIndex = 0,
        awareModeIndex = 1,
        fullAwareCnc = 10,
        modeConfigLayout = BoseBmapWireCodec.PRINCE_MODE_CONFIG_LAYOUT,
        windModeFromConfig = true,
        supportedModes = setOf(
            NoiseMode.ANC,
            NoiseMode.TRANSPARENCY,
            NoiseMode.WIND,
        ),
    ),
    miLinkCardPresentationId = BoseMiLinkPresentationIds.WIND_REPLACES_OFF,
)

class BoseQuietComfortHeadphonesAdapter : BoseBmapHeadphonesModelAdapter(quietComfortHeadphones) {
    companion object {
        const val ID = "bose-quietcomfort-headphones-4075"
        const val PRODUCT_ID = 0x4075
        val PRESENTATION_ID = BoseMiLinkPresentationIds.WIND_REPLACES_OFF
    }
}

/** QuietComfort Ultra Headphones (2nd Gen) (`wolverine`, product `0x4082`). */
private val quietComfortUltraHeadphones2 = BoseModel(
    formFactor = HeadsetFormFactor.HEADPHONES,
    create = { BoseQuietComfortUltraHeadphones2Adapter() },
    id = "bose-quietcomfort-ultra-headphones-2-4082",
    product = BoseProductCatalog.QUIETCOMFORT_ULTRA_HEADPHONES_2,
    noiseControl = twoModeAudioModes(additionalAncModeIndices = setOf(2, 3)),
    miLinkCardPresentationId = BoseMiLinkPresentationIds.TWO_MODE,
)

class BoseQuietComfortUltraHeadphones2Adapter : BoseBmapHeadphonesModelAdapter(quietComfortUltraHeadphones2)

/** QuietComfort Earbuds (`lando`, product `0x402F`). */
private val quietComfortEarbuds = BoseModel(
    formFactor = HeadsetFormFactor.TWS,
    create = { BoseQuietComfortEarbudsAdapter() },
    id = "bose-quietcomfort-earbuds-402f",
    product = BoseProductCatalog.QUIETCOMFORT_EARBUDS,
    noiseControl = twoModeAudioModes(),
    miLinkCardPresentationId = BoseMiLinkPresentationIds.TWO_MODE,
)

class BoseQuietComfortEarbudsAdapter : BoseBmapModelAdapter(quietComfortEarbuds)

/** QuietComfort Earbuds II (`smalls`, product `0x4064`). */
private val quietComfortEarbudsII = BoseModel(
    formFactor = HeadsetFormFactor.TWS,
    create = { BoseQuietComfortEarbudsIIAdapter() },
    id = "bose-quietcomfort-earbuds-ii-4064",
    product = BoseProductCatalog.QUIETCOMFORT_EARBUDS_II,
    noiseControl = twoModeAudioModes(),
    miLinkCardPresentationId = BoseMiLinkPresentationIds.TWO_MODE,
)

class BoseQuietComfortEarbudsIIAdapter : BoseBmapModelAdapter(quietComfortEarbudsII)

/** QuietComfort Ultra Earbuds (`scotty`, product `0x4072`). */
private val quietComfortUltraEarbuds = BoseModel(
    formFactor = HeadsetFormFactor.TWS,
    create = { BoseQuietComfortUltraEarbudsAdapter() },
    id = "bose-quietcomfort-ultra-earbuds-4072",
    product = BoseProductCatalog.QUIETCOMFORT_ULTRA_EARBUDS,
    noiseControl = twoModeAudioModes(additionalAncModeIndices = setOf(2, 3)),
    miLinkCardPresentationId = BoseMiLinkPresentationIds.TWO_MODE,
)

class BoseQuietComfortUltraEarbudsAdapter : BoseBmapModelAdapter(quietComfortUltraEarbuds)

/** QuietComfort Ultra Earbuds (2nd Gen) (`edith`, product `0x4062`). */
private val quietComfortUltraEarbuds2 = BoseModel(
    formFactor = HeadsetFormFactor.TWS,
    create = { BoseQuietComfortUltraEarbuds2Adapter() },
    id = "bose-quietcomfort-ultra-earbuds-2-4062",
    product = BoseProductCatalog.QUIETCOMFORT_ULTRA_EARBUDS_2,
    noiseControl = twoModeAudioModes(additionalAncModeIndices = setOf(2, 3)),
    miLinkCardPresentationId = BoseMiLinkPresentationIds.TWO_MODE,
)

class BoseQuietComfortUltraEarbuds2Adapter : BoseBmapModelAdapter(quietComfortUltraEarbuds2)

private class BoseCatalogModelAdapter(model: BoseModel) : BoseBmapModelAdapter(model)
private class BoseCatalogHeadphonesAdapter(model: BoseModel) : BoseBmapHeadphonesModelAdapter(model)

object BoseBmapModelRegistry {
    private val models = listOf(
        quietComfort35,
        quietComfort35II,
        noiseCancellingHeadphones700,
        quietComfort45,
        quietComfortUltraHeadphones,
        quietComfortHeadphones,
        quietComfortUltraHeadphones2,
        quietComfortEarbuds,
        quietComfortEarbudsII,
        quietComfortUltraEarbuds,
        quietComfortUltraEarbuds2,
        BoseModel(
            formFactor = HeadsetFormFactor.HEADPHONES,
            create = ::BoseCatalogHeadphonesAdapter,
            id = "bose-hearphones-4015",
            product = BoseProductCatalog.HEARPHONES,
        ),
        BoseModel(
            formFactor = HeadsetFormFactor.HEADPHONES,
            create = ::BoseCatalogHeadphonesAdapter,
            id = "bose-proflight-4021",
            product = BoseProductCatalog.PROFLIGHT,
        ),
        BoseModel(
            formFactor = HeadsetFormFactor.HEADPHONES,
            create = ::BoseCatalogHeadphonesAdapter,
            id = "bose-hearphones-ii-402b",
            product = BoseProductCatalog.HEARPHONES_II,
        ),
        BoseModel(
            formFactor = HeadsetFormFactor.TWS,
            create = ::BoseCatalogModelAdapter,
            id = "bose-soundsport-4012",
            product = BoseProductCatalog.SOUNDSPORT,
        ),
        BoseModel(
            formFactor = HeadsetFormFactor.TWS,
            create = ::BoseCatalogModelAdapter,
            id = "bose-soundsport-pulse-4013",
            product = BoseProductCatalog.SOUNDSPORT_PULSE,
        ),
        BoseModel(
            formFactor = HeadsetFormFactor.TWS,
            create = ::BoseCatalogModelAdapter,
            id = "bose-quietcontrol-30-4014",
            product = BoseProductCatalog.QUIETCONTROL_30,
        ),
        BoseModel(
            formFactor = HeadsetFormFactor.TWS,
            create = ::BoseCatalogModelAdapter,
            id = "bose-soundsport-free-4018",
            product = BoseProductCatalog.SOUNDSPORT_FREE,
        ),
        BoseModel(
            formFactor = HeadsetFormFactor.TWS,
            create = ::BoseCatalogModelAdapter,
            id = "bose-sport-earbuds-402d",
            product = BoseProductCatalog.SPORT_EARBUDS,
        ),
        BoseModel(
            formFactor = HeadsetFormFactor.TWS,
            create = ::BoseCatalogModelAdapter,
            id = "bose-sport-open-earbuds-403a",
            product = BoseProductCatalog.SPORT_OPEN_EARBUDS,
        ),
        BoseModel(
            formFactor = HeadsetFormFactor.TWS,
            create = ::BoseCatalogModelAdapter,
            id = "bose-ultra-open-earbuds-4068",
            product = BoseProductCatalog.ULTRA_OPEN_EARBUDS,
        ),
    )
    private val byProduct = models.associateBy { it.product.productId }
    internal val definitions = models.map { it.definition }
    val adapters: List<EarbudAdapter> get() = definitions.map { it.factory() }

    internal fun model(productId: Int): BoseModel? = byProduct[productId]
    fun find(productId: Int): BoseWireConfig? = model(productId)?.config
}

private fun twoModeAudioModes(
    additionalAncModeIndices: Set<Int> = emptySet(),
): BoseNoiseControlConfig.AudioModes = BoseNoiseControlConfig.AudioModes(
    additionalAncModeIndices = additionalAncModeIndices,
    supportedModes = setOf(NoiseMode.ANC, NoiseMode.TRANSPARENCY),
)
