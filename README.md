# Shop Creditor

Android local-first storage foundation for Shop Creditor. The app uses an internal Room database as the sole operational source of truth and remains usable without an account or network.

## Storage architecture

- `shop_creditor.db` is created through `Room.databaseBuilder` in the application's private databases directory. It is never placed in shared/public storage.
- Money is stored as signed `Long` paise. Rates use basis points (`100 = 1%`); domain calculations should use `BigDecimal` with an explicit rounding mode before converting to paise.
- Financial parents use restrictive foreign keys. Financial history is archived through `archivedAt`; destructive cascades are intentionally avoided.
- Indexed DAO queries expose `Flow`, and payment plus parent-balance updates occur in one Room transaction.
- Room schema export is enabled and migrations must be supplied explicitly. Destructive migration fallback is not enabled.
- Attachment rows contain metadata and an app-private path only. Document content must be copied into internal storage rather than retaining a public path.

## Backup format

Manual export uses the Storage Access Framework URI chosen by the user. The raw database never becomes public: a WAL checkpoint is followed by an AES-256-GCM encrypted envelope (`SCBK`, format version, DB version, random salt, random IV, authenticated ciphertext). A passphrase of at least eight characters is expanded with PBKDF2-HMAC-SHA256 (210,000 iterations). Restore authenticates the envelope, validates its versions and SQLite signature, then replaces the private database. Production UI must warn that restore replaces current data and should force an app/process restart after success.

The `CloudBackupProvider` port intentionally keeps Drive out of repositories and domain/UI. A Drive implementation should request only `drive.appdata`, upload the already encrypted bytes with parent `appDataFolder`, and never expose a public sharing URL. `WorkManagerBackupScheduler` supports daily/weekly constrained work. The worker currently fails safely until an explicit account/provider binding and credential strategy are supplied; there is no silent data upload.

## Important operational warning

Uninstalling the app deletes its private Room database on most devices. Users must be warned to make and verify a backup first. Android platform Auto Backup is disabled because the app owns a versioned encrypted backup format.

## Build and test

The repository includes a Gradle 8.13 wrapper. Open it in a current stable Android Studio with JDK 17 and Android SDK 36, or run `gradlew.bat testDebugUnitTest assembleDebug` on Windows. Instrumented database tests require an emulator or API 26+ device and can be run with `gradlew.bat connectedAndroidTest`.

For this workspace, a self-contained JDK 17.0.19, Gradle 8.13, and Android SDK 36 toolchain is installed under the ignored `.tooling/` directory. `local.properties` points Gradle to that local SDK and is intentionally ignored because its absolute path is machine-specific.

## Known limitations / next integration steps

- The project delivers the requested persistence and backup foundation, plus a minimal launch screen. CRUD screens, reminders, reporting, PDF/CSV, and app lock from the broader product brief are subsequent stages.
- Provide a real Google Identity authorization flow and Drive API adapter before enabling cloud scheduling. Keep encrypted bytes opaque to Drive.
- Add migration JSON snapshots and device tests once the first v1 schema artifact is available. Restore should be exercised on a disposable database in instrumentation tests.
