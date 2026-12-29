package dev.hyperears.ui.about

import androidx.annotation.StringRes
import dev.hyperears.R

/** Compile-time resource references for the labels used in compatibility.tsv. */
@StringRes
internal fun catalogLabel(key: String): Int = when (key) {
    "az_family" -> R.string.az_family
    "basic_noise_cancellation_off_ambient" -> R.string.basic_noise_cancellation_off_ambient
    "buds_family" -> R.string.buds_family
    "catalog_reported_modes" -> R.string.catalog_reported_modes
    "dailing" -> R.string.dailing
    "earfree_earfeel_budsfeel_product_lines" -> R.string.earfree_earfeel_budsfeel_product_lines
    "edifier" -> R.string.edifier
    "generic_bluetooth_headset" -> R.string.generic_bluetooth_headset
    "honor" -> R.string.honor
    "honor_choice_earbuds_x5s_pro" -> R.string.honor_choice_earbuds_x5s_pro
    "huawei" -> R.string.huawei
    "huazai_evo_pro" -> R.string.huazai_evo_pro
    "mirage_hatsune_miku" -> R.string.mirage_hatsune_miku
    "modes_adaptive_wind" -> R.string.modes_adaptive_wind
    "modes_anc_ambient_wind" -> R.string.modes_anc_ambient_wind
    "modes_anc_off_wind" -> R.string.modes_anc_off_wind
    "modes_wind" -> R.string.modes_wind
    "modes_wind_by_model" -> R.string.modes_wind_by_model
    "modes_wind_game" -> R.string.modes_wind_game
    "moondrop" -> R.string.moondrop
    "noise_cancellation_ambient" -> R.string.noise_cancellation_ambient
    "noise_cancellation_off" -> R.string.noise_cancellation_off
    "noise_cancellation_off_ambient" -> R.string.noise_cancellation_off_ambient
    "noise_cancellation_off_ambient_game_mode" -> R.string.noise_cancellation_off_ambient_game_mode
    "none" -> R.string.none
    "none_four_sound_effect_levels" -> R.string.none_four_sound_effect_levels
    "none_game_mode_supported" -> R.string.none_game_mode_supported
    "off_ambient" -> R.string.off_ambient
    "oneplus" -> R.string.oneplus
    "oneplus_buds_family" -> R.string.oneplus_buds_family
    "other_bose_bmap_headsets" -> R.string.other_bose_bmap_headsets
    "other_edifier_headsets" -> R.string.other_edifier_headsets
    "other_freebuds_freeclip_freelace" -> R.string.other_freebuds_freeclip_freelace
    "other_moondrop_headsets" -> R.string.other_moondrop_headsets
    "other_nicehck_yuandao_headsets" -> R.string.other_nicehck_yuandao_headsets
    "other_oppo_enco_headsets" -> R.string.other_oppo_enco_headsets
    "other_qcy_headsets" -> R.string.other_qcy_headsets
    "other_roseselsa_rose_headsets" -> R.string.other_roseselsa_rose_headsets
    "other_sennheiser_headsets" -> R.string.other_sennheiser_headsets
    "other_sony_noise_canceling_products" -> R.string.other_sony_noise_canceling_products
    "other_sony_standard_headsets" -> R.string.other_sony_standard_headsets
    "other_starring_headsets" -> R.string.other_starring_headsets
    "other_swarmoo_headsets" -> R.string.other_swarmoo_headsets
    "other_vivo_iqoo_tws" -> R.string.other_vivo_iqoo_tws
    "robin" -> R.string.robin
    "rose_ceramics_ultra" -> R.string.rose_ceramics_ultra
    "rose_ceramics_x" -> R.string.rose_ceramics_x
    "roseselsa" -> R.string.roseselsa
    "sennheiser" -> R.string.sennheiser
    "sony_protocol_family" -> R.string.sony_protocol_family
    "standard_a2dp_hfp_headset" -> R.string.standard_a2dp_hfp_headset
    "starring" -> R.string.starring
    "swarmoo" -> R.string.swarmoo
    "w820_w830_w860_series" -> R.string.w820_w830_w860_series
    "zzz_angels_ows" -> R.string.zzz_angels_ows
    "case_alert_credit" -> R.string.case_alert_credit
    "dailing_t3_credit" -> R.string.dailing_t3_credit
    "popup_credit" -> R.string.popup_credit
    "credit_layout" -> R.string.credit_layout
    "source_protocol" -> R.string.source_protocol
    "source_check" -> R.string.source_check
    "source_behavior" -> R.string.source_behavior
    "source_sdk" -> R.string.source_sdk
    "source_model" -> R.string.source_model
    "project_maintenance" -> R.string.project_maintenance
    "translation_ko_en" -> R.string.translation_ko_en
    else -> error("Unknown compatibility label: $key")
}
