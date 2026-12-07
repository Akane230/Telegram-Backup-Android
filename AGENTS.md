# Telegram Backup Android

Use [CONTEXT.md](CONTEXT.md) for current behavior and verification, the [architecture guide](docs/architecture.md) for package and storage details, and the [README](README.md) for build commands.

For every code change, review [CONTEXT.md](CONTEXT.md) and [docs/architecture.md](docs/architecture.md) before marking the work complete. Update either or both in the same change when needed to reflect current behavior, setup, verification, or architecture.

## Source layout

- Keep the existing `:app` module. Under `com.example.telegrambackupandroid`, put Compose screens, controls, and theme code in `ui/`, Android folder and Downloads access in `source/`, the shared backup pipeline in `backup/`, and Telegram integration in `telegram/`. History and schedule implementation live in `backup/history/` and `backup/schedule/`.
- Put JVM and Android instrumentation tests in `app/src/test/` and `app/src/androidTest/` respectively. Use the corresponding production package for tests of individual features.
- Preserve the application ID and the fully qualified names of `MainActivity` and `AutomaticBackupWorker` during structural changes. The manifest and launch commands reference the activity, and WorkManager persists the worker class name. Preserve existing preference keys, database paths, and destination IDs during upgrades.

## Product and UI

- Read only folders explicitly selected through Android's document-tree picker or the public Downloads folder when the user opts in. Leave source files in place. Keep preview read-only and require manual confirmation or an approved schedule before uploading.
- Share the upload planner and runner across manual and scheduled backups. Keep rule precedence, explicit destination links, and deduplication when changing the pipeline. Hold ambiguous upload attempts for review.
- Use the shared Compose Material 3 theme and string resources. Keep **Add folder** easy to find, explain what will be sent and where it will go, and use visible text for backup status. Keep the app visually distinct from Telegram. Keep visual changes separate from backup and permission changes.
- Keep bot tokens, signing material, machine-specific SDK paths, and generated files out of Git.

## Verification and Git

- Use JDK 17 and the repository Gradle wrapper. For app changes, run `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest`. Report APK builds, instrumentation runs, and manual phone checks separately.
- For changes that affect stored state or scheduling, verify an in-place upgrade with existing settings where a test device is available. Check that the app launches, saved data is preserved, and scheduled work is registered. Treat execution of an actual scheduled upload as a separate check.
- Keep changes focused. The project owner normally handles branching, commits, pushes, and PRs. When asked for a commit draft, provide exact PowerShell staging paths and a Conventional Commit subject. Leave incidental IDE files and local prompts out of feature staging. Stage `AGENTS.md` separately when requested.
