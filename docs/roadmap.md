# AcoustiQ Native (`remaster-native`) Roadmap

> **Stack:** Native Android (Kotlin, Jetpack Compose, Material 3, C++ / Oboe 1.11.2, `minSdk 26`, `targetSdk 35`)
> **Design & Copy Rules:** Plain, everyday English across UI, docs, and commits. Normal Title Case for headings and Sentence case for buttons and menus (zero unnecessary ALL CAPS, sci-fi buzzwords, emojis, em dashes, or external app names). Two looks only: Liquid Glass on floating chrome, and flat zero-blur surfaces for lists and Matte mode.
> **Planning Rule:** This roadmap sets the order and scope for Phases 0 to 8. Detailed file-level plans are written right before starting each phase.

---

## Completed Phases (Phases 0 to 3 & Sprints `4P-1` to `4P-3`)

- **Phase 0 (`280224d`: Foundation & Core Audio Engine):** Set up the native Kotlin and Compose project on `remaster-native`, upgraded Oboe to `1.11.2`, and wired the C++ audio stream, USB DAC driver, hardware volume, and native APK installer bridge.
- **Phase 1 (`2ee4638`: Library Indexer & Forensic Engine):** Added automatic multi-format local indexing (`FLAC`, `WAV`, `ALAC`, `AIFF`, `MP3`, `M4A`, `AAC`, `OPUS`, `OGG`, `DSF`/`DFF`), folder tree builder, playlist database, and pure-Kotlin FLAC parser, spectrogram (`STFT`) cutoff detector, and duplicate detector.
- **Phase 2 (`f209045`: Background Playback & Signal Path):** Added foreground `PlaybackService`, lockscreen and Bluetooth media controls, audio focus handling, silent speaker keep-alive (stops battery savers from killing USB Direct playback), USB DAC monitor, and honest 3-tier `SignalPath` evaluation.
- **Phase 3 (`265d987`: Themes & Floating Chrome):** Built the 3-tab bottom dock (`Home`, `Library`, `Inspect`), top-right `Settings` icon, mini-player, Light/Dark/AMOLED/Braun/Monochrome themes, and Liquid Glass vs. Matte mode.
- **Sprint `4P-1` (Typography, Icons & Player Surface):** Bundled `Google Sans Flex`, built custom geometric icons, added the soft artwork-tinted player background, smooth swipe-down dismiss, and balanced player controls.
- **Sprint `4P-2` (`f29c223`, `f7209a2`: Lyrics & Motion):** Built multi-format lyrics parsing (`LRC`, `Enhanced LRC`, `SRT`, `TTML`, and embedded tags), 60fps word and line karaoke sweep, 3-dot interlude waves, fullscreen controls, `±ms` lyrics sync offset, quality badges, and calm lyrics settings.
- **Sprint `4P-3` (`1fd6f19`: Home, Library & Lists):** Fixed Home tile clipping, added the compact `Quick Picks` shelf, made track rows fit phone and tablet cleanly, added drag-to-reorder in queues and playlists, filtered empty folders, added volume labels (`Internal Storage`, `SD Card`, `USB OTG`), added the pan-zoom image cropper, and verified empty-input / no-change guards on playlist and artist dialogs.

---

## Current Sprint: `4P-4` (Original Signal Path, Dual Menus, Shuffle Fix & Sleep Timer)

No Kotlin or C++ code starts until the file-level plan is approved, and all changes require passing unit tests plus Phone and Acer Tablet testing.

1. **Tap vs. Hold Menus (`AnchoredFrostMenu` & `HeldContextMenu`):**
   - Tapping `⋮` on a track row, playlist header, or top-right of Now Playing (and tapping `Sort` in Library) opens a compact frosted menu anchored right next to that button (solid matte when Liquid Glass is off).
   - Long-pressing (or right-clicking) a song, album, artist, playlist, or Quick Pick item lifts that item over a dimmed blur with 2 quick action cards at the top (`Play next`, `Add to queue` or `Inspect`) and clean hairline-separated rows below.
2. **Original Signal Path & Audio Output Redesign:**
   - Replace cloned popup titles and layouts with AcoustiQ's own clean design and wording.
   - **Signal Path:** Show a clear top verdict strip (`Bit-Exact`, `Direct HAL`, or `System Mixer`) beside a `Source -> Output` summary, followed by a connected stage chain (`Source`, `Decoder`, `Bit Check`, `Resampler`, `DSP`, `Output`) with aligned numbers, a collapsible **`Bit Depth Check`** card (replacing `"Live PCM Bit X-Ray"`), live USB DAC rate/bit-depth/gain stats, and a shortcut to `Inspect` the track.
   - **Audio Output & Bluetooth Sync:** Put volume and USB DAC hardware gain clearly alongside selectable output routes and a compact `Signal Path` footer chip. Add short retry refreshes on headphone and Bluetooth connect/disconnect events (plus the Android 12+ Bluetooth name permission prompt) so device names and active routes stay up to date.
3. **Plain Naming & Capitalization Cleanup:**
   - Replace unnecessary `ALL CAPS` headings (`QUICK PICKS`, `RECENTLY ADDED`, `NOW PLAYING`, `THEME`, `ALBUMS`, `TRACKS`, etc.) with clean Title Case and Sentence case.
   - Keep short caps only for real format or hardware codes (`FLAC`, `MP3`, `USB`, `DAC`, `AMOLED`).
   - Keep standard technical audio terms inside inspection screens where listeners expect detail, and plain everyday words everywhere else.
4. **Queue Dimming & Shuffle Clarity:**
   - Calibrate the dim scrim behind the queue sheet, match the frosted or matte surface look, and show the real upcoming shuffled order when Shuffle is on.
5. **App-Wide Shuffle Fix:**
   - Fix the queue bug where tapping `Shuffle` on Albums, Artists, Folders, Playlists, Liked Songs, or Daily Mix always starts on track `#0` instead of picking a random starting track.
6. **Home Top Row Cleanup:**
   - Remove the duplicate `Folders` shortcut at the top of Home (since Folders lives in Library) and keep 2 equal music cards: `Liked` and `Daily Mix`.
7. **Sleep Timer:**
   - Add a drift-free timer (using Android's `elapsedRealtime` clock so sleeping the screen stays accurate), a smooth 4-second volume fade-out before pausing, an `"End of track"` option, access from the anchored `⋮` menu in Now Playing, and a small live countdown badge when running.
8. **Notification Like & Repeat Sync:**
   - Give `Repeat Off`, `Repeat All`, and `Repeat One` distinct icons in the Android media notification, and keep the `Like` heart synced across the active queue so skipping tracks never flips it back.
9. **Basic Mouse & Pointer Support:**
   - Support right-click to open the lifted hold menu, hover highlights with a hand cursor on clickable items, and mouse-wheel scrolling on horizontal Home shelves.

---

## Post-`4P-4` Polish (Motion, Recommendations, DAC Volume & Hygiene)

A focused polish and engine tuning pass right before Phase 5:

- **Navigation Pill Stretch & Anti-Banding Grain:** Add an elastic lead/trail spring when switching tabs on the bottom dock, and add subtle fine noise grain on dark frosted chrome so gradients stay smooth without color bands.
- **Smoother Clock, Sheet Warmup & GPU Savings:** Smooth out player position updates between playback ticks for 60fps scrubbers and lyrics, pre-warm heavy sheets like Now Playing for 1 to 2 frames before springing open, and render the player artwork backdrop at quarter resolution at 30fps.
- **Hardware Volume Keys for USB DAC:** Wire Android's physical volume buttons directly to the USB DAC hardware gain control when USB Direct is active.
- **Offline Recommendations V2 (`B5`) & Faster Indexing:** Add a `Forgotten Gems` shelf on Home, daily-seeded mix variety (so `Daily Mix` rotates instead of repeating `Quick Picks`), smooth 14-day play history decay, a 3 early-skip artist cooldown, and faster `O(N)` (single-pass) library lookups.
- **Speed-Testing Build Types & Code Hygiene:** Add `fast` and `profileable` build variants so animation smoothness is always tested at real release speed, and remove leftover external app names from older backend comments and class names.

---

## Phase 5: `Inspect` Hub, `Settings` & In-App Updater UI

Rebuild the forensic tools and full settings cleanly with zero card bloat or scroll lag.

- **`Inspect` Hub (`Track` | `Audit` | `Duplicates` segmented switcher + top-right `Settings`):**
  - **`Track`:** In-App Picker (`Search Library`, `Browse Folders`, `System Files`), custom `Canvas` STFT spectrogram (frequency-over-time graph), cutoff frequency verdict, clean 2-column telemetry ledger, `MD5` (file integrity checksum) verification, and artwork/lyrics (`.lrc`) export.
  - **`Audit`:** Mixed-format scope banner (e.g., `"92 lossless checked, 48 lossy skipped"`), compact summary strip, filter chips (`All`, `Genuine`, `Suspicious`, `Fake`), flat track rows with subtle status dots, and a clean detail / quarantine / delete sheet.
  - **`Duplicates`:** Grouped duplicate sets with a clean side-by-side comparison table and safe cleanup (zero nested colored box clutter).
- **`Settings` (All 5 Flat Groups, reached from top-right gear icon):**
  1. **Library & Folders:** Scan paths, rescan trigger, and automatic folder-watcher toggle.
  2. **Audio & USB DAC:** USB Direct preferences, exclusive output options, and playback behavior.
  3. **Appearance:** Theme, Accent, Liquid Glass toggle, and `Aa` font previews rendered in each real font.
  4. **Updates:** Release channel toggle (Stable vs. Nightly), manual update check, skip version, and live download/install status.
  5. **About:** App version, license details, Discord community link, and playback diagnostics.
- **In-App Updater UI:**
  - Connect the existing native `PackageInstaller` and SHA-256 verifier (`AppInstallerBridge` and `UpdateInstallReceiver`) to a native Kotlin/Compose UI: silent startup update check, formatted Markdown release notes, live download progress bar with cancel/retry, `"Allow from this source"` permission guidance, and dismissible update banners in `Inspect` and `Settings`.

---

## Phase 6: Audio DSP & Extra Formats

Deliver a complete audiophile DSP suite on top of Oboe `1.11.2`, with unit-tested math and honest hardware routing.

- **10-Band Parametric EQ & Frequency Curve:** Native C++ biquad filter bank with automatic preamp headroom protection and an interactive Compose frequency response curve.
- **AutoEQ & `.fac` Preset Import + Per-Output Profiles:** Import headphone AutoEQ and `.fac` preset files, and store separate EQ profiles per output route (Speaker, Wired, Bluetooth, USB DAC).
- **`ReplayGain` Loudness Normalization:** Read `TXXX`, `R128`, `RVA2`, and iTunes SoundCheck tags with Track/Album fallback so volume stays consistent across albums.
- **Headphone Crossfeed:** `BS2B`, `Chu Moy`, `Jan Meier`, and Speaker-Angle presets (blends tiny left/right timing and level cues so headphones feel more natural like room speakers).
- **Dithering & True-Peak Limiter:** Clean `TPDF` / noise-shaping dither (smooths bit-depth conversion without harsh distortion) and a `-0.3 dBFS` true-peak limiter (prevents digital clipping).
- **Extra Native Formats:** Native `.dsf` / `.dff` DSD-to-PCM decimator (plays 1-bit DSD audio smoothly), `AIFF` extractor, and `0xFFFE` 32-bit Float WAV support.
- **Automatic Bit-Perfect Bypass Guard:** Automatically bypasses all EQ, Crossfeed, ReplayGain, and DSP whenever `USB Direct (Bit-Perfect)` is active unless the user explicitly enables DSP.

---

## Phase 7: Final QA, APK Shrink & `v1.0.0` Release

Ship a fast, compact, verified `v1.0.0` release.

- **Full Phone & Tablet Regression:** Test all screens across Phone and Acer Tablet (`Liquid Glass` on and off, Light/Dark/AMOLED/Braun/Monochrome, cold start, and in-app OTA update flow).
- **`R8` Release Shrink & Signing:** Enable `R8` (Android's code and resource optimizer) to produce a small (~12 to 18 MB) signed release APK.
- **Final USB DAC Check:** Run a final release-candidate playback and signal-path check on real USB DAC hardware.
- **Merge & Release:** Merge `remaster-native` into `main` and publish the **`v1.0.0`** GitHub Release.

---

## Phase 8: Companion Surfaces (Post-`v1.0.0`)

- Home screen widgets (Now Playing and Library shortcuts).
- Android Auto support.
- Casting (Chromecast / network playback).
- Local settings, playlist, and stats backup/restore.
