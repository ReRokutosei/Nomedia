<div align="center">

# Nomedia

纯离线 Android `.nomedia` 目录管理工具，基于 Kotlin、Jetpack Compose 和 [Miuix](https://github.com/compose-miuix-ui/miuix) 构建。

<p>
  <img alt="Release" src="https://img.shields.io/github/v/release/ReRokutosei/Nomedia?style=for-the-badge" />
  <img alt="License" src="https://img.shields.io/badge/License-MIT-238636?style=for-the-badge" />
  <img alt="Android 14+" src="https://img.shields.io/badge/Android-14%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" />
</p>

<p><strong><a href="README.md">English</a> | 简体中文</strong></p>

</div>

## 功能

- 完全离线运行。
- 可折叠目录树视图，直观可视 `.nomedia` 状态。
- 支持按目录名称搜索。
- 切换 `.nomedia` 后自动通知系统刷新媒体库。
- 递归扫描时自动跳过 `Android/data` 和 `Android/obb`。

## 界面预览

<div align="center">
  <img src="images/preview_zh.webp" alt="Nomedia 界面" width="32%">
</div>

## 系统要求

- Android 14+
- 需要授予所有文件访问权限。

## 从源码构建

构建需要 JDK 25、Android SDK 37.2、Gradle Wrapper，Miuix 依赖从 Maven Central 解析。

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

Release 构建启用 R8 代码和资源压缩并保留 `-dontobfuscate`，本地签名读取未跟踪的 `store.properties`。

## 许可证和版权声明

- **源代码**：采用 [MIT License](../LICENSE) 开源。
- **依赖**：[Miuix](https://github.com/compose-miuix-ui/miuix)、Kotlin 和 AndroidX / Jetpack Compose，均采用 Apache License 2.0。
- **应用图标**：`squirrel_8311343`，由 Magnific 设计，不包含在 MIT 许可范围内，详见 [ASSETS_LICENSE.md](../ASSETS_LICENSE.md)。
