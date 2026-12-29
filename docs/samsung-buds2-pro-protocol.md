# Samsung Galaxy Buds 协议记录

## 范围与证据

本适配以 Galaxy Buds2 Pro（SM-R510）为实测基线，协议参考
[GalaxyBudsClient 固定提交](https://github.com/timschneeb/GalaxyBudsClient/tree/754b6fdfb1c151b022cece775c8aaad4eb185afa)。
来源与许可见 [第三方声明](../THIRD_PARTY_NOTICES.md)。

贡献者在 2026 年 10 月 4 日报告 Buds2 Pro 原版 Fix25 实测通过。三星适配随
[v2.8.0](https://github.com/silverpoetry/HyperEars/releases/tag/v2.8.0) 发布。有关原版与后续调整的验证范围，见[维护记录](maintenance-history.md)。
Buds2、Buds FE、Live、Pro、Buds3、Buds3 Pro、Buds4 和 Buds4 Pro 按参考协议接入。
Core 与 Buds3 FE 仅使用家族共用字段，仍需实机验证。

## 识别与确认

官方 Galaxy Buds / Samsung Galaxy Buds 名称及 SM-R 编号选择具体型号候选；
官方名称可带四位十六进制设备后缀。自定义名称中的型号提示须同时具备三星专属服务。
仅具备专属 UUID 的未知型号选择家族回退；标准 SPP UUID 本身不证明三星身份。

候选 Adapter 保留 Android 系统整机电量、音量和流转。CRC 有效的设备状态逐项确认私有
电量、噪声和设置；协议断开或让出控制权时清除私有状态。控制 App 只负责导航与退避，
不参与型号识别。Live / Pro 使用标准 SPP，其余型号使用以下专属服务。

## 传输与帧

- RFCOMM 服务 UUID：`2e73a4ad-332d-41fc-90e2-16bef06523f2`
- 帧：`FD [size:2LE] [message id] [payload] [crc16:2LE] DD`
- `size` 包含 message id、payload 和 CRC；最低为 3。
- CRC 为 CRC16-XMODEM（多项式 `0x1021`、初值 `0`），覆盖 message id 与 payload。
- 解码器按连续字节流工作，处理拆包、粘包、前导噪声、非法长度和错误 CRC；只有完整且校验
  通过的状态帧可以成为 Adapter 的能力证据。

## 已接入消息

| ID | 方向 | 用途 |
|---:|---|---|
| `60` | 耳机 → 模块 | 基础状态与组件电量 |
| `61` | 耳机 → 模块 | 扩展状态、电量、降噪与设置 |
| `42` | 耳机 → 模块 | 写入确认；携带原命令 ID 与设备确认参数 |
| `6F` | 耳机 → 模块 | 确认厂商应用中的单耳降噪偏好 |
| `77` | 耳机 → 模块 | 降噪状态更新 |
| `78` | 模块 → 耳机 | 降噪 / 关闭 / 环境声 |
| `7A` | 模块 → 耳机 | Buds2 Pro 语音检测 |
| `88` | 模块 → 耳机 | 握手后的管理端信息 |
| `90` | 模块 → 耳机 | 触控总开关 |
| `98` / `9B` | 双向 | Live 的开关命令与状态 |

## 卡片与佩戴

按 [#166](https://github.com/silverpoetry/HyperEars/pull/166) 的佩戴记录处理
`60` 和 `61` 的耳机位置。具体型号在双耳佩戴，或单耳佩戴且设备报告允许单耳控制时可调节。
摘下耳机后继续显示当前模式。未知型号保留原有噪声控制规则。

触控和语音检测使用公共开关。Live / Pro 用单字节触控锁。支持完整触控状态的型号写入
`90` 时逐位保留耳机报告的六项媒体与通话偏好。单字节确认仅更新总开关。
`95` 耳缘音量、左右耳动作和长按切换组合交给 Galaxy Wearable。断开后清除缓存。
Buds2 Pro 的语音检测字段值为 0 或 1 时才显示开关。

Galaxy Wearable 及各型号插件按设备连接情况[交接控制权](control-apps.md)。
通过「更多设置」进入 Galaxy Wearable，可以分配手势、调整长按操作和耳缘音量。

## 验证范围

- 在 Galaxy Wearable 设置不同的单击、双击和通话手势。切换两次触控总开关后复查偏好和耳缘音量。
- 在 Buds2 Pro 上切换语音检测，核对耳机回报与重连后的开关状态。
- 核对组件电量、降噪模式和音量调节。其他品牌的抗风噪和游戏开关应照常使用。
- 核对双耳、单耳、入盒时的模式栏与调节权限，验证语音检测和重连回读。
- 确认厂商应用连接和释放该设备的通道后能自动退避与恢复。留意重启后是否短暂从设备中心消失。

自动化测试覆盖触控偏好的 64 种组合。#175 的佩戴判断与设备退避待实机复核。
