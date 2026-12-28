# Private Kotlin extensions

Kavshiri loads signed extension APKs from its own storage. The APK contains the Kotlin implementation of a network adapter. The catalog is only an index of packages. A JSON file cannot be installed as an extension.

[Extension project](https://github.com/USLTD/kavshiri-extensions) · [API sources](https://github.com/USLTD/kavshiri-extensions/tree/main/api/src/main/java/ge/usltd/kavshiri/adaptor) · [Static catalog](https://raw.githubusercontent.com/USLTD/kavshiri-extensions/gh-pages/index.json)

## Install

1. Open **Extensions → Browse** to see available APKs, or choose **Import APK** for a file you already have.
2. Check the exact Wi-Fi name, host, package, version and signer before choosing **Trust & install**. Private extensions run in the Kavshiri process with access to its permissions and data. The private installer does not register a separate app with Android.
3. Enable the extension, choose a mode if available and return to the dashboard. Tap **Start** to monitor for a matching open network. Removing or disabling the last active extension stops monitoring.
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

## Define sign-in modes

Return a nonempty ordered list of `LoginMode` values. The host snapshots the list once when loading the approved APK. There is no fixed count limit. The first item is the default. If a saved ID disappears after an update, the host uses the first item. Keep IDs stable across updates and translations.

| Field | Contract |
| --- | --- |
| `name` | Unique ID matching `[a-z][a-z0-9_-]{0,63}`. Selection follows the ID, even if the order changes. |
| `label` | Nonblank display text of up to 160 UTF-16 code units without control characters. Long labels wrap inside the list. |
| `icon` | `shield`, `bolt`, `eye`, `timer`, `wifi`, `lock`, `star`, `moon` or `cloud`. Other keys show the extension icon. |
| `visibleOnly` | Requires foreground sign-in, including when this mode is a fallback. |
| `fast` | Signals accelerated execution. A failed accelerated alternative can retry the first mode without changing the saved preference. |

The host passes the selected `LoginMode` to `openSession`. The two Boolean properties describe capabilities. An extension can define many modes with identical capabilities and distinguish them by ID.

One mode hides the picker. Two through six use a dropdown. Seven or more include a pinned search field. Every search term must match either the label or the ID, ignoring case. The host filters off the UI thread and renders only the visible portion of the list.

Keep per-attempt state inside `PortalSession`. Validate the origin and network identity, restrict subsequent navigation and let the host verify connectivity. Test these checks in the extension repository.

## Distribution

The catalog and APKs are published on the [gh-pages branch](https://github.com/USLTD/kavshiri-extensions/tree/gh-pages). The host downloads on request and checks size, SHA-256, package, version, host and signer against the catalog. Local APKs have no catalog provenance. Files are limited to 8 MiB each and the app stores at most 32 approvals.

After approval, the host checks the read-only private file again before loading the entry through Android’s class loader. The app remembers the approved file digest and verifies it on reload. Removal deletes that APK and clears its enabled state and mode. Keep your own copy of any APK you want to reinstall.
