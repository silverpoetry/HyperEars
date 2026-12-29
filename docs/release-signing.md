# 发布签名与产物验证

## 官方发布证书

从首个公开版本 `v0.10.2` 开始，GitHub Release APK 使用固定的 HyperEars Release 证书：

```text
Subject: CN=HyperEars Release, OU=Open Source, O=silverpoetry, C=CN
SHA-256: 3C:ED:7C:0E:E4:D3:0F:2B:12:5C:06:CE:51:C2:75:B7:96:39:B4:AB:99:5C:4F:0F:E3:B1:68:84:7C:35:0A:AD
```

安装后可以用 Android SDK `apksigner` 检查下载文件：

```powershell
apksigner verify --verbose --print-certs .\HyperEars-vX.Y.Z.apk
```

确认签名验证通过，签名者数量为 1。不同版本的 `apksigner` 会用 `Signer #1` 或
`V3.0 Signer:` 等前缀标识签名者。核对每个签名者的 `certificate SHA-256 digest`，应与下方指纹一致。

```text
3ced7c0ee4d30f2b125c06ce51c275b79639b4ab995c4f0fe3b168847c350aad
```

同时使用 Release 附带的 `.sha256` 文件验证 APK 内容完整性。证书摘要确认发布身份，文件
摘要确认下载内容。

## 签名密钥管理

标签发布工作流从 GitHub Actions Secrets 恢复密钥库。构建完成后，正式发布和签名测试包都运行
`apksigner`，核对签名者数量和发布证书指纹。本地和 CI 在未配置签名密钥时生成未签名包。

维护者可以在主线上运行 `Signed build`，对指定提交执行测试、Lint、签名和摘要校验。
工作流把带提交短哈希的 APK 和校验文件上传到 GitHub Actions，保留期限见构件页面。

若要重建已打标签的版本，在 `source_ref` 中填写完整标签引用，例如 `refs/tags/v5.100.0`。
先核对构件的源提交、证书与文件摘要，再按正式版本命名 APK，更新校验文件中的文件名，发布到原标签。

早期本地测试包使用开发证书，与上述公开证书不兼容。迁移方法见
[安装指南](installation.md#5-从开发测试包迁移)。

## 本地构建与归档收尾

完成[构建与测试](../CONTRIBUTING.md#开发环境)后，按任务单独收尾。以下命令使用 Python 3.11
或更新版本，默认只预览。在确认构建、签名和实测记录已保存后再加 `--apply`。

每次任务用一个新目录，例如 `.analysis/runs/2026-12-29-headset/`。先退出占用文件的工具。

| 子目录 | 放什么 | 收尾时如何处理 |
| --- | --- | --- |
| `scratch` | 临时解包、可再生成的日志、重复下载和对照输出 | 确认用途后移除 |
| `cold` | 不再使用的原始抓包、实机证据及来源说明 | 在私有归档盘保存并逐文件解压校验后移除本地副本 |
| `active` | 在查问题、回归样本、未通过复核的签名包 | 保留到问题结束 |

将来源、设备和宿主版本、测试提交、复现步骤及结论写入同批次的 `cold/README.md`。
原始隐私材料只存放在受控的本机和私有备份盘。不要把密钥、凭据、源码工作树、未提交修改、
增量编译缓存或仍有依赖的工具放进 `scratch` 或 `cold`。用途待确认的文件留在原处。

在本机设置 `HYPEREARS_ARCHIVE_ROOT` 指向仓库外已有的私有备份目录，也可以传入
`--archive-root`。有冷数据时，备份盘不可用、同名备份内容不一致或校验失败均保留原件。

```powershell
python -B tools/closeout.py finish 2026-12-29-headset
python -B tools/closeout.py finish 2026-12-29-headset --apply
$archive = Join-Path $env:HYPEREARS_ARCHIVE_ROOT '2026-12-29/headset.zip'
python -B tools/closeout.py verify $archive
python -B tools/closeout.py restore $archive .analysis/restored-headset
```

每个压缩包内的清单记录源提交、相对路径、大小与 SHA-256。恢复命令要求目标目录尚不存在，
写入后再次核对文件。重复执行空批次不会删除其他任务的产物。

发布时先将正式页下载的 APK 和同名 `.apk.sha256` 放入
`.analysis/release-版本/github/`，核对两个发布渠道的下载与覆盖安装。以下示例核对正式签名、
包名、版本、Git 标签、归档完整性和文件摘要。只清理同版本 `lsposed`、`actions`、`distribution`
中与正式包逐字节一致的 APK 及匹配的校验文件。保留最新正式包和未解决问题需要的复测包。

```powershell
$tools = Join-Path $env:ANDROID_SDK_ROOT 'build-tools/36.0.0'
python -B tools/closeout.py release 5.100.0 --build-tools $tools
python -B tools/closeout.py release 5.100.0 --build-tools $tools --apply
```

确认旧正式包不再用于升级测试后，可在两次命令中都传入 `--previous 5.0.0`。只有新包的
版本号更高、两包验证通过且旧包与校验文件已成功归档时，才移除指定旧版的本地副本。
其他历史目录逐项核对。不要对整个工程、`.analysis` 或全部构建目录执行递归清理。
