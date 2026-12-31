<div align="center">

<img src="design/logo.svg" width="96" alt="Debloat Droid logo">

# Debloat Droid

**Remove, disable and restore Android apps, right on the phone.**<br>
No computer, no root, no Shizuku.

[Hướng dẫn tiếng Việt](android/README.md)

<img src="design/screenshots.png" width="800" alt="Three Debloat Droid screens: pairing with the phone, the junk app list with three apps selected, and the history">

</div>

## Features

- **Pairs by itself** by reading the 6-digit Wireless debugging code on your screen
- **Junk app suggestions**, each with a short explanation
- **History with undo**, and a backup of the removed list
- **8 languages**: English, Vietnamese, Spanish, Portuguese, Indonesian, Hindi, Russian, Chinese

> [!WARNING]
> Early version, tried on very few phones. Back up your data first, and do not remove apps you do not recognise. Apps you installed yourself are removed for good, with their data.

## Get started

You need Android 11 or later, Wi-Fi, and Developer options turned on.

1. Download the APK from [Releases](https://github.com/n3d06/debloat-droid/releases/latest) and install it.
2. Open Debloat Droid and tap **Connect**.
3. Turn on **Wireless debugging** and tap **Pair device with pairing code**. Debloat Droid does the rest.

## Build

With JDK 21 and the Android SDK (API 36):

```bash
cd android
./gradlew testDebugUnitTest assembleRelease
```

The APK is in `android/app/build/outputs/apk/release/`.

## License

[MIT](LICENSE) © 2026 n3d06

The app icon is modified from the Android robot, which is reproduced or modified from work created and shared by Google and used according to terms described in the [Creative Commons 3.0 Attribution License](https://creativecommons.org/licenses/by/3.0/).
