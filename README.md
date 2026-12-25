<div align="center">

<img src="screenshots/hero_banner.png" width="100%" alt="AcoustiQ: Lossless Audio Inspector and Player for Android" />

<br />

<sub>A free, open-source music player and audio checker for Android. 100% offline.</sub>

<p>
  <a href="https://github.com/Clash-Projects/acoustiq/releases/latest"><img src="https://shieldcn.dev/github/release/Clash-Projects/acoustiq.svg?mode=dark&radius=8&font=geist&split=true&height=28&fontSize=13&labelColor=0d1117&labelTextColor=9ca3af&color=1c2128&valueColor=22d3ee&logoColor=22d3ee" alt="Latest Release" /></a>
  <a href="https://github.com/Clash-Projects/acoustiq/releases"><img src="https://shieldcn.dev/github/downloads/Clash-Projects/acoustiq.svg?mode=dark&radius=8&font=geist&split=true&height=28&fontSize=13&labelColor=0d1117&labelTextColor=9ca3af&color=1c2128&valueColor=34d399&logoColor=34d399" alt="Total Downloads" /></a>
  <a href="#download"><img src="https://shieldcn.dev/badge/Android-8.0%2B-1c2128.svg?mode=dark&radius=8&font=geist&split=true&height=28&fontSize=13&labelColor=0d1117&labelTextColor=9ca3af&color=1c2128&valueColor=fbbf24&logo=android&logoColor=fbbf24" alt="Android 8.0+" /></a>
  <a href="https://github.com/Clash-Projects/acoustiq/blob/main/LICENSE"><img src="https://shieldcn.dev/github/license/Clash-Projects/acoustiq.svg?mode=dark&radius=8&font=geist&split=true&height=28&fontSize=13&labelColor=0d1117&labelTextColor=9ca3af&color=1c2128&valueColor=e5e7eb&logoColor=e5e7eb" alt="GPL-3.0 License" /></a>
</p>

<p>
  <a href="https://github.com/Clash-Projects/acoustiq/releases/latest"><img src="https://shieldcn.dev/badge/Download%20APK-Latest%20Release-10b981.svg?mode=dark&radius=8&font=geist&split=true&height=30&fontSize=13&labelColor=0d1117&labelTextColor=f3f4f6&color=10b981&valueColor=0d1117&logo=android&logoColor=10b981" alt="Download Latest APK" /></a>
  &nbsp;
  <a href="https://discord.gg/DmyM2p2fMe"><img src="https://shieldcn.dev/badge/Discord-Join%20Community-1c2128.svg?mode=dark&radius=8&font=geist&split=true&height=30&fontSize=13&labelColor=0d1117&labelTextColor=f3f4f6&color=1c2128&valueColor=a5b4fc&logo=discord&logoColor=818cf8" alt="Discord Community" /></a>
</p>

</div>

---

## Features

- **Check your files:** View frequency graphs and verify FLAC checksums to catch suspicious or upscaled tracks.
- **Clean up duplicates:** Scan your library in bulk and compare duplicate copies side by side before deleting.
- **Play local music:** Works offline with your folders, playlists (including M3U import), and optional keep-playing when closed.
- **Tune your sound:** 10-band equalizer with per-output profiles (Speaker, Wired, Bluetooth, USB DAC) and direct USB DAC support.
- **Synced lyrics:** Reads local lyric files and embedded tags with smooth word and line highlights.
- **Looks your way:** Switch between Liquid Glass (Android 13+) and flat Matte mode, plus Artwork, Black, or White player backgrounds.

<details>
<summary>Full specs & audio details</summary>

- **Formats:** FLAC, WAV (including 32-bit float), ALAC, AIFF/AIFC, MP3, M4A, AAC, OPUS, OGG, and DSD (`.dsf`/`.dff`).
- **Inspection:** Spectrograms, evidence-based cutoff checks, dynamic range, loudness, and full-track decoded FLAC MD5 verification.
- **Library:** Per-folder hide/show toggles (exact parent folder, with a 1-tap `Show all` reset) and M3U playlist import.
- **Audio controls:** Auto Preamp, AutoEQ (`.txt`) and `.fac` preset import/export, ReplayGain volume leveling, headphone crossfeed, peak limiter, and dither.
- **Signal Path:** Labels `Bit-Perfect` only when a USB DAC runs at the track's exact rate with verified USB hardware volume, no DSP, and no software scaling.
- **Updates & logs:** On-demand GitHub Releases updater (Stable / Nightly) that blocks installs if the `.sha256` checksum is missing or invalid, plus a Debug Logs viewer in `Settings -> About`.
- **Lyrics:** LRC, Enhanced LRC, SRT, TTML, and embedded tags, with sync offset adjustment and lyric or cover export.

</details>

## Screenshots

<p align="center">
  <img src="screenshots/01_now_playing.png" width="225" alt="Now Playing" />
  &nbsp;&nbsp;
  <img src="screenshots/02_equalizer_sheet.png" width="225" alt="Equalizer" />
  &nbsp;&nbsp;
  <img src="screenshots/03_inspect_track.png" width="225" alt="Track Inspector" />
</p>

<details>
<summary>More screenshots</summary>
<br />
<p align="center">
  <img src="screenshots/04_home.png" width="225" alt="Home" />
  &nbsp;&nbsp;
  <img src="screenshots/05_synced_lyrics.png" width="225" alt="Synced Lyrics" />
  &nbsp;&nbsp;
  <img src="screenshots/06_audit.png" width="225" alt="Audit" />
</p>
<p align="center">
  <img src="screenshots/07_duplicates.png" width="225" alt="Duplicates" />
  &nbsp;&nbsp;
  <img src="screenshots/08_compare_copies.png" width="225" alt="Compare Copies" />
  &nbsp;&nbsp;
  <img src="screenshots/09_signal_path.png" width="225" alt="Signal Path" />
</p>
<p align="center">
  <img src="screenshots/10_settings.png" width="225" alt="Settings" />
</p>
</details>

## Download

1. Grab `AcoustiQ.apk` from [GitHub Releases](https://github.com/Clash-Projects/acoustiq/releases/latest) (Android 8.0+).
2. Allow audio/storage access so the app can find your local music.
3. *(Optional)* Verify the APK with the `.sha256` file from the same release (`sha256sum -c AcoustiQ.apk.sha256`).

> [!NOTE]
> Upgrading from an old preview build and seeing *"Package conflicts with an existing package"*? Uninstall the preview first, then install the latest release.

## Privacy

Everything stays on your device. No account, no ads, no trackers.

- **Storage / Audio:** Required to read your music folders and delete duplicates you choose.
- **Bluetooth (Optional):** Shows connected Bluetooth headphone names (Android 12+).
- **USB Host (Optional):** Sends audio directly to an external USB DAC.
- **Internet (Optional):** Used only when you check for or download updates from GitHub.

## FAQ

<details>
<summary>Common questions</summary>

**Why did my high-res FLAC score low?**
A `.flac` label does not always mean the full high-frequency range is there. If a compressed file was re-saved as lossless, AcoustiQ highlights the missing upper frequencies.

**Why does Signal Path not say `Bit-Perfect`?**
Phone speakers, headphone jacks, and Bluetooth go through Android's audio mixer. `Bit-Perfect` only shows up when a USB DAC plays at the track's exact clock rate with verified USB hardware volume, no DSP, and no software scaling.

**What happens if I turn on the Equalizer with a USB DAC?**
AcoustiQ keeps Bit-Perfect playback protected by default and asks before turning on processing for the USB DAC profile.

**Does turning off Liquid Glass help battery life?**
Yes. Matte mode turns off live blur shaders on floating bars and menus, which uses less GPU power.

</details>

## Build from Source

<details>
<summary>Build commands & requirements</summary>

Requires **Android Studio / JDK 17**, **Android SDK** (`minSdk 26`, `targetSdk 35`), **NDK** `28.2.13676358`, and **CMake** `3.22.1`.

```bash
git clone https://github.com/Clash-Projects/acoustiq.git
cd acoustiq
./gradlew :app:testDebugUnitTest assembleDebug
./gradlew assembleRelease
```

See [CONTRIBUTING.md](CONTRIBUTING.md) for bug report details and repo guidelines.

</details>

## Community & License

- **Issues:** [Report a bug or idea](https://github.com/Clash-Projects/acoustiq/issues)
- **Discord:** [Join Clash Projects](https://discord.gg/DmyM2p2fMe)
- **Telegram:** [@clashprojects](https://t.me/clashprojects)
- **License:** [GNU General Public License v3.0](LICENSE)
