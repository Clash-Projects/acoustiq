<div align="center">

<img src="screenshots/hero_banner.png" width="100%" alt="AcoustiQ: Lossless Audio Inspector and Player for Android" />

<br /><br />

**Check if your FLAC files are genuinely lossless, clean up duplicate tracks, shape your sound with a 10-band equalizer, and play hi-res audio 100% offline on Android.**

<p>
  <a href="https://github.com/Clash-Projects/acoustiq/releases/latest">
    <img src="https://img.shields.io/github/v/release/Clash-Projects/acoustiq?style=flat-square&color=00E5FF&label=Release" alt="Latest Release" />
  </a>
  <a href="https://github.com/Clash-Projects/acoustiq/releases">
    <img src="https://img.shields.io/github/downloads/Clash-Projects/acoustiq/total?style=flat-square&color=10B981&label=Downloads" alt="Total Downloads" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <a href="https://github.com/Clash-Projects/acoustiq/blob/main/LICENSE">
    <img src="https://img.shields.io/badge/License-GPL--3.0-2563EB?style=flat-square" alt="GPL-3.0 License" />
  </a>
</p>

<p>
  <a href="https://github.com/Clash-Projects/acoustiq/releases/latest">
    <img src="https://img.shields.io/badge/Download_APK-v1.0.0-00C853?style=for-the-badge&logo=android&logoColor=white" alt="Download v1.0.0 APK" />
  </a>
  &nbsp;
  <a href="https://discord.gg/DmyM2p2fMe">
    <img src="https://img.shields.io/badge/Discord-Join_Community-5865F2?style=for-the-badge&logo=discord&logoColor=white" alt="Discord Community" />
  </a>
</p>

<p>
  <a href="#screenshots">Screenshots</a> ·
  <a href="#features">Features</a> ·
  <a href="#download--install">Download</a> ·
  <a href="#permissions--privacy">Privacy</a> ·
  <a href="#faq">FAQ</a> ·
  <a href="#build-from-source">Build from Source</a>
</p>

</div>

---

## Why AcoustiQ?

Renaming a low-bitrate MP3 to `.flac` doesn't improve its sound, and normal music players can't tell the difference.

**AcoustiQ** reads the actual audio frequencies and file checksums on your device, flags upscaled files, helps you clean duplicate copies safely, and gives you a fast native Android player with synced lyrics, a 10-band equalizer, and direct USB DAC support.

## Screenshots

<p align="center">
  <img src="screenshots/01_now_playing.png" width="225" alt="Now Playing" />
  &nbsp;&nbsp;
  <img src="screenshots/02_equalizer_sheet.png" width="225" alt="Equalizer & Sound" />
  &nbsp;&nbsp;
  <img src="screenshots/03_inspect_track.png" width="225" alt="Track Spectrogram Inspector" />
</p>

<p align="center">
  <em>Now Playing · Equalizer & Sound · Track Spectrogram</em>
</p>

<details>
<summary>More Screenshots (Home, Synced Lyrics, Audit, Duplicates, Compare, Signal Path, Settings)</summary>
<br />
<p align="center">
  <img src="screenshots/04_home.png" width="225" alt="Home Screen" />
  &nbsp;&nbsp;
  <img src="screenshots/05_synced_lyrics.png" width="225" alt="Synced Lyrics" />
  &nbsp;&nbsp;
  <img src="screenshots/06_audit.png" width="225" alt="Library Audit" />
</p>
<p align="center">
  <img src="screenshots/07_duplicates.png" width="225" alt="Duplicates Resolver" />
  &nbsp;&nbsp;
  <img src="screenshots/08_compare_copies.png" width="225" alt="Compare Duplicate Copies" />
  &nbsp;&nbsp;
  <img src="screenshots/09_signal_path.png" width="225" alt="Signal Path" />
</p>
<p align="center">
  <img src="screenshots/10_settings.png" width="225" alt="Settings" />
</p>
</details>

## Features

- **Spectrogram & Cutoff Inspection:** View high-frequency spectrograms, cutoff verdicts, dynamic range, loudness, and embedded FLAC `MD5` checksums to spot upscaled or damaged files.
- **Batch Library Audit & Duplicates:** Scan lossless tracks in bulk (clearly skipping lossy formats), review suspicious files, and compare duplicate copies side by side before deleting.
- **Native Playback & Extra Formats:** Plays `FLAC`, `WAV` (including `0xFFFE` 32-bit float), `ALAC`, `AIFF`/`AIFC`, `MP3`, `M4A`, `AAC`, `OPUS`, `OGG`, and `.dsf`/`.dff` (`DSD` converted smoothly to `PCM`).
- **Honest Signal Path & USB DAC:** Uses Oboe `1.11.2` exclusive output when available and direct USB Audio Class pass-through for external DACs, labeling `Bit-Perfect` strictly when nothing alters the stream.
- **Equalizer & Sound (C++ DSP):** 10-band parametric EQ with a draggable curve, `Auto Preamp`, built-in presets, offline AutoEQ (`.txt`) and `.fac` import/export, separate profiles per output (`Speaker`, `Wired`, `Bluetooth`, `USB DAC`), `ReplayGain` volume leveling, headphone crossfeed (`BS2B`, `Chu Moy`, `Jan Meier`, `Wide`), `-0.3 dBFS` peak limiter, and `Auto` / `TPDF` / `Noise-Shaped` dither.
- **60fps Offline Synced Lyrics:** Supports `LRC`, Enhanced `LRC`, `SRT`, `TTML`, and embedded tags with word/line highlights, sync offset adjustment, and `.lrc` / artwork export.
- **Liquid Glass or Solid Matte:** Switch between frosted Liquid Glass chrome (Android 13+) and flat zero-blur Matte Mode, with Dark, Light, and Monochrome accents. Built for both phones and wide tablet screens.
- **In-App Updates:** Checks GitHub Releases only when you ask, verifies `.sha256` checksums, and supports Stable and Nightly channels.

## Download & Install

1. Download the signed APK (`AcoustiQ-v1.0.0.apk`) from [**GitHub Releases**](https://github.com/Clash-Projects/acoustiq/releases/latest) and install it on **Android 8.0+**.
2. Grant audio/storage access so AcoustiQ can index your local music folders.
3. *(Optional)* Verify the download with the `.sha256` file from the same release (`sha256sum -c AcoustiQ-v1.0.0.apk.sha256`).

> [!IMPORTANT]
> **Upgrading from an older preview build?**
> If Android shows *"Package conflicts with an existing package"*, uninstall the older preview first before installing `v1.0.0`.

## Permissions & Privacy

AcoustiQ runs **100% offline**. Your music, tags, and listening history stay on your device. No ads, no trackers, no analytics.

| Permission | Why It's Needed |
| :--- | :--- |
| **Storage / Audio Files** | Index local music, inspect audio files, and remove duplicates you approve |
| **Bluetooth (Optional)** | Show connected Bluetooth headphone names in Audio Output (Android 12+) |
| **USB Host (Optional)** | Send audio directly to an external USB DAC when connected |
| **Internet (Optional)** | Used only when checking or downloading updates from GitHub Releases |

## FAQ

<details>
<summary>Common Questions</summary>

**Why did my `24-bit / 96 kHz` FLAC score low?**
A file's container label doesn't guarantee genuine high-frequency detail. If a lossy file was re-saved into a lossless container, AcoustiQ highlights the missing upper frequencies.

**Why does Signal Path show `AAudio` or `Direct to HAL` instead of `Bit-Perfect`?**
Built-in speakers, headphone jacks, and Bluetooth route through Android's audio pipeline. `Bit-Perfect` appears only when a USB DAC plays at the track's exact clock rate with no DSP or software scaling.

**What happens if I turn on Equalizer while using a Bit-Perfect USB DAC?**
AcoustiQ protects Bit-Perfect playback by default and asks you to confirm before enabling processing on the USB DAC profile.

**Does Matte Mode improve performance and battery life?**
Yes. Turning off Liquid Glass removes live blur shaders on floating chrome for crisp flat surfaces and lower GPU usage.

</details>

## Build from Source

<details>
<summary>Prerequisites, Build Commands & Project Layout</summary>

### Prerequisites
- **Android Studio / JDK 17**
- **Android SDK** (`minSdk 26`, `targetSdk 35`) · **NDK** `28.2.13676358` · **CMake** `3.22.1`

### Build & Test
```bash
git clone https://github.com/Clash-Projects/acoustiq.git
cd acoustiq
./gradlew :app:testDebugUnitTest assembleDebug
./gradlew assembleRelease
```

### Project Layout
```text
.github/workflows/build.yml        CI verification & tagged release APKs
app/src/main/
├── cpp/
│   ├── DirectOutputStream.cpp     Oboe 1.11.2 exclusive AAudio output
│   ├── DspChain.cpp               10-band EQ, crossfeed, limiter & dither
│   ├── DsdDecimator.cpp           DSF/DFF 1-bit DSD-to-PCM converter
│   └── CMakeLists.txt             16 KB page-size alignment
└── kotlin/com/clashprojects/acoustiq/
    ├── NativeAudioEngine.kt       Playback engine & route management
    ├── dsp/                       EQ models, ReplayGain & preset import
    ├── formats/                   WAV float, AIFF & DSD readers
    ├── forensics/                 FLAC parser, STFT & duplicate checks
    ├── library/                   Indexing, folders & playlists
    ├── playback/                  Service, Signal Path & sleep timer
    ├── updater/                   GitHub Releases updater & SHA-256 check
    └── ui/                        Compose screens, sheets & themes
```

</details>

## Contributing & Community

Found a bug, edge-case audio file, or USB DAC quirk? [Open an Issue](https://github.com/Clash-Projects/acoustiq/issues) or join us:

- **Discord:** [Join Clash Projects](https://discord.gg/DmyM2p2fMe)
- **Telegram:** [@clashprojects](https://t.me/clashprojects)
- **License:** [GNU General Public License v3.0](LICENSE)
