# Nomedia (`app.local.nomedia`) — AI Agent Guide

## Overview
Offline-only Android `.nomedia` folder manager built with Kotlin + Jetpack Compose + local Miuix (`../miuix`).

- **Package / Application ID**: `app.local.nomedia`
- **SDK**: `minSdk = 34`, `targetSdk = 37`, `compileSdk = 37.2`
- **Permissions**: `MANAGE_EXTERNAL_STORAGE` only (strictly zero `INTERNET` permission, zero ads/analytics)
- **UI**: Miuix (`includeBuild("../miuix")` in `settings.gradle.kts`, `ColorSchemeMode.MonetSystem`, Edge-to-Edge)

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
./gradlew :app:assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```

## Conventions
- Keep the app strictly offline — never add `INTERNET` or network dependencies.
- Keep `minSdk = 34` / `targetSdk = 37` and Java 25 Gradle toolchain (`compileOptions` Java 21) aligned with `../miuix`.
- Skip `Android/data` and `Android/obb` during recursive storage scans.
- Always trigger `MediaScannerConnection.scanFile` after creating/deleting `.nomedia`.
