# AcoustiQ UI Invariants — Do Not Violate

> **Purpose:** Engineering and design rules for **AcoustiQ Remastered** (Native Kotlin + Jetpack Compose + Material 3 + C++/Oboe, Android Phone & Tablet).  
> Adapted from `Tryptify`'s `ui-invariants.md` discipline, `Veyl`'s zero-lag studio rows, `Clashplayer`'s editorial restraint, and `LastWave`'s adaptive layout — calibrated specifically against the real bugs and performance bottlenecks audited in the legacy Flutter app (`135` `GlassSurface` blur calls, Matte mode regressions, bottom-chrome clipping, and cluttered cards).  
>
> **Rule:** None of this is casual preference. If a UI change compiles and passes unit tests yet breaks an invariant below, **the change is wrong**.

---

## 1. Two Looks Only — Never a Third

The app has **exactly two visual modes** (`appState.isLiquidGlass`):
1. **Liquid Glass (Chrome Only):** Real backdrop blur + subtle specular rim — reserved **exclusively for floating chrome** (bottom navigation dock, mini-player, floating search pill, active overlay sheets, and player glass controls).
2. **Flat / Material Surface (Lists & Matte Mode):** Clean solid/tonal surfaces (`Color` fill, hairline divider where needed, **zero `BackdropFilter`**, **zero fake gloss gradients**, **zero thick outer borders**).

### Why This Exists (What Went Wrong Before)
- Previously, `GlassSurface` was called **135 times** across `audit_screen.dart` (28), `duplicates_screen.dart` (44), `inspect_screen.dart` (16), `settings_screen.dart` (9), and every `ExpressiveGroupRow`. Every scrollable card ran `BackdropFilter(sigma: 20)` + `ClipRRect` + specular gradients on every scroll frame — the #1 cause of scroll lag and jank.
- When **Liquid Glass = OFF** (Matte Mode), `AmbientWallpaperView` still painted a busy wallpaper behind opaque `#1E2228` boxes with harsh `0x28FFFFFF` borders (`glass_surface.dart`), creating an ugly "floating grey boxes on wallpaper" third look.

### Non-Negotiable Rules
- **ZERO `BackdropFilter` (`GlassSurface` / `GlassCard` blur) inside scrollable lists, track rows, settings rows, or nested card stacks.**
- **When `Liquid Glass = OFF`:**
  - `AmbientWallpaperView` MUST fall back to a **pure, calm solid canvas** (`#000000` AMOLED / `#12161A` Graphite / `#F2F4F7` Light) — never a busy photographic wallpaper behind opaque bordered boxes.
  - Bottom dock and mini-player become **clean flat/tonal Material surfaces** (no fake glass rim/sheen, no heavy outer drop shadow).
- **Dialogs are always opaque** (`surfaceHigh` / `lightSurface` at 100% alpha). A dialog is a separate modal layer and must never let list text bleed through behind it.

---

## 2. Floating Bottom Chrome, Thin Dock & Calibrated Insets

### Navigation & Settings Placement
- **Settings does NOT belong in the bottom dock.** Settings is a low-frequency destination and must live in a **top-right `Settings` icon** on top-level screens (`Home`, `Library`, `Inspect`), keeping the bottom dock strictly for the 3 primary tabs: **`Home` · `Library` · `Inspect`** (with optional round `Search` button beside the pill).
- **`Inspect` Hub:** Houses `Track` (STFT Spectrogram & Cutoff) · `Audit` (Batch Integrity) · `Duplicates` under one clean segmented switcher.
- Every top-level page's header must keep Settings reachable in 1 tap.

### Dock & Custom Chrome (`50–52 dp`)
- Build **bespoke Compose `Canvas`/`Layout` components** (custom slim floating dock, custom mini-player, custom tactile seekbar/scrubber, custom STFT spectrogram) rather than bulky stock widgets.
- **AGSL `RuntimeShader` Liquid Glass** runs on Android 13+ (API 33+) when `Liquid Glass = ON`; Android 8–12 and `Liquid Glass = OFF` fall back automatically to crisp **Flat / Material 3 tonal chrome**.
- The old `62.0 dp` tall × `319.0 dp` wide dock + heavy margins felt bulky and consumed too much vertical viewport.
- **Target dock height:** **`50–52 dp`** compact floating capsule with tight concentric inner padding (`3 dp`) and restrained horizontal footprint.
- **Mini-Player + Dock harmony:** `AudiophileMiniPlayer` must stay slim (`52–56 dp`), share the exact same chrome material (`Liquid Glass` or `Flat Tonal`) as the dock, and sit cleanly above it without stacking thick borders between them.

### Bottom Inset Rule (`BottomChromeInset`)
- **Never hardcode magic bottom padding like `96.dp`.** In the pre-remaster `Inspect` screen, `Verify Audio Integrity` clipped directly behind the Mini-Player + Dock.
- Every scrollable screen must pad its bottom using a **single shared `bottomChromeInset(context)` helper** calculated from:
  `safeBottomPadding + dockHeight + (hasActiveMiniPlayer ? miniPlayerHeight + gap : 0) + breathingRoom (16dp)`.
- On full-screen routes without the dock/mini-player (`NowPlayingScreen`, modal sheets), `bottomChromeInset` excludes them so there is no dead strip at the bottom.

---

## 3. List Rows — Zero Lag, Zero Overflow, Zero Badge Soup

All track lists (`Library`, `Audit`, `Search`, `Queue`, `Album/Artist Detail`, `Duplicates`) obey `Veyl` + `Tryptify` list invariants:
- **Flat Surface Only:** Rows sit directly on the canvas or a flat `materialSurface` with a subtle `1px` hairline divider (`darkHairline` / `lightHairline`) — **never** individual floating glass cards or heavy rounded boxes per song.
- **Uniform Shared Row Height:** Every standard song row uses one consistent height (derived cleanly from typography + `48dp+` minimum tap target) so scrolling reads as an even, predictable column.
- **Strict Single-Line Truncation:**
  - Title: `maxLines: 1`, `overflow: TextOverflow.ellipsis`, wrapped in `Expanded` / `Flexible`.
  - Subtitle (`Artist · Album` or folder path): `maxLines: 1`, `overflow: TextOverflow.ellipsis`.
  - **Zero horizontal text overflow or multi-line jumping** on any screen width.
- **Information Budget Per Row (Max 4 Elements):**
  1. Leading `44–48dp` squircle artwork (or clean track index inside Album detail).
  2. Title + 1-line Subtitle.
  3. **At most ONE crisp mono spec/status token** on the trailing side (e.g. `FLAC · 24/96`, `MP3 · 320k`, or `99%` verified mark in Audit) — never 3–4 stacked pills.
  4. Compact `⋮` context menu trigger (or active playing bars when playing).
- **Progressive Disclosure:** Full codec telemetry, MD5 hash, cutoff verdict, file path, and secondary actions (*Play Next*, *Add to Playlist*, *Inspect Spectrum*, *Verify Integrity*) belong in a **clean Bottom Sheet**, never crammed onto the list row.

---

## 4. Typography & Visual Hierarchy

- **Two Weights Apart (`SemiBold` Title over `Regular` Subtitle):**
  - Section & Row Titles use `FontWeight.w600` (`SemiBold`).
  - Descriptions, metadata, and subtitles use `FontWeight.w400` (`Regular`) in `subTextColor`.
  - Do not force `w800`/`w900` Bold on every heading or card label — reserve heavier weight strictly for top-level screen titles and large numeric telemetry readouts.
- **Mono for Technical Telemetry Only:** Live-ticking timers, MD5 hashes, and numeric Audio X-Ray dB readouts use monospace (`tabularFigures`) so numbers never jitter while updating. General UI badges, track specs, folder paths, and dialog percentages use `Google Sans Flex` with `tnum` (`fontFeatureSettings = "tnum"`).
- **Zero Teleportation / Zero Flash-Pop (Motion Invariant):** Whenever an existing UI element changes alignment/slot, enters/exits, or swaps with another control, animate the transition smoothly (progress-driven alpha/scale/slide, `AnimatedVisibility`, or `animateDpAsState`). Never switch layout `Arrangement` or toggle nested visibility on a raw boolean mid-transition.
- **Zero Emojis, Zero AI-Copy, Zero Redundant Icons:**
  - **Zero emojis anywhere in app UI** (no emojis in titles, cards, buttons, snackbars, or dialogs).
  - **Zero AI-ish marketing copy** (no promo feature cards on empty states, no inflated buzzwords — crisp, direct labels like `FLAC · 24/96`, `USB Direct`, `AAudio Mixer`).
  - **Zero redundant SVGs or gimmicky icons** (never map Apple logo to `SF Pro` or lightning bolts to fonts — render an actual **`Aa` specimen** in that font).
  - Empty states show **one clear primary action** (plus in-app picker with `"System Files"` fallback), never repeating the same folder trigger 3–4 times.

---

## 5. Honest Signal Path & Multi-Format Clarity

AcoustiQ indexes **all local audio formats** (`.flac`, `.wav`, `.alac`, `.aiff`, `.mp3`, `.m4a`, `.aac`, `.opus`, `.ogg`, `.dsf`/`.dff`) for playback, while keeping forensic guarantees 100% honest:
- **Never Claim `Bit-Perfect` Unless Actually Bit-Perfect:**
  - If playback routes through Android's shared mixer (`AAudio` / `AudioTrack`), label it honestly (`AAudio · 24/48` or `Mixer`), **never** *"Bit-Perfect Output"*.
  - Reserve `USB DIRECT` / `BIT-PERFECT` (emerald dot) strictly when `LastWaveUsbOutput` opens a verified UAC clock-matched stream (`isBitPerfect == true`).
- **Clear Format & Authenticity Cues While Playing:**
  - **Verified Lossless:** e.g. `FLAC · 24/96 · AAudio` (or `USB DIRECT` when active).
  - **Audited Fake / Upscaled Lossless:** subtle warning pill `FLAC · Upscaled (~16.6 kHz)` so the user knows immediately.
  - **Lossy (`MP3`/`AAC`/`Opus`):** plain neutral `MP3 · 320k · AAudio` (no hi-res glow/badge).
- **Audit Scope Transparency:** When scanning mixed folders for fake-FLAC auditing, explicitly show lossless vs skipped lossy counts (e.g. *"92 lossless audited · 48 lossy files skipped"*).

---

## 6. Contrast, Color & Glass Ink Discipline

- **Text on Glass / Dynamic Artwork Follows Surface Luminance:**
  - Any badge, button, or text sitting directly over album art or dark player canvas uses a dedicated dark scrim (`overArtScrim`) or `AppColors.getOnAccentColor(accent)` — never hardcoded theme light/dark assumptions.
  - In Monochrome accent (`#FFFFFF`), selected pills/CTAs must compute dark foreground ink (`#0F141C`) so white-on-white invisibility can never return.
- **Restrained Semantic Colors:**
  - `genuineEmerald` (`#00E676` / light `#0A7E3E`), `suspiciousAmber`, and `fakeCoral` are strictly for **audio verdict telemetry** — do not flood entire cards with thick green/red fill + thick green/red borders (e.g. keep `Duplicates` comparison rows clean with subtle status pills instead of double-nested colored boxes).
- **Dynamic Artwork Tinting (Player & Optional Subtle Tint):**
  - If dynamic artwork colors are applied outside `NowPlayingScreen`, clamp background wash to **<= 25% mix** toward the cover hue so light/dark polarity and WCAG AA text contrast never flip or strobe between tracks.

---

## 7. Adaptive Phone & Tablet Layout (`WindowSizeClass`)

AcoustiQ must treat **Acer Tablet (and wide screens)** as a first-class viewport, not a stretched phone column:
- **Breakpoints:**
  - `Compact (< 600dp)`: Standard phone single-column lists, 2-column Album grids.
  - `Medium (600dp–839dp)`: Constrained readable list width / 3-column Album & Artist grids.
  - `Expanded (>= 840dp)`: Multi-column grids + **side-by-side split layouts** (e.g. `Now Playing`: Artwork + Controls left, Synced Lyrics / Live Spectrum right; `Inspect`: Spectrum left, Key-Value Telemetry right).

---

## 8. Pre-Commit UI Verification Checklist

Before approving or committing any UI phase:
1. Check **both** `Liquid Glass = ON` and `Liquid Glass = OFF` (Matte) in **Dark, AMOLED, and Light** modes, plus **Monochrome** accent.
2. Verify **zero `BackdropFilter` inside scrolling lists** (`TrackListRow`, `Library`, `Audit`, `Duplicates`, `Settings`).
3. Verify **zero bottom clipping** behind Dock + Mini-Player (`bottomChromeInset`).
4. Verify **zero text overflow** on long song/artist/album/file paths across Phone & Acer Tablet (`./deploy.sh`).
5. Run `./gradlew :app:testDebugUnitTest assembleDebug` (`59+` unit tests + clean debug build).
