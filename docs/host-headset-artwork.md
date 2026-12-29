# 耳机图片在各个界面的来源

在首页为一副耳机选色后，支持的桌面连接弹窗、融合设备中心和超级岛连接提示会沿用这套外观。
系统继续负责通知、窗口、布局和超级岛动画播放。下表区分已接入的图片位置和仍由系统选图的位置。
想了解款式、配色和贡献方式，请看[耳机款式与素材](headset-artwork.md)。

| 界面 | 谁选图 | 能传什么 | 当前处理 |
| --- | --- | --- | --- |
| HyperEars 首页、调试预览 | HyperEars | 本地图片与设备配色 | 九种款式，五款预设和自定义色 |
| 桌面连接大弹窗 | 小米蓝牙扩展的快连控制器 | 耳机和盒子的 Drawable，宿主内部字段 | 实时绘制三维耳机，充电盒使用本地配色图 |
| 当前连接短提示、超级岛 | 小米蓝牙扩展生成参数，SystemUI 展示 | 带读取授权的媒体 URI、格式、类型、类别 | 有缓存时播放同款同色的本机动画，否则沿用系统图 |
| 带“连接”按钮的焦点通知 | 蓝牙扩展的另一条通知路径 | Android Icon，可引用静态 PNG | 设备发现和配对交给系统处理 |
| 控制中心的融合设备列表 | MiLink 提供数据，系统界面插件绘制 | 设备图标 URI | 为接管的耳机提供透明配色图 |
| MiLink 本地列表和耳机展开卡片 | MiLink | 按耳机类型和部分设备 ID 选择本地资源 | 主图跟随同一份外观配置 |
| 通用蓝牙卡片 | MiLink | 宿主资源 ID | 保留系统选图 |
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
4. 控制中心的设备列表有单独的数据源。MiLink 的 `DeviceControlProvider.query` 返回含 `icon` 的设备信息。
   系统界面插件的 `DeviceInfoWrapper` 会把类型 3 的 URI 转成 Android Icon，之后异步加载。
   `DeviceInfo.Builder.setIcon` 在数据消费端参与构建，仅在 MiLink 进程中处理 Builder 无法覆盖该路径。

### 模块如何提供图片

`MiLinkArtwork` 在 MiLink 的 UI 进程中按连接地址读取 `HeadsetAppearance`。
`MiLinkArtworkTargets` 在安装时分别定位查询入口、列表绑定和展开卡片。滚动列表时复用已解析的字段，
不会为图片扫描 DEX。单个入口失配时，该位置继续使用宿主图。两种路径共用同一张配色原图，内置素材为 627 × 627 像素。

- 控制中心通过原设备查询获得图标。模块在缓存目录写入透明 PNG，经 MiLink 的
  `com.milink.service.media.fileprovider` 授予 SystemUI 单个文件的只读权限。
  `MiLinkDeviceIcon` 仅为匹配的耳机行提供 `{"t":3,"d":"content://…"}`，保留原始数据库内容。
  切换颜色后通过 `content://com.milink.service.device/device/<设备地址>` 通知刷新。
- 本地列表和展开卡片只向主图传资源 ID。模块在这两个绑定位置读取对应设备的原图，沿用宿主的尺寸、
  裁切和交互。列表复用、异步加载和卡片刷新时重新核对绑定。暂停、断开或厂商接管时恢复宿主图片。

`MiLinkCarrierIdentity` 仍用 `01010607` 和 `01013A04` 承载两类设备。外观与设备 ID、类型、协议相互独立。
系统原生设备、归属不明确的行、通用蓝牙卡片和未确认使用的 `HeadsetInfoView` 保留宿主图。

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

小米快连插件将发现、连接中、连接成功和重置分为不同阶段。
`MiuiFastConnectResource` 可按阶段播放型号对应的序列帧。机型、资源版本和加载状态都会影响实际效果。
例如[小米对 REDMI Buds 6 的说明](https://www.mi.com/tw/support/faq/details/KA-512275/)中，
首次弹窗可能显示简图，之后再加载动态效果。

HyperEars 在连接成功后展示电量。“预览电量弹窗”和自动弹窗共用 `NativeWindowBridge`。
快连控制器继续负责窗口、电量、淡入和关闭。模块给自己绑定的控制器提供两个 Drawable，
`mHeadsetIconDrawable` 显示耳机，`mHeadsetBoxIconDrawable` 显示充电盒。
宿主日志中的 `start static pictrue animation` 指电量区的淡入，耳机 Drawable 可在此期间独立更新。

每个窗口使用一个 `ArtworkEntrance`。1.8 秒的入场时间包含 360 毫秒的起始停留，给系统淡入留出时间。
[PopupMotion](../system-module/src/main/java/dev/hyperears/motion/PopupMotion.kt)
在独立线程上用 OpenGL ES 绘制 384 × 384 的透明帧。一个像素缓冲和一张位图交替读写，
每次只处理最新进度。光源固定在场景里。头戴款的耳垫、头梁内衬和外壳分别计算反射，按遮挡深度减弱耳垫内侧的光照。
临近停稳时，将配色图的纹理投射到朝向镜头的模型表面，最后交回宿主显示同一张原图。
窗口关闭或入场结束后释放 EGL 资源，电量刷新沿用当前画面。
关闭系统动画时显示配色图，渲染不可用时也保留原图和电量布局。

## 超级岛和连接短提示

蓝牙扩展 `MiuiBluetoothNotification.getResourceUri` 可读取本地媒体和部分型号的
`ldi_<设备 ID>_tws_<名称>.mp4`。它通过 `com.xiaomi.bluetooth.fileprovider` 授予读取权限。
该版本的 Provider 限定了共享目录，允许按 URI 授权。`res/xml/file_paths.xml` 中包含
`files/my_internal_files/` 和 `cache/my_internal_cache/`。当前方法在没有型号 ID 时只查前者下的 `<名称>.mp4`。
模块在前者下使用独立的 `hyperears/` 子目录，调用宿主的 `getResourceUri` 获取文件 URI 和读取授权。
原始媒体文件保留。仅在当前耳机的连接短提示构造期间按图位传入就绪的 URI。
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
缺少配色动画时，单电量提示按款式选择宿主资源，分耳提示保留宿主选图。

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
| 单个电量 | `single_battery_head` | 左图右数值。头戴、颈挂显示整机，耳塞显示一对 |
| 左右耳分开 | `earphone_left_inear` 和 `earphone_right_inear` | 左右各一张图，各带一项电量 |
| 某侧电量为 `-` | 该侧改用 `*_no_inear` | 该侧保留系统图，省略电量 |

这里的文件名反映电量字段是否有值，不能据此推断佩戴状态。
构造分耳参数时也会先查一次 `single_battery_head`，最终使用的是分耳图。
替换时应先确认本次提示的布局，再匹配资源名。带设备 ID 的型号资源保留系统处理。

### 连接动画与缓存

[三维模型](../system-module/src/main/java/dev/hyperears/motion/ClipScene.kt)按九种款式生成耳机轮廓、材质和光照。
仅在启用“智能”或“仅超级岛”且设备归模块接管时预先准备动画。蓝牙扩展后台线程使用 OpenGL ES、
MediaCodec 和 MediaMuxer 输出 132 × 132 像素的无声 H.264 视频。
头戴、颈挂使用每秒 60 帧，共 61 帧。其余款式使用每秒 30 帧，共 45 帧。
头戴耳机转过侧面后停在与底图一致的约 31° 斜角，分耳显示时两侧按相同进度镜像转动。
时长参考 REDMI K Pad 蓝牙扩展中的 `single_battery_head.mp4` 和 `earphone_left_inear.mp4`，
画面由项目自身的模型生成。

缓存按模型版本、款式、颜色和位置区分，最多保留三组款式与颜色。左右耳都通过校验并取得 URI 后才一起使用。
编码时核对帧数和时间戳，封装完毕后检查 MP4 的文件头、媒体数据和索引所在的块边界。
部分蓝牙进程无法访问 `media.extractor`，因此缓存校验直接读取本地文件。APK 内没有预装视频。

缓存命中直接提交。首次生成时最多异步等 700 毫秒，提交前重新核对连接、控制权和屏幕状态。
超时或接口不可用时沿用原有连接提示，迟到的结果留给下次连接。

[调试入口](../system-module/src/debug/java/dev/hyperears/motion/PreviewProbe.kt)使用相同的模型、编码器与缓存。
在 PowerShell 中将 `$serial` 设为测试模拟器的序列号，重复执行可测磁盘复用。
`DeviceIconProbe` 通过 Android 的 CursorWindow 检查混合设备列表的图标和其他字段。

```powershell
./gradlew.bat :system-module:assembleDebug
adb -s $serial push system-module/build/outputs/apk/debug/system-module-debug.apk /data/local/tmp/ears-debug.apk
$probe = "CLASSPATH=/data/local/tmp/ears-debug.apk app_process /system/bin dev.hyperears.motion"
adb -s $serial shell "${probe}.PreviewProbe /data/local/tmp/ears-demo CLIP:PEARL 'BUD:#67D2B3' pair:OVER_EAR:GRAPHITE"
adb -s $serial shell "${probe}.DeviceIconProbe"
adb -s $serial pull /data/local/tmp/ears-demo/ears-motion
```

验收时，分别录制桌面弹窗和超级岛，覆盖整机电量以及左右耳和充电盒电量。
在系统淡入结束后检查耳机的转动和光照。对比弹窗停稳前后的头梁高度、耳垫开口和外壳接缝，
在超级岛展开后检查侧面和最终视角。
首次生成和缓存命中各测一次，核对实际颜色与设备设置。用模拟电量触发原生界面可以检查播放效果，
自动触发时机和重连行为还需连接耳机复核。

## 蓝牙设置和通知

- 设置列表的 `MiuiBluetoothDevicePreference` 处理若干小米特殊设备，普通耳机经
  `BluetoothDevicePreference` 和 `BluetoothUtils.getBtClassDrawableWithDescription` 按类型和 Profile 选图。
  高级详情的 `AdvancedBluetoothDetailsHeaderController` 有条件地读主图（键 5）、左耳（7）、右耳（8）和盒子（9）。
  Android 的[蓝牙元数据写入](https://android.googlesource.com/platform/packages/modules/Bluetooth/+/3b15d68f4f6fbcdec59cd5abf0ffe30c0dec1cfc/framework/java/android/bluetooth/BluetoothDevice.java)
  需要特权权限，写入会改变系统共享数据。HyperEars 保留这些字段，不增加设置进程作用域。
- 常驻电量通知 `BTHeadset` 使用系统蓝牙小图标和 `miui.appIcon` 中的 `ic_headset_notification`。
  模块只处理自身发布的通知副本，沿用原有模板。低电量提醒使用模块自己的 `ic_battery_low`。
