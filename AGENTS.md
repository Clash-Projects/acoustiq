# AcoustiQ Workspace Rules

## 1. UI & Engineering Constitution
- Always read and obey `docs/ui-invariants.md` (under `mobile_app/`) before designing or editing any UI.
- **Stack:** Native Android (**Kotlin + Jetpack Compose + Material 3 + C++/Oboe 1.11.2**) on `main` (use feature branches for work in progress).
- **Zero Emojis, Zero AI-Copy, Zero Redundant Icons, Zero Rival Names:** Never put emojis, marketing copy, redundant icons, or external/rival app names anywhere in app UI, code, comments, assets, or commit messages.
- **Two Looks Only:** AGSL Liquid Glass on floating chrome only (API 33+); flat, zero-blur lists (`BackdropFilter` banned in scrollable lists) and pure solid canvas when `Liquid Glass = OFF`.
- **Navigation:** Slim 3-tab dock (`Home · Library · Inspect`) + top-right `Settings`. `Inspect` holds `Track | Audit | Duplicates`.

## 2. Code Quality & Performance Discipline
- **900-Line File Cap:** Keep Kotlin files modular and under ~900 lines (split state, UI components, and screens cleanly).
- **Rewrite, Don't Patch:** Replace tangled functions cleanly and delete dead code, unused imports, and duplicate handlers instead of stacking extra `if` workarounds.
- **One Helper, No Speculative Toggles:** Share common helpers instead of copy-pasting logic, and never add a setting or toggle just to work around a bug.
- **Short *Why* Comments:** Use brief 1-line comments explaining *why* a guard or behavior exists; avoid verbose multi-line boilerplate comments.
- **Smoothness & Zero-Recomposition Checks:** Read frame clocks, drag offsets, and shader uniforms in `draw`/`graphicsLayer` blocks rather than composition, downscale heavy ambient backdrops, warm up heavy sheets before springing, and verify scroll/animation smoothness before calling UI work done.

## 3. Phase Reality & Expectation Protocol (Anti-Scope-Drift)
- **2-Level Planning:** Follow the Master Roadmap phases in order; write a detailed file-level micro-plan only for the phase about to start.
- **Mandatory "Phase Reality Card" after every phase build:**
  1. **Test ONLY This:** Exact features/screens implemented in the current phase.
  2. **Expected Missing:** Explicit list of future-phase features not yet built (so they are not mistaken for bugs).
  3. **Pass Criteria:** 3–5 concrete checks required to approve and commit this phase.
- **Roadmap Cross-Check Guard:** When the user asks about a missing feature, check the roadmap first. If it belongs to a later phase, state which phase delivers it and redirect focus to testing the current phase's implemented scope.

## 4. Verification & Commit Gate
- Every phase requires:
  1. Passing unit/build checks (`./gradlew :app:testDebugUnitTest`, `./gradlew assembleDebug`).
  2. **Cloud CI Builds (Blacksmith):** This repo runs on Blacksmith runners (`.github/workflows/build.yml`). Prefer Blacksmith CI for building test and release APKs instead of slow local builds (use Debug builds for quick test APKs, and Release/`R8` only for `nightly` or `v*` releases).
  3. Real-device testing on **at least one real Android device (tablet + phone when possible)** — explicitly note anything not yet verified on a device.
  4. Explicit **User Review & Approval** before `git commit` & `git push`.
- **Human Commit Messages:** Use short prefixes only (`fix:`, `feat:`, `ci:`, `docs:`, `chore:`, `test:`, `refactor:`) with no `(scope)` or `Phase X` tags. Write lowercase plain English after the colon, under ~65 characters, describing the main change in one simple phrase. Don't stuff comma-separated lists into the title—put extra details in the commit body (or split unrelated changes into separate commits).
