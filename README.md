# Shop Creditor

Android local-first storage foundation for Shop Creditor. The app uses an internal Room database as the sole operational source of truth and remains usable without an account or network.

## Storage architecture

- `shop_creditor.db` is created through `Room.databaseBuilder` in the application's private databases directory. It is never placed in shared/public storage.
- Money is stored as signed `Long` paise. Rates use basis points (`100 = 1%`); domain calculations should use `BigDecimal` with an explicit rounding mode before converting to paise.
- Financial parents use restrictive foreign keys. Financial history is archived through `archivedAt`; destructive cascades are intentionally avoided.
- Indexed DAO queries expose `Flow`, and payment plus parent-balance updates occur in one Room transaction.
- Room schema export is enabled and migrations must be supplied explicitly. Destructive migration fallback is not enabled.
- Attachment rows contain metadata and an app-private path only. Document content must be copied into internal storage rather than retaining a public path.

## Dated balances and interest

Supplier bills store the bill/goods-delivery date, pledged loans store the date money was advanced, customer credits store the goods-delivery/credit date, and every payment stores its actual payment date. These dates are selected explicitly in the forms rather than inferred from when the row was typed into the app.

Loan and customer-credit interest uses a chronological reducing-balance ledger. Interest is calculated on the full principal from the entry date until the first principal repayment date; that earned interest remains in the account. From that payment date onward, interest is calculated only on the remaining principal. Every later principal repayment starts another balance segment. Interest payments reduce unpaid accrued interest but do not alter principal. The payment record permanently stores total, principal allocation, interest allocation, method, and date for auditability. Backdated payments are replayed in date order.

## Current application behavior

- Records are organized as party directories for firms, pledgers, and customers, with their related bills, pledged loans, and credit entries shown in the same tab.
- Mobile numbers use E.164 international form (for example, `+919876543210`). The Call action opens Android's system dialer with the saved number; the app does not place calls directly and therefore does not request call permission.
- New pledged-loan and customer-credit rates are percentages per month. Calculations use `BigDecimal`, actual elapsed days, a 30.4375-day average month, and `HALF_UP` rounding to paise.
- “Remind me in days” creates both the record's attention date and a persisted WorkManager notification. Users can add another reminder from the record card.
- An optional 4–8 digit app PIN is derived with PBKDF2-HMAC-SHA256 and a random salt. The activity locks when it leaves the foreground after PIN protection is enabled.
- The generated launcher icon is stored at `app/src/main/res/drawable-nodpi/app_icon.png` and is packaged for normal and round launcher usage.

## Backup format

Manual export uses the Storage Access Framework URI chosen by the user. The raw database never becomes public: a WAL checkpoint is followed by an AES-256-GCM encrypted envelope (`SCBK`, format version, DB version, random salt, random IV, authenticated ciphertext). A passphrase of at least eight characters is expanded with PBKDF2-HMAC-SHA256 (210,000 iterations). Restore authenticates the envelope, validates its versions and SQLite signature, then replaces the private database. Production UI must warn that restore replaces current data and should force an app/process restart after success.

The `CloudBackupProvider` port intentionally keeps Drive out of repositories and domain/UI. A Drive implementation should request only `drive.appdata`, upload the already encrypted bytes with parent `appDataFolder`, and never expose a public sharing URL. `WorkManagerBackupScheduler` supports daily/weekly constrained work. The worker currently fails safely until an explicit account/provider binding and credential strategy are supplied; there is no silent data upload.

## Important operational warning

Uninstalling the app deletes its private Room database on most devices. Users must be warned to make and verify a backup first. Android platform Auto Backup is disabled because the app owns a versioned encrypted backup format.

## Build and test

The repository includes a Gradle 8.13 wrapper. Open it in a current stable Android Studio with JDK 17 and Android SDK 36, or run `gradlew.bat testDebugUnitTest assembleDebug` on Windows. Instrumented database tests require an emulator or API 26+ device and can be run with `gradlew.bat connectedAndroidTest`.

For this workspace, a self-contained JDK 17.0.19, Gradle 8.13, and Android SDK 36 toolchain is installed under the ignored `.tooling/` directory. `local.properties` points Gradle to that local SDK and is intentionally ignored because its absolute path is machine-specific.

### Production release signing

Release builds enable R8 code optimization and resource shrinking. Signing credentials are intentionally read only from environment variables and must never be committed:

- `SHOP_CREDITOR_KEYSTORE`: absolute path to the permanent upload/release keystore
- `SHOP_CREDITOR_STORE_PASSWORD`: keystore password
- `SHOP_CREDITOR_KEY_ALIAS`: signing-key alias
- `SHOP_CREDITOR_KEY_PASSWORD`: signing-key password

After setting them locally, run `gradlew.bat clean testReleaseUnitTest assembleRelease bundleRelease`. Preserve the keystore securely: future updates must be signed consistently. Without these variables, Gradle produces `app-release-unsigned.apk` and an unsigned App Bundle for verification only.

## Known limitations / next integration steps

- The project delivers the requested persistence and backup foundation, plus a minimal launch screen. CRUD screens, reminders, reporting, PDF/CSV, and app lock from the broader product brief are subsequent stages.
- Provide a real Google Identity authorization flow and Drive API adapter before enabling cloud scheduling. Keep encrypted bytes opaque to Drive.
- Add migration JSON snapshots and device tests once the first v1 schema artifact is available. Restore should be exercised on a disposable database in instrumentation tests.
