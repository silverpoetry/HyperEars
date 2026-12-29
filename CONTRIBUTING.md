# Contributing to HyperEars

欢迎提交机型适配、日志样本和修复。先查[型号速查](docs/models.md)，再按本文的提交材料清单准备证据和测试。

## 产品范围

提交前请阅读[项目范围与贡献边界](docs/project-scope.md)。HyperEars 聚焦系统设备接入、
电量、核心噪声控制、简明卡片扩展和原生连接展示；详细配置交给厂商控制 App，通过已有
设置跳转及运行时退避协作。完整 EQ、手势编辑、固件服务、配对/编码管理，以及承载这些
功能的新系统设置 Hook 或综合设备控制页，不属于型号适配的合入范围。

类型化请求、状态模型和可扩展 Adapter 服务于这一范围。新公共能力须单独说明必要性与
其他型号的回归边界；功能可用和测试通过不能代替产品范围评审。

## 开发环境

- JDK 21（Miuix 导航组件的内联接口面向 JVM 21）；
- Android SDK 37.2（SDK Manager 中的 `platforms;android-37.2`）；
- Git；
- 用于实机验证的 Android 15+ HyperOS 设备和 LSPosed API 101+。

验证命令：

```powershell
.\gradlew.bat --no-daemon testDebugUnitTest `
  :protocol-test:assembleDebug `
  :system-module:lintRelease `
  :system-module:assembleRelease
```

文档验证：

```powershell
npx --yes markdownlint-cli2@0.18.1 "*.md" "docs/**/*.md" "changes/**/*.md" ".github/**/*.md"
node tools/validate-docs.mjs
```

构建、实机验证和发布完成后，按[本地构建与归档收尾](docs/release-signing.md#本地构建与归档收尾)
清理临时解包、旧测试输出和重复下载。公开记录只附脱敏样本、版本、提交与结论。

## 设计规则

修改页面、导航或交互前，先读[界面设计约定](docs/interface-motion.md#页面与控件)。对照同一主题的设置页核对标题、摘要、行高、分组和操作图标。在开启模糊的二级页中验证弹层边缘和滚动。

1. 设备匹配按“具体型号 → 厂商家族 → 标准耳机”从窄到宽执行。
2. Adapter 声明候选身份、端点、型号差异配置和会话内已确认能力；ProtocolSession 只处理
   一个设备会话的帧状态。
3. WireCodec 不创建连接、不访问 Android Context、不修改 UI。
4. 名称、服务 UUID、设备形态和具体型号配置只允许选择候选协议。初始匹配 Adapter 不得
   静态开放私有电量源、噪声模式或专用卡片；对应合法状态响应到达后才允许逐项开放。
5. 原生系统耳机必须留在官方路径。
6. 优先 Hook 稳定的语义边界；避免按混淆方法名、视图层级或定时轮询打补丁。
7. 新增后台工作必须说明生命周期、退避、并发和耗电影响。
8. 控制操作必须使用 `ControlRequest`。新增厂商或型号请求在 `integration` 的 sealed
   请求层级中声明为 `@Serializable` 子类型，并使用带命名空间的稳定 `@SerialName`。
9. 禁止 CardAdapter 手写 Intent extra、JSON、`Bundle`、`Map<String, Any>` 或直接写蓝牙
   通道；统一调用 `environment.controlSender(address, request)`。
10. Adapter 通过继承的 `controlRequestContract` 声明请求支持范围；ProtocolSession 只
    处理已通过当前会话校验的请求，并负责字节编码。
11. 动态设备状态必须使用 `DeviceFeatureState` 子类型和 Adapter 的 `featureStateContract`；
    不得向 `EarbudState`、`AdapterRuntimeState`、Intent extra 或公共枚举增加型号专属字段。
    协议身份、能力证据和连接生命周期保持为独立模型。
12. 协议状态观测默认由 Adapter 立即接受。若实测证明某型号存在连接初期暂态值，Adapter
    必须通过 `FeatureReportDecision.HOLD` 暂缓提交，并在事件作用域中声明有界的
    `requestState(featureId, delayMs)`；达到接受条件时声明 `cancelStateRequest(featureId)`。
    Android 会话只机械执行有序 `AdapterEffect`，不得保存型号目标、重试次数或接受策略；
    WireCodec、ProtocolSession、MiLink Hook 和 UI 中不得按型号休眠或建立常驻轮询。
13. 每个具体型号都要在 `HeadsetShape` 按 Adapter ID 声明显示款式，包括协议识别后才确定的型号。
    在[耳机款式与素材](docs/headset-artwork.md)中记录官方产品页、说明书或实物核对依据。
    共用协议的不同外形分别登记。资料不足时标明暂用款式和待核对项，家族与标准适配器保留通用回退。
14. 优先复用现有中性底图。新增素材登记来源、作者和分发许可，检查浅色、深色、缩略图与自定义色。
    用户选色按设备保存，手动款式只在调试中设置。外观与协议选型、电量布局、控制权限、系统身份分开维护。
    补充 `HeadsetArtworkTest` 覆盖同系列差异，验证退避、重连及强制适配器恢复自动识别。

新增或变更厂商控制 App 时，还必须同步更新 `ControlAppCatalog`、对应 Adapter 的
`controlApps`、`META-INF/xposed/scope.list`、`scopes.xml` 中的 `xposed_scope`、
`AndroidManifest.xml` 的 `queries` 和
[控制 App 目录](docs/control-apps.md)，并补充控制权优先顺序测试。控制 App 包名只能作为
导航目标和控制权边界，不能作为耳机品牌或型号的识别证据。

## 文档规则

1. 中英文 README 和 LSPosed 介绍页保留品牌索引及独立项目、商标归属声明。新增品牌时同步更新三处，品牌链接指向[型号速查](docs/models.md)的相应章节。具体型号和功能统一维护在清单中。
2. 型号和能力从目录生成到 [型号速查](docs/models.md)。[兼容性说明](docs/compatibility.md) 记录判断依据、使用条件和容易混淆的例外。
3. 协议文档必须区分实机验证、公开实现、参考协议和家族外推，不把候选协议写成已验证支持。
4. 控制 App 显示名、包名和声明顺序以 `ControlAppCatalog` 与 `docs/control-apps.md` 为准。
5. 外部协议来源和适用许可同步维护在 `THIRD_PARTY_NOTICES.md`。
6. 用户可见设置名称、默认值和排障步骤必须与当前 Release 界面一致。
7. 行为变化附独立更新说明；文档不得使用控制 App 安装状态作为耳机判型依据。

## 新型号提交材料

- 零售名称及规范化别名；
- 设备形态（TWS/头戴）和 Android Profile；
- 厂商 UUID、RFCOMM channel 或 GATT service；
- 厂商控制 App 的显示名和 Android 包名（如适用），以及是否验证页面跳转和运行时退避；
- 只读查询、响应和字段解释；
- 每个控制命令的写入帧、设备回读和失败行为；
- 每项新增动态状态的读取证据、稳定 `@SerialName`、状态替换语义和卡片投影条件；
- 至少一个解析器单元测试和一个 Adapter 选择测试；
- 对应 `docs/*-protocol.md` 更新。

请将完整 MAC 替换成合成地址，或只保留公开 OUI。例如
`BC:87:FA:00:00:01` 可以表达厂商 OUI，而不公开个人设备标识。

## 代码与提交

### 维护分支与实机复核

设备适配 PR 需要维护者整理时，保留原作者提交，在独立维护分支中修订并提供签名验证包。
改变了协议、生命周期或卡片行为的维护版须获得针对最终维护提交的实机复核，才可合入主线并
关闭原 PR。等待期间维护 PR 保持 Draft，原 PR 保持开放，不提前添加自动关闭原 PR 的关键字。
原版实测、单元测试、CI 和签名构建分别记录，不能代替维护版实机复核。

历史授权与各次实机反馈见[维护记录](docs/maintenance-history.md)。

### 发布说明

独立 PR 在 `changes/` 下提交简短的 Markdown 更新说明。发版时对照上一个正式版，按用户能用到的新功能、能感受到的改进和修复的问题整理到 `CHANGELOG.md`。同一功能的多次调整合并成一条，开发过程和测试步骤留在 PR 中。

定稿前，逐项核对两个版本之间的提交和 `changes/` 中的说明。影响启动、耳机识别、重连或后台开销的重构，写清发生在哪个场景、减少了什么工作。引用性能数据时注明测量条件和指标。

新增型号清单、安装或排障指南时，在更新日志中说明能查到什么，附上主仓库的完整链接，方便从两个发布渠道直接打开。GitHub 和 LSPosed 使用同一版发布说明。LSPosed 介绍页链接到主仓库的型号速查和实测记录。

### 维护兼容性和翻译

1. 在 [compatibility.tsv](system-module/src/main/resources/hyperears/compatibility.tsv) 记录型号、搜索别名、适配器 ID、形态、证据和能力。条目 ID 稳定，多个注册项用逗号分开，零售别名用竖线分开。系列型号可共用同一个注册项。
   `connection` 按真实选型路径填写。请核对继承的首次协议失败处理、被禁用的替代项、产品 ID 细化和协议确认后的能力。
   新款式和功能在 [CatalogFilterTest](system-module/src/test/java/dev/hyperears/ui/about/CatalogFilterTest.kt) 中补充正反例，区分耳机外形和电量布局。
2. 固定型号直接写原名。可翻译的品牌和说明以 `@` 引用文本键，控制说明直接写键名。同步维护[五种语言的 Android 资源](system-module/src/main/res)及格式参数。目录里引用的新文本键还要在 [CatalogLabels.kt](system-module/src/main/java/dev/hyperears/ui/about/CatalogLabels.kt) 中对应到资源 ID。
3. 在协议页记录触发条件和例外。标为“实机验证”或“原版实测”的条目在 [verification.tsv](docs/verification.tsv) 按功能列出复核范围、测试环境、测试提交和证据链接。环境或提交未注明时填 `-`。区分厂商 App 抓包、原版测试和维护版测试。
4. 在 [contributors.tsv](system-module/src/main/resources/hyperears/contributors.tsv) 登记公开账号、工作摘要、原始来源、型号 ID、GitHub 数字 ID 和角色。
   先核对首次实现提交和原 PR。社区适配的首版作者记为 `AUTHOR`，来源填 `pull/编号`。维护版沿用原作者和原 PR。
   项目自行实现的适配记为 `IMPLEMENTATION`，链接到实际引入实现的 `commit/完整提交哈希`。同一份记录涉及的型号 ID 用逗号分隔，项目级贡献填 `-`。
   抓包、协议校对、实测与反馈分别记录，来源支持 `issues/编号` 和 `pull/编号`，可追加 `#issuecomment-评论编号`。
   评论署名按实际发言者核对，优先链接其原始反馈。仅在维护包上测试的型号保留测试范围。使用公开账号资料，头像由应用按需加载。
5. 在 [protocol-sources.tsv](system-module/src/main/resources/hyperears/protocol-sources.tsv) 登记实际参考的项目名、HTTPS 链接、适用型号 ID 与用途。
   `source_protocol` 为协议参考，`source_check` 为协议交叉核对，`source_behavior` 为操作表现对照，`source_model` 为型号资料，`source_sdk` 为实际采用的 SDK 实现来源。
   优先给出对应版本的文档或固定提交。公开实现、参考协议两类条目都需可追溯的外部来源。
   用 `node tools/validate-docs.mjs` 校验账号、角色、型号和来源覆盖。
6. 新增直接依赖时核对实际使用版本的许可文件、适用目录和分发材料。同步更新应用“开源与许可”和第三方声明。DexKit 升级时复查 Core 与其他目录的许可范围及随包原文。
7. 运行 `node tools/compatibility.mjs` 更新 [型号速查](docs/models.md)，然后执行文档校验与单元测试。注册表决定协议候选，目录只描述潜在支持。

应用文案放入 `strings.xml`。英语用默认目录 `values`，简体中文和繁体中文分别用
`values-b+zh+Hans` 和 `values-b+zh+Hant`，韩语和日语用 `values-ko` 和 `values-ja`。
带数量的文案使用 Android 的 `plurals`。MiLink 卡片的短标签放入各目录下的
`card_strings.xml`。构建时按 [应用语言清单](system-module/src/main/res/xml/locales_config.xml)
生成模块类加载器可读取的资源，卡片显示时按宿主语言选择。应用页面只使用
`strings.xml` 中的 Android 资源。即使当前译文相同，页面里的模式名称与卡片开关也应各自命名，
以便独立调整或移除。文档校验检查跨界引用，单元测试分别检查两份词表及其格式参数。

### 提交要求

- Kotlin/Java 使用 4 空格，Markdown/YAML 使用 2 空格，统一 LF；
- 公共协议常量说明来源和语义，不只记录十六进制值；
- 不提交 APK、密钥、抓包原文件、反编译 APK 或厂商版权图片；
- 提交信息使用简短祈使句；
- PR 说明影响范围、证据、测试和实机结果。

## 许可

提交代码即表示你有权按 GNU GPL-3.0-only 提供该贡献。引用外部协议资料时必须在
`THIRD_PARTY_NOTICES.md` 或相关协议文档中标明来源和适用许可。
