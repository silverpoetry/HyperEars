# 耳机款式与素材

连接耳机后，点首页设备名称左侧带彩色小环的耳机图标，预览和选择颜色。
首页、支持的桌面连接弹窗、融合设备中心和超级岛连接动画会跟随这副耳机的配色。
在桌面电量弹窗和超级岛里，头戴耳机会转到设备图的角度，分开显示的左右耳会各自转动。
弹窗里有充电盒电量时，盒子和耳机一起入场。
超级岛动画在本机后台生成，首次连接来不及生成时保留系统图。
各版本支持范围见[各个界面的图片来源](host-headset-artwork.md)。

- 进入“设置 → 调试 → 耳机外观预览”，可以自由组合款式和颜色。试用结果只留在预览页。
- 连接耳机后，进入“设置 → 调试”，点“预览电量弹窗”或“预览超级岛”查看这副耳机的连接动画。
- 需要更正款式时，进入“设置 → 调试 → 强制适配器”，选中通用设备或指定适配器的设备，再选择“显示款式”。
  选“跟随型号”可恢复默认。切换强制适配器会清除手选款式，保留颜色。
- 可以选择珍珠银、石墨黑、香槟金、雾蓝、浅藤紫，或在最后一项自定义颜色。
  自定义可拖动滑杆或输入六位色值，点“应用”保存。预设取自常见的中性、暖色和低饱和配色，
  参考 [Bose QuietComfort](https://support.bose.com/article/quietcomfort-headphones-specifications)
  和 [Galaxy Buds2 Pro](https://www.samsung.com/uk/business/audio-sound/galaxy-buds/galaxy-buds2-pro-bora-purple-sm-r510nlvaeua/) 等产品。
  它们用于近似展示，实际出厂颜色以实物为准。

## 怎样维护型号

在 [HeadsetShape](../integration/src/main/java/dev/hyperears/integration/HeadsetArtwork.kt) 的
`byModel` 中按适配器 ID 登记款式。同一协议下有不同外形时，按具体型号分别登记。
名称和蓝牙别名可以变化，匹配完成后用最终的适配器 ID 取图。新增具体型号时附产品页、说明书或实物核对说明。
`HeadsetArtworkTest` 校验具体型号覆盖、重复或失效的 ID、图案唯一性和跨进程传输。

| 款式 | 识别特征 | 参考机型及依据 |
| --- | --- | --- |
| 入耳式 IN_EAR | 带柄，有耳帽 | [vivo TWS 3e](https://www.vivo.com/eu/products/tws-3e)、[OnePlus Buds 4](https://www.oneplus.com/us/oneplus-buds-4/specs)、[OPPO Enco X3](https://www.oppo.com/cn/accessories/oppo-enco-x3/)、[三星 Buds3 Pro、3 FE](https://www.samsung.com/us/support/answer/ANS10003519/) [兴戈 FLD200](https://post.smzdm.com/p/admv3r4d/) 按入耳式登记。 |
| 半入耳式 OPEN_STEM | 带柄，开放出音口 | [vivo TWS Air3 Pro](https://bbs.vivo.com.cn/newbbs/thread/38687609)、[华为 FreeBuds 4](https://consumer.huawei.com/cn/support/content/zh-cn15815443/)、[三星 Buds4 标准版](https://www.samsung.com/us/support/answer/ANS10007667/)、[弱水时砂 Budsfeel MK2](https://sspai.com/post/111424) |
| 豆式耳塞 BUD | 无长柄，入耳耳帽 | [三星 Buds2 系列](https://www.samsung.com/us/support/answer/ANS10003618/)、[Technics EAH-AZ](https://www.technics.com/content/dam/Panasonic/technics-sg/en/pdf/Operating-Instructions-EAH-AZ80.pdf)、[Bose QC Earbuds](https://support.bose.com/article/wearing-and-adjusting-your-earbuds-quietcomfort-earbuds)、[森海塞尔 ACCENTUM TWS](https://cdn.sennheiser-hearing.com/product-documents/product-downloads/accentum-true-wireless/Instruction%20manual%20Accentum%20True%20Wireless/Instruction_manual_Accentum_True_Wireless.pdf) |
| 开放式豆形 BEAN | 耳廓内的扁豆形机身 | [三星 Buds Live](https://www.samsung.com/us/support/answer/ANS10003621/) |
| 耳夹式 CLIP | 从侧面夹住耳廓 | [华为 FreeClip 2](https://consumer.huawei.com/cn/headphones/freeclip2/specs/)、[漫步者 FitClip Ultra](https://cnweb.edifier.com/product/product-875.html)、[水月雨 PILL](https://moondroplab.com/en/products/pill)、[Bose Ultra Open](https://www.bose.com/pressroom/bose-ultra-open-earbuds) [兴戈 OnClip ONE](https://post.smzdm.com/p/aomo3686/) 为耳夹式。 |
| 开放式环形 RING | 中央有贯通开孔 | [索尼 LinkBuds](https://www.sony.com/en/SonyInfo/design/gallery/LinkBuds/)。LinkBuds S 使用豆式耳塞 |
| 耳挂式 HOOK | 左右独立，绕过耳廓上方 | [Bose Sport Open](https://www.bose.com/pressroom/bose-sport-open-earbuds) |
| 头戴式 OVER_EAR | 有头梁 | [索尼 WH-1000XM6](https://www.sony.com/electronics/support/wireless-headphones-bluetooth-headphones/wh-1000xm6/specifications)、[漫步者 W860NB Pro](https://www.edifier.com/cn/product/product-557.html)、[Bose QuietComfort](https://support.bose.com/article/quietcomfort-headphones-specifications) [兴戈 EH500](https://weibo.com/ttarticle/p/show?id=2309405323766908977307) 为头戴式，旧版与当前版共用轮廓。 |
| 颈挂式 NECKBAND | 两边由后挂或线缆相连 | [索尼 WI-C100](https://electronics.sony.com/audio/headphones/all-headphones/p/wic100-l)、[Bose QC30 和 SoundSport](https://www.bose.com/pressroom/bose_introduces_wireless_qc_noise_cancelling_headphones_and_wireless_sport_headphones) |

### 形态容易混淆的型号

- 有耳帽的带柄机型还包括 [OPPO Enco Air2 Pro](https://www.oppo.com/in/accessories/oppo-enco-air2-pro/)、
  [Enco Air5](https://www.oppo.com/en/accessories/enco-air5/specs/)、[荣耀亲选 X5s Pro](https://www.honor.com/cn/honor-choice/earbuds-x5s-pro/)、
  [花再 Evo Pro](https://www.edifier.com/cn/product/product-654.html)、[弱水时砂 EarFree i5](https://www.hifioasis.com/reviews/roseselsa-earfree-i5-tws-review/)。
  [芙宁娜·不休独舞](https://wiki.smzdm.com/p/v034pzj/canshu/)按入耳式显示，统一选色只能近似表现异色双耳。
- [水月雨 Pudding](https://www.52audio.com/archives/281846.html)、[琉璃 X](https://iemsandmusic.com/roseselsa-ceramics-x-review/)、
  [琉璃 Ultra](https://global.roseselsa.com/products/ceramics-ultra-anc-tws-earbuds)归豆式耳塞。
  [水月雨联名 OWS](https://www.mihoyogift.com/goods/20291436059021533513186)和 [QCY C50S](https://www.ithome.com/0/935/386.htm) 归耳夹式。
- [Bose ProFlight](https://www.bose.com/p/aviation-headsets/proflight-series-2-aviation-headset/PFS2-HEADSETAVIA.html) 有头梁和入耳部件，暂用头戴轮廓。
  [Flo S2](flos2-sport-protocol.md) 等后挂运动耳机暂用颈挂轮廓。专用图有明确差异和来源时再补充。

## 数据和加载方式

`HeadsetFormFactor` 决定电量和宿主布局，`HeadsetShape` 只决定图案。未细分的 TWS 默认入耳式，整机默认头戴式。
适配器声明的资源名随 `AdapterSnapshot` 传输。协议层保留资源名，界面与宿主各自加载图片。

`DevicePreferences` 按规范化蓝牙地址保存强制适配器、手选款式和配色，沿用原有设置同步与重试机制。
只持久化变化的字段，保留旧版 `forced_adapter_ids`。自动精确匹配或协议确认的设备使用已登记款式。
调试手选只影响外观，协议探测、可用控制、左右耳和整机电量的判断保持独立。

每种款式打包一张透明底图，充电盒另存一张。图片为 627 × 627 像素的 WebP。
`NativeArtworkLoader` 按需采样，首页图标最长边上限 320 px，预览、弹窗和融合设备中心使用上限 640 px 的原图。
静态图、配色预览和三维模型共用 `HeadsetPalette` 的亮度色表。每个进程按资源、颜色和尺寸共用 4 MiB 位图缓存。
头戴耳机在解码时用相邻的不透明材质修正边缘的白色杂边，保留原始透明度。每个图位使用独立 Drawable。专用彩色素材保留原色。电量弹窗在盒电量可用且符合布局时显示盒子。

九种款式分别按底图校准模型轮廓和停留视角。桌面弹窗实时绘制透明画面，停稳时显示设备原图。
超级岛播放本机生成的视频，沿用相同的模型、光照和转动轨迹。
同款同色的设备共用视频，文件名只含版本、款式、颜色和图位。
专用插图没有对应模型时，桌面弹窗使用原图，超级岛沿用系统素材。

## 新型号专用图片

1. 优先使用现有轮廓。专用素材放入 `system-module/src/main/res/drawable-nodpi/`，
   使用透明 WebP 或 PNG，尺寸每边 1–4096 px，文件名采用 `headset_<品牌>_<型号>_<部件>`。
2. 在适配器中覆盖 `artwork`。只换一个部件时可从 `HeadsetShape` 对应的 `artwork` 复制。
   加载失败时逐项使用默认图。资源名限小写字母、数字和下划线，只访问模块包内资源。
3. 在下表登记作者、来源和分发许可。优先提交原创素材。第三方图片需附可随包分发的依据，并按授权要求署名。
4. 执行 `node tools/validate-docs.mjs` 和单元测试，检查浅色、深色、缩略图、选色、不同电量布局以及压缩后的发布包。

## 本地素材登记

| 资源名 | 来源与作者 | 分发许可或授权依据 |
| --- | --- | --- |
| `headset_generic_earbuds` | HyperEars，[生成记录](headset-artwork-prompts.json) | [项目许可证](../LICENSE) |
| `headset_open_stem` | HyperEars，[生成记录](headset-artwork-prompts.json) | [项目许可证](../LICENSE) |
| `headset_bud` | HyperEars，[生成记录](headset-artwork-prompts.json) | [项目许可证](../LICENSE) |
| `headset_bean` | HyperEars，[生成记录](headset-artwork-prompts.json) | [项目许可证](../LICENSE) |
| `headset_clip` | HyperEars，[生成记录](headset-artwork-prompts.json) | [项目许可证](../LICENSE) |
| `headset_ring` | HyperEars，[生成记录](headset-artwork-prompts.json) | [项目许可证](../LICENSE) |
| `headset_hook` | HyperEars，[生成记录](headset-artwork-prompts.json) | [项目许可证](../LICENSE) |
| `headset_generic_headphones` | HyperEars，[生成记录](headset-artwork-prompts.json) | [项目许可证](../LICENSE) |
| `headset_neckband` | HyperEars，[生成记录](headset-artwork-prompts.json) | [项目许可证](../LICENSE) |
| `headset_generic_case` | HyperEars，[生成记录](headset-artwork-prompts.json) | [项目许可证](../LICENSE) |

## 通用资源来源

原有耳塞、头戴和充电盒保留原构图，按原先运行时解码尺寸缩放。
新增轮廓沿用本项目中性底图的材质和视角，生成时只参考项目自有插图。
[生成记录](headset-artwork-prompts.json)列出原始提示词、新增素材的生成摘要和压缩方式。
产品页与评测用于核对形态和配色。
