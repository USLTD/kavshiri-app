# Wi-Fi AutoConnector

Android 12+ utility for signing in to supported open Wi-Fi networks after Android connects. The bundled adapter recognizes **Tbilisi Loves You** on the supported Cambium portal. Other portals, including Cisco WebAuth, may require manual sign-in.

[Download builds](https://github.com/USLTD/wifi-autoconnect/releases) · [Build status](https://github.com/USLTD/wifi-autoconnect/actions/workflows/release.yml) · [Private extensions](docs/adaptors.md) · [Google Stitch design brief](docs/Google-Stitch.md)

## Get connected

1. Install the **wifi-autoconnector** APK. The two portal utilities are optional.
2. Open **Adapters**, enable the matching adapter and select one of its modes. Normal uses the provider’s timing. Visible only keeps sign-in in the foreground. The bundled adapter also offers Fast with Normal fallback.
3. In **Status**, enable Auto-connect. Allow precise location and turn on Location so Android can expose the Wi-Fi name. Allow notifications to see the monitor and its Stop action.
4. Join the supported open network. Check **Status** for validation or Retry. A portal response alone does not confirm internet access.

The gear opens **Settings**. Background sign-in and start on boot are independent. Boot monitoring may require **Allow all the time** in Android location permissions and autostart access on some devices.

## Updates

Tap the download icon beside Settings to check GitHub Releases. Include pre-releases is on by default. Review the release notes and download the APK. The app checks the file size, SHA-256, package, version code and signing certificate before opening the Android installer. If prompted, allow installation from this app and tap Install again.

Keep the signing key consistent across upgrades. Debug APKs use a local debug key and cannot replace a CI-signed installation.

## Troubleshooting

- **Checks** shows relevant network, permission, battery and device conditions. Select All to inspect every check.
- **Logs** supports live follow, history, snapshots, copying and export. Review exported logs for network identifiers before sharing.
- [Portal Test](portal-test/README.md) and [Portal Capture](portal-capture/README.md) are separate diagnostic apps. Keep captures private because they may contain session data.

## Build and test

The main app uses Kotlin, Jetpack Compose and Gradle. Use JDK 21 and the Android SDK with platform 36. From the repository root run

```sh
java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is in `app/build/outputs/apk/debug/`. GitHub Actions runs unit and version tests, builds and verifies all three signed APKs and publishes release notes, `latest.json` and `SHA256SUMS.txt`. Branch pushes produce development pre-releases. Stable releases use a `vMAJOR.MINOR.PATCH` tag. See [signing](ci/signing.md).
