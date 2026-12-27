# Nomedia (`app.local.nomedia`) — AI Agent Guide

## Overview
Offline-only Android `.nomedia` folder manager built with Kotlin + Jetpack Compose + Maven Central Miuix (`top.yukonga.miuix.kmp:*`, `0.9.5-rc06`).

- **Package / Application ID**: `app.local.nomedia`
- `minSdk = 34`, `targetSdk = 37`, `compileSdk = 37.2`
- **Permissions**: `MANAGE_EXTERNAL_STORAGE` only (strictly zero `INTERNET` permission, zero ads/analytics)
- **UI**: Miuix (`top.yukonga.miuix.kmp:*:0.9.5-rc06` from Maven Central, `ColorSchemeMode.MonetSystem`, Edge-to-Edge)

## Directory Layout
```text
app/src/main/kotlin/app/local/nomedia/
├── MainActivity.kt               # Edge-to-edge host + MiuixTheme(MonetSystem)
├── data/NomediaScanner.kt        # Storage scanner, lazy child listing, .nomedia toggle, MediaScannerConnection
├── viewmodel/NomediaViewModel.kt # Tree expand/collapse state, tab filtering, search
└── ui/NomediaApp.kt              # Collapsible directory tree view + media/hidden flat tabs
```

## Build & Verification
```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```

Release builds enable R8 code and resource shrinking with `-dontobfuscate`, reading optional signing config from gitignored `store.properties` (v2/v3 signing). CI workflows live under `.github/workflows/` (`verify.yml` and `release.yml`, JDK 25).

## Licensing & Icons
- Source code: MIT (`LICENSE`)
- App icon (`squirrel_8311343`): excluded from MIT; Magnific Free License (`ASSETS_LICENSE.md`). Keep `Designed by Magnific` attribution clickable inside the Info dialog (no raw URL text displayed).

## Conventions
- Keep the app strictly offline — never add `INTERNET` or network dependencies.
- Keep `minSdk = 34` / `targetSdk = 37` and Java 25 Gradle toolchain (`compileOptions` Java 21).
- Never commit `release.jks`, `store.properties`, `keystore.properties`, or APKs.
- Skip `Android/data` and `Android/obb` during recursive storage scans.
- Always trigger `MediaScannerConnection.scanFile` after creating/deleting `.nomedia`.
