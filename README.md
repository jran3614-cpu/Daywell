# Daywell

Daywell is a native Android app for healthy adults who want a simpler way to record meals and understand their daily intake. It offers local profiles, calorie and activity targets, photo-assisted dish estimates, editable portions, recent-meal reuse, background step counting, and suggestions based on confirmed meals. Chinese is the default; English and Japanese are available in the sidebar.

The Android client uses Java and the system SDK only. There are no runtime libraries or account requirements. Minimum API 21, target/compile API 33; current verification uses a Pixel 5 API 33 emulator.

## Install and update

Download the APK from [Releases](https://github.com/jran3614-cpu/Daywell/releases/latest). Version 2.6 adds checks against the public `update.json` release asset on opening and approximately daily through Android JobScheduler. Background timing is controlled by Android. A newer compatible version appears on the home page and in the sidebar update page. Downloading is user initiated; installation requires Android approval. GitHub connectivity can vary in mainland China.

The app verifies the APK SHA-256, size, package name, version, minimum SDK and installed signing certificate before handing it to the Android installer. It does not load remote executable code. An update failure leaves the installed version intact. Keep the same application ID and signing key for later releases; uninstalling deletes local records.

This release retains the certificate of the previous development installation so existing users can upgrade without deleting data. The distributed APK is a non-debuggable release build. Its certificate has an Android Debug subject; the private signing file is not distributed. This is an early personal-project distribution, not a production signing-key migration. Preserve that private key offline; changing it breaks ordinary in-place upgrades.

## Personal recognition key

In the sidebar, open Personal Key and recognition. Enter your own Alibaba Cloud Model Studio Beijing API Key and, if needed, the Beijing workspace ID. The app uses `qwen3-vl-flash`. Android Keystore encrypts the saved Key; it is sent only in the authorization header to the fixed official Beijing provider. Requests do not follow redirects or retry automatically. No developer model key or gateway token is included in the repository or APK.

Free mode is the default. Enable stop-on-exhaustion for this exact model in the provider console, confirm that setting in the app, and enter the quota expiry date. The app stops at midnight Beijing time on that date and also stops after a provider quota-exhaustion error. The inference Key does not let the app verify your console switch or balance; provider enforcement is essential. Paid calls require explicit opt-in and are billed to your own Alibaba Cloud account. The app switch does not change provider console settings. A managed paid service is planned but not implemented; future service keys must remain on the server.

Photo recognition estimates whole prepared dishes, grams and energy per 100 g. Unknown amounts stay blank. Users can choose all or half of the meal, edit individual values and confirm before anything is counted. Estimates are not laboratory measurements or medical advice. Manual recording works without a Key or network.

## Build and verify

Use JDK 11, Android SDK 33 and the included Gradle 7.4 wrapper / Android Gradle Plugin 7.3.1. Set `ANDROID_HOME` locally or create an untracked `local.properties`. Run `gradlew.bat :app:assembleDebug :app:assembleRelease :app:lintDebug`. Release output is unsigned; sign it locally using the retained private signing key. Never upload that key, local configuration, backups or personal data.

Native instrumentation runs in a separate `com.example.bmi.verification` app. Build with `:app:assembleVerification :app:assembleVerificationAndroidTest` and run the `VerificationInstrumentation` runner with the desired `meal`, `advice`, `recognition`, or `updates` option. Recognition fixtures need the separate legacy backend test fixture; update tests require a version-10 verification APK (build using `-PupdateFixture`) and a copy signed by a different throwaway key, placed as `update-fixture.apk` and `wrong-signer.apk` in the verification app external files directory. Never install the fixture over the normal app.

`tools/prepare_release.py` creates a fresh, allowlisted source export and release manifest from an already signed APK. It excludes historical documentation, backend configuration, reports, local data, credentials and signing material. It scans exported files and decompressed APK contents for common credential formats before preparing them. Pattern scanning supplements, rather than replaces, human review. Publish the source export and attach the signed APK plus `update.json` to a Release titled `Daywell`. Increment `versionCode` for every app update and publish both assets together. Do not overwrite the APK belonging to an existing tag.

## Privacy and scope

Profiles and records stay on the device. Backup and device transfer are disabled. Only an explicitly confirmed photo and interface language go to the recognition provider; the body profile is not uploaded. Update checks contact public GitHub endpoints without the model Key. Background steps depend on sensor availability, permissions and Android process restrictions. No schema migration, cloud account, subscription or managed billing is introduced in 2.6.

API 21 compatibility follows guarded framework calls but has not been device-tested. Physical-phone background counting and installation remain to be verified. Current tests use fake credentials and do not demonstrate real personal-account model authorization or billing.

Version 2.6 verification: release/debug builds passed; lint reported zero errors and 57 warnings. Native checks passed for encrypted personal keys and signed updates (44), meal editing (45), dietary advice (67), navigation (10), and baseline data/locale/photo behavior (28). On the API 33 emulator, the public GitHub manifest and APK downloaded successfully, the old installation certificate matched, and the Android installer completed a 2.5-to-2.6 update. All eight existing files under the normal app databases, preferences and files directories had identical hashes before and immediately after installation.

The optional `-e liveUpdate true` instrumentation check requires an older normal Daywell installation and a published newer release. It downloads the public release, verifies it against that installation, and opens the system installer. It never approves installation. Run this only when an upgrade test is intended. The verification-only manifest declares visibility of the normal package; the production app has no broad package-query permission.
