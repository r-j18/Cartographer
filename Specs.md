# Cartographer — Technical & Product Specification (`SPEC.md`)

**App Name:** Cartographer  
**Package ID:** `com.cartographer.app`  
**Target Device:** Samsung Galaxy Tab S10 Lite (EMR S Pen, Portrait & Landscape)  
**Host Environment:** Fedora Linux 45 (Headless Build via Antigravity CLI, USB-C ADB Deployment)  
**Release Scope:** v1 Trial (*Basics Courtyard*: Units T1–T3) on a future-proof DAG architecture ready for Branches 1–5 and Capstones in v2.

---

## 1. Fedora 45 Environment Bootstrap (Idempotent Setup)

Before scaffolding or building, verify and install only missing host dependencies. Do not install full Android Studio.

```bash
#!/usr/bin/env bash
set -euo pipefail

# 1. System packages (Java 21, ADB, utilities)
MISSING_PKGS=()
for pkg in java-21-openjdk-devel android-tools curl unzip; do
  rpm -q "$pkg" &>/dev/null || MISSING_PKGS+=("$pkg")
done
if [ ${#MISSING_PKGS[@]} -gt 0 ]; then
  sudo dnf install -y "${MISSING_PKGS[@]}"
fi

# 2. Android SDK environment
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
mkdir -p "$ANDROID_HOME/cmdline-tools"

if ! grep -q 'ANDROID_HOME' "$HOME/.bashrc" 2>/dev/null; then
  {
    echo 'export ANDROID_HOME="$HOME/Android/Sdk"'
    echo 'export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"'
  } >> "$HOME/.bashrc"
fi
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"

# 3. Android Command-Line Tools (download latest Linux zip if sdkmanager is absent)
if [ ! -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" ]; then
  TMP_ZIP="/tmp/cmdline-tools.zip"
  # Fetch current Linux commandlinetools URL from developer.android.com or fallback
  TOOLS_URL=$(curl -fsSL [https://developer.android.com/studio](https://developer.android.com/studio) | grep -oE 'https://dl\.google\.com/android/repository/commandlinetools-linux-[0-9]+_latest\.zip' | head -n1)
  curl -fL "$TOOLS_URL" -o "$TMP_ZIP"
  unzip -q "$TMP_ZIP" -d "$ANDROID_HOME/cmdline-tools"
  mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  rm -f "$TMP_ZIP"
fi

# 4. SDK packages (API 35 target)
yes | sdkmanager --licenses >/dev/null || true
sdkmanager --install \
  "platform-tools" \
  "platforms;android-35" \
  "build-tools;35.0.0"

# 5. Samsung USB-C udev rule (Vendor ID 04e8) for Fedora
UDEV_RULE='/etc/udev/rules.d/51-android.rules'
if ! grep -qs '04e8' "$UDEV_RULE"; then
  echo 'SUBSYSTEM=="usb", ATTR{idVendor}=="04e8", MODE="0666", TAG+="uaccess"' | sudo tee -a "$UDEV_RULE" >/dev/null
  sudo udevadm control --reload-rules
  sudo udevadm trigger
fi

# 6. Verify USB-C tablet connection
adb devices -l
```

**Build & Deploy Command:**
```bash
./gradlew installDebug && adb shell am start -n com.cartographer.app/.MainActivity
```

---

## 2. Tech Stack & Dependencies

* **Language / Build:** Kotlin 2.x, Gradle (Kotlin DSL), KSP.
* **SDK Versions:** `minSdk = 33` (Android 13+, unlocks native AGSL `RuntimeShader` and modern stylus APIs), `compileSdk = 35`, `targetSdk = 35`.
* **UI:** Jetpack Compose + Material 3 (fully custom theme; no stock neon/Material defaults).
* **Architecture:** Single-Activity MVVM/MVI, Kotlin Coroutines + `StateFlow`, manual DI (`AppContainer`).
* **Drawing & S Pen Stack:**
  * `androidx.ink:ink-authoring` — Hardware front-buffer rendering (`InProgressStrokesView`) for ultra-low-latency wet ink.
  * `androidx.ink:ink-rendering`, `ink-brush`, `ink-strokes`, `ink-geometry` — Dry ink rendering, tilt/pressure brushes, stroke eraser hit-testing, and geometric evaluation.
  * `androidx.input:input-motionprediction` — `MotionEventPredictor` for 1–2 frame stroke prediction.
  * Raw `MotionEvent` interop — Direct access to `TOOL_TYPE_STYLUS`, `getHistoricalX/Y/Pressure()`, `AXIS_TILT`, `AXIS_ORIENTATION`, `AXIS_DISTANCE`, `ACTION_HOVER_MOVE`, `BUTTON_STYLUS_PRIMARY`.
* **Shaders, Audio & Haptics:** AGSL `RuntimeShader` (world-pinned parchment texture, watercolor fill edges, 1-tap grayscale value check), `SoundPool` (subtle graphite/paper SFX), `VibrationEffect` (radial wheel ticks & angle snaps).
* **Persistence:** Room (SQLite + KSP) for progression/logs, `kotlinx.serialization` for static bundled `syllabus.json`, Preferences DataStore for user settings.

---

## 3. Visual System & Design Tokens

**Aesthetic Direction:** Vintage cartographer's field atlas on warm crumpled yellow parchment. Clean, uncluttered, zero neon, zero visible XP/percentage clutter by default.

| Token | Hex | Usage |
|---|---|---|
| `ParchmentBase` | `#EFE3C6` | World-pinned town map background |
| `ParchmentCrease` | `#D9C396` | Fold lines, edge vignette, subtle card borders |
| `DraftingSheet` | `#F7F2E7` | Clean drill canvas surface (light tooth grain, no heavy creases) |
| `InkSepia` | `#2B2118` | Completed landmarks, inked roads, primary text/icons |
| `InkGraphite` | `#262421` | Default drafting pencil/pen ink |
| `PencilFaint` | `#9C8B74` | Unexplored landmarks (low opacity) & faint background terrain |
| `AccentSage` | `#5A7562` | Single faint dotted guide path, hover highlight, watercolor washes, ideal guide overlay |
| `AccentSienna` | `#A14A36` | Boss wax seals, subtle drift feedback cues, Field Ledger accent |

* **Typography:** Classic serif (*EB Garamond* or *Playfair Display*) for Field Note titles and headers; clean monospace (*JetBrains Mono*) for timers and hidden progress popover figures.
* **Bezel Safety Margin:** All interactive HUD controls, toolbar dock edges, and drill target zones **must** stay inset at least **`24dp`** from physical screen edges (avoids magnetic folio case interference along the Tab S10 Lite bezel).
* **Orientation:** Full responsive support for both **landscape** and **portrait**.

---

## 4. Opening UI — Interactive Town Map (Root Screen)

* **Viewport & World:** Full-bleed `4000 × 4000` virtual world canvas with **3/4 oblique top-down** hand-drawn landmarks. Paper texture and fold creases are pinned to world coordinates so they pan and zoom naturally. Launches directly onto the map at `1.2x` zoom centered on the owl mascot.
* **Zero Map Clutter:** No floating node titles, XP counters, streak numbers, or progress bars on the map.
* **Single Guide Line:** Render **only one faint dotted sage line** (`AccentSage`, no text) leading from the owl's current perch to the single recommended next landmark.
* **Landmark Progression States:**
  * `UNEXPLORED`: Very faint uncolored pencil linework blending into the parchment. Never hard-locked. **1st tap:** shows quiet inline cue (*"Landmark unexplored"*). **2nd tap:** opens its Field Note Card.
  * `IN_PROGRESS`: Crisp sepia ink outline with a **proportional muted watercolor wash** filling upward based on cleared stages (`25% / 50% / 75%`). Single tap opens Field Note Card.
  * `COMPLETED`: Fully inked with cross-hatching and full sage/earth wash. Boss nodes display a small burnt sienna wax seal. Single tap opens Field Note Card.
* **Owl Mascot:** Small hand-drawn sepia owl perched on the active landmark with subtle idle motion (blink / head tilt). Hops or glides smoothly along the road when advancing or switching nodes.
* **Ambient Town Growth:** Consecutive practice days quietly ink small unclickable environmental props (hedges, trees, stone steps, lamp posts) along completed paths without showing streak numbers on the map.
* **Minimal Floating HUD (`24dp` inset, no bottom nav bar):**
  * **Top-Left:** Field Ledger stitched-notebook icon (opens modal sheet with saved Boss drawings and optional activity log).
  * **Top-Right:**
    1. **Small Pencil Icon (Hidden Progress Peek):** Opens a compact parchment popover showing completion percentage with a clean toggle between **Current Unit** and **Total Progress**. Dismisses on outside tap or second tap.
    2. **Recenter Compass:** Smoothly animates camera back to the owl at `1.2x`.
    3. **Settings Gear:** Handedness, S Pen hover sensitivity, haptics/audio, and a one-time One UI tip (*Disable Settings → Advanced features → S Pen → Air Command → Open Air command with pen button* so hover-tap reaches the app reliably).
  * **Bottom-Center:** Minimal District Jump strip (`Hub` + 5 districts) — slim pill in landscape, compact horizontal scrollable strip in portrait.
* **Camera & S Pen Hover:** Pinch-zoom (`0.4x` overview to `2.5x` close-up) + drag pan. S Pen hover (`2–5mm` above glass) softly highlights hovered landmark outlines in `AccentSage` with no text clutter.
* **Field Note Card:** Slides in as a narrow right panel in **landscape** or compact bottom sheet in **portrait**. Displays enlarged landmark sketch (matching current fill), lesson title, 1-line focus note, **4 visual stage pips** (no numeric scores), and a **Start** / **Practice Again** button.
* **Post-Drill Return Sequence:** Hold camera on landmark → animate proportional watercolor fill → animate next dotted guide path via `PathMeasure` → move owl to new perch.

---

## 5. Drawing UI — Drafting Canvas (Samsung Notes × PENUP Mix)

* **Canvas Surface:** Clean cream drafting paper (`DraftingSheet`) with subtle grain, responsive to portrait and landscape.
* **Top Chrome (Slim, Floating, `24dp` inset):**
  * **Left:** Exit to Map (`×`) + **4 visual stage pips** (Ghost → Anchor → Split → Boss).
  * **Right:** Guide/Reference Opacity slider, **1-tap Grayscale** (AGSL shader), **Horizontal Flip**, contextual **Layers** icon (hidden in v1 Basics; auto-enabled in v2 multi-pass modules), and **Check**.
* **Side-by-Side Split (Stage 3):** Draggable divider placing Reference left/top and Canvas right/bottom, with a 1-tap swap button.
* **Movable, Auto-Hiding Toolbar:**
  * Defaults to the **right edge** (`24dp` inset). Draggable handle snaps to **right, left, top, bottom, or free-float**, with 1-tap collapse to a small nib dot.
  * **Auto-Hide:** Fades out smoothly on stylus `ACTION_DOWN` and fades back in after `ACTION_UP`.
  * **Tools:** Tilt-sensitive Graphite Pencil, pressure-weighted Ink Pen, Monoline Guide Pen, Flat/Wash Brush (v2 colouring), Area & Stroke Eraser toggle, 4–5 paper-friendly swatches + expandable HSV Color Picker, inline slide-out size & opacity scrubbers, Undo, Redo, and Canvas Lock.
* **S Pen Hardware Controls (`MotionEvent`):**
  * **Strict Palm Rejection:** Only `TOOL_TYPE_STYLUS` emits ink strokes.
  * **Hold Side Button + Touch (`BUTTON_STYLUS_PRIMARY`):** Instant active Eraser while held; releasing immediately restores the previous brush.
  * **Tap Side Button While Hovering:** Pops a compact parchment **Radial Wheel** centered at the nib coordinates:
    * *Inner ring:* Brush presets + quick size steps.
    * *Outer ring:* Pinned colour swatches + HSV wheel trigger.
  * **Hover Cursor (`ACTION_HOVER_MOVE`):** Hairline brush-size ring + tilt angle indicator; also captures hover-ghosting passes (`AXIS_DISTANCE`).
* **Multi-Touch Gestures (`TOOL_TYPE_FINGER` isolated):**
  * 2-finger pinch-zoom (`0.5x`–`8x`) + 360° canvas rotation with gentle magnetic snaps + haptic tick at `0°` and `90°`.
  * 2-finger tap → Undo.
  * 3-finger tap → Redo.
  * Floating **Recenter Pill** appears only when canvas is zoomed or rotated.
* **Subtle Comparison & Feedback Loop:**
  * On stroke finish (auto-eval drills) or tapping **Check**, softly fade in the ideal guide over the user's strokes in faint `AccentSage` (`#5A7562`), highlighting noticeable drift/errors subtly in `AccentSienna` (`#A14A36`). No harsh red grades or numeric percentages.
  * Compact bottom choice pill offers **Retry** (instant clean reset) and **Move On** (advances stage or triggers map return animation).

---

## 6. v1 Trial Curriculum Scope & Evaluators

### Included Playable Nodes — *Basics Courtyard* (Center Hub: `2000, 2000`)

Every node supports progressive stages (Ghost Trace → Anchor-Only → Side-by-Side / Freehand → Boss Challenge) where applicable, backed by deterministic geometry/telemetry evaluators:

* **Unit T1: Line Confidence & Flow**
  * `T1.1` **Hover Ghosting:** Detect 3 hover passes (`ACTION_HOVER_MOVE`, `AXIS_DISTANCE > 0`) tracking between anchors A and B before `ACTION_DOWN`, then evaluate straight-line deviation.
  * `T1.2` **Point-to-Point Shots:** Measure perpendicular distance from ideal segment AB, start/end accuracy, and minimum stroke velocity (flags slow wobbly dragging).
  * `T1.3` **Superimposed Tracks:** 5 repeated passes over a base line; evaluate start-point spread and end-point fray variance.
  * `T1.4` **C-Curves & S-Curves:** Compare stroke samples against target quadratic/cubic Bezier path and measure curvature smoothness (jerk/jitter).
* **Unit T2: Pressure, Weight & Shading**
  * `T2.1` **Tapered Strokes:** Evaluate monotonic pressure falloff (`getPressure()`) from heavy entry to feather-light lift along target guide.
  * `T2.2` **Line-Weight Hierarchy:** Compare mean stroke pressure on foreground/shadow contour segments vs. lit contour segments.
  * `T2.3` **Tilted Hatching:** Verify sustained S Pen tilt (`AXIS_TILT`) and even stroke spacing/density across a 10%→90% gradient band.
* **Unit T3: 3D Primitives & Perspective**
  * `T3.1` **Ellipses in Planes:** Single-stroke closed loop check + tangency fit against 4 midpoints of a perspective quad.
  * `T3.2` **Rotating Boxes:** Evaluate edge straightness and convergence consistency toward 1-point, 2-point, and 3-point vanishing guides.
  * `T3.3` **Cylinders & Cones:** Check minor-axis alignment between opposing end-cap ellipses and tangent side walls.
  * `T3.4` **Organic Ribbons & Sausages:** Evaluate contour curve wrapping and silhouette overlap clarity.

### v2 Expansion Stubs (Defined in `syllabus.json`, Rendered as Faint Unexplored Outer Districts)
* **Branch 1 — Anatomy & Figurines** (*Sculptor's Courtyard*): Units A1–A6
* **Branch 2 — Sketching & Observation** (*Draftsman's Atelier*): Units S1–S3
* **Branch 3 — Colouring & Rendering** (*Pigment Mill*): Units C1–C3 *(soft recommendation tag pointing to S2 Values)*
* **Branch 4 — Objects & Hard-Surface** (*Tinker's Workshop*): Units H1–H2
* **Branch 5 — Environments & Space** (*Watchtower & Gardens*): Units E1–E2
* **Capstones (Connecting Bridges):** CAP-1 (Anatomy + Colouring), CAP-2 (Sketching + Environments), CAP-3 (Hard-Surface + Colouring)

---

## 7. Data Schemas & Asset Registry

### Curriculum DAG (`assets/syllabus.json`)
```json
{
  "districts": [
    { "id": "hub", "name": "Basics Courtyard", "centerX": 2000, "centerY": 2000, "isTrialEnabled": true },
    { "id": "anatomy", "name": "Sculptor's Courtyard", "centerX": 2000, "centerY": 800, "isTrialEnabled": false }
  ],
  "nodes": [
    {
      "id": "T1.1",
      "districtId": "hub",
      "unitId": "T1",
      "title": "Hover Ghosting",
      "focusNote": "Rehearse straight strokes above the glass 3x before touching down.",
      "worldX": 1920,
      "worldY": 1960,
      "prerequisiteIds": [],
      "recommendedIds": [],
      "evaluatorType": "HOVER_GHOSTING",
      "usesLayers": false,
      "isBoss": false,
      "assetKey": "landmark_cottage_01"
    }
  ]
}
```

### Room Persistence (`NodeProgressEntity`)
```kotlin
enum class NodeState { UNEXPLORED, IN_PROGRESS, COMPLETED }

@Entity(tableName = "node_progress")
data class NodeProgressEntity(
    @PrimaryKey val nodeId: String,
    val state: NodeState = NodeState.UNEXPLORED,
    val stagesClearedMask: Int = 0, // Bitmask: 1=Ghost, 2=Anchor, 4=Split, 8=Boss
    val lastPracticedEpochMs: Long = 0L,
    val bossSnapshotPath: String? = null
)
```

### Swappable Asset Registry (`LandmarkAssetRegistry`)
* In v1, map every `assetKey` (landmarks, owl mascot, wax seal, parchment grain) to clean procedural Compose `Path` drawables.
* Keep all rendering behind `LandmarkAssetRegistry.drawLandmark(key, fillFraction, state)` so final hand-drawn SVGs/VectorDrawables can drop into v2 with zero UI or state refactoring.

---

## 8. Project Structure

```text
app/src/main/
├── assets/
│   └── syllabus.json
└── java/com/cartographer/app/
    ├── MainActivity.kt
    ├── AppContainer.kt
    ├── data/
    │   ├── SyllabusRepository.kt
    │   ├── db/            # CartographerDatabase, NodeProgressDao, PracticeDayDao
    │   └── prefs/         # UserPreferencesDataStore (toolbar dock, hover, audio/haptics)
    ├── domain/
    │   ├── DagEngine.kt   # Computes single recommended next node & hidden % metrics
    │   └── ProgressModels.kt
    ├── engine/
    │   ├── spen/          # StylusInputRouter, ButtonStateMachine, InkCanvasBridge, MotionPredictor
    │   ├── gestures/      # Multi-touch zoom/rotate/undo/redo detector (finger-only)
    │   └── eval/          # T1–T3 evaluators + Sage/Sienna ideal overlay geometry
    ├── ui/
    │   ├── theme/         # Parchment/Sepia/Sage/Sienna tokens, serif/mono typography, AGSL shaders
    │   ├── map/           # TownMapScreen, CameraState, OwlOverlay, MapHud, FieldNoteSheet, ProgressPopover
    │   ├── canvas/        # DraftingScreen, MovableToolbar, RadialWheel, SplitReferencePane, FeedbackPill
    │   └── ledger/        # FieldLedgerSheet, SettingsSheet
    └── assets/
        └── LandmarkAssetRegistry.kt
```

---

## 9. Sequential Build Milestones (For Antigravity CLI)

1. **M0 — Environment & Empty Install:** Run Fedora 45 bootstrap script, scaffold Gradle Kotlin DSL project (`com.cartographer.app`, `minSdk 33`, `targetSdk 35`), verify `./gradlew installDebug` launches on Tab S10 Lite over USB-C.
2. **M1 — Data, Theme & DAG Core:** Implement custom parchment/sepia theme, `syllabus.json` (complete T1–T3 + outer district stubs), Room DB, DataStore, and `DagEngine` (unit & total progress calculators + single recommended guide resolver).
3. **M2 — Opening Town Map:** Build `4000 × 4000` zoomable/pannable canvas with world-pinned parchment shader, placeholder `LandmarkAssetRegistry` buildings, owl mascot, single faint dotted sage guide, 2-tap unexplored flow, Field Note card (landscape + portrait), District Jump bar, and top-right Pencil progress popover.
4. **M3 — S Pen Drawing Engine & Chrome:** Integrate `androidx.ink` front-buffer canvas + `MotionEventPredictor`, raw `MotionEvent` telemetry logger, strict palm rejection, hold-button eraser, hover-tap Radial Wheel, movable right-default auto-hiding toolbar, multi-touch zoom/rotate/2-finger undo/3-finger redo, and 1-tap AGSL grayscale + horizontal flip.
5. **M4 — T1–T3 Drill Evaluators & Feedback Loop:** Implement T1.1–T3.4 target guides, hover-pass counter, deviation/velocity/pressure/tilt/ellipse evaluators, subtle sage/sienna comparison overlay, *Retry* / *Move On* pill, and post-drill map watercolor/owl return animation.


## 1. Locked v1 Defaults *(Centralized in `DrillConfig.kt` for Easy Tweaking)*

* **Drill Reps & Boss Rules:**
* **Normal stages:** 5 reps for fast strokes (`T1.1`–`T2.1`), 3 reps for heavier forms (`T2.2`–`T3.4`). Unlimited retries.
* **Boss stages:** Untimed by default (no clock stress while building motor control) with a quiet 3-attempt soft reset; timer toggle ready in `DrillConfig.kt` if you want speed pressure later.


* **First Launch:** One-time parchment **S Pen Check** overlay (verify hover ring + side-button tap + quiet reminder to turn off *Settings → Advanced features → S Pen → Air Command → Open Air command with pen button*), skippable in 1 tap, then straight onto the map with the owl on `T1.1`.
* **Field Ledger & Dev Safety:** View saved Boss PNGs with 1-tap **Save to Gallery** (`MediaStore`), plus **Export / Import Progress JSON** in Settings so wiping debug builds from CLI never resets your town.
* **Ink & SDK Baseline:** `compileSdk` / `targetSdk = 36` (Android 16), `minSdk = 33`, and stable **`androidx.ink` `1.0.0`** for v1 (one-line bump to `1.1.0-alpha*` later when adding v2 textured colouring brushes).

---

## 2. `gradle/libs.versions.toml`

```toml
[versions]
agp = "9.0.0"
kotlin = "2.2.0"
ksp = "2.2.0-2.0.2"
coreKtx = "1.16.0"
lifecycle = "2.9.0"
activityCompose = "1.10.1"
composeBom = "2026.01.00"
ink = "1.0.0"
motionPrediction = "1.0.0-beta05"
room = "2.7.1"
datastore = "1.1.7"
serializationJson = "1.8.1"

[libraries]
androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version.ref = "coreKtx" }
androidx-lifecycle-runtime-ktx = { group = "androidx.lifecycle", name = "lifecycle-runtime-ktx", version.ref = "lifecycle" }
androidx-lifecycle-runtime-compose = { group = "androidx.lifecycle", name = "lifecycle-runtime-compose", version.ref = "lifecycle" }
androidx-lifecycle-viewmodel-compose = { group = "androidx.lifecycle", name = "lifecycle-viewmodel-compose", version.ref = "lifecycle" }
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }

# Jetpack Compose
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-compose-ui-graphics = { group = "androidx.compose.ui", name = "ui-graphics" }
androidx-compose-foundation = { group = "androidx.compose.foundation", name = "foundation" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3" }
androidx-compose-material-icons = { group = "androidx.compose.material", name = "material-icons-extended" }

# S Pen & Low-Latency Drawing
androidx-ink-authoring = { group = "androidx.ink", name = "ink-authoring", version.ref = "ink" }
androidx-ink-brush = { group = "androidx.ink", name = "ink-brush", version.ref = "ink" }
androidx-ink-geometry = { group = "androidx.ink", name = "ink-geometry", version.ref = "ink" }
androidx-ink-rendering = { group = "androidx.ink", name = "ink-rendering", version.ref = "ink" }
androidx-ink-strokes = { group = "androidx.ink", name = "ink-strokes", version.ref = "ink" }
androidx-input-motionprediction = { group = "androidx.input", name = "input-motionprediction", version.ref = "motionPrediction" }

# Persistence & Serialization
androidx-room-runtime = { group = "androidx.room", name = "room-runtime", version.ref = "room" }
androidx-room-ktx = { group = "androidx.room", name = "room-ktx", version.ref = "room" }
androidx-room-compiler = { group = "androidx.room", name = "room-compiler", version.ref = "room" }
androidx-datastore-preferences = { group = "androidx.datastore", name = "datastore-preferences", version.ref = "datastore" }
kotlinx-serialization-json = { group = "org.jetbrains.kotlinx", name = "kotlinx-serialization-json", version.ref = "serializationJson" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }

```

---

## 3. `AGENTS.md` *(Guardrails for Antigravity CLI)*

```markdown
# AGENTS.md — Cartographer Build Rules

Read `SPEC.md` completely before writing code. Follow these hard constraints across every session.

## 1. Environment & Build Rules
- Host OS is Fedora Linux 45 (headless CLI, no Android Studio). Target device is Samsung Galaxy Tab S10 Lite connected over USB-C (`adb devices`).
- Run the idempotent setup in `SPEC.md §1` during M0, installing `platforms;android-36` and `build-tools;36.0.0` (update `compileSdk = 36`, `targetSdk = 36`, `minSdk = 33`).
- **AGP 9.x Built-In Kotlin:** Do NOT apply the legacy `org.jetbrains.kotlin.android` plugin; AGP 9.x compiles Kotlin natively.
- If Gradle cannot resolve a specific patch version in `gradle/libs.versions.toml` during M0, resolve to the latest compatible stable release on Google Maven and keep `libs.versions.toml` updated.

## 2. Hard Design & UX Invariants
- **No Neon / No Clutter:** Strictly use the parchment, sepia, sage, and burnt sienna palette in `SPEC.md §3`. Never add visible XP bars, streak counters, or percentage numbers to the default Town Map or Drawing Canvas.
- **Hidden Progress Only:** Percentages appear ONLY inside the top-right Pencil popover (toggleable between Current Unit and Total Progress).
- **Single Guide Line:** Render only ONE faint dotted sage guide line on the map (no text attached) leading from the owl to the recommended next node.
- **Never Hard-Lock Nodes:** Unexplored nodes use the 2-tap flow (1st tap: *"Landmark unexplored"*, 2nd tap: open Field Note Card).
- **24dp Bezel Safety Inset:** Keep all interactive HUD controls, toolbar docks, and drill targets inset at least `24dp` from physical screen edges (avoids magnetic folio case distortion).
- **Both Orientations:** Every screen must adapt cleanly to portrait and landscape.

## 3. Architecture & S Pen Invariants
- **Swappable Assets:** Route ALL landmark buildings, owl mascot, wax seals, and parchment shaders through `LandmarkAssetRegistry.kt` so v2 SVG artwork drops in without UI refactors.
- **Tunable Drills:** Keep all rep counts, tolerances, hover pass thresholds, and Boss rules inside a single `engine/eval/DrillConfig.kt` file.
- **Schema Stability:** Do not modify the `syllabus.json` DAG schema or `NodeProgressEntity` fields without explicit approval.
- **Strict Palm Rejection:** Ink strokes accept ONLY `MotionEvent.TOOL_TYPE_STYLUS`. Finger touches drive pan/zoom/rotate/2-finger-undo/3-finger-redo exclusively.
- **S Pen Side Button (`BUTTON_STYLUS_PRIMARY`):**
  - Hold + touch = active Eraser (snap back to brush on release).
  - Hover tap = Radial Wheel centered at nib coordinates.
- **Progress Backup:** Include JSON export/import of Room progress in Settings and `MediaStore` PNG export in the Field Ledger.

## 4. Milestone Execution Protocol
Work strictly one milestone at a time (`M0` → `M1` → `M2` → `M3` → `M4` → `M5`):
1. Implement only the active milestone's scope.
2. Run `./gradlew assembleDebug` (and `./gradlew testDebugUnitTest` for DAG/evaluator milestones).
3. If the Tab S10 Lite is connected via USB-C, deploy and launch:
   `./gradlew installDebug && adb shell am start -n com.cartographer.app/.MainActivity`
4. Report changed files, build/test output, and any device verification checklist items, then STOP and wait for confirmation before starting the next milestone.

```

---

Drop `SPEC.md`, `AGENTS.md`, and `gradle/libs.versions.toml` into your project folder, plug in the Tab S10 Lite over USB-C (with USB Debugging enabled), and tell Antigravity CLI: **`Read SPEC.md and AGENTS.md, then execute Milestone M0.`**
