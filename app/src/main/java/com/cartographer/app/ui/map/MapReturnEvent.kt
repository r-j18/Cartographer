package com.cartographer.app.ui.map

/**
 * Payload handed back from `DraftingScreen` to `TownMapScreen` when exiting after progress
 * so the Map plays its sequenced return choreography:
 * 1. Hold camera on the practiced landmark
 * 2. Animate proportional watercolor fill bleed
 * 3. Animate the single dotted sage guide path via `PathMeasure`
 * 4. Hop/glide the owl mascot to the new perch
 */
data class MapReturnEvent(
    val nodeId: String,
    val previousFillFraction: Float,
    val targetFillFraction: Float,
    val didCompleteNode: Boolean,
    val didSaveBossSnapshot: Boolean = false
)
