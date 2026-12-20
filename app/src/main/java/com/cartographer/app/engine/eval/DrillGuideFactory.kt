package com.cartographer.app.engine.eval

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Generates deterministic, bezel-safe target construction guides for all 11 Basics Courtyard
 * drills (`T1.1`–`T3.4`) across all 4 progressive stages (`Ghost`, `Anchor`, `Split`, `Boss`)
 * and rep variations.
 */
object DrillGuideFactory {

    fun buildGuide(
        nodeId: String,
        evaluatorType: String,
        stageIndex: Int,
        repIndex: Int,
        viewportWidth: Float,
        viewportHeight: Float
    ): DrillGuideSpec {
        val w = viewportWidth.coerceAtLeast(320f)
        val h = viewportHeight.coerceAtLeast(320f)
        val marginX = w * DrillConfig.SHEET_SAFE_MARGIN_FRACTION_X
        val marginY = h * DrillConfig.SHEET_SAFE_MARGIN_FRACTION_Y
        val left = marginX
        val right = w - marginX
        val top = marginY
        val bottom = h - marginY
        val cx = w * 0.5f
        val cy = h * 0.52f
        val spanW = (right - left).coerceAtLeast(160f)
        val spanH = (bottom - top).coerceAtLeast(160f)
        val minSpan = min(spanW, spanH)

        val primitives = when (evaluatorType) {
            "HOVER_GHOSTING" -> buildStraightLineGuide(cx, cy, minSpan * 0.72f, stageIndex, repIndex, angleOffset = -0.06f)
            "POINT_TO_POINT" -> buildPointToPointGuide(cx, cy, spanW, spanH, stageIndex, repIndex)
            "SUPERIMPOSED_TRACKS" -> buildStraightLineGuide(cx, cy, minSpan * 0.74f, stageIndex, repIndex, angleOffset = 0.08f)
            "CURVE_FLOW" -> buildCurveFlowGuide(cx, cy, spanW, spanH, stageIndex, repIndex)
            "TAPERED_STROKES" -> buildTaperedStrokeGuide(cx, cy, spanW, spanH, stageIndex, repIndex)
            "LINE_WEIGHT_HIERARCHY" -> buildLineWeightGuide(cx, cy, minSpan, repIndex)
            "TILTED_HATCHING" -> buildTiltedHatchingGuide(cx, cy, spanW, spanH, repIndex)
            "ELLIPSES_IN_PLANES" -> buildEllipseInPlaneGuide(cx, cy, minSpan, repIndex)
            "ROTATING_BOXES" -> buildRotatingBoxGuide(cx, cy, minSpan, spanW, spanH, stageIndex, repIndex)
            "CYLINDERS_CONES" -> buildCylinderGuide(cx, cy, minSpan, repIndex)
            "ORGANIC_RIBBONS" -> buildOrganicRibbonGuide(cx, cy, spanW, spanH, minSpan, repIndex)
            else -> buildStraightLineGuide(cx, cy, minSpan * 0.70f, stageIndex, repIndex, angleOffset = 0f)
        }

        val perspectiveMode = if (evaluatorType == "ROTATING_BOXES") {
            ((stageIndex + repIndex) % 3) + 1 // Cycles 1-pt, 2-pt, 3-pt
        } else {
            1
        }

        return DrillGuideSpec(
            nodeId = nodeId,
            evaluatorType = evaluatorType,
            stageIndex = stageIndex,
            repIndex = repIndex,
            viewportWidth = w,
            viewportHeight = h,
            primitives = primitives,
            perspectiveMode = perspectiveMode
        )
    }

    private fun buildStraightLineGuide(
        cx: Float,
        cy: Float,
        length: Float,
        stageIndex: Int,
        repIndex: Int,
        angleOffset: Float
    ): List<GuidePrimitive> {
        val angles = floatArrayOf(0f, -0.22f, 0.24f, -0.45f, 0.38f)
        val angle = angles[(repIndex + stageIndex) % angles.size] + angleOffset
        val half = length * 0.5f
        val a = EvalPoint(cx - cos(angle) * half, cy - sin(angle) * half)
        val b = EvalPoint(cx + cos(angle) * half, cy + sin(angle) * half)
        return listOf(
            GuidePrimitive.LineSegment(a, b, GuideRole.PRIMARY),
            GuidePrimitive.AnchorDot(a, GuideRole.PRIMARY),
            GuidePrimitive.AnchorDot(b, GuideRole.PRIMARY)
        )
    }

    private fun buildPointToPointGuide(
        cx: Float,
        cy: Float,
        spanW: Float,
        spanH: Float,
        stageIndex: Int,
        repIndex: Int
    ): List<GuidePrimitive> {
        val seed = (repIndex * 7 + stageIndex * 3) % 5
        val dx = spanW * (0.28f + (seed % 3) * 0.06f)
        val dy = spanH * when (seed) {
            0 -> 0.0f
            1 -> -0.20f
            2 -> 0.22f
            3 -> -0.32f
            else -> 0.16f
        }
        val a = EvalPoint(cx - dx, cy - dy * 0.5f)
        val b = EvalPoint(cx + dx, cy + dy * 0.5f)
        return listOf(
            GuidePrimitive.LineSegment(a, b, GuideRole.PRIMARY),
            GuidePrimitive.AnchorDot(a, GuideRole.PRIMARY),
            GuidePrimitive.AnchorDot(b, GuideRole.PRIMARY)
        )
    }

    private fun buildCurveFlowGuide(
        cx: Float,
        cy: Float,
        spanW: Float,
        spanH: Float,
        stageIndex: Int,
        repIndex: Int
    ): List<GuidePrimitive> {
        val isSCurve = (repIndex + stageIndex) % 2 == 1
        val halfW = min(spanW * 0.38f, spanH * 0.55f)
        val amp = min(spanH * 0.26f, halfW * 0.65f)
        val points = if (!isSCurve) {
            // Sweeping C-curve
            val sign = if (repIndex % 4 < 2) -1f else 1f
            DrillGeometryMath.sampleQuadraticBezier(
                p0 = EvalPoint(cx - halfW, cy + sign * amp * 0.35f),
                p1 = EvalPoint(cx, cy - sign * amp * 1.15f),
                p2 = EvalPoint(cx + halfW, cy + sign * amp * 0.35f),
                steps = 40
            )
        } else {
            // Graceful S-curve
            val sign = if (repIndex % 4 < 2) 1f else -1f
            DrillGeometryMath.sampleCubicBezier(
                p0 = EvalPoint(cx - halfW, cy + sign * amp * 0.45f),
                p1 = EvalPoint(cx - halfW * 0.32f, cy - sign * amp * 1.15f),
                p2 = EvalPoint(cx + halfW * 0.32f, cy + sign * amp * 1.15f),
                p3 = EvalPoint(cx + halfW, cy - sign * amp * 0.45f),
                steps = 48
            )
        }
        return listOf(
            GuidePrimitive.Polyline(points, isClosed = false, role = GuideRole.PRIMARY),
            GuidePrimitive.AnchorDot(points.first(), GuideRole.PRIMARY),
            GuidePrimitive.AnchorDot(points.last(), GuideRole.PRIMARY)
        )
    }

    private fun buildTaperedStrokeGuide(
        cx: Float,
        cy: Float,
        spanW: Float,
        spanH: Float,
        stageIndex: Int,
        repIndex: Int
    ): List<GuidePrimitive> {
        val halfW = min(spanW * 0.34f, 340f)
        val lift = ((repIndex + stageIndex) % 3 - 1) * (spanH * 0.12f)
        val p0 = EvalPoint(cx - halfW, cy + lift * 0.4f)
        val p1 = EvalPoint(cx, cy - spanH * 0.10f)
        val p2 = EvalPoint(cx + halfW, cy - lift * 0.5f)
        val points = DrillGeometryMath.sampleQuadraticBezier(p0, p1, p2, steps = 32)
        return listOf(
            GuidePrimitive.Polyline(points, isClosed = false, role = GuideRole.PRIMARY),
            GuidePrimitive.AnchorDot(p0, GuideRole.FOREGROUND_SHADOW), // Heavy start cue
            GuidePrimitive.AnchorDot(p2, GuideRole.LIT_EDGE) // Feather lift cue
        )
    }

    private fun buildLineWeightGuide(
        cx: Float,
        cy: Float,
        minSpan: Float,
        repIndex: Int
    ): List<GuidePrimitive> {
        // Overlapping stacked stone-like blocks: upper-left lit edge, lower-right shadow/foreground edge
        val s = minSpan * 0.28f
        val offset = if (repIndex % 2 == 0) s * 0.42f else -s * 0.42f
        val fgTopLeft = EvalPoint(cx - s * 0.7f, cy - s * 0.35f)
        val fgTopRight = EvalPoint(cx + s * 0.45f, cy - s * 0.35f)
        val fgBottomLeft = EvalPoint(cx - s * 0.7f, cy + s * 0.7f)
        val fgBottomRight = EvalPoint(cx + s * 0.45f, cy + s * 0.7f)

        val bgCenter = EvalPoint(cx + offset + s * 0.2f, cy - s * 0.55f)
        val bgTopLeft = EvalPoint(bgCenter.x - s * 0.45f, bgCenter.y - s * 0.32f)
        val bgTopRight = EvalPoint(bgCenter.x + s * 0.45f, bgCenter.y - s * 0.32f)
        val bgBottomRight = EvalPoint(bgCenter.x + s * 0.45f, bgCenter.y + s * 0.35f)

        return listOf(
            // Foreground & shadow edges (heavier line weight expected)
            GuidePrimitive.LineSegment(fgBottomLeft, fgBottomRight, GuideRole.FOREGROUND_SHADOW),
            GuidePrimitive.LineSegment(fgTopRight, fgBottomRight, GuideRole.FOREGROUND_SHADOW),
            // Lit / background edges (lighter line weight expected)
            GuidePrimitive.LineSegment(fgTopLeft, fgTopRight, GuideRole.LIT_EDGE),
            GuidePrimitive.LineSegment(fgTopLeft, fgBottomLeft, GuideRole.LIT_EDGE),
            GuidePrimitive.LineSegment(bgTopLeft, bgTopRight, GuideRole.LIT_EDGE),
            GuidePrimitive.LineSegment(bgTopRight, bgBottomRight, GuideRole.LIT_EDGE),
            GuidePrimitive.AnchorDot(fgBottomRight, GuideRole.FOREGROUND_SHADOW),
            GuidePrimitive.AnchorDot(bgTopLeft, GuideRole.LIT_EDGE)
        )
    }

    private fun buildTiltedHatchingGuide(
        cx: Float,
        cy: Float,
        spanW: Float,
        spanH: Float,
        repIndex: Int
    ): List<GuidePrimitive> {
        val bandW = min(spanW * 0.76f, 680f)
        val bandH = min(spanH * 0.36f, 220f)
        val left = cx - bandW * 0.5f
        val right = cx + bandW * 0.5f
        val top = cy - bandH * 0.5f
        val bottom = cy + bandH * 0.5f
        val targetTilt = if (repIndex % 2 == 0) 0.58f else 0.72f
        val bandCorners = listOf(
            EvalPoint(left, top),
            EvalPoint(right, top),
            EvalPoint(right, bottom),
            EvalPoint(left, bottom)
        )
        return listOf(
            GuidePrimitive.HatchBand(left, top, right, bottom, targetTilt),
            GuidePrimitive.Polyline(bandCorners, isClosed = true, role = GuideRole.SECONDARY),
            GuidePrimitive.AnchorDot(EvalPoint(left, top), GuideRole.PRIMARY),
            GuidePrimitive.AnchorDot(EvalPoint(right, bottom), GuideRole.PRIMARY)
        )
    }

    private fun buildEllipseInPlaneGuide(
        cx: Float,
        cy: Float,
        minSpan: Float,
        repIndex: Int
    ): List<GuidePrimitive> {
        val rx = minSpan * 0.32f
        val ry = minSpan * when (repIndex % 3) {
            0 -> 0.19f
            1 -> 0.25f
            else -> 0.14f
        }
        val rot = when (repIndex % 3) {
            0 -> -0.18f
            1 -> 0.24f
            else -> 0.0f
        }
        val c = cos(rot)
        val s = sin(rot)
        fun rotPt(lx: Float, ly: Float): EvalPoint =
            EvalPoint(cx + lx * c - ly * s, cy + lx * s + ly * c)

        // Perspective quad enclosing the ellipse snugly at its 4 cardinal midpoints
        val quad = listOf(
            rotPt(-rx, -ry),
            rotPt(rx, -ry),
            rotPt(rx, ry),
            rotPt(-rx, ry)
        )
        val ellipse = DrillGeometryMath.sampleEllipse(EvalPoint(cx, cy), rx, ry, rot, steps = 48)
        val midpoints = listOf(
            rotPt(0f, -ry),
            rotPt(rx, 0f),
            rotPt(0f, ry),
            rotPt(-rx, 0f)
        )
        return buildList {
            add(GuidePrimitive.Polyline(quad, isClosed = true, role = GuideRole.SECONDARY))
            add(GuidePrimitive.Polyline(ellipse, isClosed = true, role = GuideRole.PRIMARY))
            add(GuidePrimitive.LineSegment(rotPt(-rx, 0f), rotPt(rx, 0f), GuideRole.MINOR_AXIS))
            midpoints.forEach { add(GuidePrimitive.AnchorDot(it, GuideRole.PRIMARY)) }
        }
    }

    private fun buildRotatingBoxGuide(
        cx: Float,
        cy: Float,
        minSpan: Float,
        spanW: Float,
        spanH: Float,
        stageIndex: Int,
        repIndex: Int
    ): List<GuidePrimitive> {
        val mode = ((stageIndex + repIndex) % 3) + 1
        val s = minSpan * 0.22f
        val primitives = mutableListOf<GuidePrimitive>()

        when (mode) {
            1 -> {
                // 1-Point Perspective Box
                val vp = EvalPoint(cx, cy - spanH * 0.28f)
                val f0 = EvalPoint(cx - s, cy + s * 0.2f)
                val f1 = EvalPoint(cx + s, cy + s * 0.2f)
                val f2 = EvalPoint(cx + s, cy + s * 1.4f)
                val f3 = EvalPoint(cx - s, cy + s * 1.4f)
                fun lerpVp(p: EvalPoint, t: Float) = EvalPoint(p.x + (vp.x - p.x) * t, p.y + (vp.y - p.y) * t)
                val b0 = lerpVp(f0, 0.36f)
                val b1 = lerpVp(f1, 0.36f)
                val b2 = lerpVp(f2, 0.36f)
                val b3 = lerpVp(f3, 0.36f)

                primitives += GuidePrimitive.VanishingPoint(vp)
                primitives += GuidePrimitive.LineSegment(f0, vp, GuideRole.CONVERGENCE_RAY)
                primitives += GuidePrimitive.LineSegment(f1, vp, GuideRole.CONVERGENCE_RAY)
                primitives += GuidePrimitive.Polyline(listOf(f0, f1, f2, f3), isClosed = true, role = GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(f0, b0, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(f1, b1, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(b0, b1, GuideRole.SECONDARY)
                primitives += GuidePrimitive.LineSegment(b1, b2, GuideRole.SECONDARY)
                primitives += GuidePrimitive.LineSegment(b2, b3, GuideRole.SECONDARY)
                primitives += GuidePrimitive.LineSegment(b3, b0, GuideRole.SECONDARY)
            }
            2 -> {
                // 2-Point Perspective Box
                val vpL = EvalPoint(cx - spanW * 0.44f, cy - spanH * 0.14f)
                val vpR = EvalPoint(cx + spanW * 0.44f, cy - spanH * 0.14f)
                val topFront = EvalPoint(cx, cy - s * 0.35f)
                val botFront = EvalPoint(cx, cy + s * 0.95f)
                fun lerp(a: EvalPoint, b: EvalPoint, t: Float) = EvalPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                val topL = lerp(topFront, vpL, 0.42f)
                val botL = lerp(botFront, vpL, 0.42f)
                val topR = lerp(topFront, vpR, 0.42f)
                val botR = lerp(botFront, vpR, 0.42f)

                primitives += GuidePrimitive.VanishingPoint(vpL)
                primitives += GuidePrimitive.VanishingPoint(vpR)
                primitives += GuidePrimitive.LineSegment(topFront, vpL, GuideRole.CONVERGENCE_RAY)
                primitives += GuidePrimitive.LineSegment(topFront, vpR, GuideRole.CONVERGENCE_RAY)
                primitives += GuidePrimitive.LineSegment(topFront, botFront, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(topL, botL, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(topR, botR, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(topFront, topL, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(botFront, botL, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(topFront, topR, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(botFront, botR, GuideRole.PRIMARY)
            }
            else -> {
                // 3-Point Perspective Box
                val vpL = EvalPoint(cx - spanW * 0.44f, cy - spanH * 0.24f)
                val vpR = EvalPoint(cx + spanW * 0.44f, cy - spanH * 0.24f)
                val vpB = EvalPoint(cx, cy + spanH * 0.48f)
                val topFront = EvalPoint(cx, cy - s * 0.45f)
                fun lerp(a: EvalPoint, b: EvalPoint, t: Float) = EvalPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                val botFront = lerp(topFront, vpB, 0.56f)
                val topL = lerp(topFront, vpL, 0.40f)
                val topR = lerp(topFront, vpR, 0.40f)
                val botL = lerp(topL, vpB, 0.52f)
                val botR = lerp(topR, vpB, 0.52f)

                primitives += GuidePrimitive.VanishingPoint(vpL)
                primitives += GuidePrimitive.VanishingPoint(vpR)
                primitives += GuidePrimitive.VanishingPoint(vpB)
                primitives += GuidePrimitive.LineSegment(topFront, vpL, GuideRole.CONVERGENCE_RAY)
                primitives += GuidePrimitive.LineSegment(topFront, vpR, GuideRole.CONVERGENCE_RAY)
                primitives += GuidePrimitive.LineSegment(topFront, vpB, GuideRole.CONVERGENCE_RAY)
                primitives += GuidePrimitive.LineSegment(topFront, botFront, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(topL, botL, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(topR, botR, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(topFront, topL, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(topFront, topR, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(botFront, botL, GuideRole.PRIMARY)
                primitives += GuidePrimitive.LineSegment(botFront, botR, GuideRole.PRIMARY)
            }
        }
        return primitives
    }

    private fun buildCylinderGuide(
        cx: Float,
        cy: Float,
        minSpan: Float,
        repIndex: Int
    ): List<GuidePrimitive> {
        val tilt = when (repIndex % 3) {
            0 -> 0f
            1 -> 0.25f
            else -> -0.28f
        }
        val halfLen = minSpan * 0.30f
        val capRx = minSpan * 0.16f
        val capRy = minSpan * 0.07f

        val axisDx = sin(tilt)
        val axisDy = -cos(tilt)
        val sideDx = cos(tilt)
        val sideDy = sin(tilt)

        val topCenter = EvalPoint(cx + axisDx * halfLen, cy + axisDy * halfLen)
        val botCenter = EvalPoint(cx - axisDx * halfLen, cy - axisDy * halfLen)

        val topEllipse = DrillGeometryMath.sampleEllipse(topCenter, capRx, capRy, tilt, steps = 40)
        val botEllipse = DrillGeometryMath.sampleEllipse(botCenter, capRx, capRy, tilt, steps = 40)

        val topLeft = EvalPoint(topCenter.x - sideDx * capRx, topCenter.y - sideDy * capRx)
        val topRight = EvalPoint(topCenter.x + sideDx * capRx, topCenter.y + sideDy * capRx)
        val botLeft = EvalPoint(botCenter.x - sideDx * capRx, botCenter.y - sideDy * capRx)
        val botRight = EvalPoint(botCenter.x + sideDx * capRx, botCenter.y + sideDy * capRx)

        return listOf(
            GuidePrimitive.LineSegment(topCenter, botCenter, GuideRole.MINOR_AXIS),
            GuidePrimitive.Polyline(topEllipse, isClosed = true, role = GuideRole.PRIMARY),
            GuidePrimitive.Polyline(botEllipse, isClosed = true, role = GuideRole.PRIMARY),
            GuidePrimitive.LineSegment(topLeft, botLeft, GuideRole.PRIMARY),
            GuidePrimitive.LineSegment(topRight, botRight, GuideRole.PRIMARY),
            GuidePrimitive.AnchorDot(topCenter, GuideRole.MINOR_AXIS),
            GuidePrimitive.AnchorDot(botCenter, GuideRole.MINOR_AXIS)
        )
    }

    private fun buildOrganicRibbonGuide(
        cx: Float,
        cy: Float,
        spanW: Float,
        spanH: Float,
        minSpan: Float,
        repIndex: Int
    ): List<GuidePrimitive> {
        val halfW = min(spanW * 0.34f, 320f)
        val tubeHalf = minSpan * 0.085f
        val sign = if (repIndex % 2 == 0) 1f else -1f
        val amp = min(spanH * 0.22f, halfW * 0.55f)

        val spine = DrillGeometryMath.sampleCubicBezier(
            p0 = EvalPoint(cx - halfW, cy + sign * amp * 0.35f),
            p1 = EvalPoint(cx - halfW * 0.3f, cy - sign * amp),
            p2 = EvalPoint(cx + halfW * 0.3f, cy + sign * amp),
            p3 = EvalPoint(cx + halfW, cy - sign * amp * 0.35f),
            steps = 36
        )

        val upper = ArrayList<EvalPoint>(spine.size)
        val lower = ArrayList<EvalPoint>(spine.size)
        for (i in spine.indices) {
            val prev = spine[(i - 1).coerceAtLeast(0)]
            val next = spine[(i + 1).coerceAtMost(spine.lastIndex)]
            val tx = next.x - prev.x
            val ty = next.y - prev.y
            val len = kotlin.math.hypot(tx, ty).coerceAtLeast(1e-4f)
            val nx = -ty / len
            val ny = tx / len
            upper.add(EvalPoint(spine[i].x + nx * tubeHalf, spine[i].y + ny * tubeHalf))
            lower.add(EvalPoint(spine[i].x - nx * tubeHalf, spine[i].y - ny * tubeHalf))
        }

        // 3 wrap-around contour arcs across the tube
        val wrapIndices = listOf(spine.size / 4, spine.size / 2, (spine.size * 3) / 4)
        val contourWraps = wrapIndices.map { idx ->
            val u = upper[idx]
            val l = lower[idx]
            val prev = spine[(idx - 1).coerceAtLeast(0)]
            val next = spine[(idx + 1).coerceAtMost(spine.lastIndex)]
            val tx = next.x - prev.x
            val ty = next.y - prev.y
            val len = kotlin.math.hypot(tx, ty).coerceAtLeast(1e-4f)
            val ctrl = EvalPoint(
                spine[idx].x + (tx / len) * tubeHalf * 0.9f,
                spine[idx].y + (ty / len) * tubeHalf * 0.9f
            )
            GuidePrimitive.Polyline(
                points = DrillGeometryMath.sampleQuadraticBezier(u, ctrl, l, steps = 16),
                isClosed = false,
                role = GuideRole.CONTOUR_WRAP
            )
        }

        return buildList {
            add(GuidePrimitive.Polyline(spine, isClosed = false, role = GuideRole.MINOR_AXIS))
            add(GuidePrimitive.Polyline(upper, isClosed = false, role = GuideRole.PRIMARY))
            add(GuidePrimitive.Polyline(lower, isClosed = false, role = GuideRole.PRIMARY))
            addAll(contourWraps)
            add(GuidePrimitive.AnchorDot(spine.first(), GuideRole.PRIMARY))
            add(GuidePrimitive.AnchorDot(spine.last(), GuideRole.PRIMARY))
        }
    }
}
