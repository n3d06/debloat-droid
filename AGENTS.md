# Debloat Droid

Android app that removes, disables and restores apps (system apps included) on the phone itself. It connects to the phone's own `adbd` over Wireless debugging and runs `pm` as the shell user. No computer, root or Shizuku.

Kotlin, Jetpack Compose, Material 3, one Gradle module (`android/app`), `minSdk 30`. It replaced a web/desktop tool called SACA, which now exists only in git history. User docs: `README.md` (English), `android/README.md` (Vietnamese).

## Rules

Mistakes here can break someone's phone.

1. Always pass `--user 0`. This is what keeps removed system apps restorable.
2. Never remove anything the user did not pick. Importing a backup only selects apps.
3. Never retry a failed shell command: it may already have run.
4. Check package names with `isValidPackageName` before putting them in a command. The app must refuse to change itself.
5. Send nothing off the device. Screen captures stay in RAM. The manifest removes ML Kit's upload backend; keep it that way.
6. A critical app is never suggested as junk.
7. Never commit signing keys or passwords.

## Layout

Under `android/app/src/main/java/io/github/n3d06/debloatdroid/`:

- `core/Contracts.kt`: shared interfaces and types. Read this first.
- `DebloatDroidApp.kt`: process-wide singletons. There is no DI library.
- `adb/`: port discovery, pairing, connection, shell protocol
- `pairing/`: foreground service that reads the 6-digit code from the screen or a notification reply
- `packages/`: `pm` commands and parsing, junk and critical lists
- `data/`: history and backup file
- `ui/`: Compose screens and `MainViewModel`

Unit tests are in `android/app/src/test/` and run on the JVM.

## How it works

- **Pairing:** `PairingService` → `ScreenReader` (capture + ML Kit OCR) → `PairingCodeExtractor` → `CodeConfirmer` (two equal reads in a row) → `AdbClient.pair` → `connect`. The UI follows `PairingStatus.state`.
- **Connection:** `AdbServiceFinder` finds this device's port over mDNS; `WirelessAdbClient` connects to `127.0.0.1` and runs one operation at a time.
- **Remove:** `pm uninstall --user 0`. If refused for a system app, falls back to disable and returns `DisabledInstead`.
- **Disable:** `pm disable-user --user 0`.
- **Restore:** `cmd package install-existing --user 0`, then `pm enable --user 0` if needed. Apps the user installed cannot be restored once removed.
- History is saved after every app, so a killed process loses nothing.

## Pitfalls

- libadb 3.1.1 has bugs the code works around: reads that hang at EOF, buffer overflow on non-ASCII commands, a statically cached key. Read the comments in `WirelessAdbClient` before editing it or upgrading.
- `TAIL_LENGTH` (64) must hold the whole shell token (36 characters) plus the exit code.
- App state comes from `pm`, because some ROMs hide apps from `PackageManager`, which is used only for labels, icons and defaults.
- `pm` can print success when a policy blocked it, so `restore` checks again.
- `AdbClient` functions throw only `AdbException` or cancellation. Do not swallow `CancellationException`.
- Backups must still load the old format name `saca-removed-apps` (0.6.0).
- Release builds use R8. Libraries that use reflection need rules in `proguard-rules.pro`, and unit tests will not catch a missing one.

## Common changes

- **Junk app:** `packages/JunkPackages.kt`, description in `strings_junk.xml`. Set `losesFeature = true` if some people use it. Do not copy data or text from UAD-ng or android-debloat-list: they are GPL/AGPL, this project is MIT.
- **Critical app:** `packages/CriticalPackages.kt`. The current launcher, keyboard, dialer and WebView are detected at runtime.
- **Text:** English is in `values/`. Update every language: `vi`, `es`, `pt`, `in`, `hi`, `ru`, `zh-rCN`. `b+es+419` overrides only a few strings. No hardcoded text in Compose.
- **Logic:** keep it free of Android classes, as in `PackageCommands`, so it can be unit tested.

## Build and test

JDK 21 and Android SDK 36, from `android/`:

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease   # app/build/outputs/apk/release/
```

- Without the key variables below, the APK is signed with the debug key.
- On Windows, `ShellProtocolTest.wrappedCommandsRunInARealShell` fails because Java misquotes the `sh` arguments. It passes on Linux and CI. All other tests must pass everywhere.
- Try changes to pairing, connection or `pm` commands on a real phone. Unit tests never reach `adbd`.

## Release

Only when the owner asks. **Build** runs on pushes to `main` that touch `android/` and on pull requests, and skips commits that have a `v*` tag. **Release** runs on `v*` tags: tests, builds, signs, checks the certificate and publishes the APK.

1. Raise `versionCode` and `versionName` in `android/app/build.gradle.kts`, update `android/release-notes.md`, commit.
2. Push the commit and a tag matching `versionName` together:

```bash
git tag v1.0.1
git push --atomic origin main v1.0.1
```

Signing uses the secrets `RELEASE_KEYSTORE_BASE64` and `RELEASE_KEYSTORE_PASSWORD`, alias `debloat-droid`. For local signed builds, set `RELEASE_KEYSTORE` (file path) and `RELEASE_KEYSTORE_PASSWORD`. Never change the key or `applicationId`: users could no longer update in place.

## Conventions

- Official Kotlin style. Comments are short, in English, and explain why.
- Commit subjects are short English imperatives.
- Avoid new dependencies; the APK is already about 15 MB.
- When features or permissions change, update both READMEs.
