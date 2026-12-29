# HyperEars

![HyperEars cover](docs/assets/coolapk-title.png)

[简体中文](README.md) · [Installation](docs/installation.md) · [Compatibility](docs/compatibility.md) · [Controller scopes](docs/control-apps.md) · [Troubleshooting](docs/troubleshooting.md)

[![CI](https://github.com/silverpoetry/HyperEars/actions/workflows/ci.yml/badge.svg)](https://github.com/silverpoetry/HyperEars/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/silverpoetry/HyperEars?display_name=tag)](https://github.com/silverpoetry/HyperEars/releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0--only-blue.svg)](LICENSE)

HyperEars is an independent LSPosed module that brings third-party Bluetooth headsets into Xiaomi HyperOS Device Center. Check battery levels, change volume and switch between supported listening modes from the headset card. Use **More settings** to open the vendor app for EQ, gestures and firmware.

[Download the latest release](https://github.com/silverpoetry/HyperEars/releases/latest) · [Look up a model](docs/models.md) · [Changes](CHANGELOG.md) · [Brand notice](#brand-and-trademark-notice)

## Supported headsets

HyperEars supports selected models from the following brands. Choose a brand to see which battery readings and listening modes each model supports and how they were verified.

- [Huawei](docs/models.md#华为) · [Honor](docs/models.md#荣耀) · [vivo / iQOO](docs/models.md#vivo--iqoo) · [OPPO Enco](docs/models.md#oppo-enco) · [OnePlus](docs/models.md#oneplus--一加) · [Samsung Galaxy Buds](docs/models.md#samsung)
- [Sony](docs/models.md#sony) · [Bose](docs/models.md#bose) · [Sennheiser](docs/models.md#sennheiser--森海塞尔) · [Technics](docs/models.md#technics) · [Edifier](docs/models.md#edifier--漫步者)
- [MOONDROP](docs/models.md#moondrop--水月雨) · [ROSESELSA](docs/models.md#roseselsa--弱水时砂) · [NiceHCK / YuanDao](docs/models.md#nicehck--yuandao) · [StarRing](docs/models.md#starring--籁特易耳)
- [QCY](docs/models.md#qcy) · [DAILING](docs/models.md#戴灵--dailing) · [SWARMOO](docs/models.md#swarmoo--贝壳王子) · [Dreame / TheAstro](docs/models.md#dreame--theastro)

For example, Huawei FreeClip reports separate battery levels for each earbud and the case. Sony WH-1000XM4 reports a single battery level and lets you switch between noise cancellation and ambient sound. See [test results by feature](docs/models.md#分项复核记录) for more examples.

## Get started

Use a rooted HyperOS device running Android 15 or later with LSPosed API 101 or later. Pair your headset in Android first. System updates can change private interfaces. Review the [recovery instructions](docs/installation.md) before installation.

1. Install the APK, enable HyperEars in LSPosed and select the scopes below.
2. Restart your device and connect the headset. Open HyperEars and tap ⓘ beside its name to check the selected adapter.
3. Check the headset card in Device Center. Under **About → Compatibility**, filter by brand or design and search by model, alias or feature. Tap a model for battery support, modes, protocol notes and test reports.

| Feature | LSPosed scope |
| --- | --- |
| Device card, battery and controls | `com.android.bluetooth` and `com.milink.service` |
| Connection popup, Super Island and battery notification | Also enable `com.xiaomi.bluetooth` |
| Yield control while the vendor app is running | Also select the [installed controller](docs/control-apps.md) and enable **Yield control at runtime** |

## Everyday settings

- **Smart** shows a popup on the home screen and a Super Island hint inside apps. You can choose one or turn both off. The battery notification has its own switch.
- **Headset color** is saved per device. With your headset connected, tap its icon on the home screen to choose one of five presets or a custom color. Supported versions of HyperOS show it in the device center and play a matching animation in the battery popup and Super Island. Try other styles under Settings → Debug → Headset preview. [How system surfaces choose artwork](docs/host-headset-artwork.md) (Chinese).
- **Retain charging case battery** keeps the last reading for the current connection and marks it as cached. Earbud and case reminders use fresh readings and have separate thresholds.
- **More settings** opens Android settings, the vendor app or HyperEars. Launching the vendor app alone requires no additional scope.
- HyperEars supports Simplified Chinese, Traditional Chinese, English, Korean and Japanese. Use Android’s app language settings where available. Device Center cards follow MiLink’s language. English is the fallback. You can search for the original retail name in any language.

## Help and privacy

Follow [troubleshooting](docs/troubleshooting.md) and include the firmware, headset model, Adapter ID, time of the issue and a redacted log excerpt. You can turn off the daily GitHub update check in settings. Read the [privacy notice](PRIVACY.md) and [security policy](SECURITY.md).

Remove personal Bluetooth addresses, account details and credentials from logs and screenshots before sharing them.

## Contributing and licensing

Open a model in **About → Compatibility** for adapter authors, original pull requests, test reports and public references.
**Contributors** links to community profiles. The app loads public GitHub thumbnails on demand and caches them locally.
**Open source and licenses** includes offline license texts and third-party notices.

See the [contribution guide](CONTRIBUTING.md), [project scope](docs/project-scope.md) and [system architecture](docs/system-module-architecture.md).
For interface changes, see the [dashboard](docs/dashboard-ui-architecture.md), [motion and rendering](docs/interface-motion.md) and [native prompts](docs/native-headset-integration-design.md).
The [release guide](docs/release-signing.md) explains how to verify the APK signature.

HyperEars is licensed under [GNU GPL-3.0-only](LICENSE). Protocol research references and
attributions are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Brand and trademark notice

HyperEars is an independent open-source project. It is not affiliated with Xiaomi, Panasonic, Huawei, Honor, vivo, iQOO, OPPO, OnePlus, Samsung, Sony, Bose, Sennheiser, Technics, Edifier, MOONDROP, ROSESELSA, NiceHCK, YuanDao, StarRing, QCY, DAILING, SWARMOO, Dreame, TheAstro or any other brand owner mentioned here.

All trademarks, brand names and product names belong to their respective owners. They are used solely to describe compatibility. Their inclusion does not imply authorization, sponsorship or endorsement of HyperEars by any vendor.
