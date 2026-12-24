# 界面动效与渲染

用“设置 → 调试 → 强制适配器 → 选择型号”检查一次完整的前进与返回。
从型号页返回时，应先看到刚才的设备列表。取消返回后，搜索词、列表位置和选中的设备都要保留。
这个路径也适用于检查连续点击、手势中断和进程恢复。

主界面在清单中启用[预测性返回](https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture)。
在 Android 15 手势导航下，长拖到半途停住，检查前后两页是否跟随手势，再分别验证松手和回撤。
只测试返回键无法验证系统是否下发了手势进度。

## 页面与控件

| 操作 | 实现位置 | 约定 |
| --- | --- | --- |
| 切换主页、设置和关于 | [TopLevelNavigation](../system-module/src/main/java/dev/hyperears/ui/navigation/TopLevelNavigation.kt) | 分页器持有唯一的页码。点击标签时，Miuix 使用 `NavProgrammaticEasing`，Material 使用主题的空间动画。拖动期间内容跟手，松手后再吸附。 |
| 打开子页面、返回或取消返回 | [HyperEarsApp](../system-module/src/main/java/dev/hyperears/ui/navigation/HyperEarsApp.kt) | 两种界面共用 `NavDisplay`。由 miuix-nav 处理进退场、遮罩和返回手势。新页面注册独立的可序列化路由，参数只传重建页面所需的标识。 |
| 展开分组、增删设备、显示权限入口 | [InterfaceMotion](../system-module/src/main/java/dev/hyperears/ui/components/InterfaceMotion.kt) | 列表行使用稳定键和局部位移动画。短内容按高度展开。切换箭头只改图层旋转，状态点只在绘制时读取进度。 |
| 模式、连接与电量变化 | [DashboardCardContent](../system-module/src/main/java/dev/hyperears/ui/dashboard/DashboardCardContent.kt) | 模式文字淡入淡出，操作可用性跟随最新状态。电量直接显示设备读数，保留未知值和缓存标记。 |
| 弹窗与菜单 | 当前页面的主题组件 | 使用组件自己的进退场。关闭时保留退场内容，避免先清空标题或正文。 |

切换页面只改变导航状态。蓝牙指令、权限申请、历史读取和更新检查由交互或明确的生命周期事件触发。
离开中的页面收到迟到的点击时，核对它仍在栈顶再导航。动画关闭时也应能立即完成上述操作。

## 顶栏与底栏

每页通过 [MiuixHyperEarsPage](../system-module/src/main/java/dev/hyperears/ui/components/MiuixHyperEarsPage.kt)
拥有自己的滚动行为。一级页使用可折叠大标题，子页使用紧凑标题和返回键。
把标题占用的高度放入列表的 `contentPadding`。检查首行、滚动中的标题和末行能否完整显示。

开启模糊且运行环境支持着色器时，顶栏采样本页内容，底栏采样分页器。
采样层使用页面底色，卡片使用容器色。毛玻璃组件位于自身采样范围之外。
关闭模糊时直接走普通绘制。悬浮和常规底栏共用实际高度测量，外观预览复用同一组件。
Material 保持原生标题栏、底栏和字体层级。

## 渲染与回归

- 在使用数据的页面收集状态。被完全遮挡的页面保留返回所需的状态，暂停绘制和页面数据订阅。
- 按输入变化重算排序和搜索。兼容目录的读取与匹配在后台执行，快速输入时仅提交最新查询的结果。
  按型号组织懒列表，搜索时直接移除过期结果，避免整组旧机型从屏幕上滑过。
- 动画参数由 [MIUIX 导航](https://compose-miuix-ui.github.io/miuix/guide/miuix-nav)、GlassMotion 和 Material 主题提供。
  帧进度尽量在布局、绘制或图层阶段读取，参见 [Compose 性能建议](https://developer.android.com/develop/ui/compose/performance/bestpractices)。
- 用相同设备、刷新率、构建类型和动画倍率对比。预热后重置帧统计，重复切页、搜索长列表、展开分组和返回。
  记录帧数、慢帧比例和 P95。需要定位慢帧时用系统跟踪检查主线程、绘制和合成。
- 两种风格都检查快速连点、横向拖动、返回取消和后台恢复。另测三键与手势导航、深浅色、模糊开关、悬浮底栏、
  系统动画倍率为零，以及不同语言和字号。涉及真实耳机的控制与回调，单独记录机型、系统和复核结果。
