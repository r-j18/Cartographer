package com.cartographer.app.engine.eval

/**
 * Single centralized configuration for all v1 Basics Courtyard (`T1.1`–`T3.4`) drill parameters.
 *
 * Adjust rep counts, hover-pass thresholds, geometry/telemetry tolerances, and Boss rules here
 * without touching evaluators or UI code.
 */
object DrillConfig {

    // --- Rep Counts ---
    /** Normal-stage reps for fast motor strokes (`T1.1`–`T2.1`). */
    const val FAST_DRILL_REPS: Int = 5

    /** Normal-stage reps for heavier shading & 3D form studies (`T2.2`–`T3.4`). */
    const val FORM_DRILL_REPS: Int = 3

    private val FAST_DRILL_IDS = setOf("T1.1", "T1.2", "T1.3", "T1.4", "T2.1")

    fun repsFor(nodeId: String, stageIndex: Int): Int {
        // Boss stage is always a single consolidated reconstruction challenge.
        if (stageIndex >= 3) return 1
        return if (nodeId in FAST_DRILL_IDS) FAST_DRILL_REPS else FORM_DRILL_REPS
    }

    // --- Boss Challenge Defaults (Untimed by default) ---
    const val BOSS_TIMED_BY_DEFAULT: Boolean = false
    const val BOSS_OPTIONAL_TIME_LIMIT_SECONDS: Int = 90
    const val BOSS_SOFT_RESET_ATTEMPTS: Int = 3

    // --- Safe Sheet Padding (relative fraction inside viewport; honors 24dp bezel margin) ---
    const val SHEET_SAFE_MARGIN_FRACTION_X: Float = 0.14f
    const val SHEET_SAFE_MARGIN_FRACTION_Y: Float = 0.18f

    // --- T1.1 Hover Ghosting ---
    const val REQUIRED_HOVER_PASSES: Int = 3
    const val HOVER_MIN_PASS_DISTANCE_PX: Float = 64f
    const val HOVER_DIRECTION_FLIP_THRESHOLD_PX: Float = 18f
    const val T1_1_MAX_DEVIATION_RATIO: Float = 0.045f // Fraction of segment length
    const val T1_1_ENDPOINT_TOLERANCE_RATIO: Float = 0.08f

    // --- T1.2 Point-to-Point Shots ---
    const val T1_2_MAX_MEAN_DEVIATION_RATIO: Float = 0.032f
    const val T1_2_MAX_PEAK_DEVIATION_RATIO: Float = 0.068f
    const val T1_2_ENDPOINT_TOLERANCE_RATIO: Float = 0.065f
    const val T1_2_MIN_AVG_SPEED_PX_PER_SEC: Float = 260f // Flags slow wobbly dragging

    // --- T1.3 Superimposed Tracks ---
    const val T1_3_MIN_PASSES_FOR_PASS: Int = 5
    const val T1_3_MAX_START_FRAY_PX: Float = 20f
    const val T1_3_MAX_END_FRAY_PX: Float = 26f
    const val T1_3_MAX_MID_SPREAD_PX: Float = 28f

    // --- T1.4 C-Curves & S-Curves ---
    const val T1_4_MAX_MEAN_DEVIATION_RATIO: Float = 0.045f
    const val T1_4_MAX_PEAK_DEVIATION_RATIO: Float = 0.095f
    const val T1_4_MAX_JERK_VARIANCE: Float = 0.22f // Radians^2 step-to-step turning delta variance

    // --- T2.1 Tapered Strokes ---
    const val T2_1_MIN_ENTRY_PRESSURE: Float = 0.55f
    const val T2_1_MAX_EXIT_PRESSURE: Float = 0.25f
    const val T2_1_MIN_PRESSURE_DROP: Float = 0.35f
    const val T2_1_MIN_MONOTONIC_RATIO: Float = 0.65f
    const val T2_1_MAX_DEVIATION_RATIO: Float = 0.055f

    // --- T2.2 Line-Weight Hierarchy ---
    const val T2_2_MIN_PRESSURE_CONTRAST: Float = 0.16f // foregroundMean - litMean
    const val T2_2_MIN_FOREGROUND_MEAN: Float = 0.48f
    const val T2_2_MAX_LIT_MEAN: Float = 0.55f
    const val T2_2_EDGE_CLASSIFY_DISTANCE_RATIO: Float = 0.10f

    // --- T2.3 Tilted Hatching ---
    const val T2_3_MIN_TILT_RADIANS: Float = 0.38f // ~22 degrees barrel lean
    const val T2_3_MIN_TILTED_SAMPLE_RATIO: Float = 0.60f
    const val T2_3_MIN_STROKES: Int = 6
    const val T2_3_BAND_COUNT: Int = 4
    const val T2_3_MAX_SPACING_CV: Float = 0.85f // Spacing regularity inside dense hatch zones

    // --- T3.1 Ellipses in Planes ---
    const val T3_1_MAX_LOOP_GAP_RATIO: Float = 0.18f // Start-end distance / ellipse perimeter approx
    const val T3_1_MIDPOINT_TANGENCY_TOLERANCE_RATIO: Float = 0.11f // Fraction of quad max span
    const val T3_1_MAX_OUTSIDE_POINTS_RATIO: Float = 0.28f

    // --- T3.2 Rotating Boxes ---
    const val T3_2_MAX_EDGE_STRAIGHTNESS_DEVIATION_RATIO: Float = 0.06f
    const val T3_2_MAX_CONVERGENCE_ERROR_DEGREES: Float = 16f
    const val T3_2_MIN_DRAWN_EDGES: Int = 4

    // --- T3.3 Cylinders & Cones ---
    const val T3_3_MAX_MINOR_AXIS_ANGLE_ERROR_DEGREES: Float = 14f
    const val T3_3_MAX_CENTER_OFFSET_RATIO: Float = 0.12f
    const val T3_3_MAX_WALL_TANGENCY_RATIO: Float = 0.11f

    // --- T3.4 Organic Ribbons & Sausages ---
    const val T3_4_MAX_SILHOUETTE_DEVIATION_RATIO: Float = 0.08f
    const val T3_4_MAX_CONTOUR_DEVIATION_RATIO: Float = 0.10f
    const val T3_4_MIN_CONTOUR_WRAPS: Int = 2
}
