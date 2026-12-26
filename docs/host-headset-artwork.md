# 耳机图片在各个界面的来源

在 HyperEars 里给一副耳机选颜色，首页和支持的桌面连接弹窗会跟随。其他界面由各自的系统组件选图。
想了解款式、配色和贡献方式，请看[耳机款式与素材](headset-artwork.md)。

| 界面 | 谁选图 | 能传什么 | 当前处理 |
| --- | --- | --- | --- |
| HyperEars 首页、调试预览 | HyperEars | 本地图片与设备配色 | 九种款式，五款预设和自定义色 |
| 桌面连接大弹窗 | 小米蓝牙扩展的快连控制器 | 耳机和盒子的 Drawable，宿主内部字段 | 模块创建的窗口使用本地图片，跟随配色 |
| 当前连接短提示、超级岛 | 小米蓝牙扩展生成参数，SystemUI 展示 | 带读取授权的媒体 URI、格式、类型、类别 | 按布局和形态选内置动画，保持系统颜色 |
| 带“连接”按钮的焦点通知 | 蓝牙扩展的另一条通知路径 | Android Icon，可引用静态 PNG | 设备发现和配对交给系统处理 |
| 融合设备中心列表、设备贴片、耳机展开卡片 | MiLink | 耳机类型和部分设备 ID 选宿主资源 | 沿用宿主选图，模块主要走普通耳塞和头戴两种 |
| 控制中心的媒体输出列表 | MiPlay 提供设备，系统界面插件绘制 | 可选的 Bitmap，空值时按类别选图 | 沿用系统的扁平设备图标 |
| 蓝牙开关与快捷设备列表 | SystemUI、SettingsLib | 开关状态图标、设备类别或符合条件的元数据图 | 沿用系统图标 |
| 蓝牙设置列表、设备详情 | 系统设置、SettingsLib | 列表按类别选图，高级详情可读主图、左右耳及盒子 URI | 保留系统行为 |
| 常驻耳机电量通知 | 小米蓝牙扩展、系统通知模板 | 蓝牙小图标和小米通知图标 | 保留原生通知图标 |
| 低电量提醒 | HyperEars | 应用自己的通知小图标 | 使用低电量符号 |

## 核对范围

在同一部手机上核对了 MiLink `18.2.5.0.2611242004`、小米蓝牙扩展 `17 (37)`、
SystemUI `17.03.260226.r`、系统界面插件 `18.3.2.57.0` 和系统设置 `17 (37)`。
另对照 MiLink `18.2.2.1.2609281717` 和此前留存的快连控制器样本。
下文记录安装包的静态调用关系、资源和本项目实现。混淆类名只用于定位对应版本。
数量以具体调用路径可选的本地资源去重统计，排除眼镜、按钮图标、在线资源及其他模板。
厂商可更新快连插件和云端素材，设备实际显示还受 ROM、插件、设备 ID 和连接状态影响。

## 融合设备中心

### 型号和配色

当前版本的耳机选图共有 15 张图。旧样本中有 11 张，新增 Q74C 三色和 AirPods Pro。
单个模板能用到其中一部分。多个设备 ID 可以指向同一张图，也可以按某一型号的配色分图。

| 类型 | 图案 | 张数 |
| --- | --- | ---: |
| 通用 | 带柄耳塞、运动后挂、开放式耳挂、头戴、耳夹 | 5 |
| Q74C 耳夹 | 黑、白、第三种配色（资源后缀 `_y`，图中呈浅金色） | 3 |
| Apple | AirPods、AirPods Pro、AirPods Max | 3 |
| Sony | 通用豆形、WF-1000XM6 黑和白 | 3 |
| EDIFIER | 蓝色耳挂 | 1 |

- O70C 的 `01013A04/05/06` 区分黑、白、彩色。三者都落到类型 7，用同一张浅色头戴图。
- Q74C 的 `01013F00/03`、`01013F01/04`、`01013F02/05` 分别用黑、白和第三色。
  同款的另一组长 ID 也按这三组映射。其他耳夹可以走通用图。
- Sony 的 `01014001` 和 `01014002` 在该表中分黑白。不能从这两个 ID 推断其他品牌的配色范围。

### 图片究竟从哪里来

1. `BluetoothServiceClient.getHeadsetType` 读取设备 ID，`pg.a.b` 和 `pg.b` 分类。
   服务属性携带 `headset_type` 和 `headset_id`。另一条设备列表路径读取 `HeadsetDeviceInfo.type` 和 `vidPid`。
2. 三处视图分别把 MiLink 自己的资源 ID 交给 `setImageResource`。部分资源共用，绑定入口各异。
   - 列表 `world.view.ball.b0` 在 `ivItem` 显示主图。按服务类型调用 `world.utils.b0.c`，
     或读取 `HeadsetDeviceInfo.type`、`vidPid` 选图。
   - 蓝牙贴片 `BluetoothCardView` 经 `world.utils.b0.c` 给 `device_item` 设图。
   - 展开卡片 `HeadSetsDetail` 经 `C` 和 `world.headset.x0.b` 给自己的 `device_item` 设图。
     服务回调可通过 `a0` 再次绑定主图。只有类型的 `HeadsetInfoView` 分支无法区分同款的多台设备。
3. 类型 8、9 的细分查询参照 `qg.c`、`qg.d`，最后从 MiLink 自己的 `R.drawable` 取 ID。
   默认、2、4、7、8 分别对应上述五种通用图。类型 5、6 涉及 Apple。类型值还参与其他功能判断。
4. 通用的 `com.miui.circulate.device.api.DeviceInfo.Builder.setIcon` 确实存在。
   对应图标对象可携带包名和资源 ID，或 URI。检索结果和存储转换会处理它。
   上述耳机分支自行按类型选图，未见它们读取这个字段。功能按钮也有自己的图标入口，和耳机主图分开。

HyperEars 的 `MiLinkCarrierIdentity` 目前用 `01010607` 和 `01013A04` 承载两类设备。
计划让已接管的设备和首页共用 `HeadsetAppearance`，由型号决定款式、设备偏好决定配色。
在每个界面的耳机主图绑定完成后，按地址核对当前会话，再为这张图设置缩略图。
沿用宿主的尺寸、裁切和交互，保留原始设备 ID、类型和协议。系统原生设备、归属不明确的视图和读图失败都保留宿主图。

验证时让两副同型号、不同颜色的耳机同时连接，检查列表滚出再滚入、展开卡片、切换设备、断开和接管状态变化。
异步读图完成时需再次核对当前视图绑定的耳机和配色。

## 媒体输出和蓝牙快捷入口

在 MiPlay 端，`com.miui.miplay.audio.device.g` 组装蓝牙设备时把地址放在 extra 中，
创建 `com.miui.miplay.audio.data.DeviceInfo(name, null, 2, bundle)`。第二个参数是可选位图，
随 Parcelable 传递。系统界面插件的 `QSControlMiPlayDetailContent` 绑定列表项时先读
`getIcon()`，有图就调用 `setImageBitmap`，为空才按类型使用 `ic_miplay_headset` 等资源。

这里显示音频输出类型，保留系统图标。耳机配色只应用于能展示实物外观的位置。

`BluetoothTile` 按开启、搜索、断开和关闭选择开关图标。
SystemUI 中的蓝牙设备列表 `DeviceItemFactory` 读取 `CachedBluetoothDevice.getDrawableWithDescription`，
可按高级元数据主图 URI 查缓存，其他情况回到设备类别图标。这两处与 MiPlay 输出列表相互独立。

## 桌面连接弹窗

快连插件样本中，`MiuiAirPodsFastConnectController.loadDynamicPicture` 按设备读取资源记录。
部分记录包含动态资源和分段动画信息，插件也有本地静态图和断开状态图。
`mHeadsetIconDrawable` 与 `mHeadsetBoxIconDrawable` 可分别提供耳机和盒子的图。
HyperEars 的 `NativeWindowBridge` 只给模块绑定的控制器设置相应 Drawable。
当前替换的是静态插图，窗口进出、电量布局和关闭行为由宿主处理。动态图片播放还需要验证控制器的启动、停止和回收时机。

## 超级岛和连接短提示

蓝牙扩展 `MiuiBluetoothNotification.getResourceUri` 可读取本地媒体和部分型号的
`ldi_<设备 ID>_tws_<名称>.mp4`。它通过 `com.xiaomi.bluetooth.fileprovider` 授予读取权限。
该版本的 Provider 限定了共享目录，允许按 URI 授权。`res/xml/file_paths.xml` 中包含
`files/my_internal_files/` 和 `cache/my_internal_cache/`。当前方法在没有型号 ID 时只查前者下的 `<名称>.mp4`。
实验目录与宿主目录分离。实际接入还需验证独立文件名、授权时机和过期文件的清理，保留原始媒体文件。
`MiuiHeadsetIslandParam` 和 `StatusBarGuideParams` 描述左右内容和图标。
SystemUI 的 `DeviceNotificationListenerImpl` 检查资源名、类型、格式和类别。
`DeviceNotificationHandlerImpl.toIconInfo` 在 MP4 分支把 URI 字符串交给 `PicInfo.pic`。
PNG 和 SVG 分支才会按包名、类别和资源名查询资源 ID。

| 蓝牙扩展 17 内置耳机媒体 | 实测视频帧数 |
| --- | ---: |
| `earphone`、`earphone_static` | 45、1 |
| `earphone_left_inear`、`earphone_right_inear` | 45、45 |
| `earphone_left_no_inear`、`earphone_right_no_inear` | 1、3 |
| `single_battery_head`、`single_battery_earphone` | 61、1 |

八个文件覆盖带柄耳塞、头戴、后挂运动款三类轮廓。部分视频只有一帧。
较旧的蓝牙扩展 15 样本缺少单独的头戴素材。厂商为具体型号准备的文件另计。
模块单电量提示在本次调用内选用宿主资源，分耳提示保留宿主选图。

### 连接提示与焦点通知各有自己的图片参数

- 模块的新版短提示调用 `showConnectToastForAirPods`。通过 `getParamsForAirPods` 构造耳机图时，
  当前连接路径传入 MP4 的 URI。扩展内其他分支还能引用静态 PNG 或按钮图标，需要按各自的参数解释。
- 扩展另有 `showNotificationForOS3`，通过 `miui.focus.pics` 中的 `miui.focus.pic_earphone`
  传递 Android Icon。`getHeadsetPic` 优先取 `ldi_<设备 ID>_tws_earphone_static_pic.png` 的 URI，
  否则选 `single_battery_headset` 或 `earphone`。这条路径有单独的连接按钮。
  设备发现、配对和这条焦点通知由系统处理。

自定义资源需要检验接收方允许的 URI、读取权限、媒体编码和播放生命周期。
小米公开的[超级岛接入流程](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2132)
和[焦点通知说明](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2146)
面向应用自身业务。现有资料未展示替换系统蓝牙设备提示素材的公开入口。

### 连接成功时的图片位置

蓝牙扩展 17 的 `showConnectToastForAirPods(2, device, …)` 使用以下分支。

| 电量布局 | 参数构造时读取的文件 | 显示方式 |
| --- | --- | --- |
| 单个电量 | `single_battery_head` | 左图右数值。模块按款式选择内置动画 |
| 左右耳分开 | `earphone_left_inear` 和 `earphone_right_inear` | 左右各一张图，各带一项电量 |
| 某侧电量为 `-` | 该侧改用 `*_no_inear` | 该侧保留系统图，省略电量 |

这里的文件名反映电量字段是否有值，不能据此推断佩戴状态。
构造分耳参数时也会先查一次 `single_battery_head`，最终使用的是分耳图。
替换时应先确认本次提示的布局，再匹配资源名。带设备 ID 的型号资源保留系统处理。

### 耳夹动画实验

[调试样例](../system-module/src/debug/java/dev/hyperears/motion/PreviewProbe.kt)使用同一份程序化三维模型生成左耳、右耳或双耳画面。
颜色来自 `HeadsetFinish`，在后台使用 OpenGL ES、MediaCodec 和 MediaMuxer 输出无声 H.264 视频。
每段 132 × 132 像素，30 帧每秒，共 45 帧。缓存按模型版本、配色和位置区分，最多保留三种颜色。
分耳文件都校验通过后一起提供给查询方。命中前查询立即返回空，便于沿用系统选图。

样例只在调试构建中提供命令行入口。可在单独的 Android 模拟器上运行以下命令，重复执行可测磁盘复用。
在 PowerShell 中将 `$serial` 设为测试模拟器的序列号。

```powershell
./gradlew.bat :system-module:assembleDebug
adb -s $serial push system-module/build/outputs/apk/debug/system-module-debug.apk /data/local/tmp/ears-debug.apk
$probe = "CLASSPATH=/data/local/tmp/ears-debug.apk app_process /system/bin dev.hyperears.motion.PreviewProbe"
adb -s $serial shell "$probe /data/local/tmp/ears-demo PEARL '#67D2B3' pair:GRAPHITE PEARL"
adb -s $serial pull /data/local/tmp/ears-demo/ears-motion
```

Android 15 模拟器上，珠白分耳两段合计 74,209 字节，自定义色 `#67D2B3` 分耳共 74,297 字节，
石墨双耳同框 32,859 字节。此次首次生成分别用时 476、404、201 毫秒，受 GPU 和编码器影响。
正式接入应在设备款式或配色确定时后台准备，连接提示只读取就绪结果。
小米蓝牙扩展的文件授权、SystemUI 实际播放和退避切换仍需在实机验证。

## 蓝牙设置和通知

- 设置列表的 `MiuiBluetoothDevicePreference` 处理若干小米特殊设备，普通耳机经
  `BluetoothDevicePreference` 和 `BluetoothUtils.getBtClassDrawableWithDescription` 按类型和 Profile 选图。
  高级详情的 `AdvancedBluetoothDetailsHeaderController` 有条件地读主图（键 5）、左耳（7）、右耳（8）和盒子（9）。
  Android 的[蓝牙元数据写入](https://android.googlesource.com/platform/packages/modules/Bluetooth/+/3b15d68f4f6fbcdec59cd5abf0ffe30c0dec1cfc/framework/java/android/bluetooth/BluetoothDevice.java)
  需要特权权限，写入会改变系统共享数据。HyperEars 保留这些字段，不增加设置进程作用域。
- 常驻电量通知 `BTHeadset` 使用系统蓝牙小图标和 `miui.appIcon` 中的 `ic_headset_notification`。
  模块只处理自身发布的通知副本，沿用原有模板。低电量提醒使用模块自己的 `ic_battery_low`。
