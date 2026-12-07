# Architecture

The project has one Gradle module, `:app`. The application ID and base Kotlin package are `com.example.telegrambackupandroid`.

## Source layout

The paths below are relative to `app/src/main/java/com/example/telegrambackupandroid/`.

| Path | Responsibility |
| --- | --- |
| `MainActivity.kt` | Android entry point, route state, and wiring between screens and their stores |
| `AutomaticBackupWorker.kt` | WorkManager entry point for scheduled runs |
| `ui/BackupNavigation.kt` | Home, Folders, Telegram, and Settings tab chrome and insets |
| `ui/screens/` | Home dashboard, folder list, Telegram destinations, appearance settings, file-type rules, preview, history, and Downloads settings |
| `ui/components/` and `ui/theme/` | Shared Neon Circuit surfaces and controls, automatic backup controls, the Compose theme, and local appearance preferences |
| `source/` | Folder selections and read grants, document-tree scanning, and Downloads access |
| `backup/` | Rule matching, preview results, upload planning, and the shared runner |
| `backup/dashboard/` | Read-only dashboard totals, saved-folder summaries, and run details |
| `backup/history/` | SQLite run history, summary queries, and upload deduplication |
| `backup/schedule/` | Per-folder settings, approved rules and destinations, and WorkManager scheduling |
| `telegram/` | Destinations, encrypted credential storage, and the Bot API client |

JVM tests live under `app/src/test/` and Android instrumentation tests under `app/src/androidTest/`. Test packages follow the code they cover. The manifest and Android resources live under `app/src/main/`.

## Backup flow

1. `BackupFolderReader` reads saved selections and rules. `BackupPreviewScanner` reads document metadata through Android's Storage Access Framework and delegates public Downloads reads to `DownloadsSource`.
2. The preview applies the selected scope, path exclusions, the Downloads baseline when applicable, and file-type rules. A matching Skip rule takes precedence. The first matching Send rule supplies the destination. Rules bind to stable destination IDs.
3. A manual run starts after confirmation. A scheduled run reloads the folder and credentials and checks the current configuration against the saved approval before scanning. Both paths call the same upload planner and `BackupRunner`.
4. The runner stages a temporary copy, computes its SHA-256 hash, and claims the upload in SQLite before sending the same staged bytes. History holds back confirmed and ambiguous attempts on repeat runs. A definite failure is eligible for retry.
5. `TelegramDocumentClient` sends the file as a document over HTTPS. A successful response must contain a positive message ID and the expected chat ID. The runner records the result in history and removes the staged copy.

## Automatic backup approval

`BackupPreviewScanner.scanForReview` yields a schedule review after a complete scan of the selected scope. The review requires at least one Send rule and valid saved destinations for all Send rules. The schedule dialog presents the bound scope and routes and submits that review on explicit confirmation. The scheduler rereads the folder and destination credentials for enable, update, and resume. A rejected review cannot be reused.

The existing `approval` field stores a fingerprint of the folder URI, ordered rules and destination links, chat and bot identities, Downloads revision, subfolder setting, and exclusions. The worker checks the same fingerprint before scanning. Legacy approvals fail this check and move to Needs Review when the worker picks them up.

## Dashboard queries

Each collection of `BackupDashboard.load` reads the current folder selections, saved destinations, schedules, and SQLite history on the I/O dispatcher. It emits loading followed by a ready snapshot or an unavailable state. Ready data includes per-folder setup states based on the saved Send rules and their destination links. The schedule status comes from stored settings, and the recent list is filtered to the saved folder URIs before applying its limit.

`BackupDashboard.runDetails` requires the exact folder URI and run ID before reading file entries. The dashboard uses the existing stores and database schema. Name search, scroll restoration, and route navigation belong to the UI.

Home reloads the snapshot when it becomes visible, when the activity resumes, when saved folders or destination data changes, and when the shared runner publishes a new history revision. The runner increments this process-local signal when a manual or scheduled run exits. Top-level destinations have separate saveable UI state. Opening a recent row passes its folder URI and run ID to History. An explicit run ID must match a run for that folder. Opening History from Preview defaults to the newest run for the selected folder.

## Appearance

Settings writes System, Light, or Dark through `AppearancePreferences.setMode` using the existing stored values. The color palette display is informational.

`AppearancePreferences` exposes the saved mode as a flow. `MainActivity` observes it and resolves System against the Android configuration. The resolved mode selects a fixed Neon Circuit Material 3 palette and matching system bar icons. The theme defines the Roboto type scale, tabular figures, and shared shapes. Roboto Mono is bundled for technical input under the SIL Open Font License. [Roboto Mono source and license](https://github.com/google/fonts/tree/main/ofl/robotomono)

Shared Material 3 controls use a cyan primary action with navy text, a visible selected outline, and flat icon-and-text status chips. Home and Settings draw the Stitch cyan, violet, and magenta lighting below the app bars and cards. Translucent surfaces composite over that soft artwork with a rounded border and zero platform elevation to keep the elevation mask out of the glass. Raised icon tiles have opposing highlight and shade, while recent-run rows use an opaque surface and dividers.

The in-window artwork and glass work on hardware-accelerated views independently of Android’s cross-window blur setting. The shared solid overlay remains available when neither effect can render. Dialogs separately use Android's window blur when enabled, fall back to an opaque fill, and reserve drawing insets for the system bars and keyboard.

## On-device storage

| Data | Location |
| --- | --- |
| Source files | Original selected folders, plus public Downloads when explicitly enabled |
| Saved folder selections and file-type rules | App-private `backup_folders` preferences |
| Downloads enrollment and existing-file baseline | App-private `downloads_settings` preferences |
| Schedule approvals and scan settings | App-private `automatic_backup` preferences |
| Appearance mode | App-private `appearance` preferences, excluded from Android backup and device transfer |
| Encrypted tokens and chat IDs | `noBackupFilesDir/telegram-destinations`, encrypted with an Android Keystore key |
| Run and upload history | `noBackupFilesDir/manual-backup.db` |
| Temporary upload copies | `cacheDir/manual-backup/` |

Android's cloud backup and device transfer rules exclude the Downloads and schedule preferences and WorkManager's database. Existing scheduled jobs reference the fully qualified name `com.example.telegrambackupandroid.AutomaticBackupWorker`. Keep that name when reorganizing source packages so WorkManager can still instantiate jobs enqueued by earlier builds.
