# ROSE CAMBRIAN 协议与适配

[Issue #133](https://github.com/silverpoetry/HyperEars/issues/133) 反馈的 `ROSE CAMBRIAN`
（弱水时砂寒武纪）为头戴式耳机，蓝牙名称固定为 `ROSE CAMBRIAN`，SDP 暴露 BudsFeel 的
RFCOMM 服务 `0cf12d31-fac3-4553-bd80-d6832e7b3931`。

## 已确认能力

`RoseCambrianAdapter` 按规范化后的完整名称匹配头戴设备，保留 Android 系统整机电量作为
握手前回退；收到合法的私有回复后依次开放整机电量与降噪、关闭、通透、抗风噪四种模式。
`RoseCambrianWireCodec` 解析 ROSELINK 实机抓包中出现的回复，不沿用 MK2 的校验字节要求。

| 项目 | 已确认值 |
| --- | --- |
| 查询帧（带 MK2 请求校验和） | `FF 00 1E FA 01 07 08 09 0C 0D 0E 12 2A 2B 2C 2D 2E 2F 31 32 33 36 37 38 39 3A 3B 3C 3D 3F 45 46 49 E9 AA` |
| 回复帧 | `DD 00 <length> <payload> AA`，无请求校验字节 |
| 噪声模式字段 | `DD 00 02 09 <mode> AA`，`01` 降噪、`02` 关闭（普通）、`03` 通透、`04` 风噪 |
| 设置模式 | `FF 00 02 09 <mode> AA`（厂商 App 抓包中不带校验字节） |
| 整机电量字段 | `DD 00 04 0C 00 00 <percent> AA`，末字节为百分比，低七位有效 |

证据来自 ROSELINK 厂商 App 的 Bluetooth HCI 抓包：连接后回复 `0C 00 00 5C`（92%）与
`09 02`（关闭/普通）；随后依次下发 `09 01`、`09 04`、`09 03`、`09 02` 均在回复中原值确认。
四种模式与 `RoseBudsFeelMk2WireCodec.NoiseMode` 的 1–4 编号一致。

## 体验验证范围

- 自动识别优先于共享服务触发的 BudsFeel 家族探测；其他名称仍走原有家族路径。
- 收到有效模式回复后，融合设备中心使用本型号的卡片呈现，并附带抗风噪开关。
- 设置模式后写入厂商 App 相同的帧并主动重新查询状态；模式切换、重连与厂商 App 退避
  仍需按实际使用继续观察。
