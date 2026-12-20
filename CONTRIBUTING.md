# Contributing to AcoustiQ

Thanks for your interest in contributing to AcoustiQ. Whether you found a bug, tested an edge-case audio file, or want to send a pull request, here is how to get started.

## Reporting Bugs & Audio Edge Cases

When opening an issue on [GitHub Issues](https://github.com/Clash-Projects/acoustiq/issues), please include:

- **Device & Android version** (for example: phone model, Android 14).
- **Audio format details** (codec, bit depth, sample rate, and whether you were using Speaker, Wired, Bluetooth, or a USB DAC).
- **What happened vs. what you expected**, plus a screenshot if it is a UI issue.

## Building & Testing Locally

Prerequisites:

- **Android Studio / JDK 17**
- **Android SDK** (`minSdk 26`, `targetSdk 35`)
- **NDK** `28.2.13676358` and **CMake** `3.22.1`

Run unit tests and build a debug APK:

```bash
./gradlew :app:testDebugUnitTest assembleDebug
```

Build the release APK:

```bash
./gradlew assembleRelease
```

## Guidelines

- **Follow `docs/ui-invariants.md`:** Keep lists flat with zero live blur inside scrolling rows, use Liquid Glass only on floating chrome, and ensure readable contrast in Dark, Light, and Monochrome themes.
- **Plain English & clean UI:** Avoid emojis, marketing copy, and references to external or rival app names in UI text, code, comments, assets, and commit messages.
- **Keep files focused and modular:** Split large screens and helpers cleanly instead of adding everything to one file.
- **Test before submitting:** Always run `./gradlew :app:testDebugUnitTest assembleDebug` and test UI or playback changes on a real Android device when possible.

## License

By contributing to AcoustiQ, you agree that your contributions will be licensed under the [GNU General Public License v3.0](LICENSE).
