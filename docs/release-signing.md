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
