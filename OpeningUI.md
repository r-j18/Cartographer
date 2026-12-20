# Opening UI — Complete Specification

## 1. Visual Aesthetic & Map Canvas

* **Surface:** Full-bleed **3/4 oblique top-down** hand-drawn town map rendered on warm, crumpled yellowed parchment (`#EFE3C6`) with subtle paper creases, fine grain, and sepia edge vignettes (`#D9C396`). The paper texture is pinned to the `4000 × 4000` virtual world canvas so creases and grain pan and zoom naturally with the map.
* **Color Palette:**
* **Iron-Gall Sepia (`#2B2118`):** Inked outlines, cross-hatching, and completed roads.
* **Faint Graphite (`#9C8B74`, low opacity):** Unexplored landmarks and background terrain.
* **Muted Sage (`#5A7562`):** Active dotted guide line, hover highlight, and watercolor fills.
* **Burnt Sienna (`#A14A36`):** Used sparingly for Boss landmark wax seals and subtle ledger accents.


* **Zero Map Clutter:** No text labels, unit titles, numbers, XP bars, or badges floating on the map itself. The parchment stays purely visual—buildings, winding roads, and quiet cartographic details.
* **Single Subtle Guide:** Only **one faint dotted sage path** is visible at any time, quietly leading from the owl's current perch to the single recommended next landmark—with no text attached to it.

---

## 2. Geography, Landmarks & The Owl Mascot

The town radiates outward from the center **Basics Courtyard (`2000, 2000`)** into 5 surrounding districts (*Sculptor's Courtyard*, *Draftsman's Atelier*, *Pigment Mill*, *Tinker's Workshop*, *Watchtower & Gardens*), connected across neighboring edges by 3 Capstone bridges.

| Landmark State | Visual Appearance | Tap Behavior |
| --- | --- | --- |
| **Unexplored** | Very faint, uncolored pencil linework blending quietly into the creased paper. Never hard-locked. | **1st Tap:** Shows a quiet inline cue (*"Landmark unexplored"*). **2nd Tap:** Opens its Field Note Card so you can jump in freely. |
| **In-Progress** | Crisp sepia ink outline with a **partial watercolor wash** filling proportionally to cleared stages (25% / 50% / 75%). | **Single Tap:** Opens its Field Note Card directly. |
| **Completed** | Fully inked with cross-hatching and full muted sage/earth watercolor fill. Boss landmarks earn a small **burnt sienna wax seal**. | **Single Tap:** Opens its Field Note Card to review or practice again. |

* **The Owl Mascot:** A small hand-drawn sepia owl perches directly on your active landmark (roof ridge, plinth, or post) with subtle idle life (occasional blink or head tilt). When you advance or switch to another branch, the owl hops or glides smoothly along the road to its new perch.
* **Ambient Growth:** Regular practice quietly inks tiny unclickable details along completed paths—hedges, ink trees, stone steps, lamp posts—letting your town visibly mature without displaying streak numbers on the home screen.

---

## 3. Minimal Floating HUD (Portrait & Landscape)

All HUD controls stay inset **`24dp`** from screen edges (avoiding folio case edge magnets), with no bottom navigation bar and **no visible percentages or counters** by default:

* **Top-Left — Field Ledger Icon:** Minimal stitched-notebook icon. Opens a modal sheet holding your saved Boss Challenge drawings and optional activity log.
* **Top-Right — Utility Trio:**
1. **Small Pencil Icon (Hidden Progress Peek):** Tapping opens a compact parchment popover showing completion percentage, with a clean toggle between **Current Unit** and **Total Progress**. Tapping away or tapping the pencil again dismisses it completely.
2. **Recenter Compass:** Smoothly glides the camera back to the owl's perch at default zoom (`1.2x`).
3. **Settings Gear:** Handedness, S Pen hover sensitivity, haptics, and subtle audio controls.


* **Bottom-Center — District Jump Bar:**
* *Landscape:* Compact floating parchment strip to smoothly glide the camera to the Center Hub or any of the 5 districts.
* *Portrait:* Horizontally scrollable slim version of the same strip tucked cleanly near the bottom margin.



---

## 4. Camera, Gestures & S Pen Behavior

* **Launch State:** Opens directly onto the map (no splash dashboard), softly zoomed to `1.2x` and centered on the owl.
* **Navigation:** Smooth pinch-zoom (`0.4x` full-town overview to `2.5x` close-up) and one-finger or S Pen drag panning.
* **S Pen Hover:** Hovering the nib `2–5mm` above any landmark softly illuminates its outline in muted sage without popping up cluttered text boxes.

---

## 5. Field Note Card & Return Animation

* **Field Note Card (On Landmark Open):**
* *Landscape:* Slides in as a narrow parchment side panel on the right, keeping the map visible on the left.
* *Portrait:* Slides up as a compact bottom sheet.
* *Contents:* Slightly enlarged hand-drawn sketch of the landmark (matching its current watercolor fill), lesson title, one-line focus note, **4 visual stage pips** (empty ink circles filling with sage wash across Ghost → Anchor → Split → Boss), and a single **Start** (or **Practice Again**) button.


* **Post-Drill Return Flow:** Returning from a completed stage holds the camera over the landmark while the watercolor wash bleeds proportionally into the ink drawing, the single faint dotted guide updates forward via a smooth ink-path animation (`PathMeasure`), and the owl moves to its next perch.

