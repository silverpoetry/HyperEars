# Third-party notices and research sources

## SIMGOT EH500 device research

EH500 的 JieLi RCSP 协议事实同样来自对官方 `SIMGOT Control`（`com.simgotcontrol.audio`）APK
及其内置 `com.jieli.bluetooth` SDK 的静态反编译分析。HyperEars 独立实现 RCSP 帧封装、设备
信息 TLV、电量/工作模式字段与自定义 ANC 命令；不复制厂商 App 或杰理 SDK 代码，不分发 APK、
反编译产物或厂商资源。详细来源、行号与未确认清单见
[EH500 协议说明](docs/simgot-eh500-protocol.md)。协议字节事实来自静态分析；2026-12-26 已在
原版 `8190d85` 上完成 EH500 当前版（pid 5）直连实机复核，EH500_OLD 与 FLD200 仍
未实机验证。

EH500 的 `SimgotEh500E1.kt` 移植自
[ebadge-e87 的 Python 实现](https://github.com/HachebeDLC/ebadge-e87/blob/bfbc9c7ab77730669ff01c758cc1631e54eb015b/tools/e1_e87.py)。
原作者为 ebadge-e87 contributors，[MIT 许可与版权声明](protocol/src/main/resources/META-INF/licenses/ebadge-e87-MIT.txt) 随协议模块打包。
维护版保留贡献者的 Kotlin 移植和协议向量测试。

## SIMGOT FLD200 device research

协议事实来自对官方 `SIMGOT Control`（`com.simgotcontrol.audio`）APK 的静态反编译分析。
HyperEars 根据其中的芯片分支、SPP 帧格式、设备信息 TLV、电量与工作模式字段独立实现互操作
协议；不复制厂商 App、杰理/Bluetrum SDK 源码，不分发 APK、反编译产物或厂商资源。
详细来源、行号和未确认清单见 [协议说明](docs/simgot-fld200-protocol.md)。全部内容仍为静态
分析结论，没有实机复核；HyperEars 原创代码按 GNU GPL-3.0-only 发布。

## SWARMOO MO3 PRO device research

[Issue #97](https://github.com/silverpoetry/HyperEars/issues/97) 的 ZaneZhang111 提供模式与电量
抓包及[传输补充资料](https://github.com/silverpoetry/HyperEars/issues/97#issuecomment-6552135643)。
HyperEars 根据其中的 UUID、帧格式、状态字段、MTU 与应答行为独立实现互操作协议，未复制
附件测试程序代码，不分发抓包原件、厂商应用或资源。固件与验证边界见
[协议说明](docs/swarmoo-mo3-protocol.md)。

HyperEars 的原创代码整体按 GNU GPL-3.0-only 发布。以下项目为协议研究、行为对照或
架构参考来源；HyperEars 不随 APK 分发它们的应用、反编译产物或品牌资源。

## OPPOPods

- 1812z/OppoPods: <https://github.com/1812z/OppoPods>
- Leaf-lsgtky/OppoPods: <https://github.com/Leaf-lsgtky/OppoPods>

用于理解 OPPO 私有 RFCOMM 帧、电量、降噪和 HyperOS 系统集成路径。1812z 项目
README 声明 GPL-3.0。HyperEars 不随 APK 分发该项目的代码、应用或资源；本项目许可证
及其与外部资料的关系以各自仓库中的许可证原文为准。

## JieLi RCSP authentication SDK

- Jieli-Tech/WeChat-Mini-Program-OTA:
  <https://github.com/Jieli-Tech/WeChat-Mini-Program-OTA>
- Reviewed revision: `fbaeecdf9b1eb15bb5cffbe6ea98303948805969` (v2.0.0)
- File: [libs/jl_auth_2.0.0.js](https://github.com/Jieli-Tech/WeChat-Mini-Program-OTA/blob/fbaeecdf9b1eb15bb5cffbe6ea98303948805969/libs/jl_auth_2.0.0.js)
- Upstream license: Apache License 2.0

`JlAuthCrypto` 的算法、默认 link key 与查找表由 Jgckm 在
[PR #129](https://github.com/silverpoetry/HyperEars/pull/129) 移植为 Kotlin，维护版保留原提交，
认证向量由上述 SDK 函数生成并交叉核对。该派生实现遵循 Apache-2.0，许可全文随源码及 APK
保存在 [JieLi-Apache-2.0.txt](protocol/src/main/resources/META-INF/licenses/JieLi-Apache-2.0.txt)。
其余型号协议与集成按项目 GPL-3.0-only 维护；不分发厂商 App、抓包原件、示例或品牌资源。

## HyperRose / ROSESELSA protocol profiles

- DOHEX/HyperRose: <https://github.com/DOHEX/HyperRose>
- Reviewed revision: `635c0dd89ee07aab95c4138ca1275e44fd666165`
- Revision link:
  <https://github.com/DOHEX/HyperRose/tree/635c0dd89ee07aab95c4138ca1275e44fd666165>
- Declared license: GNU GPL-3.0（README 声明；该固定提交未包含其链接指向的
  `LICENSE` 文件）

用于核对 ROSESELSA EARFREE i5 的 BLE GATT 特征、电量和四态噪声控制帧，以及 ROSE
BudsFeel MK2 的 RFCOMM、校验帧和 LTV 状态字段。HyperEars 在自身 Protocol/Adapter
边界内重新组织实现，不分发 HyperRose 的应用、界面、图片或其他品牌资源。上游提交
缺少许可证文件的问题在此如实记录；HyperEars 不将该仓库的代码或资源作为可再分发
组件纳入 APK。

## HyperPods and LibrePods / Apple AAP

- Art-Chen/HyperPods:
  <https://github.com/Art-Chen/HyperPods/tree/9796d947daa18a379948349442632510424a1a15>
- Upstream license: GNU GPL-3.0
- Copyright: Copyright (C) 2024 Art_Chen
- kavishdevar/aln（现 LibrePods）:
  <https://github.com/kavishdevar/aln/tree/b5a3eaee8fbe5a0c83c360bb0fdcd6705a59cc25>
- Upstream license: GNU GPL version 3 or later
- Copyright: Copyright (C) 2025 LibrePods contributors

用于交叉核对 Apple Accessory Protocol 的 SDP UUID、BR/EDR L2CAP PSM、初始化帧、
组件电量通知和降噪状态。HyperEars 只实现 MiLink 所需的最小 AAP 子集，不使用或分发
上述项目的名称、图标、图片、界面和其他品牌资产。

## NiceHCK Controller

- ZaeXT/NiceHCK_Controller:
  <https://github.com/ZaeXT/NiceHCK_Controller/tree/f1348a8d09fc57e3b7098a4f15bae5f926475771>
- Upstream license: MIT

用于核对 NiceHCK/YuanDao OriG in 的 RFCOMM UUID、帧长度、操作码、电量字段和噪声
模式枚举。保留其上游 MIT 声明如下：

```text
MIT License

Copyright (c) 2025 Zhang Xinlin

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## HyperOriG behavioral reference

- KiriChen-Wind/HyperOriG:
  <https://github.com/KiriChen-Wind/HyperOriG/tree/d2f2a4b1111e085f9720cc32ed072abb343778d0>
- License status at reviewed revision: no license file or explicit software license found

该项目只作为 YuanDao OriG in 用户可见行为的交叉参考。由于上游没有明确授予程序代码
许可，HyperEars 不复制其程序代码、界面或资源；协议实现依据 MIT 许可的
NiceHCK_Controller 及可互操作协议事实独立完成。

## Community research index

- 酷安帖子“HyperRose - 为你的弱水时砂耳机接入澎湃超级岛”：
  <https://www.coolapk.com/feed/71349652>

该帖子用于发现相关开源项目。实际协议采用、许可证判断和归属均以上述固定提交与其
仓库文件为准，帖子本身不作为程序代码来源。

## Pods Protocol Reverse Engineering

- Star-ZER0/Pods-Protocol-Reverse-Engineering:
  <https://github.com/Star-ZER0/Pods-Protocol-Reverse-Engineering>
- Upstream license: CC BY-SA 4.0

用于交叉验证 vivo、OPPO 等厂商协议字段，并提供 MOONDROP Robin / 水月雨知更鸟的
SPP 握手、电量查询与三态噪声控制协议事实。Robin 参考固定提交：
<https://github.com/Star-ZER0/Pods-Protocol-Reverse-Engineering/blob/2d97d85b2cde9ee1446e9e7f67c222ac9b9f2bb9/handmade/MOONDROP-Protocol.txt>。
相关文档在引用处保留来源链接；HyperEars 根据互操作协议事实独立实现 WireCodec 与
ProtocolSession，不复制上游程序、厂商资源或应用代码。上游文档采用 CC BY-SA 4.0。

## QCY MeloBuds N20 调查

本地 `QCY Audio` 1.2.3 APK 仅用于官方 App 的互操作取证；未从该 APK 复制代码、资源或重打包。
[FCC RDR-BH25HT20AL](https://fccid.io/RDR-BH25HT20AL) 用于核对型号 `HT20` 与蓝牙认证。N20 的
A002 双向协议来自官方 App 与本机耳机的互操作抓包，独立实现边界及复核范围见
[`qcy-melobuds-n20-protocol.md`](docs/qcy-melobuds-n20-protocol.md)。

## MOONDROP 产品目录快照与客户端协议蒸馏

- MOONDROP 公开产品 API 快照：
  <https://cdn-service.moondroplab.tech/api/v1/products/all>（只读 GET，抓取日期
  2026-09-16）
- MOONDROP Android 客户端二进制的 `classes.dex` 全量反汇编（baksmali 2.5.2），仅作
  互操作研究，反编译产物不入库。

用于协议文档中 MIRAGE / Pudding / Robin 的型号事实（UUID、
`chipType`、EQ 段数、OTA 与形态标记），以及 MIRAGE 候选适配的平面推断与协议边界
登记。本仓库只记录可互操作事实与 `文件:行` 引用，不分发 APK、原始响应、频响曲线、
壁纸或其他厂商版权素材；快照更新仅通过人工再蒸馏提交完成，运行时零外联。

## ScrewVivoTWS

- moculll/ScrewVivoTWS: <https://github.com/moculll/ScrewVivoTWS>

用于 vivo TWS 3e 的公开协议画像。该仓库当前未被 GitHub 识别出标准许可证；本项目
只记录可互操作的协议事实和独立实现，不复制其程序或资源。

## Bose BMAP research

- aaronsb/bosectl: <https://github.com/aaronsb/bosectl>
- danielgjackson/noisecancel: <https://github.com/danielgjackson/noisecancel>
- Upstream licenses: MIT

用于交叉核对 Bose BMAP 产品 ID、RFCOMM 通道，以及 QC35/35 II、NC700、QC45、
QuietComfort Earbuds 和 QuietComfort Ultra 二代的控制帧。HyperEars 只独立实现互操作
所需的协议事实，不随 APK 分发上述项目的源代码、抓包、二进制或品牌资源。

## Edifier BES protocol research

Edifier W860NB PRO 的 BES RFCOMM 帧、电量和 ANC 槽位来自本项目对 Edifier Connect
v8.4.39 的互操作行为分析，并由真实设备通信验证。花再 Evo Pro 的 `0x1B` ANC 槽位、
`0xF2` 聚合电量帧和六值模式映射由社区贡献者 MYHealer 在
[PR #17](https://github.com/silverpoetry/HyperEars/pull/17) 中提供实机抓包证据；当前实现依据
这些互操作协议事实按现有 Adapter/ProtocolSession 架构独立编写。HyperEars 不分发
厂商应用、反编译产物、图片或品牌资源；其他 Edifier 型号只在合法 BES 响应确认相应
能力后开放。

FitClip Ultra 的游戏模式、盒电量与单耳零值报告由 aodianjun 在
[PR #54](https://github.com/silverpoetry/HyperEars/pull/54)、
[PR #59](https://github.com/silverpoetry/HyperEars/pull/59) 和
[PR #61](https://github.com/silverpoetry/HyperEars/pull/61) 中提供；FitBuds Turbo 的明文 BES
负载、`0x1B` 模式及游戏控制由 sksnnjj 在
[PR #62](https://github.com/silverpoetry/HyperEars/pull/62) 中提供（原提交
`6bd1312947c4f831197ba5129fbe9368adaeebf3`）。原作者提交保留在维护分支历史中，后续按本项目
GPL-3.0-only 许可整理状态生命周期、能力门禁与共享卡片实现。

## Sony Headphones protocol research

- Plutoberth/SonyHeadphonesClient:
  <https://github.com/Plutoberth/SonyHeadphonesClient/tree/5620e8ed5deccb957338b54e371b215146080819>
- Upstream license: MIT
- Gadgetbridge Sony Headphones implementation:
  <https://codeberg.org/Freeyourgadget/Gadgetbridge/src/commit/15d45691c7eed5195fb7020dfefda49ff2be8a68/app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/sony/headphones>
- Upstream license: GNU AGPL-3.0-or-later
- Sony protocol documentation:
  <https://ohm-app.github.io/sony-headphones-bluetooth-documentation/Protocol/Specification/>

用于交叉核对 Sony RFCOMM 服务、帧转义、ACK 序号、v1/v2 初始化、电量类型及环境声
控制语义。HyperEars 根据可互操作协议事实独立实现 MiLink 所需的最小子集，不复制
Gadgetbridge 的 AGPL 程序代码，也不分发 SonyHeadphonesClient、厂商应用、图片或品牌
资源。SonyHeadphonesClient 的 MIT 许可文本由其固定提交中的 `LICENSE` 提供。

## QCYpods protocol research

- SouthautumnYa/QCYpods:
  <https://github.com/SouthautumnYa/QCYpods/tree/7bfbd951ad3fb803be84864a2a8493c78695bd61>
- Reviewed revision: `7bfbd951ad3fb803be84864a2a8493c78695bd61`
- Declared license: GNU GPL-3.0（仓库 README 声明；该固定提交未包含独立的许可证文件）

用于核对 QCY `A001/1001/1002` GATT 端点、`0xFF` 命令流、组件电量 `0x2F`、噪声模式
`0x0C`、厂商数据 `0x521C` 及伴生控制端点关联方式。HyperEars 只实现 MiLink 所需的电量
与原生三态噪声控制，并在自身 Adapter、ProtocolSession 和 WireCodec 边界内重新组织实现；
不分发 QCYpods 的应用、界面、图片、品牌资源或构建产物。上游许可证状态按固定提交如实
记录，具体条款以其仓库声明为准。

## TechincsPods / Technics RACE research

- MartinKayJr/TechincsPods:
  <https://github.com/MartinKayJr/TechincsPods/tree/a378106659d4a90ed7ac28a4ac94d592bebbec85>
- Reviewed revision: `a378106659d4a90ed7ac28a4ac94d592bebbec85`
- Declared license: GPL-3.0（仓库 README 声明；该固定提交未包含独立的许可证文件）

用于核对 Technics EAH-AZ TWS 的 Airoha RACE 帧、RFCOMM UUID、组件电量查询和噪声模式
写入序列。协议事实以固定提交的当前代码为准，不采用其 README 中英文功能说明或旧协议笔记
作为当前行为证据。HyperEars 只在自身 WireCodec、ProtocolSession 与 Adapter 边界内实现
MiLink 所需子集，不分发 TechincsPods 的应用、界面、图片、APK、抓包或厂商品牌资源。
上游许可证状态按固定提交如实记录，具体条款以其仓库声明为准。

## Sennheiser GAIA protocol research

- Oein/sennheiser-desktop-client (`PROTOCOL.md`):
  <https://github.com/Oein/sennheiser-desktop-client>
- HellzYeahh/earshot: <https://github.com/HellzYeahh/earshot> (MIT)
- Picazsoo/android-momentum-4-widget: <https://github.com/Picazsoo/android-momentum-4-widget> (MIT)

用于核对 Sennheiser MOMENTUM 4 与 ACCENTUM 的 Qualcomm GAIA V3 帧结构、RFCOMM 服务 UUID、
电量查询、组合模式与双开关方言的噪声写入序列。协议事实以实机抓包向量为准，已固化为
`protocol/src/test` 下的单元测试。HyperEars 只在自身 WireCodec、ProtocolSession 与 Adapter
边界内重新实现 MiLink 所需子集，不复制上述项目的程序代码、界面、图片或品牌资源；MIT 项目的
署名义务以各自仓库的许可证原文为准。无许可证项目（Young-Lord/momentum4-control-android）
只用于理解重同步与通道探测思路，未复制任何代码。

## OpenFreebuds (Huawei protocol research)

- melianmiko/OpenFreebuds: <https://github.com/melianmiko/OpenFreebuds>
- Reviewed revision: `035bf2a87cdda9e9c8e8e90c662b7fa61270c6ee`
- Upstream license: GNU GPL-3.0（仓库 `LICENSE` 文件，版权归 MelianMiko）

用于理解华为 FreeBuds Pro 3 的私有 SPP 通道 1 帧格式与 CRC16-XMODEM 校验、电量查询
（读响应 `[level, mode]` 与写命令 `[mode, level]` 的字节序差异、组件电量与整机充电标志
语义）、ANC 档位与透传档位枚举、`2B 03` 降噪变更通知等协议事实；共享帧格式和校验规则也
用于交叉核对 FreeBuds 5i 的独立捕获记录。HyperEars 在自身
WireCodec、ProtocolSession 与 Adapter 边界内重新组织实现，不复制或分发 OpenFreebuds 的
程序代码、应用、界面、图片或品牌资源；上游 GPL-3.0 义务以该仓库 `LICENSE` 原文为准。

## Huawei FreeBuds 5i capture evidence (hardware-verified)

FreeBuds 5i 的型号专属证据来自用户提供的 Android `btsnoop_hci` 文件和同步人工时间线，并已由
HyperEars 端到端实机验证复核。Channel 16、短模式帧和模式值的语义按“抓包确认”或“强推断”分别
标注，不能证明其他固件或其他型号通用。该材料不包含可再分发的软件代码、厂商资源或独立许可证要求。

## Huawei FreeBuds Pro 3 / 智慧音频

华为 FreeBuds Pro 3 的协议字段语义依据 OpenFreebuds 的公开实现、贡献者实机记录与
可互操作协议事实；华为智慧音频（`com.huawei.smartaudio`）仅作为控制权边界与导航目标登记在
`ControlAppCatalog`、`scope.list` 与[控制 App 目录](docs/control-apps.md)中，不作为耳机
品牌或型号的识别证据。HyperEars 不随 APK 分发华为应用、反编译产物、固件、抓包文件、
图片或品牌资源；所有商标、产品名称归其各自权利人所有。

## GalaxyBudsClient / Samsung Galaxy Buds protocol research

- timschneeb/GalaxyBudsClient: <https://github.com/timschneeb/GalaxyBudsClient>
- Reviewed release: `5.1.2`（用户提供的源码归档，修订标识 `b39e90c`）
- Family expansion review: `754b6fdfb1c151b022cece775c8aaad4eb185afa`（2026-10-03）
- Upstream license: GNU GPL-3.0

用于核对 Galaxy Buds2 Pro 的 RFCOMM UUID、`FD/ DD` 帧、CRC16-XMODEM、扩展状态字段、
三态降噪与设置命令。HyperEars 在自身 WireCodec、ProtocolSession 和 Adapter 边界中重新组织
实现；Fix25 同时核对 Live / Pro 的传统 SPP、布尔 ANC 与触控锁，以及新款共同长按字段。
Core / Buds3 FE 的参考布局仍有 TODO，不把家族外推记为实测，不分发参考二进制或固件。
不分发上游应用、界面、图片或三星品牌资源。

## Android and LSPosed APIs

- Android Open Source Project: <https://source.android.com/>
- libxposed API: <https://github.com/libxposed/api>

## Miuix

- compose-miuix-ui/miuix: <https://github.com/compose-miuix-ui/miuix>
- Reviewed release: `v0.9.5-rc06` (`5c732e1181e5d7d1d19b36fcd1c93fdc6cc5014e`)
- Version used by HyperEars: `0.9.5-rc06`
- Upstream license: Apache License 2.0

应用使用 miuix-nav 管理子页面和返回动画。Miuix 风格的顶栏和悬浮底栏分别使用上游
`GlassTopAppBar` 与 `GlassNavigationBar`，配合其背景采样、模糊和动效组件。

## KernelSU UI reference

- tiann/KernelSU: <https://github.com/tiann/KernelSU/tree/4521784328352c54334beb29e05c74360b60d7cb>
- Upstream license: GNU GPL-3.0

界面设置的独立页面、界面缩放与普通菜单栏模糊参考 KernelSU Manager。
分页手势、列表回弹与弹层组织参考 [KernelSU Manager a142d896](https://github.com/tiann/KernelSU/tree/a142d89611cdc1accbb633da050fee30673f4a2b/manager/app/src/main/java/me/weishu/kernelsu/ui)，使用 Miuix 提供的组件和手势处理。
早期从上述提交适配的悬浮底栏、动画和手势代码已移除，由 Miuix 原生组件替代。
HyperEars 仅接入自身三个顶层页面，未引入 KernelSU 的 Root 管理业务、品牌资源或应用状态代码。

## DexKit

The compatibility resolvers for MiLink and the Xiaomi Bluetooth extension use DexKit to locate
host methods when stable entry points and cached signatures are unavailable.

- Project: <https://github.com/LuckyPray/DexKit>
- License used by HyperEars: Apache License 2.0 (selected from the artifact's published
  Apache-2.0/LGPL-3.0 license metadata)
- HyperEars shares a single on-demand index across compatible searches during host initialization.
  The index is released after discovery. Protocol sessions and card interactions use resolved methods.

各依赖的二进制和许可证信息由 Gradle 依赖元数据及其上游项目提供。

## SIMGOT OnClip ONE interoperability research

The user-provided SIMGOT Control Android application (`com.simgotcontrol.audio`, version 1.1.4) was
analyzed only to identify Bluetooth interoperability facts for the SIMGOT OnClip ONE, including
Bluetrum SPP command/type identifiers and battery-field semantics. The application, APK, decompiled
output, original source and vendor resources are not included or redistributed. HyperEars records
only the minimum protocol facts needed for its independent WireCodec implementation; component
battery percentages and left/right charging states were verified on a real device, while case
charging-state support was confirmed unavailable through a side-by-side comparison with the
vendor application. SIMGOT names and marks belong to their respective owners.

## Honor X5s Pro community contribution

荣耀亲选耳机 X5s Pro（BTV-ME10）的 SPP 帧样本、字段映射与实机验证由 Te_River 在
[PR #23](https://github.com/silverpoetry/HyperEars/pull/23) 提供。HyperEars 在项目现有的
Adapter、ProtocolSession 与 WireCodec 边界内合并和维护该贡献；不随项目分发厂商应用、
抓包文件、固件或品牌资源。该贡献合入后的源代码遵循本项目的 GNU GPL-3.0-only 许可。

## FloS2 community protocol contribution

TheAstro OpenPro S2 的 GATT 帧、CRC、整机电量、四档音效、脱敏测试向量与原版实机结果由
Conastin 在 [PR #90](https://github.com/silverpoetry/HyperEars/pull/90) 提供；Dreame Flo S2
按贡献者资料作为家族候选。维护分支保留其原始提交及后续充电字段修正，源代码及贡献者绘制的模式图标按
本项目 GNU GPL-3.0-only 许可维护。协议资料来自贡献者对伴侣 App 的互操作研究和实机记录，
不分发厂商应用、固件、反编译产物或厂商图片。贡献者补充的实采 App 为流宇
`com.tytech.theastro.wear` 1.4.3（10）。

## MOONDROP PILL contribution

PILL 的型号信息、GAIA 握手、电量样本与适配实现由
[kiyonoRin / RIN 在 PR #130](https://github.com/silverpoetry/HyperEars/pull/130) 提供，
保留原作者提交，按本项目 GNU GPL-3.0-only 许可维护。协议资料来自固件 1.6.0、MOONDROP
App 2.16.1c-251216ai 的互操作抓包与模块实测，复用既有 ZZZ-ANGELS-OWS 编解码和电量策略；
不分发原始抓包、厂商 App、反编译代码或厂商资源。验证范围见 [PILL 协议](docs/moondrop-pill-protocol.md)。

## MOONDROP Link application research

- MOONDROP Link for Android（`com.moondroplab.moondrop.moondrop_app`），官方下载
  <https://download.moondroplab.com/moondroplink/android-release.apk>
- 分析版本：官网 2.25.0c（未混淆构建）与 2.26.2c（混淆构建，用于常量交叉核对）

仅为互操作性目的分析该闭源厂商应用，提取接口事实：MOONDROP GAIA 线协议族的 QTIL
厂商 ID 29、feature/type/command 字编码、API 版本握手（vendor 10、`0x0300`）、电量
组件表（左/右/盒）与标准 SPP 端点。ZZZ-ANGELS-OWS 适配据此独立实现，并与该 App 同
设备实机抓包交叉验证。HyperEars 只记录可互操作的协议事实，不复制任何代码，不分发
厂商应用、反编译产物、固件、图片或品牌资源；厂商应用的权利归成都水月雨科技有限公司
所有。

所有商标、产品名称和厂商应用名称仅用于描述兼容性，归其各自权利人所有。

## Xiaomi BluetoothExtension interoperability research

原生连接展示兼容依据 Xiaomi HyperOS 系统包中的 `BluetoothExtension.apk` 及其内置插件，
仅记录原生登记存储、方法签名、行为标识和调用关系等互操作事实。HyperOS 3.0.304 / Android 16
样本及 HyperOS 4 / Android 17 对照样本的版本、散列和验证边界见
[原生展示设计](docs/native-headset-research.md#25-hyperos-3-静态兼容核对)。
HyperEars 独立实现解析与接入代码，不分发厂商 APK、反编译代码、图片或其他资源；
系统组件及相关商标的权利归其各自权利人所有。

Android 15 的追加研究样本为 Redmi K60 官方 OS3.0.5.0.VMNCNXM ROM 中的 BluetoothExtension
15/35 及内置插件，仅记录缺失接口、存储键与通知调用签名等互操作事实；散列和结论边界见
[Android 15 定位记录](docs/native-headset-research.md#95-android-15-登记检查定位)。
旧小米后端根据该样本的控制器、原生连接提示工厂、服务接口和资源表独立接入。弹窗布局、
电量图标及超级岛格式均在运行时复用已安装系统组件；模块不打包这些厂商资源或反编译实现。

## OnePlus OPO compatibility research

OnePlus 的核心三态与经典 RFCOMM 端点依据 #94 用户 zyanvan 的复核日志，以及以下公开实现
交叉核对。HyperEars 继承原有 OPPO ProtocolSession/WireCodec，不复制这些工程的控制软件、
认证逻辑或厂商资源；新增名称匹配、注册与测试独立实现。

- `Megalodon-sharky/OP-Buds-4-PC-Controls`，提交 `de25f9eda94da80234c9f8dfb1112fd2fd8c1d25`，MIT。
- `nic0manz/oneplus_buds3_pro_python`，提交 `faec7e5fe66acba7b89a907610ba1d0c86bdbba9`，
  未发现明确许可证，仅作协议事实参考，不复制源码。
- `Sarfraz-droid/OnePlusBudsManager`，提交 `de6625c1102369e30cdf883b56777cd44d0fdde9`，
  未发现明确许可证，仅核对另一路 BLE/型号方言边界，不引入源码。

固定来源链接、适用范围及测试状态见[OnePlus OPO 协议说明](docs/oneplus-opo-protocol.md)。
