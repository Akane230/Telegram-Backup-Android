# Telegram Backup Android

Back up files from selected Android folders to Telegram using your own bot. Set file-type rules for each folder, preview what will be sent, and run backups manually or on an approved schedule. The app sends files as Telegram documents and records each result in local backup history.

## Build and run

Open the repository root in Android Studio. Use JDK 17 for Gradle and install Android SDK 36. The app supports Android 11 and later.

Run the JVM tests and build the debug app and instrumentation APKs from PowerShell.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
```

The app APK is at `app/build/outputs/apk/debug/app-debug.apk`. To install the debug build on a connected device, run `.\gradlew.bat :app:installDebug`. To run the instrumentation tests, use `.\gradlew.bat :app:connectedDebugAndroidTest`.

See [Architecture](docs/architecture.md) for the source layout, backup flow, and on-device storage.
