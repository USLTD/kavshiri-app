# WI-FI AutoConnector

A native Android application written in **Kotlin** and **Jetpack Compose** (Gradle Kotlin DSL) that automatically signs in to supported captive Wi-Fi portals. Ported from the Java/shell-script `USLTD/wifi-autoconnect` repository while keeping the `ge.usltd.autoconnect` package ID, Adaptor API v1 contract, and core business logic.

## Features

- **Status tab**: Auto-connect toggle, Normal vs. opt-in Fast sign-in mode (with automatic Normal fallback), background sign-in toggle, start-on-boot toggle, live status badge, and manual Retry button.
- **Diagnostics tab**: Real-time Android system, permission, network, Wi-Fi identity/validation, Private DNS, proxy, battery optimization, Doze, Data Saver, WebView, and Xiaomi/MIUI checks with All/Relevant filtering and direct settings shortcuts.
- **Logs tab**: Colorized monospace log viewer with rotating 8 MB private file storage, Copy (sensitive clipboard flag), Export (`ACTION_CREATE_DOCUMENT`), Snapshot, Clear confirmation dialog, Follow switch, and Older/Newer/Latest pagination.
- **Updates tab**: GitHub Releases checker (`USLTD/wifi-autoconnect`) with prerelease channel toggle, release notes, trusted HTTPS host checks, SHA-256 verification, package/version/signing certificate validation, and read-only `ContentProvider` APK installer handoff.
- **Background & foreground sign-in**: `MonitorService` (`foregroundServiceType="location"`) monitors open Wi-Fi networks and coordinates `BackgroundLogin` (own-content-only `VirtualDisplay` + `Presentation`) or the foreground Compose `LoginActivity` WebView host, both powered by `LoginEngine` with process network binding and independent HTTPS 204 verification.
- **Bundled Adaptor API v1**: `AdaptorRegistry` registers `TbilisiLovesYouAdaptor` supporting Cambium cnPilot and XV2-23T GET/POST portals while recognizing and rejecting Cisco-style WebAuth for manual sign-in.

## Project Structure

- `app/src/main/java/ge/usltd/autoconnect/` — Core Android services, engine, updater, diagnostics, state, and Compose UI (`ui/`).
- `app/src/main/java/ge/usltd/autoconnect/adaptor/` — Adaptor API v1 interfaces, registry, and `TbilisiLovesYouAdaptor`.
- `app/src/test/java/ge/usltd/autoconnect/` — JUnit regression tests (`AdaptorTest`, `UpdatePolicyTest`).
- `docs/adaptors.md` — Adaptor API v1 reference documentation.

## Building & Testing

```bash
./gradlew assembleDebug
./gradlew :app:testDebugUnitTest
```

## Notes & Scope

- Companion standalone Java/shell utilities (`portal-test` and `portal-capture`) and the legacy non-Gradle build/CI scripts (`ci/`, `.github/`, `wifi-autoconnector/build.sh`) were omitted in this rewrite.
- Upgrading from an APK built with a different signing key requires using the matching signing keystore.
