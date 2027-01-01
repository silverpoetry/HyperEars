package dev.hyperears.integration

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val artworkNamePattern = Regex("headset_[a-z0-9_]{1,100}")

/** A local illustration or bundled module drawable, independent of Android resource IDs and native device identity. */
@Serializable
@JvmInline
value class HeadsetArtworkId(val value: String) {
    init {
        require(artworkNamePattern.matches(value))
    }
}

/** Models inherit these defaults and may override either original, licensed illustration. */
@Serializable
data class HeadsetArtwork(
    val headset: HeadsetArtworkId,
    val chargingCase: HeadsetArtworkId? = null,
) {
    companion object {
        val CASE = HeadsetArtworkId("headset_generic_case")
        val EARBUDS get() = HeadsetShape.IN_EAR.artwork
        val HEADPHONES get() = HeadsetShape.OVER_EAR.artwork

        fun defaultFor(form: HeadsetFormFactor, adapterId: String? = null): HeadsetArtwork =
            HeadsetShape.forModel(form, adapterId).artwork
    }
}

/** Visual silhouettes are independent of protocol matching and battery layout. */
enum class HeadsetShape(id: HeadsetArtworkId, form: HeadsetFormFactor = HeadsetFormFactor.TWS) {
    IN_EAR(HeadsetArtworkId("headset_generic_earbuds")),
    OPEN_STEM(HeadsetArtworkId("headset_open_stem")),
    BUD(HeadsetArtworkId("headset_bud")),
    BEAN(HeadsetArtworkId("headset_bean")),
    CLIP(HeadsetArtworkId("headset_clip")),
    RING(HeadsetArtworkId("headset_ring")),
    HOOK(HeadsetArtworkId("headset_hook")),
    OVER_EAR(HeadsetArtworkId("headset_generic_headphones"), HeadsetFormFactor.HEADPHONES),
    NECKBAND(HeadsetArtworkId("headset_neckband"), HeadsetFormFactor.HEADPHONES);

    val artwork = HeadsetArtwork(id, HeadsetArtwork.CASE.takeIf { form == HeadsetFormFactor.TWS })

    companion object {
        private val byArtwork = entries.associateBy { it.artwork.headset }
        internal val byModel = buildMap {
            fun register(shape: HeadsetShape, vararg ids: String) {
                for (id in ids) check(put(id, shape) == null) { "Duplicate headset shape for $id" }
            }
            register(
                IN_EAR,
                "vivo-tws-3e", "oppo-enco-air2-pro", "oppo-enco-free4", "oppo-enco-x3", "oppo-enco-air5",
                "oneplus-buds-4", "starring-ultra", "dailing-t3", "swarmoo-mo3-pro", "edifier-evo-pro",
                "edifier-fitbuds-turbo", "roseselsa-earfree-i5", "nicehck-yuandao-orig-in", "moondrop-robin",
                "moondrop-mirage", "honor-x5spro", "huawei-freebuds-5i", "huawei-freebuds-pro3",
                "qcy-melobuds-n20", "samsung-galaxy-buds3-pro", "samsung-galaxy-buds3-fe",
                "samsung-galaxy-buds4-pro", "furina-endless-budsfeel",
            )
            register(
                OPEN_STEM,
                "vivo-tws-air3-pro", "huawei-freebuds-4", "rose-budsfeel-mk2",
                "samsung-galaxy-buds3", "samsung-galaxy-buds4",
            )
            register(
                BUD,
                "samsung-galaxy-buds2-pro", "samsung-galaxy-buds2", "samsung-galaxy-buds-fe",
                "samsung-galaxy-buds-core", "samsung-galaxy-buds-pro", "sennheiser-accentum-tws",
                "technics-eah-az", "bose-quietcomfort-earbuds-402f", "bose-quietcomfort-earbuds-ii-4064",
                "bose-quietcomfort-ultra-earbuds-4072", "bose-quietcomfort-ultra-earbuds-2-4062",
                "bose-soundsport-free-4018", "bose-sport-earbuds-402d", "sony-wf-1000xm3", "sony-wf-1000xm4",
                "sony-wf-1000xm5", "sony-wf-1000xm6", "sony-wf-c500", "sony-wf-c510", "sony-wf-c700n",
                "sony-wf-c710n", "sony-wf-sp800n", "sony-linkbuds-s", "rose-luli-x-gatt",
                "rose-luli-ultra-budsfeel", "moondrop-pudding",
            )
            register(BEAN, "samsung-galaxy-buds-live")
            register(
                CLIP,
                "huawei-freeclip", "huawei-freeclip-2", "edifier-fitclip-ultra", "moondrop-pill",
                "moondrop-zzz-angels-ows", "qcy-crossky-c50s", "bose-ultra-open-earbuds-4068",
            )
            register(RING, "sony-linkbuds")
            register(HOOK, "bose-sport-open-earbuds-403a")
            register(
                OVER_EAR,
                "sennheiser-momentum-4", "sennheiser-accentum", "rose-cambrian", "bose-quietcomfort-headphones-4075",
                "bose-quietcomfort-35-400c", "bose-quietcomfort-35-ii-4020", "bose-nc-headphones-700-4024",
                "bose-quietcomfort-45-4039", "bose-quietcomfort-ultra-headphones-4066",
                "bose-quietcomfort-ultra-headphones-2-4082", "bose-proflight-4021", "edifier-w860nb-pro",
                "sony-wh-1000xm2", "sony-wh-1000xm3", "sony-wh-1000xm4", "sony-wh-1000xm5", "sony-wh-1000xm6",
                "sony-wh-ch720n", "sony-wh-ult900n",
            )
            register(
                NECKBAND,
                "sony-wi-c100", "sony-wi-sp600n", "bose-hearphones-4015", "bose-hearphones-ii-402b",
                "bose-soundsport-4012", "bose-soundsport-pulse-4013", "bose-quietcontrol-30-4014",
                "theastro-openpro-s2", "flos2-sport-family",
            )
        }

        fun registered(adapterId: String): HeadsetShape? = byModel[adapterId]

        fun fromArtwork(id: HeadsetArtworkId): HeadsetShape? = byArtwork[id]

        fun forModel(form: HeadsetFormFactor, id: String?): HeadsetShape =
            byModel[id] ?: when (form) {
                HeadsetFormFactor.TWS -> IN_EAR
                HeadsetFormFactor.HEADPHONES -> OVER_EAR
            }
    }
}

object HeadsetArtworkTransport {
    private val json = Json { ignoreUnknownKeys = true }
    fun encode(artwork: HeadsetArtwork): String = json.encodeToString(artwork)
    fun decode(value: String): HeadsetArtwork? =
        value.takeIf { it.length <= 512 }?.let {
            runCatching { json.decodeFromString<HeadsetArtwork>(it) }.getOrNull()
        }
}
