<div align="center">

# Nomedia

Offline-only Android `.nomedia` folder manager built with Kotlin, Jetpack Compose, and [Miuix](https://github.com/compose-miuix-ui/miuix).

<p>
  <img alt="Release" src="https://img.shields.io/github/v/release/ReRokutosei/Nomedia?style=for-the-badge" />
  <img alt="License" src="https://img.shields.io/badge/License-MIT-238636?style=for-the-badge" />
  <img alt="Android 14+" src="https://img.shields.io/badge/Android-14%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" />
</p>

<p><strong>English | <a href="README_CN.md">简体中文</a></strong></p>

</div>

## Features

- Strictly offline: zero `INTERNET` permission, zero ads, zero analytics
- Collapsible directory tree showing media folders and `.nomedia` status
- Flat tabs for quickly filtering media folders and hidden folders
- Search by folder name
- Automatically triggers `MediaScannerConnection.scanFile` when toggling `.nomedia`
- Skips `Android/data` and `Android/obb` during recursive storage scans
- Dynamic system color (`ColorSchemeMode.MonetSystem`) with Edge-to-Edge layout

## Screenshots

<div align="center">
  <img src="images/preview_en.webp" alt="Nomedia UI" width="32%">
</div>

## Requirements

- Android 14+ (`minSdk = 34`, `targetSdk = 37`)
- **All files access** (`MANAGE_EXTERNAL_STORAGE`)

## Build

Requires Android SDK 37.2 and JDK 25. Dependencies resolve from Maven Central (`top.yukonga.miuix.kmp:*:0.9.5-rc06`).

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

Release builds enable R8 code and resource shrinking with `-dontobfuscate`. Signing reads optional credentials from a gitignored `store.properties` file (or via GitHub Actions Secrets on tag pushes).

## License

- Source code: [MIT License](../LICENSE)
- App icon (`squirrel_8311343`, Designed by Magnific): **excluded** from the MIT License; see [ASSETS_LICENSE.md](../ASSETS_LICENSE.md) for attribution and restrictions.
