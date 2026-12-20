# Drawing UI — Complete Specification

## 1. Canvas Surface & Top Chrome

* **Surface:** Clean cream drafting paper (`#F7F2E7`) with faint tooth grain (free of heavy map creases) across full-bleed **portrait and landscape** layouts. All floating controls sit inset **`24dp`** from screen edges.
* **Slim Top Bar:**
* **Left:** Back to Map (`×`) + **4 visual stage pips** (Ghost → Anchor → Split → Boss; no numeric score clutter).
* **Right:** Guide/Reference opacity slider, **1-tap Grayscale** value check, **Horizontal Flip**, contextual **Layers** icon (hidden unless the active lesson uses layers), and **Check**.


* **Side-by-Side Split (Stage 3):** Draggable divider placing the reference on the left (landscape) or top (portrait) and your canvas opposite, with a 1-tap swap button.

---

## 2. Movable, Auto-Hiding Toolbar

Styled in the same parchment and iron-gall sepia aesthetic as the map:

* **Placement:** Defaults to the **right edge** (`24dp` inset). Drag the top grip to snap to **left, right, top, bottom, or float freely**, or tap once to collapse into a minimal nib dot.
* **Auto-Hide:** Smoothly fades out the moment the S Pen touches the glass (`ACTION_DOWN`) so the canvas stays completely unobstructed mid-stroke, then gently fades back in after you lift the nib.
* **Core Toolset:**
* **Brushes:** Tilt-sensitive **Graphite Pencil**, pressure-weighted **Ink Pen**, clean **Monoline Guide**, and **Flat/Wash Brush** (surfaced in Colouring units).
* **Eraser:** Toggle between **Area Eraser** and **Stroke Eraser** (whole-line delete).
* **Swatches & Sliders:** 4–5 pinned paper-friendly inks + expandable **HSV Color Picker**, alongside slim slide-out size and opacity scrubbers.
* **Utilities:** Undo, Redo, and **Canvas Lock** (temporarily locks pan/zoom/rotate).



---

## 3. S Pen Hardware & Radial Wheel

Built directly on Android's native EMR stylus events (`MotionEvent.BUTTON_STYLUS_PRIMARY`):

* **Hold Button + Touch → Instant Eraser:** Switches to your active eraser while held; releasing snaps straight back to your pen.
* **Tap Button (While Hovering) → Radial Wheel:** Pops a compact parchment-and-sepia **radial wheel** centered right around the nib:
* *Inner ring:* Quick brush presets + size steps.
* *Outer ring:* Pinned colour swatches + 1-tap HSV wheel opener.
* Selecting an item (or tapping outside) dismisses the wheel immediately without reaching for the toolbar.


* **Hover Cursor (`ACTION_HOVER_MOVE`):** Crisp hairline brush-size ring + tilt angle indicator above the glass; also tracks Stage 1 hover-ghosting passes.
* **Strict Palm Rejection:** Only `TOOL_TYPE_STYLUS` leaves ink.

---

## 4. Multi-Touch Canvas Gestures

* **2-Finger Pinch & Twist:** Smooth zoom (`0.5x`–`8x`) and 360° canvas rotation with gentle magnetic snaps at `0°` and `90°`.
* **2-Finger Tap:** Undo.
* **3-Finger Tap:** Redo.
* **Recenter Pill:** Appears unobtrusively only when zoomed or rotated; 1 tap snaps the sheet back to 100% upright.

---

## 5. Contextual Layers (Shown Only When Needed)

* **Hidden by Default:** Single-pass drills (line confidence, pressure, ellipses, gesture sweeps) stay pure single-layer with no layer button visible.
* **Auto-Enabled Modules:** Unlocks cleanly in the top bar for multi-pass units (e.g., *Sketch-to-Ink*, *Flatting & Cel Shading*, *Coloured Light*). Capped at **3–4 lightweight layers** (e.g., *Underdrawing*, *Ink*, *Colour*, *Shadow*) with simple visibility toggles and an opacity slider.

---

## 6. Subtle Comparison & Feedback Flow

No harsh red grades or numeric scores on the canvas:

* **Ideal Guide Overlay:** When a motor-drill stroke finishes or you tap **Check**, the ideal construction guide softly fades in over your drawing in **faint muted sage (`#5A7562`)**, using a whisper of **burnt sienna (`#A14A36`)** only where line drift, proportion, or value missed noticeably.
* **Choice Pill:** A compact bottom parchment bar gives two clean options:
* **Retry:** Clears/resets immediately for another attempt while keeping the guide fresh in your mind.
* **Move On:** Advances to the next stage—or, after a Boss stage, returns to the map to play the watercolor fill and owl progression animation.

