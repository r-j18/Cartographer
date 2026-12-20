package com.cartographer.app.engine.eval

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Dispatcher for all 11 Basics Courtyard (`T1.1`–`T3.4`) deterministic geometry & telemetry evaluators.
 */
object DrillEvaluatorEngine {

    fun evaluate(input: DrillEvaluationInput): DrillEvaluationResult {
        val drawStrokes = input.strokes.filter { !it.isAreaEraser && it.samples.size >= 2 }
        if (drawStrokes.isEmpty()) {
            val cues = input.guide.primitives
                .filterIsInstance<GuidePrimitive.AnchorDot>()
                .take(2)
                .map { DriftCue.Marker(it.point, radius = 18f) }
            return DrillEvaluationResult(
                passed = false,
                driftCues = cues,
                diagnosticMetrics = mapOf("strokeCount" to 0f),
                softHint = "Add a stroke along the guide."
            )
        }

        val cleaned = input.copy(strokes = drawStrokes)
        return when (input.guide.evaluatorType) {
            "HOVER_GHOSTING" -> HoverGhostingEvaluator.evaluate(cleaned)
            "POINT_TO_POINT" -> PointToPointEvaluator.evaluate(cleaned)
            "SUPERIMPOSED_TRACKS" -> SuperimposedTracksEvaluator.evaluate(cleaned)
            "CURVE_FLOW" -> CurveFlowEvaluator.evaluate(cleaned)
            "TAPERED_STROKES" -> TaperedStrokesEvaluator.evaluate(cleaned)
            "LINE_WEIGHT_HIERARCHY" -> LineWeightHierarchyEvaluator.evaluate(cleaned)
            "TILTED_HATCHING" -> TiltedHatchingEvaluator.evaluate(cleaned)
            "ELLIPSES_IN_PLANES" -> EllipsesInPlanesEvaluator.evaluate(cleaned)
            "ROTATING_BOXES" -> RotatingBoxesEvaluator.evaluate(cleaned)
            "CYLINDERS_CONES" -> CylindersConesEvaluator.evaluate(cleaned)
            "ORGANIC_RIBBONS" -> OrganicRibbonsEvaluator.evaluate(cleaned)
            else -> PointToPointEvaluator.evaluate(cleaned)
        }
    }
}

/**
 * `T1.1` Hover Ghosting:
 * Requires `DrillConfig.REQUIRED_HOVER_PASSES` hover passes (`AXIS_DISTANCE > 0`) before touching down,
 * then evaluates straight-line deviation and endpoint alignment between anchors A and B.
 */
object HoverGhostingEvaluator {
    fun evaluate(input: DrillEvaluationInput): DrillEvaluationResult {
        val seg = input.guide.primitives.filterIsInstance<GuidePrimitive.LineSegment>().firstOrNull()
            ?: return DrillEvaluationResult(passed = true)
        val stroke = input.strokes.last()
        val pts = DrillGeometryMath.strokePoints(stroke.samples)
        val segLen = DrillGeometryMath.distance(seg.start, seg.end).coerceAtLeast(1f)

        val dists = pts.map { DrillGeometryMath.pointToSegmentDistance(it, seg.start, seg.end) }
        val meanDev = DrillGeometryMath.mean(dists)
        val maxAllowedDev = segLen * DrillConfig.T1_1_MAX_DEVIATION_RATIO
        val endpointTol = segLen * DrillConfig.T1_1_ENDPOINT_TOLERANCE_RATIO

        val startErr = min(
            DrillGeometryMath.distance(pts.first(), seg.start),
            DrillGeometryMath.distance(pts.first(), seg.end)
        )
        val endErr = min(
            DrillGeometryMath.distance(pts.last(), seg.end),
            DrillGeometryMath.distance(pts.last(), seg.start)
        )

        val hoverOk = input.hoverPassCount >= DrillConfig.REQUIRED_HOVER_PASSES
        val devOk = meanDev <= maxAllowedDev
        val endpointsOk = startErr <= endpointTol && endErr <= endpointTol

        val cues = mutableListOf<DriftCue>()
        if (!hoverOk) {
            cues += DriftCue.Marker(seg.start, radius = 22f)
        }
        if (startErr > endpointTol) {
            cues += DriftCue.Marker(pts.first(), radius = 15f)
        }
        if (endErr > endpointTol) {
            cues += DriftCue.Marker(pts.last(), radius = 15f)
        }
        if (!devOk) {
            val worstIdx = dists.indices.maxByOrNull { dists[it] } ?: 0
            val p = pts[worstIdx]
            val ideal = DrillGeometryMath.closestPointOnSegment(p, seg.start, seg.end)
            cues += DriftCue.Segment(p, ideal)
        }

        val hint = when {
            !hoverOk -> "Rehearse ${DrillConfig.REQUIRED_HOVER_PASSES} hover passes before touching down."
            !devOk -> "Let the arm glide smoothly between the anchors."
            !endpointsOk -> "Aim both ends closer to the anchor dots."
            else -> null
        }

        return DrillEvaluationResult(
            passed = hoverOk && devOk && endpointsOk,
            driftCues = cues,
            diagnosticMetrics = mapOf(
                "hoverPasses" to input.hoverPassCount.toFloat(),
                "meanDevRatio" to (meanDev / segLen),
                "startErrRatio" to (startErr / segLen),
                "endErrRatio" to (endErr / segLen)
            ),
            softHint = hint
        )
    }
}

/**
 * `T1.2` Point-to-Point Shots:
 * Measures perpendicular deviation from segment AB, endpoint snap precision, and average velocity
 * to gently flag slow, wobbly dragging.
 */
object PointToPointEvaluator {
    fun evaluate(input: DrillEvaluationInput): DrillEvaluationResult {
        val seg = input.guide.primitives.filterIsInstance<GuidePrimitive.LineSegment>().firstOrNull()
            ?: return DrillEvaluationResult(passed = true)
        val stroke = input.strokes.last()
        val pts = DrillGeometryMath.strokePoints(stroke.samples)
        val segLen = DrillGeometryMath.distance(seg.start, seg.end).coerceAtLeast(1f)

        val dists = pts.map { DrillGeometryMath.pointToSegmentDistance(it, seg.start, seg.end) }
        val meanDev = DrillGeometryMath.mean(dists)
        val peakDev = dists.maxOrNull() ?: 0f
        val avgSpeed = DrillGeometryMath.averageSpeedPxPerSec(stroke.samples)

        val startErr = min(
            DrillGeometryMath.distance(pts.first(), seg.start),
            DrillGeometryMath.distance(pts.first(), seg.end)
        )
        val endErr = min(
            DrillGeometryMath.distance(pts.last(), seg.end),
            DrillGeometryMath.distance(pts.last(), seg.start)
        )

        val endpointTol = segLen * DrillConfig.T1_2_ENDPOINT_TOLERANCE_RATIO
        val meanOk = meanDev <= segLen * DrillConfig.T1_2_MAX_MEAN_DEVIATION_RATIO
        val peakOk = peakDev <= segLen * DrillConfig.T1_2_MAX_PEAK_DEVIATION_RATIO
        val endpointsOk = startErr <= endpointTol && endErr <= endpointTol
        val speedOk = avgSpeed >= DrillConfig.T1_2_MIN_AVG_SPEED_PX_PER_SEC

        val cues = mutableListOf<DriftCue>()
        if (startErr > endpointTol) cues += DriftCue.Marker(pts.first(), 15f)
        if (endErr > endpointTol) cues += DriftCue.Marker(pts.last(), 15f)
        if (!meanOk || !peakOk || !speedOk) {
            // Highlight up to 2 spots with the largest drift
            val worstIdx = dists.indices.maxByOrNull { dists[it] } ?: 0
            val p = pts[worstIdx]
            cues += DriftCue.Segment(p, DrillGeometryMath.closestPointOnSegment(p, seg.start, seg.end))
        }
        if (!speedOk) {
            val midIdx = pts.size / 2
            cues += DriftCue.Marker(pts[midIdx], 18f)
        }

        val hint = when {
            !speedOk -> "Commit faster—one crisp sweep avoids wobble."
            !meanOk || !peakOk -> "Keep your eye on the destination anchor."
            !endpointsOk -> "Ease the landing onto both dots."
            else -> null
        }

        return DrillEvaluationResult(
            passed = meanOk && peakOk && endpointsOk && speedOk,
            driftCues = cues,
            diagnosticMetrics = mapOf(
                "meanDevRatio" to (meanDev / segLen),
                "peakDevRatio" to (peakDev / segLen),
                "avgSpeedPxPerSec" to avgSpeed,
                "startErrRatio" to (startErr / segLen),
                "endErrRatio" to (endErr / segLen)
            ),
            softHint = hint
        )
    }
}

/**
 * `T1.3` Superimposed Tracks:
 * Evaluates repeated overlapping passes over a base line, focusing on start-point spread,
 * end-point fray variance, and mid-span spread.
 */
object SuperimposedTracksEvaluator {
    fun evaluate(input: DrillEvaluationInput): DrillEvaluationResult {
        val seg = input.guide.primitives.filterIsInstance<GuidePrimitive.LineSegment>().firstOrNull()
            ?: return DrillEvaluationResult(passed = true)
        val strokes = input.strokes
        val segLen = DrillGeometryMath.distance(seg.start, seg.end).coerceAtLeast(1f)

        // Normalize stroke direction so start aligns closer to seg.start
        val startPoints = mutableListOf<EvalPoint>()
        val endPoints = mutableListOf<EvalPoint>()
        val midPoints = mutableListOf<EvalPoint>()
        for (s in strokes) {
            val pts = DrillGeometryMath.strokePoints(s.samples)
            val dFirstToStart = DrillGeometryMath.distance(pts.first(), seg.start)
            val dLastToStart = DrillGeometryMath.distance(pts.last(), seg.start)
            if (dFirstToStart <= dLastToStart) {
                startPoints += pts.first()
                endPoints += pts.last()
            } else {
                startPoints += pts.last()
                endPoints += pts.first()
            }
            midPoints += pts[pts.size / 2]
        }

        val startFray = DrillGeometryMath.pointSpreadStdDev(startPoints)
        val endFray = DrillGeometryMath.pointSpreadStdDev(endPoints)
        val midSpread = DrillGeometryMath.pointSpreadStdDev(midPoints)
        val passCountOk = strokes.size >= DrillConfig.T1_3_MIN_PASSES_FOR_PASS
        val startOk = startFray <= DrillConfig.T1_3_MAX_START_FRAY_PX
        val endOk = endFray <= DrillConfig.T1_3_MAX_END_FRAY_PX
        val midOk = midSpread <= DrillConfig.T1_3_MAX_MID_SPREAD_PX

        val cues = mutableListOf<DriftCue>()
        if (!startOk) cues += DriftCue.Marker(seg.start, radius = max(16f, startFray * 0.9f))
        if (!endOk) cues += DriftCue.Marker(seg.end, radius = max(16f, endFray * 0.9f))
        if (!midOk) {
            val midIdeal = EvalPoint((seg.start.x + seg.end.x) * 0.5f, (seg.start.y + seg.end.y) * 0.5f)
            cues += DriftCue.Marker(midIdeal, radius = max(16f, midSpread * 0.85f))
        }

        val hint = when {
            !passCountOk -> "Layer ${DrillConfig.T1_3_MIN_PASSES_FOR_PASS} passes over the same line."
            !startOk -> "Place the nib on the exact same start dot each pass."
            !endOk -> "Release cleanly to calm end-point fraying."
            !midOk -> "Ghost the arc before tracing over it."
            else -> null
        }

        return DrillEvaluationResult(
            passed = passCountOk && startOk && endOk && midOk,
            driftCues = cues,
            diagnosticMetrics = mapOf(
                "passes" to strokes.size.toFloat(),
                "startFrayPx" to startFray,
                "endFrayPx" to endFray,
                "midSpreadPx" to midSpread,
                "meanDevRatio" to (midSpread / segLen)
            ),
            softHint = hint
        )
    }
}

/**
 * `T1.4` C-Curves & S-Curves:
 * Compares drawn curve points against the target quadratic/cubic Bezier polyline and
 * evaluates curvature smoothness (jerk/jitter variance).
 */
object CurveFlowEvaluator {
    fun evaluate(input: DrillEvaluationInput): DrillEvaluationResult {
        val curve = input.guide.primitives.filterIsInstance<GuidePrimitive.Polyline>().firstOrNull()
            ?: return DrillEvaluationResult(passed = true)
        val stroke = input.strokes.last()
        val pts = DrillGeometryMath.strokePoints(stroke.samples)
        val curveLen = DrillGeometryMath.polylineLength(curve.points, curve.isClosed).coerceAtLeast(1f)

        val dists = pts.map { DrillGeometryMath.pointToPolylineDistance(it, curve.points, curve.isClosed) }
        val meanDev = DrillGeometryMath.mean(dists)
        val peakDev = dists.maxOrNull() ?: 0f
        val jerkVar = DrillGeometryMath.computeCurvatureJerkVariance(pts)

        val meanOk = meanDev <= curveLen * DrillConfig.T1_4_MAX_MEAN_DEVIATION_RATIO
        val peakOk = peakDev <= curveLen * DrillConfig.T1_4_MAX_PEAK_DEVIATION_RATIO
        val smoothOk = jerkVar <= DrillConfig.T1_4_MAX_JERK_VARIANCE

        val cues = mutableListOf<DriftCue>()
        if (!meanOk || !peakOk) {
            val worstIdx = dists.indices.maxByOrNull { dists[it] } ?: 0
            val p = pts[worstIdx]
            cues += DriftCue.Segment(p, DrillGeometryMath.closestPointOnPolyline(p, curve.points, curve.isClosed))
        }
        if (!smoothOk && pts.size >= 5) {
            cues += DriftCue.Marker(pts[pts.size / 2], radius = 20f)
        }

        val hint = when {
            !smoothOk -> "Sweep from the elbow or shoulder for fluid flow."
            !meanOk || !peakOk -> "Follow the curve's apex gently."
            else -> null
        }

        return DrillEvaluationResult(
            passed = meanOk && peakOk && smoothOk,
            driftCues = cues,
            diagnosticMetrics = mapOf(
                "meanDevRatio" to (meanDev / curveLen),
                "peakDevRatio" to (peakDev / curveLen),
                "jerkVariance" to jerkVar
            ),
            softHint = hint
        )
    }
}

/**
 * `T2.1` Tapered Strokes:
 * Checks monotonic pressure falloff (`getPressure()`) from heavy entry to feather-light lift,
 * plus alignment to the target arc.
 */
object TaperedStrokesEvaluator {
    fun evaluate(input: DrillEvaluationInput): DrillEvaluationResult {
        val curve = input.guide.primitives.filterIsInstance<GuidePrimitive.Polyline>().firstOrNull()
        val stroke = input.strokes.last()
        val samples = stroke.samples
        val pts = DrillGeometryMath.strokePoints(samples)
        val pressures = samples.map { it.pressure }

        val quarter = max(1, pressures.size / 4)
        val entryMean = DrillGeometryMath.mean(pressures.take(quarter))
        val exitMean = DrillGeometryMath.mean(pressures.takeLast(quarter))
        val drop = entryMean - exitMean

        // Bin pressures into ~8 segments to suppress single-sample sensor chatter
        val binCount = min(8, pressures.size).coerceAtLeast(2)
        val binned = List(binCount) { b ->
            val from = (b * pressures.size) / binCount
            val to = (((b + 1) * pressures.size) / binCount).coerceAtLeast(from + 1).coerceAtMost(pressures.size)
            DrillGeometryMath.mean(pressures.subList(from, to))
        }
        val monoRatio = DrillGeometryMath.monotonicDecreaseRatio(binned)

        var meanDevRatio = 0f
        var guideOk = true
        val cues = mutableListOf<DriftCue>()
        if (curve != null) {
            val len = DrillGeometryMath.polylineLength(curve.points).coerceAtLeast(1f)
            val dists = pts.map { DrillGeometryMath.pointToPolylineDistance(it, curve.points) }
            meanDevRatio = DrillGeometryMath.mean(dists) / len
            guideOk = meanDevRatio <= DrillConfig.T2_1_MAX_DEVIATION_RATIO
            if (!guideOk) {
                val worst = dists.indices.maxByOrNull { dists[it] } ?: 0
                cues += DriftCue.Segment(pts[worst], DrillGeometryMath.closestPointOnPolyline(pts[worst], curve.points))
            }
        }

        val entryOk = entryMean >= DrillConfig.T2_1_MIN_ENTRY_PRESSURE
        val exitOk = exitMean <= DrillConfig.T2_1_MAX_EXIT_PRESSURE
        val dropOk = drop >= DrillConfig.T2_1_MIN_PRESSURE_DROP
        val monoOk = monoRatio >= DrillConfig.T2_1_MIN_MONOTONIC_RATIO

        if (!entryOk) cues += DriftCue.Marker(pts.first(), 18f)
        if (!exitOk) cues += DriftCue.Marker(pts.last(), 18f)

        val hint = when {
            !entryOk -> "Settle firmer at the start of the stroke."
            !exitOk -> "Feather the nib lighter as you lift off."
            !dropOk || !monoOk -> "Ease pressure gradually without pressing back down."
            !guideOk -> "Keep the tapered arc riding closer to the guide."
            else -> null
        }

        return DrillEvaluationResult(
            passed = entryOk && exitOk && dropOk && monoOk && guideOk,
            driftCues = cues,
            diagnosticMetrics = mapOf(
                "entryPressure" to entryMean,
                "exitPressure" to exitMean,
                "pressureDrop" to drop,
                "monotonicRatio" to monoRatio,
                "meanDevRatio" to meanDevRatio
            ),
            softHint = hint
        )
    }
}

/**
 * `T2.2` Line-Weight Hierarchy:
 * Compares mean stroke pressure near foreground/shadow edges vs lit edges.
 */
object LineWeightHierarchyEvaluator {
    fun evaluate(input: DrillEvaluationInput): DrillEvaluationResult {
        val segments = input.guide.primitives.filterIsInstance<GuidePrimitive.LineSegment>()
        val fgSegs = segments.filter { it.role == GuideRole.FOREGROUND_SHADOW }
        val litSegs = segments.filter { it.role == GuideRole.LIT_EDGE }
        if (fgSegs.isEmpty() || litSegs.isEmpty()) return DrillEvaluationResult(passed = true)

        val refSpan = min(input.guide.viewportWidth, input.guide.viewportHeight).coerceAtLeast(1f)
        val classifyTol = refSpan * DrillConfig.T2_2_EDGE_CLASSIFY_DISTANCE_RATIO

        val fgPressures = mutableListOf<Float>()
        val litPressures = mutableListOf<Float>()
        for (stroke in input.strokes) {
            for (sample in stroke.samples) {
                val p = EvalPoint(sample.x, sample.y)
                val dFg = fgSegs.minOf { DrillGeometryMath.pointToSegmentDistance(p, it.start, it.end) }
                val dLit = litSegs.minOf { DrillGeometryMath.pointToSegmentDistance(p, it.start, it.end) }
                if (min(dFg, dLit) <= classifyTol) {
                    if (dFg <= dLit) fgPressures += sample.pressure else litPressures += sample.pressure
                }
            }
        }

        val fgMean = DrillGeometryMath.mean(fgPressures)
        val litMean = DrillGeometryMath.mean(litPressures)
        val contrast = fgMean - litMean

        val hasBoth = fgPressures.isNotEmpty() && litPressures.isNotEmpty()
        val fgOk = fgMean >= DrillConfig.T2_2_MIN_FOREGROUND_MEAN
        val litOk = litMean <= DrillConfig.T2_2_MAX_LIT_MEAN
        val contrastOk = contrast >= DrillConfig.T2_2_MIN_PRESSURE_CONTRAST

        val cues = mutableListOf<DriftCue>()
        if (fgPressures.isEmpty() || !fgOk) {
            fgSegs.forEach { cues += DriftCue.Segment(it.start, it.end) }
        } else if (litPressures.isEmpty() || !litOk) {
            litSegs.forEach { cues += DriftCue.Segment(it.start, it.end) }
        } else if (!contrastOk) {
            fgSegs.firstOrNull()?.let { cues += DriftCue.Segment(it.start, it.end) }
        }

        val hint = when {
            !hasBoth -> "Trace both the shaded foreground and lit upper edges."
            !fgOk -> "Give the foreground/shadow edges firmer weight."
            !litOk -> "Keep the lit background edges whisper light."
            !contrastOk -> "Widen the contrast between shadow and lit lines."
            else -> null
        }

        return DrillEvaluationResult(
            passed = hasBoth && fgOk && litOk && contrastOk,
            driftCues = cues,
            diagnosticMetrics = mapOf(
                "foregroundMeanPressure" to fgMean,
                "litMeanPressure" to litMean,
                "pressureContrast" to contrast
            ),
            softHint = hint
        )
    }
}

/**
 * `T2.3` Tilted Hatching:
 * Verifies sustained S Pen barrel tilt (`AXIS_TILT`) and even stroke spacing rising smoothly
 * from light density (10%) on the left to dark density (90%) on the right.
 */
object TiltedHatchingEvaluator {
    fun evaluate(input: DrillEvaluationInput): DrillEvaluationResult {
        val band = input.guide.primitives.filterIsInstance<GuidePrimitive.HatchBand>().firstOrNull()
            ?: return DrillEvaluationResult(passed = true)
        val allSamples = input.strokes.flatMap { it.samples }
        val tiltedCount = allSamples.count { it.tiltRadians >= DrillConfig.T2_3_MIN_TILT_RADIANS }
        val tiltedRatio = if (allSamples.isEmpty()) 0f else tiltedCount.toFloat() / allSamples.size.toFloat()

        val bandWidth = (band.right - band.left).coerceAtLeast(1f)
        val bandCount = DrillConfig.T2_3_BAND_COUNT
        val bandCounts = IntArray(bandCount)
        val strokeCentersX = mutableListOf<Float>()

        for (stroke in input.strokes) {
            val mid = stroke.samples[stroke.samples.size / 2]
            if (mid.x in band.left..band.right && mid.y in (band.top - 40f)..(band.bottom + 40f)) {
                strokeCentersX += mid.x
                val idx = (((mid.x - band.left) / bandWidth) * bandCount).toInt().coerceIn(0, bandCount - 1)
                bandCounts[idx]++
            }
        }

        val sortedX = strokeCentersX.sorted()
        val gaps = if (sortedX.size >= 3) {
            List(sortedX.size - 1) { i -> (sortedX[i + 1] - sortedX[i]).coerceAtLeast(0f) }
        } else {
            emptyList()
        }
        val spacingCv = if (gaps.isNotEmpty() && DrillGeometryMath.mean(gaps) > 1e-3f) {
            DrillGeometryMath.stdDev(gaps) / DrillGeometryMath.mean(gaps)
        } else {
            0f
        }

        // Value gradient check: right half should carry more hatch density than left half
        val leftDensity = bandCounts.take(bandCount / 2).sum()
        val rightDensity = bandCounts.takeLast(bandCount / 2).sum()
        val gradientOk = rightDensity >= leftDensity && rightDensity > 0

        val tiltOk = tiltedRatio >= DrillConfig.T2_3_MIN_TILTED_SAMPLE_RATIO
        val countOk = input.strokes.size >= DrillConfig.T2_3_MIN_STROKES
        val spacingOk = gaps.isEmpty() || spacingCv <= DrillConfig.T2_3_MAX_SPACING_CV

        val cues = mutableListOf<DriftCue>()
        val midY = (band.top + band.bottom) * 0.5f
        if (!tiltOk) {
            cues += DriftCue.Marker(EvalPoint((band.left + band.right) * 0.5f, midY), radius = 28f)
        }
        if (!gradientOk) {
            cues += DriftCue.Segment(
                EvalPoint(band.right - bandWidth * 0.2f, band.top),
                EvalPoint(band.right - bandWidth * 0.2f, band.bottom)
            )
        }

        val hint = when {
            !tiltOk -> "Lean the S Pen barrel gently for side-graphite shading."
            !countOk -> "Layer a few more diagonal passes across the band."
            !gradientOk -> "Pack strokes denser toward the shadow side."
            !spacingOk -> "Keep hatch stroke rhythm steadier."
            else -> null
        }

        return DrillEvaluationResult(
            passed = tiltOk && countOk && gradientOk && spacingOk,
            driftCues = cues,
            diagnosticMetrics = mapOf(
                "tiltedSampleRatio" to tiltedRatio,
                "strokeCount" to input.strokes.size.toFloat(),
                "leftDensity" to leftDensity.toFloat(),
                "rightDensity" to rightDensity.toFloat(),
                "spacingCv" to spacingCv
            ),
            softHint = hint
        )
    }
}

/**
 * `T3.1` Ellipses in Planes:
 * Single-stroke closed loop check + tangency fit against the 4 midpoints of the tilted quad.
 */
object EllipsesInPlanesEvaluator {
    fun evaluate(input: DrillEvaluationInput): DrillEvaluationResult {
        val quad = input.guide.primitives
            .filterIsInstance<GuidePrimitive.Polyline>()
            .firstOrNull { it.role == GuideRole.SECONDARY }
            ?: return DrillEvaluationResult(passed = true)
        val midpoints = input.guide.primitives
            .filterIsInstance<GuidePrimitive.AnchorDot>()
            .map { it.point }

        val stroke = input.strokes.last()
        val pts = DrillGeometryMath.strokePoints(stroke.samples)
        val perimeter = DrillGeometryMath.strokeLength(stroke.samples).coerceAtLeast(1f)
        val quadSpan = max(
            DrillGeometryMath.distance(quad.points[0], quad.points[1]),
            DrillGeometryMath.distance(quad.points[1], quad.points[2])
        ).coerceAtLeast(1f)

        val loopGap = DrillGeometryMath.distance(pts.first(), pts.last())
        val loopRatio = loopGap / perimeter
        val loopOk = loopRatio <= DrillConfig.T3_1_MAX_LOOP_GAP_RATIO

        val midpointTol = quadSpan * DrillConfig.T3_1_MIDPOINT_TANGENCY_TOLERANCE_RATIO
        val tangentMisses = midpoints.filter { mp ->
            pts.minOf { DrillGeometryMath.distance(it, mp) } > midpointTol
        }
        val tangencyOk = tangentMisses.isEmpty()

        val outsideRatio = pts.count { !DrillGeometryMath.isPointInsidePolygon(it, quad.points, marginPx = 12f) }
            .toFloat() / pts.size.coerceAtLeast(1).toFloat()
        val containedOk = outsideRatio <= DrillConfig.T3_1_MAX_OUTSIDE_POINTS_RATIO

        val cues = mutableListOf<DriftCue>()
        if (!loopOk) {
            cues += DriftCue.Segment(pts.first(), pts.last())
        }
        tangentMisses.forEach { cues += DriftCue.Marker(it, radius = 16f) }

        val hint = when {
            !loopOk -> "Close the ellipse smoothly in one continuous motion."
            !tangencyOk -> "Kiss all four plane midpoints cleanly."
            !containedOk -> "Tuck the ellipse gently inside the perspective quad."
            else -> null
        }

        return DrillEvaluationResult(
            passed = loopOk && tangencyOk && containedOk,
            driftCues = cues,
            diagnosticMetrics = mapOf(
                "loopGapRatio" to loopRatio,
                "tangentMissCount" to tangentMisses.size.toFloat(),
                "outsideRatio" to outsideRatio
            ),
            softHint = hint
        )
    }
}

/**
 * `T3.2` Rotating Boxes:
 * Checks drawn edge straightness and convergence consistency toward 1-pt, 2-pt, or 3-pt
 * vanishing point guides.
 */
object RotatingBoxesEvaluator {
    fun evaluate(input: DrillEvaluationInput): DrillEvaluationResult {
        val vps = input.guide.primitives.filterIsInstance<GuidePrimitive.VanishingPoint>().map { it.point }
        if (vps.isEmpty()) return DrillEvaluationResult(passed = true)

        val refSpan = min(input.guide.viewportWidth, input.guide.viewportHeight).coerceAtLeast(1f)
        val maxStraightErr = refSpan * DrillConfig.T3_2_MAX_EDGE_STRAIGHTNESS_DEVIATION_RATIO

        val cues = mutableListOf<DriftCue>()
        var straightFailures = 0
        val convErrors = mutableListOf<Float>()

        for (stroke in input.strokes) {
            val pts = DrillGeometryMath.strokePoints(stroke.samples)
            val chord = DrillGeometryMath.distance(pts.first(), pts.last())
            if (chord < 24f) continue

            val bend = DrillGeometryMath.straightnessMaxDeviation(pts)
            if (bend > maxStraightErr) {
                straightFailures++
                cues += DriftCue.Segment(pts.first(), pts.last())
            }

            // Skip nearly vertical/horizontal front-face edges when measuring VP convergence
            val angleDeg = abs(Math.toDegrees(DrillGeometryMath.lineDirectionAngle(pts.first(), pts.last()).toDouble())).toFloat()
            val isCardinalAxis = angleDeg < 10f || abs(angleDeg - 90f) < 10f || abs(angleDeg - 180f) < 10f
            if (!isCardinalAxis || input.guide.perspectiveMode == 3) {
                val bestVpErr = vps.minOf { vp ->
                    DrillGeometryMath.convergenceAngleErrorDegrees(pts.first(), pts.last(), vp)
                }
                convErrors += bestVpErr
                if (bestVpErr > DrillConfig.T3_2_MAX_CONVERGENCE_ERROR_DEGREES) {
                    val mid = EvalPoint((pts.first().x + pts.last().x) * 0.5f, (pts.first().y + pts.last().y) * 0.5f)
                    cues += DriftCue.Marker(mid, radius = 15f)
                }
            }
        }

        val countOk = input.strokes.size >= DrillConfig.T3_2_MIN_DRAWN_EDGES
        val straightOk = straightFailures == 0
        val meanConvErr = if (convErrors.isEmpty()) 0f else DrillGeometryMath.mean(convErrors)
        val convOk = meanConvErr <= DrillConfig.T3_2_MAX_CONVERGENCE_ERROR_DEGREES

        val hint = when {
            !countOk -> "Complete the receding box edges toward the vanishing points."
            !straightOk -> "Pull each box edge in a straight ghosted shot."
            !convOk -> "Angle receding edges gently toward the ${input.guide.perspectiveMode}-point horizon."
            else -> null
        }

        return DrillEvaluationResult(
            passed = countOk && straightOk && convOk,
            driftCues = cues.take(5),
            diagnosticMetrics = mapOf(
                "edgeCount" to input.strokes.size.toFloat(),
                "straightFailures" to straightFailures.toFloat(),
                "meanConvergenceErrorDeg" to meanConvErr
            ),
            softHint = hint
        )
    }
}

/**
 * `T3.3` Cylinders & Cones:
 * Evaluates minor-axis alignment between opposing end-cap ellipses and tangent side walls.
 */
object CylindersConesEvaluator {
    fun evaluate(input: DrillEvaluationInput): DrillEvaluationResult {
        val axisSeg = input.guide.primitives
            .filterIsInstance<GuidePrimitive.LineSegment>()
            .firstOrNull { it.role == GuideRole.MINOR_AXIS }
            ?: return DrillEvaluationResult(passed = true)
        val wallSegs = input.guide.primitives
            .filterIsInstance<GuidePrimitive.LineSegment>()
            .filter { it.role == GuideRole.PRIMARY }

        val axisAngle = DrillGeometryMath.lineDirectionAngle(axisSeg.start, axisSeg.end)
        val axisLen = DrillGeometryMath.distance(axisSeg.start, axisSeg.end).coerceAtLeast(1f)
        val centerOffsetTol = axisLen * DrillConfig.T3_3_MAX_CENTER_OFFSET_RATIO

        // Closed/looping strokes are candidate end-cap ellipses
        val ellipseStrokes = input.strokes.filter { s ->
            val pts = DrillGeometryMath.strokePoints(s.samples)
            val len = DrillGeometryMath.strokeLength(s.samples).coerceAtLeast(1f)
            pts.size >= 8 && DrillGeometryMath.distance(pts.first(), pts.last()) / len < 0.28f
        }

        val cues = mutableListOf<DriftCue>()
        val axisErrors = mutableListOf<Float>()
        val offsetErrors = mutableListOf<Float>()

        for (e in ellipseStrokes) {
            val pts = DrillGeometryMath.strokePoints(e.samples)
            val pca = DrillGeometryMath.computePrincipalAxes(pts)
            val errDeg = DrillGeometryMath.undirectedLineAngleErrorDegrees(pca.minorAngleRad, axisAngle)
            val offPx = DrillGeometryMath.pointToSegmentDistance(pca.centroid, axisSeg.start, axisSeg.end)
            axisErrors += errDeg
            offsetErrors += offPx
            if (errDeg > DrillConfig.T3_3_MAX_MINOR_AXIS_ANGLE_ERROR_DEGREES || offPx > centerOffsetTol) {
                cues += DriftCue.Marker(pca.centroid, radius = 18f)
            }
        }

        val hasCaps = ellipseStrokes.size >= 2
        val meanAxisErr = if (axisErrors.isEmpty()) 90f else DrillGeometryMath.mean(axisErrors)
        val meanOffset = if (offsetErrors.isEmpty()) Float.MAX_VALUE else DrillGeometryMath.mean(offsetErrors)
        val axisOk = hasCaps && meanAxisErr <= DrillConfig.T3_3_MAX_MINOR_AXIS_ANGLE_ERROR_DEGREES
        val centerOk = hasCaps && meanOffset <= centerOffsetTol

        // Side wall tangency check
        val wallTol = axisLen * DrillConfig.T3_3_MAX_WALL_TANGENCY_RATIO
        var wallOk = true
        if (wallSegs.isNotEmpty() && input.strokes.size >= 4) {
            val openStrokes = input.strokes.filterNot { it in ellipseStrokes }
            for (wall in wallSegs) {
                val best = openStrokes.minOfOrNull { s ->
                    val pts = DrillGeometryMath.strokePoints(s.samples)
                    DrillGeometryMath.mean(pts.map { DrillGeometryMath.pointToSegmentDistance(it, wall.start, wall.end) })
                } ?: Float.MAX_VALUE
                if (best > wallTol) {
                    wallOk = false
                    cues += DriftCue.Segment(wall.start, wall.end)
                }
            }
        }

        if (!hasCaps) {
            cues += DriftCue.Marker(axisSeg.start, 18f)
            cues += DriftCue.Marker(axisSeg.end, 18f)
        }

        val hint = when {
            !hasCaps -> "Draw both opposing end-cap ellipses around the spine."
            !axisOk -> "Square each ellipse's minor axis onto the central line."
            !centerOk -> "Center the end-caps cleanly over the spine."
            !wallOk -> "Connect the outer ellipse rims with crisp tangent walls."
            else -> null
        }

        return DrillEvaluationResult(
            passed = hasCaps && axisOk && centerOk && wallOk,
            driftCues = cues,
            diagnosticMetrics = mapOf(
                "capCount" to ellipseStrokes.size.toFloat(),
                "meanMinorAxisErrorDeg" to meanAxisErr,
                "meanCenterOffsetRatio" to (meanOffset / axisLen).coerceAtMost(9f)
            ),
            softHint = hint
        )
    }
}

/**
 * `T3.4` Organic Ribbons & Sausages:
 * Evaluates outer silhouette contour fidelity and wrap-around cross-contour curves.
 */
object OrganicRibbonsEvaluator {
    fun evaluate(input: DrillEvaluationInput): DrillEvaluationResult {
        val silhouettes = input.guide.primitives
            .filterIsInstance<GuidePrimitive.Polyline>()
            .filter { it.role == GuideRole.PRIMARY }
        val wraps = input.guide.primitives
            .filterIsInstance<GuidePrimitive.Polyline>()
            .filter { it.role == GuideRole.CONTOUR_WRAP }

        if (silhouettes.isEmpty()) return DrillEvaluationResult(passed = true)
        val refLen = DrillGeometryMath.polylineLength(silhouettes.first().points).coerceAtLeast(1f)
        val silTol = refLen * DrillConfig.T3_4_MAX_SILHOUETTE_DEVIATION_RATIO
        val wrapTol = refLen * DrillConfig.T3_4_MAX_CONTOUR_DEVIATION_RATIO

        val matchedSilhouettes = silhouettes.filter { sil ->
            input.strokes.any { s ->
                val pts = DrillGeometryMath.strokePoints(s.samples)
                DrillGeometryMath.mean(pts.map { DrillGeometryMath.pointToPolylineDistance(it, sil.points) }) <= silTol
            }
        }
        val matchedWraps = wraps.filter { wrap ->
            input.strokes.any { s ->
                val pts = DrillGeometryMath.strokePoints(s.samples)
                val meanDist = DrillGeometryMath.mean(pts.map { DrillGeometryMath.pointToPolylineDistance(it, wrap.points) })
                meanDist <= wrapTol
            }
        }

        val silOk = matchedSilhouettes.size == silhouettes.size
        val wrapOk = matchedWraps.size >= min(DrillConfig.T3_4_MIN_CONTOUR_WRAPS, wraps.size)

        val cues = mutableListOf<DriftCue>()
        silhouettes.filterNot { it in matchedSilhouettes }.forEach { sil ->
            cues += DriftCue.Arc(sil.points)
        }
        if (!wrapOk) {
            wraps.filterNot { it in matchedWraps }.forEach { wrap ->
                cues += DriftCue.Arc(wrap.points)
            }
        }

        val hint = when {
            !silOk -> "Sweep both outer ribbon silhouettes smoothly."
            !wrapOk -> "Wrap curved cross-contours across the tube to turn the form."
            else -> null
        }

        return DrillEvaluationResult(
            passed = silOk && wrapOk,
            driftCues = cues,
            diagnosticMetrics = mapOf(
                "matchedSilhouettes" to matchedSilhouettes.size.toFloat(),
                "matchedWraps" to matchedWraps.size.toFloat()
            ),
            softHint = hint
        )
    }
}
