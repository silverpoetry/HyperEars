# SIMGOT EH500 核心协议（实机验证）

## 1. 来源与验证边界

字节事实来自兴戈官方 App `SIMGOT Control`（包名 `com.simgotcontrol.audio`）的静态反编译
（jadx 1.5.7，证据定位到 `文件:行号`）、2026-12-10 小米 25102RKBEC（Android 17 / HyperOS）
的 btsnoop HCI 抓包，以及 2026-12-26 在**不启动官方 App** 条件下
HyperEars 直连 EH500 的真机复核。本文不分发 APK、反编译产物、厂商资源或任何密钥。

| 等级 | 含义 | 本文是否存在 |
| --- | --- | --- |
| 实机验证 | HyperEars 直接通过自身 SPP 会话完成认证、状态回读与降噪控制 | **是** |
| 公开实现 | 厂商公开协议文档或开源实现 | 否 |
| 参考协议 | 第三方逆向仓库（注明来源与许可） | 认证算法见 `THIRD_PARTY_NOTICES.md` |
| 静态分析 | 官方 APK 反编译得出的厂商 SDK 实现 | 是（产品定义、TLV 语义） |

Adapter 初始仍锁定系统整机回退，只有在收到合法设备响应后才逐项开放私有能力。

## 2. 芯片分支与端点

`Product.java` 中 EH500（product id 5）声明 `ChipType.JL`（`Product.java:910-911`）、
`BatteryType.SINGLE`（`Product.java:813-814`）、`isSupportAnc=true`。`DeviceViewModel.java:51-59`
据此选择 `DeviceModelJLImpl`，通过 `com.jieli.bluetooth` 的 `RCSPController` 通信。

真机修正：EH500 音频设备只有 BR/EDR 链路在线（`ACL BR/EDR:Y LE:N`），BLE 链路反复
`Connection Timeout`，私有控制实际走 **SPP/RFCOMM**（`00001101-...`，SDP `scn:1`）。
官方 App 以 `setPriority(1)` 初始化（`App.java:30`、`DeviceManager.java:170`），同样 SPP 优先。
`SimgotEh500Adapter` 先尝试显式 RFCOMM channel 1，再回退标准 SPP UUID。

注意区分：FLD200 走 Bluetrum SPP（另一套协议），EH500 走 JieLi RCSP，两者帧格式完全不通。

### 两个硬件变体

`Product.java` 定义了同名的两个 EH500 产品，二者蓝牙名称相同（都显示 `SIMGOT EH500`），只能
用厂商 product id 区分：

| 变体 | product id | 检测 | workMode 偏移 | 抗风噪 |
| --- | --- | --- | --- | --- |
| 当前 EH500 | `5` | 读/写 workMode 时 `-1`/`+1`（`DeviceModelJLImpl.java:338-340,351-353`） | 有（`+1`） | UI 隐藏，不开放（`DeviceActivity.java:116-118`） |
| EH500_OLD | `15986` (`0x3E72`) | 无偏移判断 | 无 | UI 保留，开放 |

HyperEars 的 `EarbudIdentity` 不含广播 pid，因此按名称选中 EH500 家族候选后，用 `mask=-1`
的设备信息查询读取 TLV type 6（`ParseHelper.java:306-315`）。尾部两字节为 5 或 15986 时，
通过 `ProductIdentified` 将适配器细化到对应版本。未知的非零值或与已确认版本冲突的值仍会拒绝。

[#177 的实机反馈](https://github.com/silverpoetry/HyperEars/pull/177)中，设备报告
`07 06 05 D6 00 00 00 00`，产品 ID 为零。此时保留同一连接，接受整机电量和耳机实际回报的三态。
工作模式值 1 在两代硬件上含义相反，等到确定版本后才处理游戏模式。抗风噪仅对旧版开放。
未包含 ID 的增量包沿用本次连接的识别结果。维护版仍需实机复核。

## 3. 应用层帧格式（HCI 实机确认）

**RFCOMM 自身会在应用层帧外添加地址/控制/长度/信用/FCS 字节；这些字节不属于 RCSP 协议，
不能写入 socket。** 早期实现把 RFCOMM 头部误当成协议帧，导致设备静默；剥离后握手与查询
全部得到设备响应。

### 3.1 认证握手（17 字节消息，byte0 = 阶段）

```text
host -> device   00 <random16>          getRandomAuthData()
device -> host   01 <challenge16>       验 E1(random) == challenge
host -> device   02 'p' 'a' 's' 's'      getAuthOkData()
device -> host   00 <confirm16>         第二组 challenge
host -> device   01 <E1(confirm16)>     getEncryptedAuthData(00 + confirm)
device -> host   02 'p' 'a' 's' 's'     认证完成，开始接受内层 RCSP 帧
```

算法为蓝牙 SAFER+/E1，与 `RcspAuth.java:150-152,218-231` 的 native 实现等价；纯 Kotlin 实现
`SimgotEh500E1.kt` 已通过两组 EH500 HCI 向量验证（见 `SimgotEh500E1Test.kt`）。

### 3.2 认证后的内层 RCSP 帧

```text
FE DC BA | flags | opcode | len(2 BE) | body[len] | EF
```

| body 布局 | flags | 含义 |
| --- | --- | --- |
| `[SN][payload]` | `C0`（命令，需响应） | 主机命令；`len = 1 + payload.size` |
| `[status][SN][payload]` | `00`（响应） | 设备响应；`len = 2 + payload.size` |
| `[SN][payload]` | `C0`（通知） | 设备主动上报 |

### 3.3 命令表

| 用途 | opcode | 载荷 | 来源 |
| --- | --- | --- | --- |
| 读设备信息 | `0xC1` | 4 字节大端掩码：`0x01` 电量、`0x20` 工作模式、`-1` 全部（含 pid） | `CommandBuilder.java:162-164`、`GetADVInfoParam.java:18-21` |
| 写设备信息 | `0xC0` | LTV `[valueLen+1, attrId, value...]`；工作模式 attr=5 | `CommandBuilder.java:434-439` |
| 自定义命令 | `0xFF` | `[0D FF]` 查询 ANC / `[0D mode]` 设置 ANC（0 关、1 降噪、2 通透、3 抗风噪） | `DeviceModelJLImpl.java:314-321`、`AncMode.java:5-8` |

响应 TLV 为 `[totalLen, type, value...]`（`ParseHelper.parseADVInfo`）：type 0 为电量
（byte0=`左电量|0x80 充电`，byte1 右，byte2 盒），type 5 为 workModel，type 6 为设备 id
（尾部 2 字节大端 pid）。ANC 上报为自定义载荷 `[0D, mode]`。

当前 EH500（pid 5）的 workMode 线上值 = `enum + 1`（普通 1、游戏 2），旧版（pid 15986）
无偏移。EH500 是 `BatteryType.SINGLE`，HyperEars 按整机聚合投影，不虚构左右耳。

## 4. 实现边界与生命周期

- `SimgotEh500RcspCodec` 是纯 JVM 编解码器，含流式 `Decoder`（支持分片/粘包重组），不建连接、
  不访问 Android Context、不修改 UI。
- `SimgotEh500ProtocolSession` 持有 E1 认证状态机、滚动 SN、pid 证据与字节交换；
  `SimgotEh500Adapter` 只声明身份、SPP 端点、契约与已确认能力。匹配阶段只选候选、不发包。
- 控制与状态回读均走模块自建 SPP 通道，同一份已接受状态驱动卡片、原生弹窗与系统通知；
  初始协议不可用时回退标准耳机适配器，不依赖官方 App 会话。
- 控制 App `com.simgotcontrol.audio` 已加入目录与作用域，按现有导航与运行时退避协作，不作为
  判型依据。EQ、音效、OTA、双设备管理等详细配置交给官方 App，不在本适配范围。

## 5. 原版实机记录（2026-12-26，提交 `8190d85`）

原作者使用 `8190d85` 完成 EH500 当前版的直连复核；复核包由作者本地测试证书签名
（`CN=Simgot HyperEars Dev`，非官方 Release 证书）。

- 环境与设备：小米 25102RKBEC / Android 17 / HyperOS（OS4.0.5.0.XPMCNXM），
  EH500 `89:FA:4E:77:42:89`，官方 `SIMGOT Control` 未运行，模块独立自建 SPP 连接；
- 认证与状态：完整 17 字节 SAFER+/E1 握手（`00 <random16>` → `01 <challenge16>` →
  `02 pass` → `00 <confirm16>` → `01 <E1(confirm)>` → `02 pass`），随后私有整机 60%、
  设备信息 TLV 与 ANC 模式回读正常；设备信息显示 `Adapter ID=simgot-eh500`、
  `协议确认=已确认`、`电量来源=私有协议`、`控制归属=HyperEars`；
- 控制写入与回读：卡片点击「关闭」下发 `FE DC BA C0 FF 00 03 05 0D 00 EF`，设备回读
  `0D 00`；点击「降噪」下发 `0D 01`，设备回读 `0D 01`，状态稳定；原生耳机面板同步显示
  电量与三态噪声控制；
- 导航与兼容性：卡片「更多设置」跳转、运行时退避与「关于 → 兼容性」中 EH500 / FLD200 /
  SIMGOT 搜索正常；
- 构建与文档：完整 CI（单测 + `protocol-test` + `lintRelease` + `assembleRelease`）、
  `validate-docs.mjs` 与 markdownlint 均通过。

**未覆盖、不得外推**：仅 EH500 当前版在 `8190d85` 上完成上述复核。`EH500_OLD`
（pid 15986）、workMode `+1` 偏移、抗风噪、低延迟开关、多点/回盒重连后的重认证行为，以及
FLD200 均未做实机复核，仍属静态分析候选协议；按 `CONTRIBUTING.md`，单元测试、CI 和签名构建
不构成这些范围的实机复核。复核记录见[维护记录](maintenance-history.md)。

## 维护版复核范围

维护版等待设备报告产品 ID 后才解读模式。切换到对应版本时保留同一个会话和已收到的电量、降噪状态。
请在当前版确认重连、整机电量、三态回读、系统卡片同步和 SIMGOT Control 的控制权交接。旧版与 FLD200 分开记录。
