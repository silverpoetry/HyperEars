# 耳机兼容性说明

在 HyperEars「关于 → 兼容性」或[型号速查](models.md)中搜索耳机名称、别名或型号编号。例如，输入 `SM-R510` 可以找到 Galaxy Buds2 Pro。应用内也支持跨语言搜索，在英文界面输入“降噪”同样能筛选相关条目。具体测试过哪些功能，见[分项复核记录](models.md#分项复核记录)。

## 读懂型号表

**为什么有整机电量，却没有左右耳电量或降噪开关？** Android 能直接提供整机电量。HyperEars 还会根据设备名称、形态或服务选择候选协议，再向耳机读取状态。电量与模式分开确认，耳机回复哪项，就能用哪项。

- **系统电量、整机电量与聚合电量**都可能只有一个数值。部分系统卡片会在左右两侧显示同一个数值。
- **组件电量**表示协议能区分部件。耳机可能只在开盖时报告盒电量。开启“保留充电盒电量”后，主页会用小字标出本次连接的缓存读数。
- **模式**列记录不同型号可能开放的操作。举例来说，只有游戏模式得到确认的耳机会显示游戏开关。控制 App 接管期间，私有操作会暂时让给它。

| 证据 | 可以据此确认什么 |
| --- | --- |
| 实机验证 | 有该设备的协议抓包或实际操作记录，具体测试过哪些功能见分项记录 |
| 原版实测 | 贡献者验证过原版，维护版改过的行为仍待复核 |
| 公开实现 | 有可检查的协议实现，当前适配还需要设备反馈 |
| 参考协议 | 依据相近型号或协议资料适配，实际能力取决于回包 |
| 家族探测 | 名称、设备形态或专用服务符合候选规则，连接后尝试读取状态 |
| 标准回退 | 使用 Android 提供的连接、音量和电量信息 |

### 强制适配器与正式识别

调试页可以给指定设备选择一个协议入口。例如，OnePlus Buds Pro 2 使用 OPPO Enco Air2 Pro 适配器读到了电量，只说明这台耳机回复了相应查询。模式写入、切换后的读数、重连和连接弹窗需要分别观察。取消强制选择后重新连接，就可以核对自动识别结果。

厂商 App 用来打开“更多设置”和让出控制。包名与作用域见[控制 App 目录](control-apps.md)。安装情况不参与型号识别。

## 各品牌的使用条件

### vivo 和 iQOO

Air3 Pro、3e 和其他 TWS 家族候选使用 GAIA RFCOMM 服务 `0837`，3e 还可尝试通道 13。连接初期 Android 的电量可能先到，左右耳与充电盒读数随后更新。详见 [Air3 Pro](vivo-tws-air3-pro-protocol.md) 和[家族型号与证据](vivo-family-support.md)。

### OPPO 和一加

两者共用 OPO 传输实现，型号与开关按品牌分别登记。服务 `079a` 用于连接，品牌仍需名称等依据。OnePlus Buds 4 有维护版实测，Buds 和 Buds Pro 的其他数字代际按家族规则尝试。详见 [OPPO Enco](oppo-enco-protocol.md) 和[一加的名称规则](oneplus-opo-protocol.md)。

### Bose

连接后读取 BMAP 产品身份。即使更改过蓝牙名称，也可以根据设备回报选用更精确的适配器。例如 QuietComfort Headphones 对应 `prince / 0x4075`。两态 AudioModes 机型沿用系统三项布局，“关闭”会置灰。各产品编号、控制方式及电量格式见 [BMAP 协议](bose-bmap-protocol.md)。

### Edifier 漫步者

优先使用 BES 服务，必要时尝试 RFCOMM 通道 1。设备回报决定使用 `0x10` 还是 `0x1B` 模式命令。

- Evo Pro 从 `0xF2` 响应读取左右耳，充电盒和充电标志尚待确认。其他型号返回单一电量时按聚合值显示。
- FitClip Ultra 和 FitBuds Turbo 分别确认游戏模式。Turbo 收到降噪状态后使用三态布局，抗风噪和游戏开关各自按实际回复显示。[原版反馈](https://github.com/silverpoetry/HyperEars/pull/62)覆盖左右耳电量和降噪，盒电量、维护版共享卡片的验证范围另见 [BES 协议](edifier-bes-protocol.md)。
- W820 系列的家族探测记录只能说明尝试了该协议。判断具体机型是否可控，需要核对实际响应和切换回读。

### ROSESELSA 弱水时砂

**琉璃 X** 通过 `CERAMICS X BLE` 或与音频共用地址的端点控制。部分批次上报 `0x8418`，模块会核对载荷中的地址后缀。模式由 `0x27/0x28` 响应确认，写入后再读一次。已有记录中的 100% 来自 Android，左右耳和盒电量字段仍待确认。扫描、连接和模式查询的区分方法见[琉璃 X 协议](rose-ceramics-x-protocol.md)。

**EARFREE / EARFEEL** 使用 GATT 服务 `011bf5da` 和特征 `7777/8888`。**BudsFeel** 使用 `0cf12d31` 开头的 RFCOMM 服务。名称或专用服务可以触发家族探测，重试结束仍未确认时回到标准蓝牙能力。

- Furina Endless Solo of Solitude 复用 BudsFeel 帧，实机可分别报告左右耳与盒电量。
- 琉璃 Ultra 的状态帧带扩展记录，`09` 表示噪声，`0C` 表示电量。`05` 自适应和 `06` 极致降噪都映射到“降噪”。电量取低七位，高位含义尚待确认。

### MOONDROP 水月雨

使用标准 SPP 的设备先按名称选型，再校验握手。标准 SPP 被多个品牌共用。精确型号握手暂时失败时会按原型号恢复连接。

- [Robin](moondrop-robin-protocol.md) 的蓝牙名可能是 `Robin's Earphones`。Robin 和 [Pudding](moondrop-pudding-protocol.md) 切换模式后会主动查询回读。Pudding 写入自适应降噪档，基础降噪回报也显示为“降噪”。[MIRAGE](moondrop-mirage-protocol.md) 使用基础档。
- [ZZZ-ANGELS-OWS](moondrop-zzz-angels-protocol.md) 使用完整名称识别，跳过 `-LEA` 身份。[PILL](moondrop-pill-protocol.md) 同样只查询电量。单耳入盒后读数可能暂时不变，出盒后以新回复为准。

### 华为和荣耀

- [FreeBuds 和 FreeClip](huawei-freebuds-protocol.md) 按型号选择端点。5i 使用通道 16，Pro 3、4、两代 FreeClip 使用通道 1。家族候选依次尝试 1 和 16。两代 FreeClip 只查询电量。
- FreeBuds Pro 3 的降噪深度与透传档位有独立状态。双设备连接时，耳机向两端发送 `2B 03` 通知，各端重新读取状态。其他客户端占用同一私有通道时，基础卡片仍可用。5i 的专用档位测试尚未通过。
- [荣耀亲选 X5s Pro](honor-x5s-protocol.md)（BTV-ME10）通过 SPP 分别确认电量、模式和降噪深度。三态和四档深度的回报分开处理。

### Sony、Technics 和三星

- [Sony](sony-headphones-protocol.md) 的 WH 与 WF 代表不同产品。型号决定 RFCOMM v1/v2 优先级、整机或组件电量及环境声命令。查同代产品时加上完整前缀。
- [Technics](technics-race-protocol.md) 先尝试 Airoha 厂商服务，再尝试标准 SPP。通道由 SDP 解析。AZ80 实机验证了组件电量与三态，模式以 `0x000A` 回读为准。其他型号的参考实现测试单独记录。
- [Galaxy Buds](samsung-buds2-pro-protocol.md) 按官方名称或 SM-R 编号选型。Live 和 Pro 使用标准 SPP，其余已配置机型使用三星专属服务。自定义名称的型号提示还需专属服务佐证。仅命中专属服务时，先读取基础状态。Buds2 Pro 的原版反馈和维护版复核见[维护记录](maintenance-history.md)。

### SIMGOT

[SIMGOT OnClip ONE](simgot-onclip-one-protocol.md) 按规范化精确名称选择候选，标准 SPP 仅用于传输；只有结构合法的 `0x27` 电量响应或 `0x28` 电量通知确认私有能力后，才发布左耳、右耳和充电盒电量。确认前保留 Android 系统整机电量。

官方 APK 静态分析及应用层被动抓取确认 Bluetrum sequence/fragment/payload-length 封装、`0x27` 设备信息、`0x28` 通知、电量 tag `0x01`，以及三字节组件顺序左耳/右耳/盒和每字节低七位百分比。实机样本已确认电量 TLV `[01 03 left right case]`、三组件百分比与左右耳充电状态；按 APK 静态分析，组件字节最高位表示充电，但充电盒接电/拔电对照中盒字节始终未置高位且官方 App 同样不显示盒充图标，已确认设备/官方 App 不提供充电盒充电状态，详见协议记录。单耳、入盒、充电通知和重连特殊值仍待验证。未知格式安全丢弃并保留系统整机电量。详细设置交给 SIMGOT Control，不开放噪声控制、EQ、按键或固件功能。

### 其他控制方式

| 设备 | 识别与回读 |
| --- | --- |
| [StarRing Ultra](starring-ultra-protocol.md) | 使用 GATT 特征 `7777/8888`，厂商 RFCOMM 为备用端点 |
| NiceHCK YuanDao OriG in | 以型号名称选择候选，连接 RFCOMM 服务 `a100`，电量与模式分别确认 |
| [QCY MeloBuds N20 / HT20](qcy-melobuds-n20-protocol.md) | 使用 A002 伴生端点。按耳机回报显示左右耳电量与降噪、关闭、通透。维护包已通过实机复核。 |
| [QCY / Crossky](qcy-standard-gatt-protocol.md) | 先尝试音频设备上的 GATT 服务。需要独立控制端点时按 `0x521C` 扫描最多 8 秒，再核对关联地址或精确 `-APP` 名称 |
| [Dreame / TheAstro FloS2](flos2-sport-protocol.md) | 使用 AC00 GATT，整机电量以 10% 为一档。标准、游泳、人声和增强音效按回读更新 |
| [贝壳王子 MO3 PRO](swarmoo-mo3-protocol.md) | 两条特征各自确认状态。标准降噪写入自适应档。[单耳复核](https://github.com/silverpoetry/HyperEars/issues/97#issuecomment-7641694782)覆盖左右单耳及恢复双耳 |
| [森海塞尔](sennheiser-gaia-protocol.md) | MOMENTUM 4 读取主开关、通透开关和抗风噪选择器。ACCENTUM 读取独立开关，通透优先 |
| [戴灵 T3](dailing-t3-protocol.md) | RCSP 认证后分别确认降噪与游戏状态，切换后主动回读。固件 1.6.0 已验证重连和退避恢复 |

## 系统支持和问题反馈

项目面向 Android 15 及以上的小米澎湃 OS，使用 LSPosed API 101。Xiaomi 14 Pro、Xiaomi Pad 6S Pro 12.4 和 REDMI K Pad 有流转实测。卡片、弹窗和连接提示由不同的系统组件提供，排查时请记录系统构建号及组件版本。

系统已接管的耳机继续走原生流程。标准回退面向能识别为耳机的蓝牙设备，音箱和车机保持原有行为。遇到问题先看[故障排查](troubleshooting.md)。提交新型号时，请附上[脱敏后的设备资料和操作回读](../CONTRIBUTING.md#新型号提交材料)。
