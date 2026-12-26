package dev.hyperears.integration

enum class EarbudAdapterKind {
    MODEL,
    FAMILY,
    STANDARD,
}

data class EarbudAdapterDescriptor(
    val id: String,
    val displayName: String,
    val kind: EarbudAdapterKind,
) {
    init {
        require(id.isNotBlank())
        require(displayName.isNotBlank())
    }
}

data class EarbudAdapterGroup(
    val id: String,
    val displayName: String,
    val adapters: List<EarbudAdapterDescriptor>,
) {
    init {
        require(id.isNotBlank())
        require(displayName.isNotBlank())
        require(adapters.isNotEmpty())
    }
}

/** Before a handshake a private candidate may offer standard Bluetooth features only. */
internal fun EarbudAdapter.canStartProbe(): Boolean {
    if (!privateProtocolRequired) return true
    val caps = effectiveCapabilities()
    return transportReadiness == TransportReadiness.PROTOCOL_HANDSHAKE &&
        effectiveBatterySource() != BatterySource.PRIVATE_PROTOCOL &&
        !caps.noiseControl && !caps.windNoiseControl && !caps.spatialAudio &&
        !caps.wearDetection && !caps.findDevice &&
        effectiveSupportedNoiseModes().isEmpty() && miLinkCardPresentationId == null
}

/** Captures the selected factory, never the device, transport or an adapter instance. */
class AdapterSelection internal constructor(
    val id: String,
    private val factory: () -> EarbudAdapter,
) {
    fun create(): EarbudAdapter? = factory().takeIf {
        it.id == id && it.integrationEnabled && it.canStartProbe()
    }
}

/** A matcher sees only the Bluetooth identity and immutable model configuration. */
internal class AdapterDefinition(
    val id: String,
    val displayName: String,
    resolution: AdapterResolution,
    val factory: () -> EarbudAdapter,
    val matches: (EarbudIdentity) -> Boolean,
) {
    val descriptor = EarbudAdapterDescriptor(id, displayName, when (resolution) {
        AdapterResolution.STANDARD -> EarbudAdapterKind.STANDARD
        AdapterResolution.FAMILY_MATCH -> EarbudAdapterKind.FAMILY
        AdapterResolution.EXACT_MATCH, AdapterResolution.PROTOCOL_CONFIRMED -> EarbudAdapterKind.MODEL
    })
    val selection = AdapterSelection(id, factory)
}

object EarbudAdapterRegistry {
    private data class GroupMetadata(val id: String, val displayName: String)
    private class Registration(val group: GroupMetadata, val definition: AdapterDefinition)

    private val vivoGroup = GroupMetadata("vivo", "vivo / iQOO")
    private val oppoGroup = GroupMetadata("oppo", "OPPO Enco")
    private val onePlusGroup = GroupMetadata("oneplus", "OnePlus / 一加")
    private val starRingGroup =
        GroupMetadata("starring", "StarRing / 籁特易耳")
    private val boseGroup = GroupMetadata("bose", "Bose")
    private val edifierGroup =
        GroupMetadata("edifier", "Edifier / 漫步者")
    private val roseGroup =
        GroupMetadata("rose", "ROSESELSA / 弱水时砂")
    private val niceHckGroup =
        GroupMetadata("nicehck", "NiceHCK / 原道")
    private val moondropGroup =
        GroupMetadata("moondrop", "MOONDROP / 水月雨")
    private val honorGroup = GroupMetadata("honor", "荣耀")
    private val huaweiGroup = GroupMetadata("huawei", "华为")
    private val sonyGroup = GroupMetadata("sony", "Sony")
    private val qcyGroup = GroupMetadata("qcy", "QCY")
    private val flos2Group = GroupMetadata("flos2", "Dreame / TheAstro")
    private val swarmooGroup = GroupMetadata("swarmoo", "SWARMOO / 贝壳王子")
    private val simgotGroup = GroupMetadata("simgot", "SIMGOT / 兴戈")
    private val technicsGroup = GroupMetadata("technics", "Technics")
    private val sennheiserGroup = GroupMetadata("sennheiser", "Sennheiser")
    private val samsungGroup = GroupMetadata("samsung", "Samsung Galaxy Buds")
    private val dailingGroup = GroupMetadata("dailing", "戴灵 / DAILING")
    private val standardGroup = GroupMetadata("standard", "标准蓝牙耳机")

    private val initialRegistrations: List<Registration> = buildList {
        add(Registration(vivoGroup, VivoTwsAir3ProAdapter.definition))
        add(Registration(vivoGroup, VivoTws3eAdapter.definition))
        add(Registration(vivoGroup, VivoEarbudAdapter.definition))
        add(Registration(starRingGroup, StarRingUltraAdapter.definition))
        add(Registration(starRingGroup, StarRingEarbudAdapter.definition))
        add(Registration(oppoGroup, OppoEncoAir2ProAdapter.definition))
        add(Registration(oppoGroup, OppoEncoFree4Adapter.definition))
        add(Registration(oppoGroup, OppoEncoX3Adapter.definition))
        add(Registration(oppoGroup, OppoEncoAir5Adapter.definition))
        add(Registration(oppoGroup, OppoEarbudAdapter.definition))
        add(Registration(onePlusGroup, OnePlusBuds4Adapter.definition))
        add(Registration(onePlusGroup, OnePlusEarbudAdapter.definition))
        add(Registration(boseGroup, BoseHeadphonesAdapter.definition))
        add(Registration(boseGroup, BoseEarbudAdapter.definition))
        add(Registration(edifierGroup, EdifierW860NBProAdapter.definition))
        add(Registration(edifierGroup, EdifierEvoProAdapter.definition))
        add(Registration(edifierGroup, EdifierFitClipUltraAdapter.definition))
        add(Registration(edifierGroup, EdifierFitBudsTurboAdapter.definition))
        add(Registration(edifierGroup, EdifierHeadphonesAdapter.definition))
        add(Registration(edifierGroup, EdifierEarbudAdapter.definition))
        add(Registration(roseGroup, FurinaEndlessAdapter.definition))
        add(Registration(roseGroup, RoseLuliXAdapter.definition))
        add(Registration(roseGroup, RoseLuliUltraAdapter.definition))
        add(Registration(roseGroup, RoseEarfreeI5Adapter.definition))
        add(Registration(roseGroup, RoseEarfreeProtocolFamilyAdapter.definition))
        add(Registration(roseGroup, RoseBudsFeelMk2Adapter.definition))
        add(Registration(roseGroup, RoseBudsFeelProtocolFamilyAdapter.definition))
        add(Registration(roseGroup, RoseEarbudAdapter.definition))
        add(Registration(niceHckGroup, NiceHckYuanDaoOrigAdapter.definition))
        add(Registration(niceHckGroup, NiceHckEarbudAdapter.definition))
        add(Registration(moondropGroup, MoondropPuddingAdapter.definition))
        add(Registration(moondropGroup, MoondropRobinAdapter.definition))
        add(Registration(moondropGroup, MoondropMirageAdapter.definition))
        add(Registration(moondropGroup, MoondropZzzAngelsAdapter.definition))
        add(Registration(moondropGroup, MoondropPillAdapter.definition))
        add(Registration(moondropGroup, MoondropEarbudAdapter.definition))
        add(Registration(honorGroup, HonorX5sProAdapter.definition))
        add(Registration(huaweiGroup, HuaweiFreebuds5iAdapter.definition))
        add(Registration(huaweiGroup, HuaweiFreebudsPro3Adapter.definition))
        add(Registration(huaweiGroup, HuaweiFreeBuds4Adapter.definition))
        add(Registration(huaweiGroup, HuaweiFreeClipAdapter.definition))
        add(Registration(huaweiGroup, HuaweiFreeClip2Adapter.definition))
        add(Registration(huaweiGroup, HuaweiFreebudsFamilyAdapter.definition))
        add(Registration(qcyGroup, QcyMelobudsN20Adapter.definition))
        add(Registration(qcyGroup, QcyCrosskyC50sAdapter.definition))
        add(Registration(qcyGroup, QcyStandardGattAdapter.definition))
        add(Registration(flos2Group, TheAstroOpenProS2Adapter.definition))
        add(Registration(flos2Group, FloS2SportGattAdapter.definition))
        add(Registration(swarmooGroup, SwarmooMo3ProAdapter.definition))
        add(Registration(swarmooGroup, SwarmooEarbudAdapter.definition))
        add(Registration(simgotGroup, SimgotEh500Adapter.definition))
        add(Registration(simgotGroup, SimgotFld200Adapter.definition))
        add(Registration(simgotGroup, SimgotOnClipOneAdapter.definition))
        add(Registration(simgotGroup, SimgotEarbudAdapter.definition))
        add(Registration(technicsGroup, TechnicsEarbudAdapter.definition))
        addAll(SamsungBuds2ProAdapter.definitions.map { Registration(samsungGroup, it) })
        addAll(SennheiserAdapterRegistry.definitions.map { Registration(sennheiserGroup, it) })
        addAll(SonyAdapterRegistry.definitions.map { Registration(sonyGroup, it) })
        add(Registration(dailingGroup, DailingT3Adapter.definition))
        add(Registration(standardGroup, StandardEarbudAdapter.definition))
    }

    /** These variants require a product response. They are never offered for a probe. */
    private val catalogRegistrations by lazy {
        initialRegistrations +
            BoseBmapModelRegistry.definitions.map { Registration(boseGroup, it) } +
            Registration(simgotGroup, SimgotEh500OldAdapter.definition)
    }

    val groups: List<EarbudAdapterGroup> by lazy {
        groupsFor(catalogRegistrations)
    }

    /** Only fresh, capability-locked entry adapters may be selected for a manual probe. */
    val probeGroups: List<EarbudAdapterGroup> by lazy { groupsFor(initialRegistrations) }

    private fun groupsFor(registrations: List<Registration>): List<EarbudAdapterGroup> =
        registrations
            .groupBy(Registration::group)
            .map { (group, members) ->
                EarbudAdapterGroup(
                    id = group.id,
                    displayName = group.displayName,
                    adapters = members.map { it.definition.descriptor },
                )
            }

    /** Builds the settings-only catalog without touching the connection matching hot path. */
    fun preloadCatalog() {
        groups.size
    }

    val adapters: List<EarbudAdapter> get() = catalogRegistrations.map { it.definition.factory() }

    val adapterIds: Set<String> by lazy {
        catalogRegistrations.mapTo(linkedSetOf()) { it.definition.id }
    }

    private val byId = initialRegistrations.associateBy({ it.definition.id }, { it.definition.selection })

    fun resolve(identity: EarbudIdentity, disabledAdapterIds: Set<String> = emptySet()): EarbudAdapter? =
        select(identity, disabledAdapterIds)?.create()

    fun select(
        identity: EarbudIdentity,
        disabledAdapterIds: Set<String> = emptySet(),
        forcedAdapterId: String? = null,
    ): AdapterSelection? {
        if (PlatformReservedHeadsetPolicy.reserves(identity)) return null
        if (forcedAdapterId != null) {
            if (!identity.standardHeadset) return null
            return byId[forcedAdapterId]?.takeUnless { it.id in disabledAdapterIds }
                ?: byId[StandardEarbudAdapter.ID]?.takeUnless { it.id in disabledAdapterIds }
        }
        for (registration in initialRegistrations) {
            val model = registration.definition
            if (model.id !in disabledAdapterIds && model.matches(identity)) return model.selection
        }
        return null
    }

    fun forIntegration(
        identity: EarbudIdentity,
        disabledAdapterIds: Set<String> = emptySet(),
        forcedAdapterId: String? = null,
    ): EarbudAdapter? = select(identity, disabledAdapterIds, forcedAdapterId)?.create()
}
