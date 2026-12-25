<div align="center">

<img src="screenshots/hero_banner.png" width="100%" alt="AcoustiQ: Lossless Audio Inspector and Player for Android" />

<br />

<sub>A free, open-source music player and audio checker for Android. 100% offline.</sub>

<p>
  <a href="https://github.com/Clash-Projects/acoustiq/releases/latest"><img src="https://shieldcn.dev/github/release/Clash-Projects/acoustiq.svg?mode=dark&radius=8&font=geist&split=true&height=28&fontSize=13&labelColor=0d1117&labelTextColor=9ca3af&color=1c2128&valueColor=22d3ee&logoColor=22d3ee" alt="Latest Release" /></a>
  <a href="https://github.com/Clash-Projects/acoustiq/releases"><img src="https://shieldcn.dev/github/downloads/Clash-Projects/acoustiq.svg?mode=dark&radius=8&font=geist&split=true&height=28&fontSize=13&labelColor=0d1117&labelTextColor=9ca3af&color=1c2128&valueColor=34d399&logoColor=34d399" alt="Total Downloads" /></a>
  <a href="https://github.com/Clash-Projects/acoustiq/stargazers"><img src="https://shieldcn.dev/github/stars/Clash-Projects/acoustiq.svg?mode=dark&radius=8&font=geist&split=true&height=28&fontSize=13&labelColor=0d1117&labelTextColor=9ca3af&color=1c2128&valueColor=fbbf24&logoColor=fbbf24" alt="Stars" /></a>
  <a href="#download"><img src="https://shieldcn.dev/badge/Android-8.0%2B-1c2128.svg?mode=dark&radius=8&font=geist&split=true&height=28&fontSize=13&labelColor=0d1117&labelTextColor=9ca3af&color=1c2128&valueColor=e5e7eb&logo=android&logoColor=34d399" alt="Android 8.0+" /></a>
</p>

<p>
  <a href="https://github.com/Clash-Projects/acoustiq/releases/latest"><img src="https://shieldcn.dev/badge/Download%20APK-Latest%20Release-059669.svg?mode=dark&radius=8&font=geist&split=true&height=30&fontSize=13&labelColor=0d1117&labelTextColor=f3f4f6&color=059669&valueColor=0d1117&logo=android&logoColor=10b981" alt="Download Latest APK" /></a>
  &nbsp;
  <a href="https://discord.gg/DmyM2p2fMe"><img src="https://shieldcn.dev/badge/Discord-Join%20Community-1c2128.svg?mode=dark&radius=8&font=geist&split=true&height=30&fontSize=13&labelColor=0d1117&labelTextColor=f3f4f6&color=1c2128&valueColor=a5b4fc&logo=discord&logoColor=818cf8" alt="Discord Community" /></a>
</p>

</div>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/divider-dark.svg" />
    <img src="assets/readme/divider-light.svg" alt="" width="100%" />
  </picture>
</p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/flow-dark.svg" />
    <img src="assets/readme/flow-light.svg" alt="Decode, Measure, Verdict" width="100%" />
  </picture>
</p>

## Features

<table>
  <tr>
    <td width="50%" valign="top">
      <img src="assets/readme/feat-inspect.svg" width="42" alt="" /><br />
      <strong>Check your files</strong><br />
      Inspect frequency graphs and full-track FLAC checksums to catch suspicious or upscaled tracks.<br /><br />
      <code>Spectrogram</code> <code>FLAC MD5</code> <code>Audit</code>
    </td>
    <td width="50%" valign="top">
      <img src="assets/readme/feat-duplicates.svg" width="42" alt="" /><br />
      <strong>Clean up duplicates</strong><br />
      Scan your library in bulk and compare duplicate copies side by side before deleting anything.<br /><br />
      <code>Batch scan</code> <code>Side by side</code> <code>Safe delete</code>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <img src="assets/readme/feat-playback.svg" width="42" alt="" /><br />
      <strong>Play local music</strong><br />
      Works 100% offline with folders, per-folder hide/show toggles, M3U import, and optional keep-playing when closed.<br /><br />
      <code>FLAC</code> <code>WAV</code> <code>ALAC</code> <code>DSD</code> <code>M3U</code>
    </td>
    <td width="50%" valign="top">
      <img src="assets/readme/feat-eq.svg" width="42" alt="" /><br />
      <strong>Tune your sound</strong><br />
      10-band equalizer with separate profiles for Speaker, Wired, Bluetooth, and direct USB DAC playback.<br /><br />
      <code>10-band EQ</code> <code>AutoEQ</code> <code>USB DAC</code>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <img src="assets/readme/feat-lyrics.svg" width="42" alt="" /><br />
      <strong>Synced lyrics</strong><br />
      Reads local lyric files and embedded tags with word and line highlights plus sync offset controls.<br /><br />
      <code>LRC</code> <code>ELRC</code> <code>SRT</code> <code>TTML</code>
    </td>
    <td width="50%" valign="top">
      <img src="assets/readme/feat-theme.svg" width="42" alt="" /><br />
      <strong>Looks your way</strong><br />
      Switch between Liquid Glass (Android 13+) and flat Matte mode, with Artwork, Black, or White player backgrounds.<br /><br />
      <code>Liquid Glass</code> <code>Matte</code> <code>Phone &amp; Tablet</code>
    </td>
  </tr>
</table>

<details>
<summary>Full specs &amp; audio details</summary>

- **Formats:** FLAC, WAV (including 32-bit float), ALAC, AIFF/AIFC, MP3, M4A, AAC, OPUS, OGG, and DSD (`.dsf`/`.dff`).
- **Inspection:** Spectrograms, evidence-based cutoff checks, dynamic range, loudness, and full-track decoded FLAC MD5 verification.
- **Library:** Per-folder hide/show toggles (exact parent folder, with a 1-tap `Show all` reset) and M3U playlist import.
- **Audio controls:** Auto Preamp, AutoEQ (`.txt`) and `.fac` preset import/export, ReplayGain volume leveling, headphone crossfeed, peak limiter, and dither.
- **Signal Path:** Labels `Bit-Perfect` only when a USB DAC runs at the track's exact rate with verified USB hardware volume, no DSP, and no software scaling.
- **Updates & logs:** On-demand GitHub Releases updater (Stable / Nightly) that blocks installs if the `.sha256` checksum is missing or invalid, plus a Debug Logs viewer in `Settings -> About`.
- **Lyrics:** LRC, Enhanced LRC, SRT, TTML, and embedded tags, with sync offset adjustment and lyric or cover export.

</details>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/divider-dark.svg" />
    <img src="assets/readme/divider-light.svg" alt="" width="100%" />
  </picture>
</p>

## Screenshots

<table>
  <tr>
    <td width="33%" align="center"><img src="screenshots/01_now_playing.png" width="100%" alt="Now Playing" /></td>
    <td width="33%" align="center"><img src="screenshots/02_equalizer_sheet.png" width="100%" alt="Equalizer" /></td>
    <td width="33%" align="center"><img src="screenshots/03_inspect_track.png" width="100%" alt="Track Inspector" /></td>
  </tr>
</table>

<details>
<summary>More screenshots</summary>
<br />
<table>
  <tr>
    <td width="33%" align="center"><img src="screenshots/04_home.png" width="100%" alt="Home" /></td>
    <td width="33%" align="center"><img src="screenshots/05_synced_lyrics.png" width="100%" alt="Synced Lyrics" /></td>
    <td width="33%" align="center"><img src="screenshots/06_audit.png" width="100%" alt="Audit" /></td>
  </tr>
  <tr>
    <td width="33%" align="center"><img src="screenshots/07_duplicates.png" width="100%" alt="Duplicates" /></td>
    <td width="33%" align="center"><img src="screenshots/08_compare_copies.png" width="100%" alt="Compare Copies" /></td>
    <td width="33%" align="center"><img src="screenshots/09_signal_path.png" width="100%" alt="Signal Path" /></td>
  </tr>
  <tr>
    <td width="33%" align="center"><img src="screenshots/10_settings.png" width="100%" alt="Settings" /></td>
    <td width="33%"></td>
    <td width="33%"></td>
  </tr>
</table>
</details>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/divider-dark.svg" />
    <img src="assets/readme/divider-light.svg" alt="" width="100%" />
  </picture>
</p>

## Download

1. Grab `AcoustiQ.apk` from [GitHub Releases](https://github.com/Clash-Projects/acoustiq/releases/latest) (Android 8.0+).
2. Allow audio/storage access so AcoustiQ can find your local music.
3. *(Optional)* Verify the APK with the `.sha256` file from the same release (`sha256sum -c AcoustiQ.apk.sha256`).

> [!NOTE]
> Upgrading from an old preview build and seeing *"Package conflicts with an existing package"*? Uninstall the preview first, then install the latest release.

## Privacy

Everything stays on your device. No account, no ads, no trackers.

- **Storage / Audio:** Required to read your music folders and delete duplicates you choose.
- **Bluetooth (Optional):** Shows connected Bluetooth headphone names (Android 12+).
- **USB Host (Optional):** Sends audio directly to an external USB DAC.
- **Internet (Optional):** Used only when you check for or download updates from GitHub.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/divider-dark.svg" />
    <img src="assets/readme/divider-light.svg" alt="" width="100%" />
  </picture>
</p>

## FAQ

<details>
<summary><strong>Why did my 24-bit / 96 kHz FLAC score low?</strong></summary>

Renaming a compressed MP3 to `.flac` doesn't add the missing frequencies back — it just makes the file bigger. AcoustiQ checks the actual audio spectrum and flags what's missing.

</details>

<details>
<summary><strong>Why does Signal Path not say Bit-Perfect?</strong></summary>

Phone speakers, headphone jacks, and Bluetooth go through Android's audio mixer. `Bit-Perfect` only appears when a USB DAC runs at the track's exact clock rate with verified USB hardware volume, no DSP, and no software scaling.

</details>

<details>
<summary><strong>What happens if I turn on the Equalizer with a USB DAC?</strong></summary>

AcoustiQ protects Bit-Perfect playback by default and asks before turning on processing for the USB DAC profile.

</details>

<details>
<summary><strong>Does turning off Liquid Glass help battery life?</strong></summary>

Yes. Matte mode turns off live blur shaders on floating bars and menus, which saves GPU work and feels snappier on older phones.

</details>

<details>
<summary><strong>Can I stream music or log in with an account?</strong></summary>

No — and that's on purpose. Your files, your phone, zero accounts, zero monthly fees.

</details>

<details>
<summary><strong>Will catching a fake FLAC automatically make it sound better?</strong></summary>

Sadly no. Physics still wins. It just helps you stop wasting storage on bloated MP3s wearing a FLAC costume.

</details>

## Build from Source

<details>
<summary>Build commands &amp; requirements</summary>

Requires **Android Studio / JDK 17**, **Android SDK** (`minSdk 26`, `targetSdk 35`), **NDK** `28.2.13676358`, and **CMake** `3.22.1`.

```bash
git clone https://github.com/Clash-Projects/acoustiq.git
cd acoustiq
./gradlew :app:testDebugUnitTest assembleDebug
./gradlew assembleRelease
```

See [CONTRIBUTING.md](CONTRIBUTING.md) for bug report details and repo guidelines.

</details>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/divider-dark.svg" />
    <img src="assets/readme/divider-light.svg" alt="" width="100%" />
  </picture>
</p>

<p align="center">
  <a href="https://github.com/Clash-Projects/acoustiq/issues">Issues</a> ·
  <a href="https://t.me/clashprojects">Telegram</a> ·
  <a href="CONTRIBUTING.md">Contributing</a> ·
  <a href="LICENSE">GPL-3.0</a>
</p>
