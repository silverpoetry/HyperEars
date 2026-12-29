# 界面动效与渲染

用“设置 → 调试 → 强制适配器 → 选择型号”检查一次完整的前进与返回。
从型号页返回时，应先看到刚才的设备列表。
系统返回手势松开确认后再播放退场动画。回撤时应停留在当前页，保留搜索词、列表位置和选中的设备。
主界面在[清单](../system-module/src/main/AndroidManifest.xml)中关闭[预测性返回](https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture)。
同时测试三键返回、手势返回和左上角返回键，确认每次只退出一层。

## 页面与控件

以同主题设置页为基准。共享业务数据和导航，各主题用自己的文字样式、列表控件与反馈。
关于、兼容性、型号详情、贡献者和许可页从 [DirectoryPage](../system-module/src/main/java/dev/hyperears/ui/about/DirectoryPage.kt) 进入。

| 元素 | Miuix | Material 3 |
| --- | --- | --- |
| 页面、分组 | `MiuixHyperEarsPage` 提供边距与顶栏，`MiuixSectionTitle`、`MiuixGroupRow` 负责分组，组内用原生行间距 | `HyperEarsPage`、主题容器色与分隔线 |
| 内部导航、外链 | `ArrowPreference` 处理内部导航，`BasicComponent` 的外链使用单个圆角右上箭头，与前进箭头右侧对齐 | 共用 Material 列表行，区分前进和外链图标 |
| 文字 | 行标题沿用 `headline1`，摘要用 `body2`，脚注用 `footnote1`，型号标题用 `title3` | `titleMedium`、`bodyMedium`、`labelMedium`、`titleLarge` |
| 搜索与筛选 | `MiuixListSearch`、`TabRowWithContour`、`GlassBottomSheet` 和 `Button` | `TextField`、`SecondaryScrollableTabRow` 与 `ModalBottomSheet` |

页面通过 `Link`、`Label` 和 `Paragraph` 使用主题文字。新增文字层级先在共享组件定义，
由主题决定字号、字重和颜色。型号详情的 `propertyValue` 用于右侧属性值。
Miuix 取 `body2` 与 `body1` 的中间字号，沿用摘要的字重与颜色，Material 3 沿用 `bodyMedium`。
标题、摘要、行高随系统字体缩放，长编号允许换到下一行。
依赖列表按名称、版本与许可展示，许可的适用范围放在第三方声明中。

兼容性与强制适配器搜索共用 Miuix 搜索组件。胶囊取 `surfaceContainerHighest`，放大镜和占位文字使用摘要色，输入文字使用正文色。
异步目录就绪前保留顶栏和返回入口，显示主题加载指示。数据到齐后再让列表恢复滚动位置并开始背景采样。外链返回复测要同时核对实际画面、筛选条件和滚动位置。
站内页面沿用主题箭头。Miuix 站外链接统一使用圆角斜箭头，图形与站内箭头对齐。
项目链接由 `openProjectLink` 使用 `ACTION_VIEW` 和 `FLAG_ACTIVITY_NEW_TASK` 交给外部应用。
检查浏览器与 HyperEars 的任务编号，确认浏览器退到后台后，原任务仍保留打开的明细和列表位置。

型号页的适配贡献和反馈各自按 GitHub 用户 ID 分组，每人一行。单条记录直接打开来源。
多条记录在姓名下汇总工作内容，点开后用 `DirectorySheet` 逐条列出，保留每条评论的独立链接。
复测戴灵 T3 的两个 PR 和 MO3 PRO 在同一 Issue 下的不同评论。

二级页弹层从当前页面的 `overlay` 插槽打开，与记录背景的列表同级。
筛选面板内只有选项区滚动，标题、分类、重置和结果按钮固定。手势导航与三键导航都要留出底部安全区。
列表和面板共用款式与结果计算。切换分组保留草稿，点应用后更新列表，返回或下滑收起时放弃修改。
测试组合筛选、重置、无结果、逐个移除和“型号 → 来源 → 返回”。用深浅两种主题、横屏、放大字体和关闭模糊复测。

| 操作 | 实现位置 | 约定 |
| --- | --- | --- |
| 切换主页、设置和关于 | [TopLevelNavigation](../system-module/src/main/java/dev/hyperears/ui/navigation/TopLevelNavigation.kt) | 分页器持有唯一的页码。Miuix 标签使用 `springAnimateToPage`，Material 使用主题的空间动画。横滑交给 `pagerGestureOverride`，纵向拖动和速度留给列表。 |
| 打开子页面、返回或取消返回 | [HyperEarsApp](../system-module/src/main/java/dev/hyperears/ui/navigation/HyperEarsApp.kt) | 两种界面共用 `NavDisplay`。由 miuix-nav 处理进退场和遮罩。新页面注册独立的可序列化路由，参数只传重建页面所需的标识。 |
| 展开分组、增删设备、显示权限入口 | [InterfaceMotion](../system-module/src/main/java/dev/hyperears/ui/components/InterfaceMotion.kt) | 列表行使用稳定键和局部位移动画。短内容按高度展开。切换箭头只改图层旋转，状态点只在绘制时读取进度。 |
| 模式、连接与电量变化 | [DashboardCardContent](../system-module/src/main/java/dev/hyperears/ui/dashboard/DashboardCardContent.kt) | 模式文字淡入淡出，操作可用性跟随最新状态。电量直接显示设备读数，保留未知值和缓存标记。 |
| 耳机选色 | [FinishImage](../system-module/src/main/java/dev/hyperears/ui/components/FinishImage.kt) | 耳机和盒子共用一条 210 毫秒的颜色过渡。连点从当前色继续，停下 240 毫秒或关闭面板时保存最后一次选择。自定义颜色跟随拖动，点应用后保存。图像位置和透明度保持不变。 |
| 弹窗与菜单 | 当前页面的主题组件 | 使用组件自己的进退场。关闭时保留退场内容，避免先清空标题或正文。 |

切换页面只改变导航状态。蓝牙指令、权限申请、历史读取和更新检查由交互或明确的生命周期事件触发。
离开中的页面收到迟到的点击时，核对它仍在栈顶再导航。动画关闭时也应能立即完成上述操作。

## 顶栏与底栏

[MiuixHyperEarsPage](../system-module/src/main/java/dev/hyperears/ui/components/MiuixHyperEarsPage.kt)
统一提供可折叠标题、列表与安全区。子页使用 Miuix 返回箭头。列表的边缘回弹通过
`overScrollVertical` 同步到顶栏，列表自带的回弹关闭。标题高度计入列表的 `contentPadding`。

[GlassTopAppBar](https://compose-miuix-ui.github.io/miuix/components/glass/glasstopappbar)
用页面底色逐渐遮住滚到标题后的内容。渐变由共享页面通过 `bandBrush` 提供，向标题下方延伸 22 dp。
开启模糊且设备支持时，一级页的菜单、对话框和底栏共用分页器的背景，
二级页的玻璃返回键采样本页列表。弹层由根 Scaffold 显示在底栏之上。关闭模糊时省去背景采样，
保留同样的菜单进退场和点击区域。设置选项使用 `GlassDropdownPreference`，弹出时只有选中的行和菜单改变外观。
悬浮和常规底栏共用实际高度测量，外观预览复用同一组件。Material 保留自己的标题栏、底栏、菜单和字体层级。

## 弹窗

设备信息、配色与记录使用相同的操作区。布局先测量关闭按钮，正文在剩余高度内滚动。
短内容按实际高度显示。Material 保留 AlertDialog 的独立操作区。
在横屏、窄分屏和大字体下分别打开三类弹窗，检查按钮文字、触摸范围及滚动到最后一行的能力。
噪声模式列表也要能在短窗口内滚动。

## 渲染与回归

- 在主页点“设置”，趁翻页还没结束开始竖滑，从新页面已滑入的区域起手，分别向左、向右偏移。
  列表应随手指滚动并留在设置页。
  反向再测一次横滑，覆盖列表惯性滚动和边缘回弹期间的翻页。再次进入各标签时检查原滚动位置。
- 打开“连接时显示”，比较弹出前后页面空白处与相邻卡片的亮度。测试点空白、点选菜单项、系统返回，
  以及模糊关闭、深色、字体放大和屏幕边缘时的菜单位置。
- 以相同的持续时间和位移上下往返滚动设置页。模糊与悬浮底栏同时打开、同时关闭各测一组。
  单独记录切页中第一次触摸和稳定滚动的表现。
- 在使用数据的页面收集状态。被完全遮挡的页面保留返回所需的状态，暂停绘制和页面数据订阅。
- 按输入变化重算排序和搜索。兼容目录的读取与匹配在后台执行，快速输入时仅提交最新查询的结果。
  按型号组织懒列表，搜索时直接移除过期结果，避免整组旧机型从屏幕上滑过。
- 在“关于 → 兼容性”中按品牌与款式筛选，输入 `xm4` 后打开一个型号。返回列表检查关键词、筛选和滚动位置。用平板横屏和大字体检查列宽、型号名称与模式换行。目录缩略图复用本地中性素材，跨主题换色，目录读取不建立设备会话。
- 动画参数由 [MIUIX 导航](https://compose-miuix-ui.github.io/miuix/guide/miuix-nav)、GlassMotion 和 Material 主题提供。
  帧进度尽量在布局、绘制或图层阶段读取，参见 [Compose 性能建议](https://developer.android.com/develop/ui/compose/performance/bestpractices)。
- 用相同设备、刷新率、构建类型和动画倍率对比。预热后重置帧统计，重复切页、搜索长列表、展开分组和返回。
  记录帧数、慢帧比例和 P95。需要定位慢帧时用系统跟踪检查主线程、绘制和合成。
- 两种风格都检查快速连点、横向拖动、返回取消和后台恢复。另测三键与手势导航、深浅色、模糊开关、悬浮底栏、
  系统动画倍率为零，以及不同语言和字号。涉及真实耳机的控制与回调，单独记录机型、系统和复核结果。
