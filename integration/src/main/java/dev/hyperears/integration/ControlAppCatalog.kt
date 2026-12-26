package dev.hyperears.integration

/**
 * Verified Android package identities for vendor headset controllers.
 *
 * Package names are transport ownership boundaries, not device-identification evidence. Adapters
 * opt into one or more entries; an installed application alone never changes adapter matching.
 */
object ControlAppCatalog {
    val vivoEarphones = ControlAppSpec(
        packageName = "com.vivo.vivotws",
        displayName = "vEarphones",
    )

    val heyMelody = ControlAppSpec(
        packageName = "com.heytap.headset",
        displayName = "HeyMelody",
    )

    val oplusWirelessEarphones = ControlAppSpec(
        packageName = "com.oplus.melody",
        displayName = "Wireless Earphones",
    )

    val colorOsWirelessEarphones = ControlAppSpec(
        packageName = "com.coloros.oppopods",
        displayName = "Wireless Earphones (ColorOS 11)",
    )

    val bose = ControlAppSpec(
        packageName = "com.bose.bosemusic",
        displayName = "Bose",
    )

    val boseChina = ControlAppSpec(
        packageName = "com.bose.bosemusic.china",
        displayName = "Bose（中国版）",
    )

    val boseConnect = ControlAppSpec(
        packageName = "com.bose.monet",
        displayName = "Bose Connect",
    )

    val edifierConnect = ControlAppSpec(
        packageName = "com.edifier.edifierconnect",
        displayName = "Edifier Connect",
    )

    val edifierConnex = ControlAppSpec(
        packageName = "com.edifier.edifierconnex",
        displayName = "EDIFIER ConneX",
    )

    val roseLink = ControlAppSpec(
        packageName = "cn.ikaile.ruoshui.client",
        displayName = "ROSELINK",
    )

    val lightYear = ControlAppSpec(
        packageName = "cn.lightyeartech.android",
        displayName = "LightYear",
    )

    val yuanDao = ControlAppSpec(
        packageName = "com.yuandao.nicehck",
        displayName = "原道",
    )

    val sonySoundConnect = ControlAppSpec(
        packageName = "com.sony.songpal.mdr",
        displayName = "Sony | Sound Connect",
    )

    val qcy = ControlAppSpec(
        packageName = "com.qcymall.googleearphonesetup",
        displayName = "QCY",
    )

    val qcyChina = ControlAppSpec(
        packageName = "com.qcymall.earphonesetup",
        displayName = "QCY（中国版）",
    )

    /** Current QCY controller; the MeloBuds N20 is managed by this package. */
    val qcyAudio = ControlAppSpec(
        packageName = "com.qcy.audio",
        displayName = "QCY Audio",
    )

    val technicsAudioConnect = ControlAppSpec(
        packageName = "com.panasonic.technicsaudioconnect",
        displayName = "Technics Audio Connect",
    )

    val sennheiserSmartControl = ControlAppSpec(
        packageName = "com.sonova.chb.control",
        displayName = "Sennheiser Smart Control",
    )

    val huaweiSmartAudio = ControlAppSpec(
        packageName = "com.huawei.smartaudio",
        displayName = "智慧音频",
    )

    val huaweiAiLife = ControlAppSpec(
        packageName = "com.huawei.smarthome",
        displayName = "智慧生活 / AI Life",
    )

    val moondrop = ControlAppSpec(
        packageName = "com.moondroplab.moondrop.moondrop_app",
        displayName = "MOONDROP",
    )

    val dailing = ControlAppSpec(
        packageName = "com.dailing.audio",
        displayName = "戴灵耳机",
    )

    val theAstro = ControlAppSpec(
        packageName = "com.tytech.theastro.wear",
        displayName = "流宇",
    )

    val simgotControl = ControlAppSpec(
        packageName = "com.simgotcontrol.audio",
        displayName = "SIMGOT Control",
    )

    val tigerListening = ControlAppSpec(
        packageName = "com.example.tigerlistening",
        displayName = "轻链智能",
    )

    val galaxyWearable = ControlAppSpec(
        packageName = "com.samsung.android.app.watchmanager",
        displayName = "Galaxy Wearable",
    )

    val galaxyBuds2ProManager = ControlAppSpec(
        packageName = "com.samsung.accessory.zenithmgr",
        displayName = "Galaxy Buds2 Pro Manager",
    )

    val galaxyBuds2Manager = ControlAppSpec(
        packageName = "com.samsung.accessory.berrymgr",
        displayName = "Galaxy Buds2 Manager",
    )

    val galaxyBudsFeManager = ControlAppSpec(
        packageName = "com.samsung.accessory.pearlmgr",
        displayName = "Galaxy Buds FE Manager",
    )

    val galaxyBudsProManager = ControlAppSpec(
        packageName = "com.samsung.accessory.atticmgr",
        displayName = "Galaxy Buds Pro Manager",
    )
    val galaxyBudsLiveManager = ControlAppSpec(
        packageName = "com.samsung.accessory.neobeanmgr",
        displayName = "Galaxy Buds Live Manager",
    )
    val galaxyBuds3Manager = ControlAppSpec(
        packageName = "com.samsung.accessory.jellymgr",
        displayName = "Galaxy Buds3 Manager",
    )
    val galaxyBuds3ProManager = ControlAppSpec(
        packageName = "com.samsung.accessory.paranmgr",
        displayName = "Galaxy Buds3 Pro Manager",
    )
    val galaxyBudsCoreManager = ControlAppSpec(
        packageName = "com.samsung.accessory.pianomgr",
        displayName = "Galaxy Buds Core Manager",
    )
    val galaxyBuds3FeManager = ControlAppSpec(
        packageName = "com.samsung.accessory.gemstonemgr",
        displayName = "Galaxy Buds3 FE Manager",
    )
    val galaxyBudsUnified = ControlAppSpec(
        packageName = "com.samsung.accessory.budsunitemgr",
        displayName = "Galaxy Buds",
    )

    val all: List<ControlAppSpec> = listOf(
        vivoEarphones,
        heyMelody,
        oplusWirelessEarphones,
        colorOsWirelessEarphones,
        bose,
        boseChina,
        boseConnect,
        edifierConnect,
        edifierConnex,
        roseLink,
        lightYear,
        yuanDao,
        sonySoundConnect,
        qcy,
        qcyChina,
        qcyAudio,
        technicsAudioConnect,
        sennheiserSmartControl,
        huaweiSmartAudio,
        huaweiAiLife,
        moondrop,
        dailing,
        theAstro,
        simgotControl,
        tigerListening,
        galaxyWearable,
        galaxyBuds2ProManager,
        galaxyBuds2Manager,
        galaxyBudsFeManager,
        galaxyBudsProManager,
        galaxyBudsLiveManager,
        galaxyBuds3Manager,
        galaxyBuds3ProManager,
        galaxyBudsCoreManager,
        galaxyBuds3FeManager,
        galaxyBudsUnified,
    )

    private val byPackage = all.associateBy(ControlAppSpec::packageName)

    init {
        require(byPackage.size == all.size) { "Control app package names must be unique" }
    }

    fun find(packageName: String): ControlAppSpec? = byPackage[packageName]

    val packageNames: Set<String> = byPackage.keys

    /** Preserves adapter-declared priority when several controller processes are alive. */
    fun activeOwner(
        candidates: List<ControlAppSpec>,
        activePackages: Set<String>,
    ): ControlAppSpec? = candidates.firstOrNull { it.packageName in activePackages }
}
