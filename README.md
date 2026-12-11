<h1 align="center">Cheessey Loader</h1>

<p align="center">
  <img src="art/cheessey.jpg" alt="Cheessey Loader" width="128" />
</p>

<p align="center">
  A Java launcher for Chess.com (Android) with runtime hooks, a live Stockfish engine and a floating cheat menu.
</p>

> [!WARNING]
> **Experimental project.** This launcher is experimental and is provided as-is. Chess.com updates can change or remove the hooks at any time, and an update can break the loader, the overlay or the engine. Use it at your own risk. This project is not affiliated with, endorsed by or supported by Chess.com.

> [!CAUTION]
> **Fair play.** Chess.com prohibits engine assistance and runs automated fair play checks that close accounts. Using this launcher can get your account permanently banned. You are solely responsible for your account and for following the Chess.com terms of service. The authors are not responsible for bans, lost accounts, lost games or any other damage caused by using this project.

<p align="center">
  <img src="art/preview.jpg" alt="Cheessey ClickGUI" width="32%" />
  <img src="art/preview2.jpg" alt="Analysis overlay and eval bar" width="32%" />
  <img src="art/preview3.jpg" alt="Live game with best move arrow" width="32%" />
</p>

## Features

**Launcher**

- Loads Chess.com 4.10.36 (280171; the supported version may change between loader releases) in an isolated `:chessy` process.
- Keeps the guest session and data between restarts.
- Blocks ads and telemetry.
- Includes a built-in update checker.

**Cheat menu**

- Floating ClickGUI with drag and position memory.
- Stockfish 12 NNUE best move, evaluation and line.
- Arrow and evaluation overlay on the board.
- Depth, threads, hash and humanization presets.

## Get Started

1. Install the required Chess.com version (`4.10.36-googleplay`, `280171`) on an `arm64-v8a` device.
2. Download the latest Cheessey Loader APK:

   [Download the latest release](https://github.com/xzyyysh/Cheessey/releases/latest)

3. Install the APK and open Cheessey Loader.
4. Tap Launch.
5. Wait for the guest splash and the floating Cheessey button.
6. Open the ClickGUI, enable the cheat and choose your depth or preset.

Use the Check button inside Settings, Source to check for new releases. Until a release is published, this shows Up-to-date.

If Launch crashes, report it on [GitHub Issues](https://github.com/xzyyysh/Cheessey/issues). Include your device model, Android version and the Cheessey log.

## Requirements

### Device

- Android 9 or newer (`minSdk 28`).
- `arm64-v8a` device. Other ABIs are not supported.
- Chess.com Android `4.10.36-googleplay` (`versionCode 280171`) installed.
- Permission to install APKs from unknown sources for the update checker.

### Development

- Android Studio with Android SDK Platform 37.
- JDK 17 or newer.
- Gradle wrapper included in the repository, Gradle 9.6.
- Android NDK is only required if you rebuild the native engine or hooks.
- The Stockfish binary is already versioned at `app/src/main/jniLibs/arm64-v8a/libstockfish.so`.

## Build

### Android Studio

1. Clone the repository:

   ```bash
   git clone https://github.com/xzyyysh/Cheessey.git
   cd Cheessey
   ```

2. Open the `Cheessey` folder in Android Studio.
3. Wait for Gradle sync to finish.
4. Select the `app` configuration and your device.
5. Click Run, or use Build, Build Bundle(s) and APK(s), Build APK(s).

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### Command line

```bash
git clone https://github.com/xzyyysh/Cheessey.git
cd Cheessey
./gradlew :app:assembleDebug
```

On Windows:

```bat
gradlew.bat :app:assembleDebug
```

Install it on a connected device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Useful build commands

```bash
./gradlew :app:compileDebugJavaWithJavac
./gradlew :app:processDebugManifest
./gradlew :app:assembleDebug
```

## Contributing

Contributions are welcome. Any help is appreciated:

- Bug reports and device logs.
- Fixes for new Chess.com versions.
- Overlay, ClickGUI and UX improvements.
- Documentation and build tooling.
- Tests on different devices and Android versions.

Before opening a pull request:

1. Keep changes focused.
2. Test on a real `arm64-v8a` device when possible.
3. Include the relevant `Cheessey` logs for runtime issues.
4. Do not include the guest APK, decompiled guest code or credentials.

Open an issue or a pull request at:

https://github.com/xzyyysh/Cheessey

## Credits

- xzyyysh (`f3l1x`) - project owner and developer.
- [Stockfish 12](https://github.com/official-stockfish/Stockfish) - chess engine, GPL-3.0.
- [ShadowHook](https://github.com/bytedance/android-inline-hook) - native hooking, Apache-2.0.
- [AndroidX AppCompat](https://developer.android.com/jetpack/androidx/releases/appcompat) - Android compatibility, Apache-2.0.
- [Material Components for Android](https://github.com/material-components/material-components-android) - UI components, Apache-2.0.

## License

Cheessey Loader is licensed under the [GNU General Public License v3.0](https://www.gnu.org/licenses/gpl-3.0.html). The full license text is in [LICENSE](LICENSE).

This covers the loader, the `:chessEngine` module and the `:CheesseyGUI` module. It does not cover Chess.com, its APK, its assets or its trademarks. Those remain the property of Chess.com. Third-party components keep their own licenses and are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
