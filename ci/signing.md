# Release signing

Configure the GitHub Actions repository secrets ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS and ANDROID_KEY_PASSWORD. Use the original signing key for existing installations. Keep backups outside the repository.

The main Gradle release build produces an unsigned APK. CI signs it with apksigner and verifies the resulting APK before publishing. Local debug builds use Android's default debug keystore.
