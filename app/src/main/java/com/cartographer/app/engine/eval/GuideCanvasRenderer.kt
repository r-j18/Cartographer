package com.cartographer.app.engine.eval

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.toArgb
import com.cartographer.app.ui.theme.CartographerColors

/**
 * Draws deterministic [DrillGuideSpec] construction guides and subtle [DriftCue] feedback overlays
 * using the parchment / muted sage / whisper-soft burnt sienna aesthetic.
 *
 * Strictly zero numeric grades or harsh red annotations on the canvas.
 */
class GuideCanvasRenderer {

    private val primaryGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = CartographerColors.AccentSage.toArgb()
        pathEffect = DashPathEffect(floatArrayOf(14f, 11f), 0f)
    }

    private val secondaryGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.9f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = CartographerColors.AccentSage.toArgb()
        pathEffect = DashPathEffect(floatArrayOf(8f, 10f), 0f)
    }

    private val heavyGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.6f
        strokeCap = Paint.Cap.ROUND
        color = CartographerColors.AccentSage.toArgb()
    }

    private val rayGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
        color = CartographerColors.PencilFaint.toArgb()
        pathEffect = DashPathEffect(floatArrayOf(6f, 10f), 0f)
    }

    private val solidIdealOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.0f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = CartographerColors.AccentSage.toArgb()
    }

    private val anchorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = CartographerColors.InkSepia.toArgb()
    }

    private val vpStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
        color = CartographerColors.AccentSage.toArgb()
    }

    private val hatchBandFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = CartographerColors.ParchmentCrease.toArgb()
    }

    private val driftRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        strokeCap = Paint.Cap.ROUND
        color = CartographerColors.AccentSienna.toArgb()
    }

    private val driftLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = CartographerColors.AccentSienna.toArgb()
        pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
    }

    private val path = Path()

    /**
     * Draws the background construction guide according to the active stage:
     * - Stage 0 (Ghost): full dotted sage construction lines + anchors.
     * - Stage 1 (Anchor): anchors, vanishing points, band corners, or quad outlines only.
     * - Stage 2 (Split) & Stage 3 (Boss): clean sheet (subtle framing only; no guide spoilers).
     */
    fun drawBackgroundGuide(
        canvas: Canvas,
        guide: DrillGuideSpec,
        stageIndex: Int,
        guideOpacity: Float
    ) {
        if (stageIndex >= 2) return
        val baseAlpha = (guideOpacity.coerceIn(0f, 1f) * 255f).toInt()
        if (baseAlpha <= 3) return

        val showLines = stageIndex == 0

        for (primitive in guide.primitives) {
            when (primitive) {
                is GuidePrimitive.HatchBand -> {
                    hatchBandFillPaint.alpha = (baseAlpha * 0.22f).toInt().coerceIn(0, 60)
                    canvas.drawRect(primitive.left, primitive.top, primitive.right, primitive.bottom, hatchBandFillPaint)
                    if (showLines) {
                        // Light left-to-right gradient hint using faint tick lines
                        rayGuidePaint.alpha = (baseAlpha * 0.5f).toInt().coerceIn(0, 140)
                        val w = primitive.right - primitive.left
                        for (i in 1..3) {
                            val x = primitive.left + (w * i) / 4f
                            canvas.drawLine(x, primitive.top, x, primitive.bottom, rayGuidePaint)
                        }
                    }
                }
                is GuidePrimitive.LineSegment -> {
                    if (!showLines && primitive.role != GuideRole.MINOR_AXIS) continue
                    val paint = when (primitive.role) {
                        GuideRole.FOREGROUND_SHADOW -> heavyGuidePaint.apply { alpha = (baseAlpha * 0.72f).toInt() }
                        GuideRole.CONVERGENCE_RAY -> rayGuidePaint.apply { alpha = (baseAlpha * 0.65f).toInt() }
                        GuideRole.MINOR_AXIS -> secondaryGuidePaint.apply {
                            alpha = (baseAlpha * if (showLines) 0.7f else 0.35f).toInt()
                        }
                        else -> primaryGuidePaint.apply { alpha = baseAlpha }
                    }
                    canvas.drawLine(primitive.start.x, primitive.start.y, primitive.end.x, primitive.end.y, paint)
                }
                is GuidePrimitive.Polyline -> {
                    val showPoly = showLines || (stageIndex == 1 && primitive.role == GuideRole.SECONDARY)
                    if (!showPoly || primitive.points.size < 2) continue
                    buildPath(primitive.points, primitive.isClosed)
                    val paint = when (primitive.role) {
                        GuideRole.SECONDARY -> secondaryGuidePaint.apply { alpha = (baseAlpha * 0.75f).toInt() }
                        GuideRole.CONTOUR_WRAP -> secondaryGuidePaint.apply { alpha = (baseAlpha * 0.68f).toInt() }
                        GuideRole.MINOR_AXIS -> rayGuidePaint.apply { alpha = (baseAlpha * 0.68f).toInt() }
                        else -> primaryGuidePaint.apply { alpha = baseAlpha }
                    }
                    canvas.drawPath(path, paint)
                }
                is GuidePrimitive.AnchorDot -> {
                    val radius = when (primitive.role) {
                        GuideRole.FOREGROUND_SHADOW -> 7.2f
                        GuideRole.LIT_EDGE -> 4.6f
                        else -> 5.8f
                    }
                    anchorFillPaint.color = when (primitive.role) {
                        GuideRole.FOREGROUND_SHADOW -> CartographerColors.InkSepia.toArgb()
                        GuideRole.LIT_EDGE -> CartographerColors.PencilFaint.toArgb()
                        else -> CartographerColors.InkSepia.toArgb()
                    }
                    anchorFillPaint.alpha = (baseAlpha * 0.92f).toInt().coerceIn(0, 215)
                    canvas.drawCircle(primitive.point.x, primitive.point.y, radius, anchorFillPaint)
                }
                is GuidePrimitive.VanishingPoint -> {
                    vpStrokePaint.alpha = (baseAlpha * 0.95f).toInt().coerceIn(0, 220)
                    val p = primitive.point
                    canvas.drawCircle(p.x, p.y, 7f, vpStrokePaint)
                    canvas.drawLine(p.x - 11f, p.y, p.x + 11f, p.y, vpStrokePaint)
                    canvas.drawLine(p.x, p.y - 11f, p.x, p.y + 11f, vpStrokePaint)
                }
            }
        }
    }

    /**
     * Draws the calm comparison overlay *above* the user's strokes when Check is active:
     * - Faint `AccentSage` (`#5A7562`) ideal guide
     * - Whisper-soft `AccentSienna` (`#A14A36`) drift cues only where drift occurred
     */
    fun drawComparisonOverlay(
        canvas: Canvas,
        guide: DrillGuideSpec,
        result: DrillEvaluationResult?,
        revealAlpha: Float
    ) {
        val alphaFactor = revealAlpha.coerceIn(0f, 1f)
        if (alphaFactor <= 0.01f) return

        val sageAlpha = (alphaFactor * 145f).toInt()
        val siennaAlpha = (alphaFactor * 135f).toInt()

        // 1. Faint ideal guide in muted sage
        for (primitive in guide.primitives) {
            when (primitive) {
                is GuidePrimitive.LineSegment -> {
                    if (primitive.role == GuideRole.CONVERGENCE_RAY) {
                        rayGuidePaint.alpha = (sageAlpha * 0.65f).toInt()
                        canvas.drawLine(primitive.start.x, primitive.start.y, primitive.end.x, primitive.end.y, rayGuidePaint)
                    } else {
                        solidIdealOverlayPaint.strokeWidth = if (primitive.role == GuideRole.FOREGROUND_SHADOW) 4.4f else 2.6f
                        solidIdealOverlayPaint.alpha = sageAlpha
                        canvas.drawLine(primitive.start.x, primitive.start.y, primitive.end.x, primitive.end.y, solidIdealOverlayPaint)
                    }
                }
                is GuidePrimitive.Polyline -> {
                    if (primitive.points.size < 2) continue
                    buildPath(primitive.points, primitive.isClosed)
                    solidIdealOverlayPaint.strokeWidth = if (primitive.role == GuideRole.SECONDARY) 2.0f else 2.6f
                    solidIdealOverlayPaint.alpha = if (primitive.role == GuideRole.SECONDARY) (sageAlpha * 0.7f).toInt() else sageAlpha
                    canvas.drawPath(path, solidIdealOverlayPaint)
                }
                is GuidePrimitive.AnchorDot -> {
                    anchorFillPaint.color = CartographerColors.AccentSage.toArgb()
                    anchorFillPaint.alpha = sageAlpha
                    canvas.drawCircle(primitive.point.x, primitive.point.y, 4.8f, anchorFillPaint)
                }
                is GuidePrimitive.VanishingPoint -> {
                    vpStrokePaint.alpha = sageAlpha
                    canvas.drawCircle(primitive.point.x, primitive.point.y, 7f, vpStrokePaint)
                }
                is GuidePrimitive.HatchBand -> {
                    secondaryGuidePaint.alpha = (sageAlpha * 0.75f).toInt()
                    canvas.drawRect(primitive.left, primitive.top, primitive.right, primitive.bottom, secondaryGuidePaint)
                }
            }
        }

        // 2. Whisper-soft burnt sienna drift cues
        val cues = result?.driftCues ?: return
        driftRingPaint.alpha = siennaAlpha
        driftLinePaint.alpha = (siennaAlpha * 0.92f).toInt()
        for (cue in cues) {
            when (cue) {
                is DriftCue.Marker -> {
                    canvas.drawCircle(cue.point.x, cue.point.y, cue.radius, driftRingPaint)
                }
                is DriftCue.Segment -> {
                    canvas.drawLine(cue.start.x, cue.start.y, cue.end.x, cue.end.y, driftLinePaint)
                }
                is DriftCue.Arc -> {
                    if (cue.points.size >= 2) {
                        buildPath(cue.points, isClosed = false)
                        canvas.drawPath(path, driftLinePaint)
                    }
                }
            }
        }
    }

    private fun buildPath(points: List<EvalPoint>, isClosed: Boolean) {
        path.reset()
        path.moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) {
            path.lineTo(points[i].x, points[i].y)
        }
        if (isClosed) {
            path.close()
        }
    }
}
