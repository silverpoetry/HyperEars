# Nothing Ear (2) 电量协议

[反馈 #134](https://github.com/silverpoetry/HyperEars/issues/134) 的原始名称为 `Ear (2)`，固件 `1.0.1.102`。
该反馈只确认设备身份。协议字段参考 [ear (web) 的串口实现](https://github.com/radiance-project/ear-web/blob/108c85457722f10475873f84425964cc0414bd1f/res/js/bluetooth_socket.js)，测试帧为合成数据。

## 连接与电量

1. 按完整名称选择候选，使用 `aeac4a03-dff5-498f-843a-34487cf133eb` 连接 RFCOMM。更多设置打开 [Nothing X](https://play.google.com/store/apps/details?id=com.nothing.smartcenter)。
2. 帧头以 `55` 开始，偏移 3 和 5 依次为小端命令和载荷长度，偏移 7 为操作序号。控制字节的 `0x20` 表示带 CRC16/MODBUS，低字节在前。
3. 发 `C007` 查询。解析电量回复 `4007` 和主动报告 `6001 / E001`。首字节为条目数，随后是部件号和电量。2、3、4 分别表示左耳、右耳和充电盒，最高位为充电标志。
4. 收到有效的组件电量前沿用 Android 整机电量。验证时请核对左右耳、盒电量、充电状态、单耳使用与重连。若盒未出现，先核实设备有无上报该部件。

## 降噪调研

公开实现用 `C01E` 查询，`401E` 与 `6003 / E003` 可返回模式信息。记录类型 1 表示模式，类型 2 表示强度。
参考实现将 1 到 4 归为降噪、0 或 5 归为关闭、7 或 FE 归为通透。需用上述固件对照三种状态与强度后再开放控制。
本版仅请求电量。
