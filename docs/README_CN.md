<div align="center">

# Nomedia

纯离线 Android `.nomedia` 目录管理工具，基于 Kotlin、Jetpack Compose 与 [Miuix](https://github.com/compose-miuix-ui/miuix) 构建。

<p>
  <img alt="Release" src="https://img.shields.io/github/v/release/ReRokutosei/Nomedia?style=for-the-badge" />
  <img alt="License" src="https://img.shields.io/badge/License-MIT-238636?style=for-the-badge" />
  <img alt="Android 14+" src="https://img.shields.io/badge/Android-14%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" />
</p>

<p><strong><a href="README.md">English</a> | 简体中文</strong></p>

</div>

## 主要功能

- 严格离线：零 `INTERNET` 权限、无广告、无遥测统计
- 可折叠目录树视图，直观展示媒体目录与 `.nomedia` 状态
- 扁平标签页，快速筛选媒体目录与已隐藏目录
- 支持按目录名称搜索
- 切换 `.nomedia` 后自动触发 `MediaScannerConnection.scanFile` 刷新媒体库
- 递归扫描自动跳过 `Android/data` 与 `Android/obb`
- 跟随系统动态取色（`ColorSchemeMode.MonetSystem`）与 Edge-to-Edge 布局

## 界面预览

<div align="center">
  <img src="images/preview_zh.webp" alt="Nomedia 界面" width="32%">
</div>

## 系统要求

- Android 14 及以上（`minSdk = 34`，`targetSdk = 37`）
- **所有文件访问权限**（`MANAGE_EXTERNAL_STORAGE`）

## 构建

需要 Android SDK 37.2 与 JDK 25，依赖从 Maven Central 解析（`top.yukonga.miuix.kmp:*:0.9.5-rc06`）。

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

Release 构建启用 R8 代码与资源压缩并保留 `-dontobfuscate`；本地签名配置读取被忽略的 `store.properties`，tag 推送时由 GitHub Actions Secrets 完成签名发布。

## 许可证

- 源代码：**MIT License**（见 [LICENSE](../LICENSE)）
- 应用图标（`squirrel_8311343`，**Designed by Magnific**）：**不包含**在 MIT 许可证范围内，详见 [ASSETS_LICENSE.md](../ASSETS_LICENSE.md)。
