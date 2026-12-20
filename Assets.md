# Cartographer — Asset Manifest & Directory Spec (`ASSETS.md`)

**Rule for Antigravity CLI:** Every asset below must be resolved through `LandmarkAssetRegistry.kt` (or typed resource wrappers). If a file does not exist yet in `res/` during early milestones, fall back cleanly to a procedural Compose `Path` / AGSL placeholder so the app always compiles and runs.

---

## 1. Folder Structure

```text
app/src/main/
├── assets/
│   ├── syllabus.json               # Curriculum DAG (references landmark keys below)
│   └── guides/                     # (v2) SVG/PNG drill reference overlays
└── res/
    ├── drawable/                   # Crisp VectorDrawables (.xml) — UI icons & ink line art
    ├── drawable-nodpi/             # Raster PNGs (.png) — paper textures, watercolor washes, hand-drawn art
    ├── font/                       # Typography (.ttf)
    └── raw/                        # Short SoundPool SFX (.ogg)
```

*(Keep raw source files like Krita `.kra` or Inkscape `.svg` in a top-level `/art_source/` folder outside `app/` so they never bloat the APK.)*

---

## 2. How Landmarks Work (2-Layer System)

Do **not** draw 4 separate images per building. Every landmark splits into **2 aligned layers** on the same square canvas (`512 × 512 px`, transparent background):

1. **`<key>_line.png` (or `.xml`)** — Pure black/sepia ink outlines + cross-hatching only.
   * *Unexplored:* App renders this layer at `22%` opacity tinted to `PencilFaint` (`#9C8B74`).
   * *In-Progress / Completed:* App renders at `100%` opacity in `InkSepia` (`#2B2118`).
2. **`<key>_wash.png`** — Soft watercolor color fill only (sage, ochre, warm earth tones).
   * App dynamically clips this layer from bottom-to-top at `0%`, `25%`, `50%`, `75%`, or `100%` based on `stagesClearedMask`.

---

## 3. Paper & Surface Textures (`res/drawable-nodpi/`)

| Filename | Format & Size | Usage |
|---|---|---|
| `tex_parchment_tile.png` | Seamless tile, `1024 × 1024` | World-pinned aged yellow parchment (`#EFE3C6`) for the `4000 × 4000` town map |
| `tex_parchment_creases.png` | Transparent PNG, `2048 × 2048` | Subtle fold creases & edge wear overlaid on world map |
| `tex_drafting_grain.png` | Seamless tile, `512 × 512` | Clean cream tooth grain (`#F7F2E7`, subtle alpha) for the drawing canvas |
| `tex_watercolor_mask.png` | Grayscale noise, `512 × 512` | Organic ragged edge mask used by AGSL shader when filling partial landmark washes |

---

## 4. Map Landmarks (`res/drawable-nodpi/`)

### v1 Playable — *Basics Courtyard* (11 Landmarks)
*Every landmark needs both `_line.png` and `_wash.png` (`512 × 512 px`, 3/4 oblique top-down angle).*

| Node ID | `assetKey` in `syllabus.json` | Files to Create | Subject Idea |
|---|---|---|---|
| `T1.1` | `lm_t1_1_surveyor_post` | `lm_t1_1_surveyor_post_line.png`<br>`lm_t1_1_surveyor_post_wash.png` | Wooden surveyor's marker & lantern post |
| `T1.2` | `lm_t1_2_stone_arch` | `lm_t1_2_stone_arch_line.png`<br>`lm_t1_2_stone_arch_wash.png` | Small cobblestone courtyard archway |
| `T1.3` | `lm_t1_3_timber_bridge` | `lm_t1_3_timber_bridge_line.png`<br>`lm_t1_3_timber_bridge_wash.png` | Parallel plank footbridge over a dry creek |
| `T1.4` *(Boss)* | `lm_t1_4_courtyard_fountain` | `lm_t1_4_courtyard_fountain_line.png`<br>`lm_t1_4_courtyard_fountain_wash.png` | Curved stone fountain basin |
| `T2.1` | `lm_t2_1_reed_shrine` | `lm_t2_1_reed_shrine_line.png`<br>`lm_t2_1_reed_shrine_wash.png` | Small tapered roof pavilion |
| `T2.2` | `lm_t2_2_ink_wellhouse` | `lm_t2_2_ink_wellhouse_line.png`<br>`lm_t2_2_ink_wellhouse_wash.png` | Layered stone wellhouse with bucket roof |
| `T2.3` *(Boss)* | `lm_t2_3_draftsman_cabin` | `lm_t2_3_draftsman_cabin_line.png`<br>`lm_t2_3_draftsman_cabin_wash.png` | Steep-roofed draftsman's timber cabin |
| `T3.1` | `lm_t3_1_sundial_plinth` | `lm_t3_1_sundial_plinth_line.png`<br>`lm_t3_1_sundial_plinth_wash.png` | Circular stone sundial on square plinth |
| `T3.2` | `lm_t3_2_clock_tower` | `lm_t3_2_clock_tower_line.png`<br>`lm_t3_2_clock_tower_wash.png` | Tall square architectural bell/clock tower |
| `T3.3` | `lm_t3_3_stone_windmill` | `lm_t3_3_stone_windmill_line.png`<br>`lm_t3_3_stone_windmill_wash.png` | Cylindrical stone mill with conical cap |
| `T3.4` *(Hub Boss)* | `lm_t3_4_grand_observatory` | `lm_t3_4_grand_observatory_line.png`<br>`lm_t3_4_grand_observatory_wash.png` | Domed cartographer's observatory (unlocks branches) |

### v2 Outer District Stubs (Unexplored Horizon Landmarks)
*Only `_line.png` is required for v1 since these remain unexplored faint pencil outlines until v2.*

| District ID | `assetKey` | Filename | Subject Idea |
|---|---|---|---|
| `anatomy` | `lm_stub_anatomy` | `lm_stub_anatomy_line.png` | Classical sculptor's columned courtyard gate |
| `sketching` | `lm_stub_sketching` | `lm_stub_sketching_line.png` | Skylight-roofed atelier studio |
| `colouring` | `lm_stub_colouring` | `lm_stub_colouring_line.png` | Waterwheel pigment mill & dye vats |
| `objects` | `lm_stub_objects` | `lm_stub_objects_line.png` | Chimneys & gear-house workshop |
| `environments` | `lm_stub_environments` | `lm_stub_environments_line.png` | Tall terraced garden watchtower |
| `capstones` | `lm_stub_capstone_bridge` | `lm_stub_capstone_bridge_line.png` | Arched stone bridge connecting districts |

---

## 5. Owl Mascot, Stamps & Ambient Town Props (`res/drawable-nodpi/`)

| Filename | Size | Usage |
|---|---|---|
| `owl_perch_idle.png` | `256 × 256` | Small hand-drawn sepia owl perched on the active node |
| `owl_perch_blink.png` | `256 × 256` | Same silhouette with closed eyes (swapped briefly every 4–6s) |
| `owl_glide.png` | `256 × 256` | Wings spread mid-hop/glide while traveling between nodes |
| `stamp_wax_seal.png` | `128 × 128` | Burnt sienna (`#A14A36`) wax seal stamped on completed Boss landmarks |
| `map_compass_rose.png` | `512 × 512` | Faint ink compass rose drawn into a quiet corner of the `4000 × 4000` map |
| `prop_tree_01.png` | `128 × 128` | Ambient ink pine/cypress tree (auto-placed along completed roads) |
| `prop_tree_02.png` | `128 × 128` | Ambient ink oak cluster |
| `prop_hedge_01.png` | `128 × 128` | Low ink hedge / stone wall segment |
| `prop_lamppost.png` | `128 × 128` | Tiny iron street lamp along inked roads |
| `prop_hills_faint.png` | `512 × 256` | Faint cartographic contour hills for uncharted parchment borders |

---

## 6. UI & Drawing Toolbar Icons (`res/drawable/`)

*All icons exported as single-color VectorDrawable XMLs (`24dp × 24dp` viewport, `1.5dp` hand-inked stroke feel, black `#000000` so Compose tints them cleanly to `InkSepia`, `AccentSage`, or `AccentSienna`).*

### Opening Map HUD
| Filename | Usage |
|---|---|
| `ic_ledger_book.xml` | Top-left Field Ledger button |
| `ic_pencil_peek.xml` | Top-right hidden progress percentage popover button |
| `ic_compass_recenter.xml` | Top-right snap-camera-to-owl button |
| `ic_settings_gear.xml` | Top-right Settings button |
| `ic_stage_pip_empty.xml` | Uncompleted stage circle in Field Note Card & Top Bar |
| `ic_stage_pip_filled.xml` | Sage-washed completed stage circle |

### Drafting Canvas & Movable Toolbar
| Filename | Usage |
|---|---|
| `ic_brush_graphite.xml` | Tilt-sensitive Graphite Pencil |
| `ic_brush_ink.xml` | Pressure-weighted Fountain/Dip Ink Pen |
| `ic_brush_monoline.xml` | Clean technical Monoline Guide Pen |
| `ic_brush_wash.xml` | Flat / Watercolor Wash Brush |
| `ic_eraser_area.xml` | Standard Area Eraser |
| `ic_eraser_stroke.xml` | Whole-Stroke Eraser |
| `ic_undo.xml` | Undo stroke |
| `ic_redo.xml` | Redo stroke |
| `ic_canvas_lock.xml` | Lock pan/zoom/rotate |
| `ic_grayscale_check.xml` | 1-tap AGSL grayscale value check |
| `ic_flip_horizontal.xml` | 1-tap mirror canvas check |
| `ic_guide_opacity.xml` | Reference / guide opacity toggle |
| `ic_layers.xml` | Contextual layers drawer (hidden in v1 Basics, active in v2) |
| `ic_toolbar_grip.xml` | Drag handle to dock/float movable toolbar |
| `ic_nib_collapse.xml` | Minimized toolbar floating nib dot |
| `ic_split_swap.xml` | Swap left/right (or top/bottom) reference pane |
| `ic_check_done.xml` | Check drill / Move On confirmation |
| `ic_retry_loop.xml` | Clear & retry drill |

---

## 7. Typography (`res/font/`)

Download open-source `.ttf` files from Google Fonts and place them directly in `app/src/main/res/font/`:

| Filename | Font Family | Usage |
|---|---|---|
| `eb_garamond_regular.ttf` | EB Garamond Regular | Field Note descriptions, subtle cues (*"Landmark unexplored"*) |
| `eb_garamond_semibold.ttf` | EB Garamond SemiBold | Lesson titles, district jump labels, sheet headers |
| `eb_garamond_italic.ttf` | EB Garamond Italic | Focus notes and soft recommendations |
| `jetbrains_mono_regular.ttf` | JetBrains Mono Regular | Hidden percentage popover (`35%`), timers (if enabled), settings values |

---

## 8. Tactile Audio SFX (`res/raw/`)

*Keep every file short (`< 1.5s`), mono, subtle, and encoded as `.ogg` (Ogg Vorbis) for near-zero latency in `SoundPool`.*

| Filename | Usage |
|---|---|
| `sfx_paper_tap.ogg` | Soft papery tap when opening Field Note Card or switching tools |
| `sfx_pencil_tick.ogg` | Crisp subtle tick on Radial Wheel selection & `0°`/`90°` canvas snap |
| `sfx_watercolor_fill.ogg` | Gentle soft brush/chime sweep when a landmark fills on map return |
| `sfx_wax_stamp.ogg` | Muted thud when stamping a Boss wax seal |
| `sfx_owl_hop.ogg` | Very faint feather flutter when the owl moves to a new node |

---

## 9. Quick Priority Order (If Drawing Assets Gradually)

You don't need all of these before M0–M4 works. Build or draw them in 3 small batches:
1. **Batch 1 (Instant Atmosphere — 8 files):** The 4 textures in §3 + the 4 font `.ttf` files in §7. Just adding these makes the placeholder geometry look like an authentic vintage atlas immediately.
2. **Batch 2 (Map Soul — 15 files):** The 3 owl PNGs, `stamp_wax_seal.png`, and the 11 `_line.png` + `_wash.png` pairs for Basics Courtyard (you can even sketch them right on your Tab S10 Lite once M3 works!).
3. **Batch 3 (Polish):** Custom ink toolbar icons (§6), ambient props (§5), and the 5 `.ogg` SFX (§8).
