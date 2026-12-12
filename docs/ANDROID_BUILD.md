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
./gradlew --no-daemon clean testDebugUnitTest createDebugUnitTestCoverageReport assembleDebug lintDebug
```

The APK CI publishes is written to:

`app/build/outputs/apk/debug/app-debug.apk`

Play Protect automatically blocks internet-sideloaded apps that declare sensitive permissions including an accessibility service. Yusuf's phone proved this on 2026-12-12: the non-debuggable 0.16.1-debug APK (versionCode 18) was still hard-blocked with "App blocked to protect your device" and only a Got it button, because it declared `TraderAccessibilityService` with `BIND_ACCESSIBILITY_SERVICE`. Debuggability was not the remaining trigger.

Distribution is therefore split by variant. Sideload builds (`debug`, which CI publishes, plus `installable` and `release`) remove the accessibility service from their merged manifest through build-type manifest overlays (`tools:node="remove"` in `app/src/debug`, `app/src/installable` and `app/src/release`) and set `BuildConfig.ACCESSIBILITY_INCLUDED=false`. They install from a downloaded APK but have no Android app control, and the operator panel says so truthfully. The `operator` build type is the only variant that declares the accessibility service (`ACCESSIBILITY_INCLUDED=true`); it is non-debuggable, keeps the same `com.yusufculcu.trader.debug` application ID and persistent signing, and must be installed over ADB (`adb install -r app-operator.apk`) or distributed through Play, never as an internet-downloaded sideload.

The existing CI workflow builds and uploads the `debug` variant, and the GitHub App integration cannot modify `.github/workflows/android.yml` (403 Resource not accessible by integration), so for now the `debug` build type itself is configured `isDebuggable = false`. It keeps the stable application ID, the `-debug` version name suffix and, in CI, the persistent Trader signing certificate, so it updates the existing app in place and retains its Room database and app-private preferences. Tradeoffs of publishing the debug variant: no debugger attach or `run-as` on the installed app, and `debugImplementation` dependencies (Compose tooling, UI test manifest) are still packaged. The dedicated non-debuggable `installable` build type (`assembleInstallable`, output `app/build/outputs/apk/installable/app-installable.apk`, same application ID and signing, also no accessibility service) becomes the published sideload build once the workflow file can be changed to build and upload it instead. The full operator build is `assembleOperator`, output `app/build/outputs/apk/operator/app-operator.apk`.

## CI

GitHub Actions runs the same Gradle tasks on pushes to `main`, `build/**` and `feature/**`, and on pull requests targeting `main` or `feature/**`. It uploads `trader-installable-apk` (currently the non-debuggable debug variant APK, with no accessibility service declared so Play Protect allows the sideload install) only on a manual `workflow_dispatch` run with `approve_installable_apk=true` and only when both `TRADER_KEYSTORE_BASE64` and `TRADER_KEYSTORE_PASSWORD` repository Actions secrets are configured, so the APK carries the persistent Trader certificate. Without the secrets the APK would carry an ephemeral CI signature and must never be sideloaded as an update target.


Robolectric tests use Maven Central's canonical `repo.maven.apache.org` host for Android SDK artifacts rather than the default `repo1.maven.org` checksum endpoint, which returned intermittent 404 responses in CI.

## Persistent development signing setup

A dedicated development keystore is generated for Trader and is deliberately not committed to Git. Configure these two repository Actions secrets under **Settings → Secrets and variables → Actions**:

- `TRADER_KEYSTORE_BASE64`: base64-encoded contents of the supplied `trader-upload.jks` file (the setup bundle includes the exact base64 text).
- `TRADER_KEYSTORE_PASSWORD`: the password in the setup bundle. Alias is fixed as `trader-upload`; key password equals store password.

The certificate SHA-256 fingerprint pinned in `.github/workflows/android.yml` and `CERTIFICATE_FINGERPRINT.txt` in the private signing bundle`. After setting both secrets, rerun the Android workflow. The workflow will produce the installable artifact only when the stable key is present. Keep the keystore and password in a secure password manager and retain an offline backup. Never reuse signing identities from VaultOS, Memo or another project.

**Important migration boundary:** an APK previously signed with a different ephemeral CI debug key cannot be updated in place with this new key. Do not uninstall it casually. First export a verified encrypted Trader workspace backup (snapshot v2 includes public discovery feed settings); only then plan a one-time signature transition. Once installed from the stable-signed artifact, future versionCode increments update in place and retain app data. Release signing remains a separate future identity and must not silently replace this development key.


## Launcher identity and data continuity

The Android manifest declares the Trader adaptive launcher icon (`ic_launcher` and `ic_launcher_round`). The app ID remains `com.yusufculcu.trader.debug`; the Room database and app-private preferences remain in place on an in-place package update. `allowBackup=false` disables Android cloud auto-backup; it does not erase data during an update. Uninstalling or clearing app storage removes local data. Use Trader's explicit encrypted export/restore for migration or device replacement.

## Latest verified Discover build

- Branch: `feature/discovery-run-persistence`; commit `9adb46cce95baa733e7c6f346904b313f924230d`.
- CI run [44998620615](https://github.com/ysfclc/Trader/actions/runs/44998620615) passed `./gradlew --no-daemon clean testDebugUnitTest assembleDebug lintDebug`: **115 tests, 0 failures, 0 errors, 0 skipped**.
- CI also passed `apksigner verify` and exact `aapt` assertions for package `com.yusufculcu.trader.debug`, versionCode `2`, versionName `0.2.0-debug`.
- Artifact: `trader-ci-debug-apk-not-for-installation`, artifact ID `14745225976`, APK size 69,554,096 bytes; SHA-256 `dd3b28aa150c360584abc67a273129bab627b665c7c22ecda3a84124abb463d5`.
- Persistent Trader signing secrets were absent in this run. The artifact uses the ephemeral CI debug key and is not a stable-signed update target; provide the APK to the user's own signing step, and do not install over an existing copy expecting data-preserving update compatibility.
- This commit makes the durable discovery-run coordinator reachable from the actual Discover UI, with one objective-driven DuckDuckGo search, enabled feeds, recent run/source history, timeout isolation, cancellation and URL deduplication. It is still a manual, bounded source scan; it does not create company dossiers or qualified matches.
- CI does not prove live provider markup/access, physical-device UI acceptance, database migration/backup restore on Redmi or stable in-place update continuity.

