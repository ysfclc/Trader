# Android build and signing

## Pinned toolchain

- JDK 17
- Gradle Wrapper 8.13
- Android Gradle Plugin 8.13.0
- Kotlin Android/Compose 2.4.21
- KSP 2.3.12
- Compile SDK 36 / Build Tools 36.0.0
- Minimum Android API 26; target API 35

The Gradle wrapper is committed. Do not replace it with an unpinned system Gradle.

## Local build

Open the repository in Android Studio or run:

```bash
./gradlew --no-daemon clean testDebugUnitTest assembleDebug lintDebug
```

The debug APK is written to:

`app/build/outputs/apk/debug/app-debug.apk`

The feature candidate is `0.16.0-debug`, versionCode 17, with stable application ID `com.yusufculcu.trader.debug`. The package ID is intentionally unchanged across updates. The dedicated Trader development keystore is configured in GitHub Actions; CI #750 and #752 verified that the APK certificate matches the pinned certificate. The debug key is not a production release identity. The latest published installable artifact remains `0.14.0-debug` until the manual publication gate is approved.

## CI

GitHub Actions runs tests, coverage, debug assembly, lint, SBOM/OSV and package/signature verification on pushes and pull requests. The stable certificate is checked whenever the dedicated key is available. `trader-installable-apk` is uploaded only for `workflow_dispatch` when stable signing is ready and `approve_installable_apk=true`; ordinary push/PR runs deliberately skip installable publication. Never sideload a CI-only artifact as an update target.


Robolectric tests use Maven Central's canonical `repo.maven.apache.org` host for Android SDK artifacts rather than the default `repo1.maven.org` checksum endpoint, which returned intermittent 404 responses in CI.

## Persistent development signing setup

A dedicated development keystore is generated for Trader and is deliberately not committed to Git. Configure these two repository Actions secrets under **Settings → Secrets and variables → Actions**:

- `TRADER_KEYSTORE_BASE64`: base64-encoded contents of the supplied `trader-upload.jks` file (the setup bundle includes the exact base64 text).
- `TRADER_KEYSTORE_PASSWORD`: the password in the setup bundle. Alias is fixed as `trader-upload`; key password equals store password.

The certificate SHA-256 fingerprint is pinned in `.github/workflows/android.yml` and recorded in the private signing bundle. As of 2026-12-02, both repository secrets are configured; feature CI #750 and #752 report `STABLE_SIGNING_READY=true` and pass the exact certificate comparison. Keep the keystore and password in a secure password manager and retain an offline backup. Never reuse signing identities from VaultOS, Memo or another project. Installable artifact publication still requires the explicit workflow-dispatch approval described above.

**Important migration boundary:** an APK previously signed with a different ephemeral CI debug key cannot be updated in place with this new key. Do not uninstall it casually. First export a verified encrypted Trader workspace backup (snapshot v2 includes public discovery feed settings); only then plan a one-time signature transition. Once installed from the stable-signed artifact, future versionCode increments update in place and retain app data. Release signing remains a separate future identity and must not silently replace this development key.


## Launcher identity and data continuity

The Android manifest declares the Trader adaptive launcher icon (`ic_launcher` and `ic_launcher_round`). The app ID remains `com.yusufculcu.trader.debug`; the Room database and app-private preferences remain in place on an in-place package update. `allowBackup=false` disables Android cloud auto-backup; it does not erase data during an update. Uninstalling or clearing app storage removes local data. Use Trader's explicit encrypted export/restore for migration or device replacement.

## Latest verified feature candidate

- Branch: `feature/discovery-run-persistence`; current code/test head [`87f1948`](https://github.com/ysfclc/Trader/commit/87f194885cd8492a7d37ef85467cf14f9711133f).
- Feature CI [#752](https://github.com/ysfclc/Trader/actions/runs/46877117736) passed `testDebugUnitTest`, coverage generation and the 67-class historical coverage floor, `assembleDebug`, `lintDebug`, dependency graph capture, CycloneDX SBOM generation and OSV scan.
- CI also verified package `com.yusufculcu.trader.debug`, version `0.16.0-debug`, versionCode `17`, APK signature and exact pinned persistent-certificate equality (`STABLE_SIGNING_READY=true`).
- The push-triggered run skipped `trader-installable-apk` because publication is restricted to `workflow_dispatch` with `approve_installable_apk=true`. No installable artifact was published; the latest published installable remains `0.14.0-debug`.
- Stable Trader development signing secrets are configured and the pinned certificate matched in CI #752. Do not use the CI build as an installable artifact unless it is published through the explicit workflow-dispatch gate.
- T6.0f's real-MainActivity Compose smoke journey now creates a supplier source through the supplier dossier UI, attaches it in the supplier-offer editor, and asserts same-supplier evidence provenance plus buyer requirement, line item and shortlist persistence. It covers one offer only; it does not prove multi-offer comparison, share handoff or the full product workflow.
- CI does not prove physical-device navigation/UX, install-over-existing, Room v18→v19 migration, encrypted backup v14→v15 restore, multiple-offer comparison or share handoff. These remain product/device acceptance gates.

