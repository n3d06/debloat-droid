<img src="design/logo.svg" width="96" alt="SACA logo">

# SACA - System ADB Cleaner Assistant

An Android app that removes, disables and restores apps, including preinstalled ones, directly on the phone. It connects to the phone's own **Wireless debugging**, so it needs no computer, root, Shizuku or accessibility permission.

Developed by **3ky4r0**.

> **Early version.** It has been tried on very few phones. Back up your data first, and do not remove packages you do not recognise.

## Features

- **Pairs by itself**: reads the 6-digit pairing code from the screen, on the device. You can also type it in the notification.
- **Remove, disable or restore** several apps at once, with a separate warning for critical ones.
- **Junk apps**: suggestions with a short explanation and a safety label.
- **History** with undo, and a **backup** of the removed list to apply after a reset or on another phone.
- **Search, filter and sort** by name, size or last use.
- **Languages**: English, Vietnamese, Spanish, Portuguese (Brazil), Indonesian, Hindi, Russian and Simplified Chinese.

## Requirements

- Android 11 or later, connected to Wi-Fi
- Developer options turned on

## Install and build

See [android/README.md](android/README.md) (in Vietnamese) for installation, permissions, risks and recovery.

To build it yourself you need JDK 21 and the Android SDK (API 36):

```bash
cd android
./gradlew testDebugUnitTest assembleRelease
```

## Translations

Texts are in `android/app/src/main/res/values*/`. Translations other than English and Vietnamese have not been reviewed by native speakers; corrections are welcome.

## License

[MIT License](LICENSE) - Copyright (c) 2026 **3ky4r0**.

The app icon is modified from the Android robot, which is reproduced or modified from work created and shared by Google and used according to terms described in the [Creative Commons 3.0 Attribution License](https://creativecommons.org/licenses/by/3.0/).
