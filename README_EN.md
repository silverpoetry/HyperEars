# HyperEars

![HyperEars cover](docs/assets/coolapk-title.png)

[简体中文](README.md) · [Installation](docs/installation.md) · [Compatibility](docs/compatibility.md) · [Controller scopes](docs/control-apps.md) · [Troubleshooting](docs/troubleshooting.md)

[![CI](https://github.com/silverpoetry/HyperEars/actions/workflows/ci.yml/badge.svg)](https://github.com/silverpoetry/HyperEars/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/silverpoetry/HyperEars?display_name=tag)](https://github.com/silverpoetry/HyperEars/releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0--only-blue.svg)](LICENSE)

HyperEars integrates selected third-party Bluetooth headsets with Xiaomi HyperOS and the MiLink
device center. It complements Android's existing audio stack with device identity, battery,
noise-control state and handoff metadata for supported vivo/iQOO, OPPO Enco, OnePlus, Technics, Sennheiser, Bose, Edifier,
StarRing, ROSESELSA, NiceHCK, MOONDROP, Honor, Huawei, QCY, Dreame/TheAstro, DaiLing, SWARMOO, Sony and Samsung devices.

The project focuses on core system integration. Detailed EQ, gesture assignments and firmware
settings remain in vendor control apps, reached through shared settings navigation and runtime
yielding. New integrations follow the [project scope and contribution boundaries](docs/project-scope.md).

## Languages

The app uses Korean, English or Chinese text based on the process locale.
Other locales fall back to English. Headset cards displayed inside system processes follow the
host process locale. Compatibility search accepts terms in all three languages.
Translations live in `system-module/src/main/resources/hyperears/i18n/` as UTF-8 properties
files. Keep the keys and numbered format arguments in sync across the three files.

> [!WARNING]
> HyperEars requires root, LSPosed and private HyperOS APIs. Be prepared to recover your system
> before installing it. ROM updates may temporarily break compatibility. This project is not
> affiliated with Xiaomi, vivo, iQOO, OPPO, Panasonic, Technics, Sennheiser, Bose, Edifier, ROSESELSA, NiceHCK, MOONDROP, Honor, Huawei, QCY, Dreame, TheAstro, Sony, Samsung or any
> other device vendor.

## Scope

### System integration

- Adds native connection popups and island hints. Smart mode is selected by default and uses the
  system's scene check to choose a popup on the home screen or an island hint inside other apps.
  Popup only, Island only and Off are also available.
- Provides an independent battery notification with access to headset settings and the native disconnect action.
  These displays require the `com.xiaomi.bluetooth` scope. Hardware evidence includes the HyperOS 4
  baseline and successful HyperOS 3 feedback with vivo TWS 4.
- The native headset host checks system ownership directly for connection displays and battery notifications; MiLink does not need to be running and the control center does not need to be opened first.
- Publishes eligible third-party headsets to the MiLink device center for device handoff and system volume.
- Provides the same handoff and volume path to standard A2DP/HFP headsets, with Android aggregate-battery fallback.

### Device capabilities

- Publishes battery according to the headset form and confirmed protocol: left/right and case, headphone aggregate, or Android system battery.
- Can show the last case battery reading for the current connection and send separate low-battery
  reminders for the headset and case. Reminders use HyperEars notification permission.
- Publishes noise cancellation, off, transparency and model-specific modes only after private-protocol confirmation; unconfirmed private controls remain unavailable.
- Supports the stock three-state headset cards used by earlier HyperOS releases and HyperOS 4. Depending on the model, wind-noise control uses an ANC-branch switch or replaces an unsupported native mode slot.
- Devices with confirmed noise control can select the existing Mode metric on the HyperEars home-page session card and switch modes from its drop-down list.
- The MiLink card's “More settings” action, battery notification and connection popup content share one destination setting: the real Android Bluetooth-device details page, the declared vendor controller, or HyperEars. An unavailable destination falls back to system settings.

### Sessions and ownership

- Maintains recognition, connection channel, protocol and MiLink-publication state independently for each connected headset; the app displays these per-device sessions.
- When runtime yielding is enabled and the declared vendor controller is hooked by LSPosed, HyperEars yields private-protocol ownership while that app is running. MiLink handoff, system volume and Android audio routing remain available.
- HyperEars integration can be paused without disabling Android Bluetooth or audio routing; reconnect the headset after resuming to create a new module session.

### Settings and diagnostics

- The primary Settings page switches directly between Material 3 and Miuix. Appearance settings
  provide light and dark modes, interface scaling and the navigation options supported by the
  active renderer. Material 3 always uses system-derived colors and its standard bottom bar;
  Miuix alone exposes blur and floating-bottom-bar options with a preview. Switching preserves
  the current page, settings destination and earbud sessions.
- Provides a drop-down for choosing what the MiLink card's “More settings” action opens, plus settings for runtime yielding, automatic update checks and pausing the integration.
- Provides a Debug > Adapters page that groups every model, family fallback and standard fallback Adapter by brand, with a group switch that disables or restores all Adapters in that brand.
- Allows selecting an initial protocol adapter for an individual device in Debug > Force adapter to test possible compatibility; features still require valid protocol responses.
- Provides a Debug page for detailed logging and diagnostic export.
- Provides root-only shortcuts for restarting MiLink, restarting Bluetooth and stopping supported vendor controllers.
- No module diagnostics are produced while detailed logging is disabled. When enabled, injected-process logs are written through the LSPosed daemon; settings changes and shortcut results are kept in the app's bounded local log and merged during export.

## Runtime boundary

HyperEars does not replace Android's A2DP/HFP audio path, proxy audio streams or continuously scan for
Bluetooth devices. Private GATT, RFCOMM or BR/EDR L2CAP channels are created only for adapters that
need vendor telemetry and remain bound to the corresponding device session.

## Requirements

- Xiaomi HyperOS on Android 15 or newer;
- LSPosed API 101 or newer;
- required LSPosed scopes are `com.android.bluetooth` and `com.milink.service`;
- native connection displays and battery notifications also require `com.xiaomi.bluetooth`;
- to enable runtime yielding, also select the matching installed package from the
  [controller-app catalog](docs/control-apps.md); opening an installed controller from “More
  settings” does not by itself require that optional scope;
- a headset already paired through Android Bluetooth settings.

The public test baseline includes the HyperOS 4 MiLink three-state card. AOSP, MIUI, non-Xiaomi
ROMs and Android releases below 15 remain outside the supported scope.

## Compatibility overview

| Adapter scope | Evidence level | Battery capability | Noise control |
|---|---|---|---|
| vivo / iQOO TWS | hardware-verified, public implementation, family extrapolation | private components | noise cancellation, off, transparency |
| OPPO Enco | reference protocol | private components | noise cancellation, off, transparency |
| OnePlus Buds / Buds Pro | Buds 4 maintenance hardware-verified; other generations family-probed | private components | noise cancellation, off, transparency |
| StarRing | Ultra hardware-verified; others standard fallback | Ultra private components; others Android aggregate | Ultra: noise cancellation, off, transparency, wind-noise reduction |
| Bose | one hardware-verified model; public implementation, reference protocol and family extrapolation for others | private aggregate or components | explicit subset selected by BMAP product and control dialect |
| Edifier | W860NB PRO, Huazai Evo Pro, FitClip Ultra and FitBuds Turbo device-verified; others family extrapolation | headphone aggregate, TWS components or aggregate | model-dependent noise cancellation, off, transparency and wind-noise reduction; FitClip Ultra has game mode only, Turbo also offers game mode |
| ROSESELSA / ROSE | Furina Endless Solo of Solitude and ROSE Ceramics Ultra hardware-verified; two public implementations; product-line extrapolation; others standard fallback | private components after protocol confirmation; Android aggregate on fallback | noise cancellation, off, transparency and wind-noise reduction after protocol confirmation |
| NiceHCK / YuanDao | OriG in public implementation; others standard fallback | private components after protocol confirmation; Android aggregate on fallback | OriG in: noise cancellation, off, transparency and wind-noise reduction after protocol confirmation |
| MOONDROP | Robin public protocol; Pudding, MIRAGE and ZZZ-ANGELS-OWS maintenance hardware-verified; PILL contributor-verified; others standard fallback | Robin, ZZZ-ANGELS-OWS and PILL left/right; Pudding / MIRAGE left/right and case after valid reports; Android aggregate on fallback | Robin / MIRAGE three modes; Pudding also offers wind-noise reduction; ZZZ-ANGELS-OWS / PILL have no noise cancellation |
| Honor | X5s Pro hardware-verified; others standard fallback | X5s Pro private components after protocol confirmation; Android aggregate on fallback | X5s Pro: noise cancellation, off and transparency after protocol confirmation |
| Huawei | FreeBuds 5i, FreeBuds Pro 3, FreeClip (1st gen) and FreeClip 2 hardware-verified; FreeBuds 4 public implementation; FreeBuds / FreeLace family probe; others standard fallback | private components or aggregate after valid protocol responses; Android aggregate on fallback | 5i and Pro 3: three modes; Pro 3 also has model-specific levels; FreeBuds 4: cancellation and off; FreeClip: none; family candidates: three modes after protocol confirmation, without level controls |
| QCY | Crossky C50S public protocol; same-protocol family probe; others standard fallback | private components after protocol confirmation; Android aggregate on fallback | noise cancellation, off and transparency after protocol confirmation |
| DaiLing | T3 maintenance build verified on hardware | left/right battery after valid reports | cancellation, off, transparency; game mode independently confirmed |
| Dreame / TheAstro (FloS2) | OpenPro S2 maintenance hardware-verified; Dreame Flo S2 family extrapolation | private whole-device battery after protocol confirmation (10% steps); Android aggregate before confirmation | none; sound-effect switching as a model-specific control |
| SWARMOO | MO3 PRO verified with either earbud alone and with both earbuds. Other models use standard Bluetooth | left/right and known case battery after valid reports | noise cancellation, off, transparency and wind-noise reduction |
| Technics EAH-AZ TWS | AZ80 hardware-verified; public implementation for other models, with the reference implementation contributor-verified on AZ60, AZ80, AZ100 and others | private components after protocol confirmation | noise cancellation, off and transparency after a valid mode report; all three writes and device readback verified on AZ80 |
| Sennheiser MOMENTUM 4 / ACCENTUM | Original MOMENTUM 4 implementation tested on hardware. Maintenance revalidation is pending. ACCENTUM and ACCENTUM True Wireless use the reference protocol | private aggregate after a valid GAIA battery report; Android aggregate before confirmation | MOMENTUM 4 offers cancellation, off, transparency and anti-wind; ACCENTUM and ACCENTUM True Wireless offer cancellation, off and transparency |
| Sony | public implementation, family extrapolation and standard fallback | private aggregate, private components or Android aggregate by form factor | explicit model-specific modes listed in the detailed matrix |
| Samsung Galaxy Buds | Buds2 Pro original device-verified, maintenance revalidation pending; other models use reference implementations or family extrapolation | private components after valid reports; Android aggregate before confirmation | model-specific cancellation, off and ambient; Live, Buds3 and Buds4 offer cancellation and off |
| other standard A2DP/HFP headsets | standard fallback | Android aggregate | none |

Every row includes device handoff and system volume. Public implementations, reference protocols
and family extrapolations are not hardware verification. A family name selects only a candidate
protocol; adapters that require confirmation also validate a service, on-wire identity or
accepted state frame. Bose devices are refined by
their on-wire BMAP product ID. Unknown BMAP devices retain battery telemetry and use GET-only
AudioModes, ANR and CNC discovery; no write is exposed before a valid status response.

FitBuds Turbo device evidence covers the contributor's original implementation. The maintained
shared card layout still awaits device revalidation.

Sony private adapters require a valid RFCOMM v1/v2 initialization response. Exact model adapters
select battery topology and the ambient-control dialect; unknown product-line models use
conservative family fallbacks. The exhaustive model list, transports, evidence and known limits are
maintained in the [compatibility matrix](docs/compatibility.md).

## Install

1. Download the APK and matching `.sha256` file from
   [Releases](https://github.com/silverpoetry/HyperEars/releases).
2. Verify the SHA-256 digest.
3. Install the APK, enable HyperEars in LSPosed and select at least `com.android.bluetooth` and
   `com.milink.service`. Also select `com.xiaomi.bluetooth` for native connection displays or battery
   notifications. If runtime yielding is needed, select the matching installed package
   from the [controller-app catalog](docs/control-apps.md); do not select Settings, System UI or
   every application.
4. Reboot the device, pair/connect the headset and inspect the HyperEars dashboard.

Early development builds used a different certificate. Android cannot update such a build in
place; disable it in LSPosed, uninstall it, install the public release and enable it again. The
complete upgrade and removal procedure is documented in [installation.md](docs/installation.md).

The public signing-certificate fingerprint and verification procedure are documented in
[release-signing.md](docs/release-signing.md).

## Repository layout

- `protocol`: stateless wire codecs and incremental decoders.
- `integration`: stateful adapters, capabilities and transferable per-device `ProtocolSession`s.
- `system-module`: production LSPosed module, Bluetooth lifecycle, MiLink bridge and dashboard.
- `protocol-test`: developer protocol laboratory; not shipped as a production artifact.

Controls use typed requests throughout: cards submit standard or model-specific requests, adapters
validate confirmed capabilities, the framework automatically transports versioned requests between
MiLink and Bluetooth, and `ProtocolSession` turns only accepted requests into vendor bytes. New
models do not write IPC or JSON by hand.

Battery, noise mode, and future model-specific state use one typed feature snapshot. Handshake,
capability evidence, and connection lifecycle remain separate concerns; MiLink's native battery
and ANC callbacks are only projections at the bridge boundary and do not constrain new state types.

Architecture, process boundaries, state revisioning and extension rules are described in
[system-module-architecture.md](docs/system-module-architecture.md).

When runtime yielding is enabled and a declared controller app is actually hooked, HyperEars
yields private-protocol ownership while that app is running. It closes only its own
GATT/RFCOMM/L2CAP channel and keeps MiLink handoff, system volume and standard Bluetooth
integration. Presence is determined solely by a process Binder token and Binder death, never by
whether the vendor app opened a Bluetooth connection. Private control is restored after all
hooked processes of that app have exited. The authoritative app names, package names,
Adapter-declared priority and scope behavior are maintained in the
[controller-app catalog](docs/control-apps.md).

## Privacy and security

The production app uses Internet access only to query the public latest GitHub Release. Automatic
checks are enabled by default, run only while HyperEars is opened, and are limited to once per day;
they can be disabled in Settings. No Bluetooth identity, settings, logs or protocol data is sent,
and injected processes never perform network requests. The app includes no analytics, advertising
or remote crash reporting. Bluetooth addresses remain local and are masked in normal module logs.
The protocol laboratory intentionally displays raw frames and device addresses, so redact them
before sharing diagnostics. See [PRIVACY.md](PRIVACY.md) and [SECURITY.md](SECURITY.md).

## Build

JDK 17 and Android SDK 36 are required:

```powershell
.\gradlew.bat --no-daemon clean testDebugUnitTest `
  :protocol-test:assembleDebug `
  :system-module:lintRelease `
  :system-module:assembleRelease
```

Without the four `HYPEREARS_KEY*`/`HYPEREARS_KEYSTORE*` environment variables, the Release APK is
left unsigned. Tagged GitHub builds retrieve the durable release key from repository Secrets,
verify the resulting APK and publish a matching SHA-256 file.

CI also validates Markdown structure, local links, controller-catalog consistency, unit tests,
Android Lint and the Release build.

## Documentation

- [Installation, upgrade and removal](docs/installation.md)
- [Device compatibility and evidence levels](docs/compatibility.md)
- [Vendor controller apps and LSPosed scopes](docs/control-apps.md)
- [Troubleshooting and log collection](docs/troubleshooting.md)
- [System-module architecture](docs/system-module-architecture.md)
- [QCY standard GATT protocol](docs/qcy-standard-gatt-protocol.md)
- [Dreame / TheAstro FloS2 protocol](docs/flos2-sport-protocol.md)
- [Huawei FreeBuds protocol record, including FreeBuds 5i capture evidence](docs/huawei-freebuds-protocol.md)
- [Technics EAH-AZ / Airoha RACE protocol](docs/technics-race-protocol.md)
- [Sennheiser MOMENTUM 4 / ACCENTUM GAIA protocol](docs/sennheiser-gaia-protocol.md)
- [Release signing and artifact verification](docs/release-signing.md)

## Contributing and licensing

Read [CONTRIBUTING.md](CONTRIBUTING.md) before submitting a model or protocol change. Never publish
a complete personal Bluetooth MAC, account data, credentials or proprietary vendor assets.

HyperEars is licensed under [GNU GPL-3.0-only](LICENSE). Protocol research references and
attributions are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Product and trademark
names are used only to describe compatibility and remain the property of their respective owners.
