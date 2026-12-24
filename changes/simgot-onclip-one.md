# SIMGOT OnClip ONE 电量适配

- 新增 SIMGOT OnClip ONE 的 Bluetrum SPP 只读电量适配：按规范化精确名称选择候选，收到合法 `0x27` 响应或 `0x28` 电量 TLV 后分别显示左耳、右耳与充电盒百分比；确认前保留 Android 系统整机电量。
- 组件字节的充电标志在部分实机场景下与耳机实际摆放不符，暂不作为已确认能力；协议文档记录脱敏样本与待复核范围。
- 将 SIMGOT Control 纳入控制 App 目录和 LSPosed 作用域，支持“更多设置”跳转与运行时退避；不开放噪声控制、EQ、按键或固件功能。
