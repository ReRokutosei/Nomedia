<div align="center">

# Nomedia

Offline Android `.nomedia` folder manager built with Kotlin, Jetpack Compose, and [Miuix](https://github.com/compose-miuix-ui/miuix).

<p>
  <img alt="Release" src="https://img.shields.io/github/v/release/ReRokutosei/Nomedia?style=for-the-badge" />
  <img alt="License" src="https://img.shields.io/badge/License-MIT-238636?style=for-the-badge" />
  <img alt="Android 14+" src="https://img.shields.io/badge/Android-14%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" />
</p>

<p><strong>English | <a href="README_CN.md">简体中文</a></strong></p>

</div>

## Features

- Runs completely offline.
- Collapsible directory tree showing `.nomedia` state at a glance.
- Search by folder name.
- Automatically triggers a media store rescan after toggling `.nomedia`.
- Skips `Android/data` and `Android/obb` during recursive scans.

## UI Preview

<div align="center">
  <img src="images/preview_en.webp" alt="Nomedia UI" width="32%">
</div>

## Requirements

- Android 14+
- All files access permission.

## Building from Source

Building requires JDK 25, Android SDK 37.2, and Gradle Wrapper. Miuix dependencies resolve from Maven Central.

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

Release builds enable R8 code and resource shrinking with `-dontobfuscate`, reading optional signing credentials from a gitignored `store.properties`.

## License and Attributions

- **Source Code**: Licensed under the [MIT License](../LICENSE).
- **Dependencies**: [Miuix](https://github.com/compose-miuix-ui/miuix), Kotlin, and AndroidX / Jetpack Compose, all under Apache License 2.0.
- **Application Icon**: `squirrel_8311343`, designed by Magnific, excluded from the MIT License. See [ASSETS_LICENSE.md](../ASSETS_LICENSE.md) for details.
