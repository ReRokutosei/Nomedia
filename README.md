# Nomedia

Offline-only Android `.nomedia` folder manager built with Kotlin, Jetpack Compose, and [Miuix](https://github.com/compose-miuix-ui/miuix).

## Features

- Strictly offline: zero `INTERNET` permission, zero ads, zero analytics
- Collapsible directory tree view showing media folders and `.nomedia` status
- Flat tabs for quick filtering across media folders and hidden folders
- Search by folder name
- Automatically triggers `MediaScannerConnection.scanFile` when toggling `.nomedia`
- Skips `Android/data` and `Android/obb` during storage scans
- System dynamic color (`ColorSchemeMode.MonetSystem`) with Edge-to-Edge layout

## Screenshots

_Coming soon._

## Requirements

- Android 14+ (`minSdk = 34`, `targetSdk = 37`)
- **All files access** (`MANAGE_EXTERNAL_STORAGE`)

## Build

Requires Android SDK 37.2 and JDK 25. Dependencies resolve from Maven Central (`top.yukonga.miuix.kmp:*:0.9.5-rc06`).

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

Release builds enable R8 code and resource shrinking with `-dontobfuscate`. Signing is configured via a gitignored `store.properties` file (or via GitHub Actions Secrets on tag pushes).

## License

- Source code: [MIT License](LICENSE)
- App icon (`squirrel_8311343`, Designed by Magnific): **excluded** from the MIT License; see [ASSETS_LICENSE.md](ASSETS_LICENSE.md) for attribution and restrictions.
