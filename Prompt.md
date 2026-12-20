# Prompt.md — Phased Execution Directive for Cartographer (v1 Trial)

You are building **Cartographer** (`com.cartographer.app`), a native Kotlin + Jetpack Compose Android drawing-trainer app for the **Samsung Galaxy Tab S10 Lite** (EMR S Pen, Portrait & Landscape), built headlessly on **Fedora Linux 45** with USB-C ADB deployment.

## Global Operating Rules (Apply to Every Phase)
1. **Execute ONE phase at a time.** Never start the next phase automatically.
2. **Scoped Reading (Save Tokens):** Read ONLY the spec files listed for the active phase plus `STATUS.md` (if it exists). Do not re-read unrelated source files or specs.
3. **Technical Baseline:**
   * `minSdk = 33`, `compileSdk = 36`, `targetSdk = 36` (install `platforms;android-36`, `build-tools;36.0.0`).
   * Use `androidx.ink` `1.0.0` (stable) + `androidx.input:input-motionprediction`.
   * Under **AGP 9.x**, use built-in Kotlin support—do **NOT** apply `org.jetbrains.kotlin.android`. If any library patch version fails to resolve on Google Maven, update `gradle/libs.versions.toml` to the latest compatible stable release and note it in `STATUS.md`.
4. **Hard UX Invariants:** Zero neon; parchment/sepia/sage/sienna palette only; no visible XP/streaks/percentages on default map or canvas (percentages ONLY inside top-right Pencil popover); only **one** faint dotted sage guide line (no text); 2-tap unexplored flow (*"Landmark unexplored"* → Field Note Card); `24dp` bezel safety inset on all HUD controls/docks/targets; full portrait + landscape support.
5. **Hard Asset Stop Rule:** NEVER download, scrape, generate, or fabricate external PNG art, SVG packs, TTF fonts, or OGG audio files. Every asset key from `Assets.md` must resolve cleanly through `LandmarkAssetRegistry.kt` / `AssetResolver.kt` with procedural Compose/AGSL/system fallbacks so dropping real files into `res/` later works with zero code changes.
6. **End-of-Phase Protocol (Mandatory):**
   * Verify build (`./gradlew assembleDebug` + `./gradlew testDebugUnitTest` when tests exist).
   * If Tab S10 Lite is attached (`adb devices`), install and launch:
     `./gradlew installDebug && adb shell am start -n com.cartographer.app/.MainActivity`
   * Update **`STATUS.md`** (strictly ≤ 35 lines: completed phases, resolved versions, key paths, next phase).
   * Print the exact **CHECKPOINT STOP** banner for that phase and **STOP immediately**.

---

## PHASE 0 — Environment Bootstrap & Complete Scaffolding
*Recommended runner: **Hydrogen** (`/effort medium`)*  
**Read only:** `Specs.md` (§1, §2, §8), `Assets.md` (§1).

1. Run idempotent Fedora 45 setup (install only missing packages: `java-21-openjdk-devel`, `android-tools`, `curl`, `unzip`; headless Android `cmdline-tools` under `$ANDROID_HOME`; accept licenses; install `platform-tools`, `platforms;android-36`, `build-tools;36.0.0`; Samsung USB udev rule `idVendor=="04e8"`). Do not install Android Studio.
2. Create the entire folder hierarchy upfront with `.gitkeep` placeholders:
   * `app/src/main/assets/guides/`
   * `app/src/main/res/drawable/`
   * `app/src/main/res/drawable-nodpi/`
   * `app/src/main/res/font/`
   * `app/src/main/res/raw/`
   * `art_source/icons/`, `art_source/textures/`, `art_source/landmarks/`, `art_source/audio/`
3. Scaffold Gradle Kotlin DSL (`settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, Gradle wrapper) and a minimal parchment-colored `MainActivity.kt`.
4. Verify `./gradlew assembleDebug` (and USB-C `installDebug` if connected) and write `STATUS.md`.

**CHECKPOINT STOP 0 — Print verbatim and STOP:**
> **PHASE 0 COMPLETE.** Stay on **Hydrogen (`/effort medium`)** (optional `/clear`), then run: `Continue Prompt.md — Phase 1`

---

## PHASE 1 — Theme, Data Layer, DAG Engine & Asset Registry
*Recommended runner: **Hydrogen** (`/effort medium`)*  
**Read only:** `STATUS.md`, `Specs.md` (§3, §7), `Syllabus.md`, `Assets.md`.

1. Implement custom parchment/sepia/sage/sienna Compose theme (`ui/theme/`) with system serif/monospace fallbacks that automatically switch to `res/font/` TTFs when present.
2. Create `LandmarkAssetRegistry.kt` and `AssetResolver.kt` mapping every exact `lowercase_snake_case` name in `Assets.md` (`tex_*`, `lm_*_line`, `lm_*_wash`, `owl_*`, `stamp_wax_seal`, `map_compass_rose`, `prop_*`, `ic_*`, `sfx_*`) to runtime resource lookup with crisp procedural Compose `Path` / icon / silent-audio fallbacks.
3. Author bundled `app/src/main/assets/syllabus.json`: all 11 playable Basics Courtyard nodes (`T1.1`–`T3.4`) placed cleanly around `(2000, 2000)` + faint unexplored outer stubs for Branches 1–5 and 3 Capstones.
4. Implement Room DB (`NodeProgressEntity`, `PracticeDayEntity`, DAOs), Preferences DataStore (toolbar dock, hover sensitivity, audio/haptics, first-launch S Pen check flag), `AppContainer`, and `DagEngine` (recommended next node resolver + Current Unit / Total Progress calculators).
5. Implement Settings JSON Progress Export/Import helpers and Field Ledger `MediaStore` PNG export helper.
6. Write unit tests for `DagEngine`, progress calculations, and 2-tap unexplored state transitions; verify `assembleDebug` + `testDebugUnitTest`; update `STATUS.md`.

**CHECKPOINT STOP 1 — Print verbatim and STOP:**
> **PHASE 1 COMPLETE.** Switch to **Helium (`/effort high`)**, run `/clear`, then run: `Continue Prompt.md — Phase 2`

---

## PHASE 2 — Opening UI (Zoomable Parchment Town Map)
*Recommended runner: **Helium** (`/effort high`)*  
**Read only:** `STATUS.md`, `OpeningUI.md`, `Specs.md` (§3, §4), `Assets.md` (§2–§5).

1. Build `TownMapScreen` on a `4000 × 4000` virtual canvas with smooth pinch-zoom (`0.4x`–`2.5x`), drag pan, `1.2x` launch framing centered on the owl, and world-pinned procedural AGSL parchment/crease shader (auto-uses `tex_parchment_tile` / `tex_parchment_creases` once dropped in).
2. Render 3/4 oblique procedural landmarks via `LandmarkAssetRegistry` with 2-layer states (`UNEXPLORED` faint 22% pencil, `IN_PROGRESS` proportional 25/50/75% sage wash with ragged AGSL edge, `COMPLETED` full ink + wash + burnt sienna wax seal on Bosses), plus subtle ambient road props based on practice days.
3. Render the perched Owl mascot (idle blink/tilt + smooth path glide) and **only one** faint dotted sage guide line (`PathMeasure` animated, zero text).
4. Implement S Pen hover highlight (`2–5mm` above glass, no text popup), 2-tap unexplored flow (*"Landmark unexplored"* → Field Note Card), responsive Field Note Card (right panel in landscape, bottom sheet in portrait, 4 visual stage pips, Start button).
5. Build `24dp`-inset minimal floating HUD: Top-left Field Ledger modal; Top-right Pencil Progress Peek popover (toggle Current Unit vs. Total Progress), Recenter Compass, Settings sheet (with JSON backup + One UI Air Command tip); Bottom-center District Jump bar; skippable one-time parchment **S Pen Check** overlay on first launch.
6. Verify `assembleDebug` (and USB-C deploy if attached); update `STATUS.md`.

**CHECKPOINT STOP 2 — Print verbatim and STOP:**
> **PHASE 2 COMPLETE.** Stay on **Helium (`/effort high`)**, run `/clear`, then run: `Continue Prompt.md — Phase 3`

---

## PHASE 3 — S Pen Low-Latency Drawing Engine & Drafting UI
*Recommended runner: **Helium** (`/effort high`; bump to `/effort xhigh` only if an `androidx.ink` / `MotionEvent` bug loops)*  
**Read only:** `STATUS.md`, `DrawingUI.md`, `Specs.md` (§2, §5).

1. Build `DraftingScreen` with clean cream drafting sheet (`#F7F2E7`, subtle procedural tooth grain) supporting portrait and landscape, plus Stage 3 draggable side-by-side split reference pane with 1-tap swap.
2. Integrate `androidx.ink:ink-authoring` front-buffer wet ink (`InProgressStrokesView`) + `MotionEventPredictor` + dry-ink `CanvasStrokeRenderer` and brush presets (Graphite Pencil, Ink Pen, Monoline Guide, Flat/Wash, Area & Stroke Eraser).
3. Build raw `MotionEvent` stylus router (`engine/spen/`):
   * **Strict palm rejection:** Only `TOOL_TYPE_STYLUS` emits ink.
   * Capture `getHistoricalX/Y/Pressure()`, `AXIS_TILT`, `AXIS_ORIENTATION`, `AXIS_DISTANCE`, and `ACTION_HOVER_MOVE` (crisp hairline hover cursor + tilt indicator).
   * **S Pen Side Button (`BUTTON_STYLUS_PRIMARY`):** Hold + touch = active Eraser (snap back on release); tap while hovering = parchment **Radial Wheel** centered at nib (inner ring brushes/sizes, outer ring swatches + HSV picker).
4. Build isolated `TOOL_TYPE_FINGER` multi-touch detector: 2-finger pinch-zoom (`0.5x`–`8x`) + 360° canvas rotation with magnetic snaps + haptic tick at `0°`/`90°`, 2-finger tap Undo, 3-finger tap Redo, and floating Recenter pill.
5. Build `24dp`-inset slim Top Bar (Exit `×`, 4 visual stage pips, Guide Opacity slider, 1-tap AGSL Grayscale check, Horizontal Flip, Check) and **movable, auto-hiding Toolbar** (defaults to right edge, snaps to any edge or free-floats, collapses to nib dot, fades out on stylus `ACTION_DOWN` and returns after `ACTION_UP`).
6. Wire navigation between Field Note Card → `DraftingScreen` → Map; verify `assembleDebug` (and USB-C deploy); update `STATUS.md`.

**CHECKPOINT STOP 3 — Print verbatim and STOP:**
> **PHASE 3 COMPLETE.** Stay on **Helium (`/effort high`)**, run `/clear`, then run: `Continue Prompt.md — Phase 4`

---

## PHASE 4 — T1–T3 Drill Evaluators, Feedback Loop & Final Asset-Ready Handoff
*Recommended runner: **Helium** (`/effort high`)*  
**Read only:** `STATUS.md`, `Syllabus.md`, `DrawingUI.md` (§6), `Specs.md` (§6).

1. Create `engine/eval/DrillConfig.kt` centralizing all tunable rep counts (5 reps `T1.1`–`T2.1`, 3 reps `T2.2`–`T3.4`), tolerances, hover-pass count (3), and untimed Boss defaults (soft 3-attempt reset, optional timer flag).
2. Implement deterministic target guides and stroke/telemetry evaluators for all 11 Basics Courtyard drills (`T1.1`–`T3.4`): hover-ghost pass detection, segment deviation + velocity, superimposed fray variance, C/S-curve smoothness, monotonic pressure taper, line-weight pressure contrast, tilted hatching consistency, ellipse-in-plane tangency, perspective box convergence, cylinder minor-axis alignment, and organic ribbon contour checks.
3. Build subtle comparison overlay: faint `AccentSage` (`#5A7562`) ideal guide with whisper-soft `AccentSienna` (`#A14A36`) drift cues (zero numeric grades on canvas) + bottom **Retry / Move On** pill.
4. Wire Boss completion snapshot saving (to `filesDir` + Room) and post-drill Map return animation (watercolor fill bleed → `PathMeasure` dotted guide advance → owl hop).
5. Add comprehensive unit tests for all T1–T3 evaluators; run `./gradlew assembleDebug` and `./gradlew testDebugUnitTest` until 100% green; deploy and launch on Tab S10 Lite if attached via USB-C; update `STATUS.md`.

**FINAL HARD STOP — DO NOT CREATE OR DOWNLOAD REAL ASSETS:**
Present a concise handoff summary covering:
1. Everything installed and built across Phases 0–4.
2. Build, unit test, and USB-C deployment status.
3. Exact `res/` and `art_source/` paths ready for final assets to be dropped in later.
Then **STOP**.
