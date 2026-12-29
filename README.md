# HyperEars

![HyperEars 标题图](docs/assets/coolapk-title.png)

[English](README_EN.md) · [安装指南](docs/installation.md) · [兼容性](docs/compatibility.md) · [控制 App 作用域](docs/control-apps.md) · [问题排查](docs/troubleshooting.md)

[![CI](https://github.com/silverpoetry/HyperEars/actions/workflows/ci.yml/badge.svg)](https://github.com/silverpoetry/HyperEars/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/silverpoetry/HyperEars?display_name=tag)](https://github.com/silverpoetry/HyperEars/releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0--only-blue.svg)](LICENSE)

HyperEars 是一款独立开发的 LSPosed 模块，让第三方蓝牙耳机接入小米澎湃 OS 的融合设备中心。连接耳机后，可以在卡片里查看电量、调节音量，并在支持的型号上切换降噪和通透。点击“更多设置”可打开厂商 App，继续调整均衡器、手势等功能。

[下载正式版](https://github.com/silverpoetry/HyperEars/releases/latest) · [按型号查功能](docs/models.md) · [查看更新](CHANGELOG.md) · [品牌声明](#品牌与商标声明)

## 支持的耳机

HyperEars 支持以下品牌的部分型号。点击品牌，查看对应耳机的电量显示、可用模式和适配依据。

- [华为](docs/models.md#华为) · [荣耀](docs/models.md#荣耀) · [vivo / iQOO](docs/models.md#vivo--iqoo) · [OPPO Enco](docs/models.md#oppo-enco) · [一加 OnePlus](docs/models.md#oneplus--一加) · [三星 Galaxy Buds](docs/models.md#samsung)
- [索尼 Sony](docs/models.md#sony) · [Bose](docs/models.md#bose) · [森海塞尔 Sennheiser](docs/models.md#sennheiser--森海塞尔) · [Technics](docs/models.md#technics) · [漫步者 Edifier](docs/models.md#edifier--漫步者)
- [水月雨 MOONDROP](docs/models.md#moondrop--水月雨) · [弱水时砂 ROSESELSA](docs/models.md#roseselsa--弱水时砂) · [NiceHCK / YuanDao](docs/models.md#nicehck--yuandao) · [籁特易耳 StarRing](docs/models.md#starring--籁特易耳)
- [QCY](docs/models.md#qcy) · [戴灵 DAILING](docs/models.md#戴灵--dailing) · [贝壳王子 SWARMOO](docs/models.md#swarmoo--贝壳王子) · [Dreame / TheAstro](docs/models.md#dreame--theastro)

连接华为 FreeClip 后，可分别查看左右耳和充电盒电量。使用索尼 WH-1000XM4 时，可查看整机电量，切换降噪和环境声。更多机型见[分项实测记录](docs/models.md#分项复核记录)。

## 开始使用

准备一台运行 Android 15 或更高版本澎湃 OS 的设备，确认 Root 和 LSPosed API 101 或更高版本可用。先让耳机通过系统蓝牙完成配对。系统更新可能改变私有接口，请提前熟悉[停用与恢复方法](docs/installation.md)。

1. 安装 APK，在 LSPosed 启用 HyperEars，勾选下表中需要的作用域。
2. 重启设备，连接耳机。打开 HyperEars，点击耳机名称旁的 ⓘ 查看识别结果。
3. 打开融合设备中心，核对耳机卡片。在 HyperEars「关于 → 兼容性」中按品牌、款式或功能筛选，点开型号查看电量、模式、协议和实测来源。

| 要使用的功能 | 在 LSPosed 勾选 |
| --- | --- |
| 设备卡片、电量与控制 | 系统蓝牙 `com.android.bluetooth` 和设备互联 `com.milink.service` |
| 连接弹窗、超级岛、耳机电量通知 | 另选系统蓝牙扩展 `com.xiaomi.bluetooth` |
| 厂商 App 运行时自动让出控制 | 另选[实际使用的厂商 App](docs/control-apps.md)，并在设置中打开“运行时退避” |

## 常用设置

- **连接时显示**默认使用“智能”。在桌面显示弹窗，在应用内显示超级岛。可以单独选择其中一种或关闭。通知栏里的“耳机电量通知”单独设置。
- **耳机颜色**可在连接后点首页设备名称左侧的耳机图标设置。颜色按设备保存，首页、连接弹窗和兼容的融合设备中心都能显示。在兼容的系统上，桌面电量弹窗和超级岛会播放对应的转动动画。到“设置 → 调试 → 耳机外观预览”可以试用[不同款式](docs/headset-artwork.md)。[各系统界面怎样选图](docs/host-headset-artwork.md)
- **保留充电盒电量**会在耳机暂时读不到充电盒时显示本次连接的上一次读数，标为“（缓存）”。耳机与充电盒的低电量提醒可分别设置，只看有效的新读数。
- **更多设置**可选择系统设置、厂商 App 或 HyperEars。仅打开厂商 App 时，安装并确保它能启动即可。
- **语言**支持简体中文、繁体中文、英语、韩语和日语。系统提供「应用语言」时，可单独设置 HyperEars 的语言。融合设备中心的卡片跟随 MiLink 的语言。没有匹配语言时使用英语。

## 遇到问题

查看[卡片和连接提示排查](docs/troubleshooting.md)。提交反馈时请写明系统版本、耳机型号、Adapter ID 和复现时间，附上已脱敏的相关日志片段。

应用打开时每天最多自动检查一次 GitHub 新版本，可在设置中关闭。详见[隐私说明](PRIVACY.md)和[安全策略](SECURITY.md)。

## 参与开发

[贡献指南](CONTRIBUTING.md) · [项目范围](docs/project-scope.md) · [系统架构](docs/system-module-architecture.md) · [看板](docs/dashboard-ui-architecture.md) · [界面动效](docs/interface-motion.md) · [原生提示](docs/native-headset-integration-design.md) · [签名和发布](docs/release-signing.md)

协议和实测记录按型号列在[兼容性文档](docs/compatibility.md)。
在「关于 → 兼容性」点开型号，可查看适配作者、原始 PR、实测记录与公开参考资料。
「贡献者」列出社区成员，公开头像按需加载并缓存。「开源与许可」支持离线查阅许可全文和第三方声明。

## 品牌与商标声明

HyperEars 是独立开源项目，与小米（Xiaomi）、松下（Panasonic）、华为、荣耀、vivo、iQOO、OPPO、一加（OnePlus）、三星（Samsung）、索尼（Sony）、Bose、森海塞尔（Sennheiser）、Technics、漫步者（Edifier）、水月雨（MOONDROP）、弱水时砂（ROSESELSA）、NiceHCK、YuanDao、籁特易耳（StarRing）、QCY、戴灵（DAILING）、贝壳王子（SWARMOO）、Dreame、TheAstro 及其他相关品牌的权利人无隶属关系。

文中商标、品牌名和产品名均归各自权利人所有。列出这些名称仅为说明兼容性，不代表相关厂商授权、赞助或认可本项目。

## 许可与致谢

HyperEars 以 [GNU GPL-3.0-only](LICENSE) 发布。协议研究参考了
[1812z/OppoPods](https://github.com/1812z/OppoPods)、
[DOHEX/HyperRose](https://github.com/DOHEX/HyperRose)、
[Art-Chen/HyperPods](https://github.com/Art-Chen/HyperPods)、
[ZaeXT/NiceHCK_Controller](https://github.com/ZaeXT/NiceHCK_Controller)、
[Plutoberth/SonyHeadphonesClient](https://github.com/Plutoberth/SonyHeadphonesClient)、
[SouthautumnYa/QCYpods](https://github.com/SouthautumnYa/QCYpods)、
[Star-ZER0/Pods-Protocol-Reverse-Engineering](https://github.com/Star-ZER0/Pods-Protocol-Reverse-Engineering)
、[MelianMiko/OpenFreebuds](https://github.com/MelianMiko/OpenFreebuds)
 和 [moculll/ScrewVivoTWS](https://github.com/moculll/ScrewVivoTWS)，并包含本项目的实机
抓包与验证结果。具体来源及许可说明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

QCY 协议资料入口与 `QYCC50S` 设备标识由
[@998-998](https://github.com/998-998) 在
[PR #21](https://github.com/silverpoetry/HyperEars/pull/21) 中提供。
