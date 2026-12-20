# HyperEars

![HyperEars cover](docs/assets/coolapk-title.png)

[简体中文](README.md) · [Installation](docs/installation.md) · [Compatibility](docs/compatibility.md) · [Controller scopes](docs/control-apps.md) · [Troubleshooting](docs/troubleshooting.md)

[![CI](https://github.com/silverpoetry/HyperEars/actions/workflows/ci.yml/badge.svg)](https://github.com/silverpoetry/HyperEars/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/silverpoetry/HyperEars?display_name=tag)](https://github.com/silverpoetry/HyperEars/releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0--only-blue.svg)](LICENSE)

HyperEars brings third-party Bluetooth headsets into Xiaomi HyperOS Device Center. Check battery levels, change volume and switch between supported listening modes from the headset card. Use **More settings** to open the vendor app for EQ, gestures and firmware.

[Download the latest release](https://github.com/silverpoetry/HyperEars/releases/latest) · [Look up a model](docs/models.md) · [Changes](CHANGELOG.md)

## Get started

Use a rooted HyperOS device running Android 15 or later with LSPosed API 101 or later. Pair your headset in Android first. System updates can change private interfaces. Review the [recovery instructions](docs/installation.md) before installation.

1. Install the APK, enable HyperEars in LSPosed and select the scopes below.
2. Restart your device and connect the headset. Open HyperEars and tap ⓘ beside its name to check the selected adapter.
3. Open Device Center and compare the readings with the [model list](docs/models.md). Some headsets report only a single charge level.

| Feature | LSPosed scope |
| --- | --- |
| Device card, battery and controls | `com.android.bluetooth` and `com.milink.service` |
| Connection popup, Super Island and battery notification | Also enable `com.xiaomi.bluetooth` |
| Yield control while the vendor app is running | Also select the [installed controller](docs/control-apps.md) and enable runtime yield |

## Everyday settings

- **Smart** shows a popup on the home screen and a Super Island hint inside apps. You can choose one or turn both off. The battery notification has its own switch.
- **Retain charging case battery** keeps the last reading for the current connection and marks it as cached. Earbud and case reminders use fresh readings and have separate thresholds.
- **More settings** opens Android settings, the vendor app or HyperEars. Launching the vendor app alone requires no additional scope.
- HyperEars supports Simplified Chinese, Traditional Chinese, English, Korean and Japanese. Use Android’s app language settings where available. Device Center cards follow MiLink’s language. English is the fallback. You can search for the original retail name in any language.

## Help and privacy

Follow [troubleshooting](docs/troubleshooting.md) and include the firmware, headset model, Adapter ID, time of the issue and a redacted log excerpt. You can turn off the daily GitHub update check in settings. Read the [privacy notice](PRIVACY.md) and [security policy](SECURITY.md).

## Contributing and licensing

Read [CONTRIBUTING.md](CONTRIBUTING.md) before submitting a model or protocol change. Never publish
a complete personal Bluetooth MAC, account data, credentials or proprietary vendor assets.

HyperEars is licensed under [GNU GPL-3.0-only](LICENSE). Protocol research references and
attributions are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Product and trademark
names are used only to describe compatibility and remain the property of their respective owners.
