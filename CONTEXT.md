# Telegram Backup Android — project context

The app supports folder selection, file-type rules, local preview, Telegram destination setup, manual uploads, opt-in Downloads access, and scheduled backups. See the [README](README.md) for build and install commands, [architecture guide](docs/architecture.md) for the source layout, and [AGENTS.md](AGENTS.md) for repository instructions.

## Product scope

This is a native Android app that backs up files from explicitly selected phone folders to Telegram through a user-owned bot. The main questions the UI answers are **what will be sent, where will it go, and what happened on the last run**. It uses the original file bytes, leaves the source files in place, and needs no PC service or backend. The Android app and the Windows backup project are separate.

The app backs up files **to** Telegram. Exporting Telegram chats, reading Telegram’s private app data, and restoring files from within the app are outside the current feature set. The intended Downloads setup is **Images → Photos** and **Audio → Skip** because the laptop already backs up music. These are user-configured rules, not app defaults.

## Stack and entry points

- Single Gradle module `:app`. Application ID and namespace are `com.example.telegrambackupandroid`.
- Kotlin 2.0.21, Jetpack Compose and Material 3, Compose BOM 2024.09.00, and WorkManager 2.10.5. Dependencies are in [gradle/libs.versions.toml](gradle/libs.versions.toml).
- Minimum Android SDK 30. Compile and target SDK 36. The Gradle wrapper is pinned to 8.13 with Android Gradle Plugin 8.13.2. Use a JDK 17 Gradle runtime. App bytecode targets Java 11.
- The base package contains `MainActivity.kt`, which hosts Compose navigation, and `AutomaticBackupWorker.kt`, the WorkManager entry point. WorkManager stores the worker's fully qualified class name in queued work.
- Under the base package, `ui/` holds screens, components, and the theme. `source/` handles folder and Downloads access. `backup/` holds the shared backup pipeline, with history in `backup/history/` and scheduling in `backup/schedule/`. `telegram/` holds destinations, encrypted credentials, and the Bot API client. Tests follow the corresponding packages in `app/src/test/` and `app/src/androidTest/`. UI strings live in [strings.xml](app/src/main/res/values/strings.xml).

## User flows and behavior

| Area | Current behavior |
| --- | --- |
| **Home and navigation** | Home shows backup totals and recent runs from local records. The main tabs are Home, Folders, Telegram, and Settings. **Add folder** opens the Android picker from first-use Home or Folders. A recent run opens History for its exact folder and run. |
| **Folders** | Search saved names and open a folder for its rules, preview, history, automatic backup, and removal. Folder details replaces the tab bar and shows access, routing, the latest run, and shortcuts. Automatic backup opens a review sheet over Preview. **Add folder** uses Android’s document-tree picker and persists a read grant. The app saves the selected folder list separately from Android’s grants, keeps unavailable entries visible, and releases the read grant when a regular folder is removed. Removal never deletes source files. |
| **File type rules** | Select a numbered rule to edit it inline or use **Add rule**. Each folder can have Images, Audio, Video, or extension rules. Users can select **Skip** or **Send** to a saved destination. Any matching Skip wins. If several Send rules match, the first listed wins. Unmatched files stay on the device. Extensions are case-insensitive and can include compound suffixes. |
| **Destinations** | Use **+** or select a row to open the editor below the saved list. A destination has a user-facing name, a bot token, and a nonzero numeric Telegram chat ID. Several rules can share one destination. Rules bind by stable ID, so a rename preserves the links. Old rules that stored only a name stay blocked until explicitly linked. A missing destination never redirects a file to another matching Send rule. |
| **Preview** | **Preview backup → Scan folder** reads file metadata and explains send, skip, exclusion, and blocked results. Subfolders are off by default. Exclusions are exact, case-sensitive paths relative to the selected folder, one per line. A listed folder exclusion skips its subtree. Unreadable subfolders are shown so users can tell the scan was incomplete. Results are grouped by proposed sends, skips, and items needing attention. Preview scanning itself sends nothing. |
| **Manual backup** | After scanning, the fixed **Back up now** button opens a separate confirmation with the folder, eligible count, destination names, chat IDs, and total size when known. After confirmation, the app sends eligible files as Telegram documents and shows per-file results in **Backup history**. History shows run totals and individual file statuses. **Earlier** opens other runs for the same folder. Manual runs are tied to the app process and do not automatically resume after it is terminated. |
| **Downloads** | **Add Downloads** is a separate opt-in for the top-level public Downloads folder. Android’s **All files access** is requested only through that setup. The regular picker continues to work if access is declined. **New files only** snapshots the files that are already present, including files in subfolders, and skips them in later runs. **Include existing files** applies the rules to existing and new files. Uploads still require manual confirmation or an explicitly approved schedule. |
| **Automatic backup** | Open **Automatic backup** from folder details or the Preview menu. Scan, review the scope, rules, chats, network, and charging requirements, then explicitly approve the schedule. Enable, update, and resume all require a valid review. An empty preview can qualify when Send rules are linked to saved destinations. Each folder has its own schedule and scan settings. Unmetered networks are the default, any connected network is optional, and charging can be required. **Pause** disables scheduled work, and **Back up now** remains available for manual runs. |
| **Appearance** | **Settings → Appearance** saves the local System, Light, or Dark preference and applies it throughout the app. System follows Android's light and dark setting by default. The four tabs share a raised navigation bar, with inset selected controls, raised panels, and grouped lists. Folder details, rules, Preview, and History have their own back headers. |

## Dashboard data

Home uses `BackupDashboard` for totals, saved-folder summaries, and recent runs. Counts refresh when Home or Folders opens, on app resume, after saved folder or destination changes, and when a manual or scheduled run exits. The saved-folder count includes enrolled Downloads and unavailable folders. Confirmed sends and definite failures are device-wide counts from recorded manual and automatic history, including history retained after folder removal. Saved destination configurations are counted locally without a connectivity check.

Folder summaries include access, configured destinations, saved schedule status, and the latest recorded run. Setup states distinguish folders with no Send rules from folders with unresolved destination links. Rules resolve by saved destination ID before any scan. Recent runs cover the current saved folders. History can look up a specific run by folder URI and run ID. Scheduled runs omit some routine skips, so historical skip counts cover recorded entries only.

## How backups run

1. `BackupFolders.kt` manages saved selections and rules. `BackupFolderReader` gives the UI and worker the same view of folder configuration. `BackupPreviewScanner.kt` reads Storage Access Framework metadata for regular folders and delegates Downloads to `DownloadsSource.kt`.
2. `BackupPreview.kt` walks the selected scope and applies exclusions, the Downloads baseline when relevant, and `FileTypeRule.kt`. The result carries the matched rule and, where eligible, document metadata. `ManualBackupPlan.kt` resolves that rule to a configured destination for both manual and scheduled runs.
3. `ManualBackup.kt` contains the shared `BackupRunner`. It processes one upload run at a time in the app process. For an eligible file it stages a bounded temporary copy in the app’s private cache, computes SHA-256 over those bytes, and uses that same copy for the upload. The copy is deleted after processing. Leftovers are cleared when the next run starts.
4. `BackupHistory.kt` stores runs and file outcomes in the local SQLite database `manual-backup.db`. A transaction claims the upload before the network call. The duplicate key combines source document identity, content hash, and Telegram chat. Private chats are also scoped to the bot. Confirmed or ambiguous prior attempts are held back on repeat runs. Definite failures can be retried. The version 2 migration labels scheduled runs and retains earlier manual history.
5. `TelegramDocumentClient.kt` sends multipart `sendDocument` requests over HTTPS to the hosted Telegram Bot API. **Sent** requires Telegram’s successful response with a positive message ID and the expected chat ID. The app caps documents at 50,000,000 bytes and checks streamed bytes as well as known file size. It surfaces rate limits, rejections, network failures, and unconfirmed uploads without showing raw server payloads.

## Scheduled work

`backup/schedule/AutomaticBackup.kt` stores per-folder approvals and configures unique periodic WorkManager requests. The scheduler rechecks the reviewed folder, ordered rules, linked destinations, chat and bot identities, Downloads revision, and scan settings before saving. A rejected review requires a new scan and explicit approval. `AutomaticBackupWorker.kt` checks the stored approval against the current configuration before scanning and running the shared uploader. Pre-existing schedules keep their settings and registered work on upgrade. When a worker encounters a legacy approval, it requires review before scanning or uploading. Removing a folder disables its schedule.

- The current implementation makes the first scheduled check eligible 15 minutes after setup. That initial delay is an app choice. WorkManager’s 15-minute minimum applies to the repeating interval. Android decides the actual run time based on system state and the selected constraints.
- Each scheduled batch attempts up to 20 uploads. A definite network failure can trigger up to two retries in that cycle with exponential backoff. Rate limiting ends the current batch. Ambiguous sends are held back to avoid posting duplicates.
- Scheduled work can run while the screen is off or the app is out of the foreground. WorkManager can reschedule after reboot. An Android **Force stop** cancels jobs until the app is reopened. The schedule provides periodic catch-up, not immediate file-change detection.

## Storage, permissions, and safety

| Data | Storage and handling |
| --- | --- |
| Folder selections and file rules | App preferences under `backup_folders`. Regular folders are read through persisted document-tree grants. |
| Downloads enrollment and baseline | App preferences under `downloads_settings`, excluded from Android cloud backup and device transfer. Direct reads are scoped to the primary public Downloads directory. The baseline records relative paths and uses stable file identities when storage provides them. |
| Telegram credentials | `TelegramDestinationStore.kt` encrypts tokens and chat IDs using AES-GCM with an Android Keystore key. The encrypted file is in `noBackupFilesDir`. Token input is masked, excluded from saved UI state, and never filled with the saved value on edit. |
| Upload history | SQLite in `noBackupFilesDir`. History and duplicate detection are device-local. A lost upload response can leave an **Unconfirmed** result. Check the chat before trying to recover that upload, because the app cannot determine whether Telegram accepted it. |
| Schedules | App-local approval and scan settings in `automatic_backup` preferences, excluded from Android backup and transfer. WorkManager persists scheduling state. |
| Appearance | Device-local `appearance` preferences, excluded from Android backup and transfer. Missing or unrecognized values use System. |

`INTERNET` supports Telegram uploads. `MANAGE_EXTERNAL_STORAGE` is the special Android permission used for the opt-in Downloads feature in this personal APK. The app does not use that broader capability to scan arbitrary folders. Keep tokens, signing material, machine-specific SDK paths, and generated artifacts out of Git.

## Build and run on Windows

Open the repository root in Android Studio. Select the **app** run configuration and use **Run** with a connected device. Android Studio uses its own configured Gradle JDK, so set **Gradle JDK** to JDK 17 if sync selects Java 25. Android Studio and PowerShell can also use different ADB binaries. If Android Studio reports an outdated ADB, update **Android SDK Platform-Tools** for the SDK Android Studio uses.

Use the wrapper from PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. To build and install from PowerShell once `adb devices` lists the phone as `device`:

```powershell
.\gradlew.bat :app:installDebug
adb shell am start -n com.example.telegrambackupandroid/.MainActivity
```

For Android 12 wireless debugging, enable **Developer options → Wireless debugging** on the phone while the phone and PC are on the same Wi-Fi. Use `adb pair` with the address and port in **Pair device with pairing code**. If needed, use `adb connect` with the address and port on the main **Wireless debugging** screen. The pairing and connection ports can differ.

## Verification and open items

- The Stitch screen layouts passed 30 JVM tests and built both debug APKs with JDK 17. All 20 instrumentation tests passed on a 390 dp emulator. Synthetic fixtures covered both Home themes, first use, folder search and details, inline editors, preview and cancellation, history, appearance, and both bottom sheets. The optional instrumentation argument `-e captureFixtures true` writes fixture screenshots to the emulator app cache. Physical phone and live upload checks remain separate.

- Home and navigation passed all 30 JVM tests on JDK 17, including exact-run selection and the default newest-run path from Preview. The debug app and instrumentation APKs built successfully after the Stitch visual refinements. Instrumentation, emulator and manual phone checks, and an in-place upgrade were outside this branch's verification.
- The Neon Circuit theme passed all 28 JVM tests and built both debug APKs on JDK 17. All 9 instrumentation tests passed on an offline API 36 emulator, including the solid overlay regression test. Emulator checks at 360 dp covered both System palettes, Light and Dark overrides, a long saved folder name, 150% text with animations disabled, and dismissing the destination editor with the keyboard open.
- An in-place emulator upgrade from the previous debug build preserved the saved folder and appearance preference byte-for-byte. Physical phone checks, scheduled work registration, and actual scheduled uploads were outside this verification.
- Appearance preferences passed all 28 JVM tests and built both debug APKs on JDK 17. All 8 instrumentation tests passed on an offline Android emulator. Separate emulator checks verified System following both Android modes, Light and Dark overrides, and Dark surviving activity recreation and process restart.
- The appearance build launched after an in-place emulator upgrade. Saved folder rules, Downloads settings, encrypted destinations, schedule settings, and history matched byte-for-byte, and Android listed one scheduled job before the upgrade and one after relaunch. Physical phone checks and scheduled upload execution were outside this verification.
- Automatic backup approval passed all 26 JVM tests and built both debug APKs on JDK 17. All 7 instrumentation tests passed on an offline Android emulator. A separate emulator fixture verified stale review rejection, empty preview approval, update, pause, and resume.
- An in-place emulator upgrade with synthetic saved settings launched successfully. Folder rules, Downloads settings, encrypted destinations, the saved schedule, and the history database matched byte-for-byte. Android had one scheduled job before the upgrade and one after relaunch. Scheduled upload execution and physical phone checks were outside this verification.
- The dashboard backend passed all 23 JVM tests and built both debug APKs on JDK 17. All 7 instrumentation tests passed on an offline Android emulator. The dashboard fixtures cover saved folders, Downloads, destination links, run summaries, and exact history lookup.
- The folder refactor passed all 22 JVM tests and built both debug APKs. All 3 Android instrumentation tests passed on the connected phone.
- The refactored APK installed over the existing app and launched. Folder selections and rules, schedule approvals, encrypted destinations, and the history database were preserved byte-for-byte. One WorkManager job was registered before the upgrade and one after relaunch, with a different Android job ID. An actual scheduled upload remains unverified for this build.
- The project owner reported successful Android 12 phone testing across the feature branches, including automatic backup. The conversation does not establish which individual scheduler scenarios were covered.
- The remaining device checks to document are screen-off execution, reboot, network loss and recovery, Pause, and battery impact. For UI changes, check empty and populated states, long folder names, larger text, usable touch targets, contrast, and light and dark modes.
- Current boundaries include the hosted upload size cap, device-local history and deduplication, no in-app restore, and no automatic resend for an ambiguous Telegram result.

## Working conventions

- Keep each change on a focused branch from the latest `main`. The implemented sequence was folder management, file-type rules, backup preview, Telegram destinations, manual backup, Downloads access, background backup, and source package reorganization.
- The project owner normally runs Git commands, creates branches, commits, pushes, and manages PRs. For a requested commit draft, use the supplied Git status and give PowerShell commands with exact paths and a Conventional Commit subject. Leave incidental IDE files and local prompts out of feature staging. Stage changes to `AGENTS.md` separately when requested.
- Use the owner’s **Codex Settings → Git → PR instructions** for PR drafts. The current format uses **What?**, **Why?**, **How?**, **Testing?**, and **Anything Else?**. Include **Screenshots (optional)** only when relevant screenshots are available. State confirmed tests precisely, and distinguish building an APK from testing it on a phone.
- For UI work, follow [AGENTS.md](AGENTS.md). Keep **Add folder** clear, use the shared Compose Material 3 theme, retain visible text for status, and keep visuals distinct from Telegram. A visual refresh should stay separate from backup behavior and permission changes.

## References

- [Android folder picker and directory restrictions](https://developer.android.com/training/data-storage/shared/documents-files)
- [Android All files access](https://developer.android.com/training/data-storage/manage-all-files)
- [Android Keystore](https://developer.android.com/privacy-and-security/keystore)
- [Android Studio Gradle JDK settings](https://developer.android.com/build/jdks#gradle-config)
- [ADB wireless debugging](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi)
- [WorkManager scheduling and constraints](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work)
- [Telegram Bot API document uploads](https://core.telegram.org/bots/api#senddocument)
