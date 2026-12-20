package com.cartographer.app.engine.eval

import com.cartographer.app.engine.spen.StylusSample

/**
 * Pure 2D point in drafting-sheet world coordinates (decoupled from Android/Compose classes
 * so all evaluators stay cleanly JVM-unit-testable).
 */
data class EvalPoint(val x: Float, val y: Float)

enum class GuideRole {
    PRIMARY,
    SECONDARY,
    FOREGROUND_SHADOW,
    LIT_EDGE,
    MINOR_AXIS,
    CONVERGENCE_RAY,
    CONTOUR_WRAP
}

sealed interface GuidePrimitive {
    data class LineSegment(
        val start: EvalPoint,
        val end: EvalPoint,
        val role: GuideRole = GuideRole.PRIMARY
    ) : GuidePrimitive

    data class Polyline(
        val points: List<EvalPoint>,
        val isClosed: Boolean = false,
        val role: GuideRole = GuideRole.PRIMARY
    ) : GuidePrimitive

    data class AnchorDot(
        val point: EvalPoint,
        val role: GuideRole = GuideRole.PRIMARY
    ) : GuidePrimitive

    data class HatchBand(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val targetTiltRadians: Float
    ) : GuidePrimitive

    data class VanishingPoint(
        val point: EvalPoint
    ) : GuidePrimitive
}

/**
 * Deterministic target guide specification for a single drill rep.
 */
data class DrillGuideSpec(
    val nodeId: String,
    val evaluatorType: String,
    val stageIndex: Int,
    val repIndex: Int,
    val viewportWidth: Float,
    val viewportHeight: Float,
    val primitives: List<GuidePrimitive>,
    val perspectiveMode: Int = 1 // Used by T3.2 Rotating Boxes (1-pt / 2-pt / 3-pt)
)

/**
 * Subtle visual drift cues rendered in whisper-soft burnt sienna (`#A14A36`).
 * Strictly non-numeric and calm.
 */
sealed interface DriftCue {
    data class Marker(val point: EvalPoint, val radius: Float = 16f) : DriftCue
    data class Segment(val start: EvalPoint, val end: EvalPoint) : DriftCue
    data class Arc(val points: List<EvalPoint>) : DriftCue
}

/**
 * Pure stroke representation consumed by evaluators without needing `androidx.ink.strokes.Stroke`.
 */
data class EvalStroke(
    val samples: List<StylusSample>,
    val isAreaEraser: Boolean = false
)

data class DrillEvaluationInput(
    val guide: DrillGuideSpec,
    val strokes: List<EvalStroke>,
    val hoverPassCount: Int = 0
)

/**
 * Result emitted by every T1–T3 evaluator.
 *
 * `diagnosticMetrics` is for unit tests and internal tuning only—never rendered as text/numbers
 * on the drawing canvas.
 */
data class DrillEvaluationResult(
    val passed: Boolean,
    val driftCues: List<DriftCue> = emptyList(),
    val diagnosticMetrics: Map<String, Float> = emptyMap(),
    val softHint: String? = null
)
