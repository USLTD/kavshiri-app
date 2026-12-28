# Kavshiri · კავშირი

An Android 12+ Wi-Fi monitor with private Kotlin extensions, a searchable activity feed and a local portal recorder. Android joins the network. Kavshiri can handle sign-in for an open network you explicitly enable.

[Download Kavshiri](https://github.com/USLTD/kavshiri-app/releases) · [Extensions](https://github.com/USLTD/kavshiri-extensions) · [Builds](https://github.com/USLTD/kavshiri-app/actions) · [Extension API](docs/adaptors.md) · [Design brief](docs/Google-Stitch.md)

<p>
  <img src="docs/setup.png" width="28%" alt="First launch with no extensions and a portal capture shortcut">
  <img src="docs/dashboard.png" width="30%" alt="Wi-Fi summary, modes and activity for a sample connection">
  <img src="docs/extensions.png" width="30%" alt="Installed private APK with extension-provided modes">
</p>

Native screens with sample data · [320 dp](docs/narrow.png) · [One mode](docs/single-mode.png) · [Search](docs/mode-search.png) · [Long result](docs/mode-filtered.png)

## Get connected

1. Install the **kavshiri** APK from Releases. This is a fresh installation using `ge.usltd.kavshiri`. If an older Wi-Fi utility is monitoring the same network, turn it off first.
2. Open **Browse**. Choose an extension, download it and review the network, portal host, package and signing certificate. You can also use **Import APK** with a local file.
3. Choose **Trust & install**. Open **Extensions** and enable the switch. Choose a sign-in mode if the extension offers several. New installations and updates start disabled.
4. Return to the dashboard and tap **Start**. Grant precise location and turn on Location so Android can identify the Wi-Fi network. Allow notifications for the Stop action.
5. Join the matching open network. The network badge shows Android’s validation state. Sign-in progress and retries appear when needed. Tap **Auto on** to pause.

Kavshiri ships with **zero extensions**. No network profile is preselected. You can inspect Wi-Fi, run device checks and record a portal straight away. A private installation saves the APK inside Kavshiri. It runs with Kavshiri’s permissions, so approve only code you trust.

## Sign-in modes

Each extension supplies its own modes. The dashboard and **Extensions** share the same selection. The number beside the list icon tells you how many modes are available.

| Modes | What you see |
| --- | --- |
| 1 | Kavshiri uses it automatically and hides the selector. |
| 2–6 | Tap the current mode for a list. The active row has a blue check. |
| 7 or more | The same list adds **Search modes** at the top. Filter by name or ID, then tap a result. |

The choice is saved per extension. Back or an outside tap closes the list without changing it. The search field at the bottom of the dashboard filters activity independently.

## Dashboard

- Tap the network to open Android Wi-Fi settings. Available measurements include band, signal, link speed and local IPv4 address.
- Search recent events by time or message. Filter All, Wi-Fi, Sign-in or Issues. Tap a row for details and the full log.
- **Checks** highlights network, permission and battery conditions. **Logs** supports live follow, history, snapshots, copy and export.
- **Settings** includes density, AMOLED black, background sign-in, boot behavior and pre-releases. Boot monitoring may require background location and manufacturer autostart permission.
- **Updates** is immediately before Settings. The updater checks the app package, version, size, SHA-256 and signing certificate before Android confirms installation. Extension downloads are managed separately.

## Portal capture

Open **Logs → Portal capture**. On a fresh dashboard the same action appears below Device checks. Pause monitoring when prompted, join an open Wi-Fi network awaiting sign-in, then tap **Capture**. Interact with the portal in the app. Choose **Finish**, then **Save JSONL** or **Copy log**. Tap **Start** on the dashboard when you want monitoring again.

The recorder keeps one private file up to 16 MiB. It records network state, page origins, request methods, timing and errors. It leaves out URL paths, query values, form contents, cookies, response bodies and raw HTML. The file can still identify a network. Review it before sharing. Leaving capture stops recording and releases the Wi-Fi binding.

## Build and test

Use JDK 21 and Android SDK 36. From the repository root run

```sh
java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:testDebugUnitTest :app:assembleDebug
```

The native UI tests use sample data at 320, 360 and 412 dp. The device workflow downloads a checksum-pinned APK into the test package only. The release job publishes one signed APK, `latest.json` and `SHA256SUMS.txt`. Branch builds are development pre-releases. Stable builds use a `vMAJOR.MINOR.PATCH` tag.

[Release signing](ci/signing.md) · [Extension source and publishing](https://github.com/USLTD/kavshiri-extensions)
