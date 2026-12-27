# Private Kotlin extensions

Kavshiri loads signed extension APKs from its own storage. The APK contains the Kotlin implementation of a network adapter. The catalog is only an index of packages. A JSON file cannot be installed as an extension.

[Extension project](https://github.com/USLTD/kavshiri-extensions) · [API sources](https://github.com/USLTD/kavshiri-extensions/tree/main/api/src/main/java/ge/usltd/kavshiri/adaptor) · [Static catalog](https://raw.githubusercontent.com/USLTD/kavshiri-extensions/gh-pages/index.json)

## Install

1. Open **Extensions → Browse** to see available APKs, or choose **Import APK** for a file you already have.
2. Check the exact Wi-Fi name, host, package, version and signer before choosing **Trust & install**. Private extensions run in the Kavshiri process with access to its permissions and data. The private installer does not register a separate app with Android.
3. Enable the extension, choose a mode and return to the dashboard. Tap **Start** to monitor for a matching open network. Removing or disabling the last active extension stops monitoring.
4. Browse again to check for a newer version. Updates must have a greater version code and the same signer. A new publisher requires an explicit removal and a new trust decision. Development builds made without a persistent signing key can change signer between builds.

## Write an extension

Build the extension as an Android application module in the extensions repository. Use the API module as a compile-only dependency. The host supplies the API at runtime. The APK needs a public zero-argument implementation of `PortalAdaptor` and the following application metadata.

| Manifest key | Required value |
|---|---|
| `kavshiri.api` | Integer 1 |
| `kavshiri.entry` | Fully qualified Kotlin implementation class in the APK package |
| `kavshiri.ssid` | Exact open Wi-Fi network name, up to 32 UTF-8 bytes |
| `kavshiri.host` | Portal DNS name in lowercase |

Use the package prefix `ge.usltd.kavshiri.extension.` plus a lowercase identifier. Return the package name from `id()` and the exact SSID from `displayName()`. The declared API, name and host must match the implementation. The host checks the Wi-Fi identity before consulting the extension.

The extension supplies one to eight `LoginMode` objects with unique stable names, display labels and icons. The host recognizes `shield`, `bolt`, `eye` and `timer` and uses a puzzle icon for other names. The first mode is the default. A visible-only mode requires the foreground. An accelerated mode can fall back to the default. The selected mode is passed to the session factory.

Keep per-attempt state inside `PortalSession`. Validate the origin and network identity, restrict subsequent navigation and let the host verify connectivity. Test these checks in the extension repository.

## Distribution

The catalog and APKs are published on the [gh-pages branch](https://github.com/USLTD/kavshiri-extensions/tree/gh-pages). The host downloads on request and checks size, SHA-256, package, version, host and signer against the catalog. Local APKs have no catalog provenance. Files are limited to 8 MiB each and the app stores at most 32 approvals.

After approval, the host checks the read-only private file again before loading the entry through Android’s class loader. The app remembers the approved file digest and verifies it on reload. Removal deletes that APK and clears its enabled state and mode. Keep your own copy of any APK you want to reinstall.
