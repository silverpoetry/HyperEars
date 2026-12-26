# SIMGOT FLD200 核心协议（静态分析，未实机验证）

## 1. 来源与验证边界

本协议的全部字节事实来自对兴戈官方 App `SIMGOT Control`（包名
`com.simgotcontrol.audio`）的**静态反编译分析**，样本为 2026-12-09 本机下载目录中时间最新的
`base.apk`（约 35.89 MB）。使用 jadx 1.5.7 反编译，证据定位到反编译输出中的
`文件:行号`。本文不分发 APK、反编译产物、厂商资源或任何密钥。

证据等级说明：

| 等级 | 含义 | 本文是否存在 |
| --- | --- | --- |
| 实机验证 | HyperEars 最终包在目标真机通过 Frida/HCI/卡片复核 | **否** |
| 公开实现 | 厂商公开协议文档或开源实现 | 否 |
| 参考协议 | 第三方逆向仓库（注明来源与许可） | 否 |
| 静态分析 | 官方 APK 反编译得出的厂商 SDK 实现 | **是，本文全部内容** |

因此：本文中的所有命令、字段、帧格式均应视为**候选协议**，不是已验证支持。Adapter 只有在
收到合法设备响应后才逐项开放私有能力；没有 Frida dump 与 HCI 抓包前，不应把本文结论当作
实机事实。计划中的 Phase 2（Frida hook 框架层 API）和 Phase 3（HCI 日志交叉验证）尚未执行。
2026-12-26 最终维护提交仅完成 EH500 当前版的实机复核，**未对 FLD200 做任何
实机验证**，相关支持仍停留在静态分析阶段，不得从 EH500 复核结果外推。

## 2. 芯片分支与端点

`Product.java` 中 FLD200（product id 6）声明 `ChipType.BT`（`Product.java:1099-1101`）。
`DeviceViewModel.java:51-59` 据此选择 `DeviceModelBTImpl`。该实现通过 `com.bluetrum`
（杰理/Bluetrum SDK）通信，`BluetrumDevice.java:175-181` 使用标准 SPP UUID
`00001101-0000-1000-8000-00805F9B34FB` 建立经典蓝牙 RFCOMM 连接；发送间隔默认 15ms
（`BluetrumDevice.java:20, 68`）。

```text
端点：标准 SPP / RFCOMM UUID 00001101-0000-1000-8000-00805F9B34FB
身份：仅蓝牙名称 SIMGOT FLD200 / FLD200（规范化匹配），标准耳机、非系统原生设备
```

标准 SPP UUID 属于蓝牙 SIG，大量厂商共用，**不能单独作为品牌或型号证据**。控制 App 包名
只用于设置导航与运行时退避，同样不是判型依据。

APK 中另有两条与 FLD200 无关的协议栈，注意不要混淆：新固件型号 OJ0 走 BES 芯片，使用 GATT
`FF77/FF88/FF99`（`BluetoothConstant.java:6-9`）与 `FE/BE` 帧加 CRC16；EH500/JL 系列走
JieLi 原生栈 GATT `AE00/AE01/AE02`。FLD200 使用本文的 Bluetrum SPP 栈。

## 3. 帧格式（静态）

`com.bluetrum.devicemanager.DeviceCommManager.a()`（编码）与 `f.b()`（解析）给出精确帧布局。
每个方向都是 5 字节头加载荷：

| 字节 | 含义 |
| --- | --- |
| 0 | 序号低 4 位（seq & 0x0F），每发一个分片加 1，模 16 |
| 1 | 命令号：0x27 设备信息，0x28 通知信封，0x25 工作模式 |
| 2 | 命令类型：1=请求，2=响应，3=通知 |
| 3 | 分片：低 4 位为当前分片序号（从 0 起），高 4 位为总分片数减 1 |
| 4 | 本分片载荷长度（默认 MTU 下最大 15 字节，`e.java:7`） |
| 5.. | 载荷 |

该帧没有 CRC。完整性依赖帧边界、分片重组和命令号匹配。设备-info 响应（命令 0x27）载荷是
TLV 列表 `[信息键, 长度, 值...]`（`DeviceCommManager.processDeviceInfoData()`）；通知（类型 3）
也携带 `命令号=信息键` 加原始值（`DefaultDeviceCommManager.registerNotificationCallback()`）。
此外命令 `0x28`（`COMMAND_NOTIFY`）是通知信封，其载荷同样是一组 `[信息键, 长度, 值...]` TLV
记录，按信息键分发（`DeviceCommManager.processNotificationData()`）。实现同时处理「命令号即
信息键的原始通知」与「0x28 信封的 TLV 通知」两种形态。

### 3.1 电量

设备-info 信息键 `0x01`（`INFO_DEVICE_POWER`），值 3 字节，依次为左耳、右耳、充电盒：
字节最高位表示充电中，低 7 位为百分比（`DeviceComponentPower.java:12-15`）。
通知帧直接以命令号 `0x01` 承载同样的 3 字节（`PowerPayloadHandler.java`、`DevicePower.java`）。

```text
通知样本（左耳 81% 充电中、右耳 85%、盒 6% 充电中）：
00 01 03 00 03 D1 55 86
```

0 表示 0%，不是"未连接"；组件缺失时字段更短或不存在，解析侧按可用长度处理。

### 3.2 工作模式 / 低延迟（游戏模式）

设备-info 信息键 `0x08`（`INFO_WORK_MODE`），值 1 字节：`1`=游戏/低延迟，`0`=普通
（`DeviceModelBTImpl.postLatencyIfPossible()`：`value.byteValue() == 1`）。通知帧以命令号
`0x08` 承载同样的值。SET 用命令 `0x25`（`COMMAND_WORK_MODE`），载荷 1 字节
（`WorkModeRequest.java`）：`1`=开启游戏模式，`0`=关闭。

```text
开启游戏模式：seq 00，命令 25，类型 01，分片 00，长度 01，载荷 01
```

### 3.3 降噪模式（仅记录，未开放）

设备-info 信息键 `0x0C`（`INFO_ANC_MODE`）与命令 `0x2C`（`COMMAND_ANC_MODE`）：
`0`=关闭，`1`=降噪，`2`=通透（`BluetrumModelMapper.java:40-54`）。SET 命令 `0x2C` 载荷
1 字节。由于计划明确把 EQ/音效交给官方 App，且本文无实机证据，当前 Adapter 不开放降噪控制。

## 4. 命令表（候选）

| 用途 | 命令/信息键 | 载荷 | 来源 |
| --- | --- | --- | --- |
| 查询设备信息 | `0x27` 请求 | TLV 请求列表（仅 0x01/0x08/0x0C） | `DeviceInfoRequest.java:15-21,92-100` |
| 电量响应/通知 | `0x27`/`0x28` TLV 键 `0x01`，或命令 `0x01` | 3 字节电量 | `DevicePower.java`, `PowerPayloadHandler.java` |
| 工作模式响应/通知 | `0x27`/`0x28` TLV 键 `0x08`，或命令 `0x08` | 1 字节（0/1） | `DeviceModelBTImpl.java:227-243` |
| 设置游戏模式 | 命令 `0x25` | 1 字节（0/1） | `WorkModeRequest.java:11-19` |
| 降噪模式响应/设置（未开放） | 键/命令 `0x0C`/`0x2C` | 1 字节（0/1/2） | `BluetrumModelMapper.java` |

SET 后设备状态通过通知或后续查询回报；计划中记录的 0.5~2s 异步生效特性尚未实测，本实现
使用 `DEVICE_REPORT` 确认，不乐观修改状态，也不按型号内置休眠或常驻轮询。

## 5. 未确认清单

- 真实蓝牙名称字符串、广播名称与系统显示名称是否完全一致（匹配依赖名称）。
- 电量字节在单耳/在盒状态、0% 与未连接时的实际语义，以及充电位是否如静态定义。
- 游戏模式 SET 的实际生效延迟、回读值与失败行为。
- 连接后是否需要解锁/握手首帧；SPP 建立后首个设备-info 查询是否足够。
- 分片序号、响应序号与请求序号的实际对应方式；短帧是否可能携带多语义长度字段。
- 多点切换、回盒重连后是否必须重发初始化序列。
- 固件版本差异、OTA 后协议是否变化。
- 官方 App 运行时退避与卡片行为。

## 6. 实现边界与生命周期

`SimgotSppCodec` 是纯 JVM 编解码器，不建连接、不访问 Android Context。`SimgotFld200ProtocolSession`
持有分片重组、序号、握手证据和字节交换；`SimgotFld200Adapter` 只声明身份、SPP 端点、契约和
已确认能力。匹配阶段只选择候选、不发包；初始能力锁定为系统整机回退，收到合法电量帧才开放
私有电量，收到合法工作模式帧才开放型号专属的 `simgot.game_mode` 状态与
`simgot.set_game_mode` 请求。

控制 App `com.simgotcontrol.audio` 已加入 `ControlAppCatalog`、scope、queries 与文档，按现有
导航与运行时退避协作；它不作为判型依据。重连重新确认全部能力；初始协议始终未确认时回退
标准家族。EQ、游戏音效、OTA、配对/编码管理不在本适配范围。

## 7. 实机复核状态

暂无。2026-12-26 最终维护提交仅复核了 EH500 当前版，未对 FLD200 做任何实机
验证；本适配仅完成静态分析与单元测试（`SimgotSppCodecTest`、`SimgotEarbudAdapterTest`），
CI 构建与 lint 状态见提交记录。按 `CONTRIBUTING.md`，改变协议、生命周期或卡片行为的维护版
仍须在最终签名包上完成真机复核，不能由 EH500 复核、静态分析、单元测试或签名构建替代。

## 维护版的共用范围

FLD200 与 OnClip ONE 共用三路电量字段解析。两份资料对分片总数的编码不同，分别保留各自的组帧规则。
FLD200 的游戏模式复用标准与游戏双选项卡片，只有设备确认工作模式后才显示。EH500 另有降噪区，游戏模式使用同一个状态和控制请求，接入原有快捷开关。
