package com.cartographer.app

import com.cartographer.app.engine.eval.DrillConfig
import com.cartographer.app.engine.eval.DrillEvaluationInput
import com.cartographer.app.engine.eval.DrillEvaluatorEngine
import com.cartographer.app.engine.eval.DrillGuideFactory
import com.cartographer.app.engine.eval.EvalPoint
import com.cartographer.app.engine.eval.EvalStroke
import com.cartographer.app.engine.eval.GuidePrimitive
import com.cartographer.app.engine.eval.GuideRole
import com.cartographer.app.engine.spen.StylusSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class Phase4EvaluatorsTest {

    private fun lineStroke(
        start: EvalPoint,
        end: EvalPoint,
        steps: Int = 20,
        durationMs: Long = 350L,
        pressureAt: (Float) -> Float = { 0.6f },
        tiltAt: (Float) -> Float = { 0.35f },
        wobbleOffset: (Float) -> Float = { 0f }
    ): EvalStroke {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len
        val ny = dx / len
        val samples = List(steps + 1) { i ->
            val t = i.toFloat() / steps.toFloat()
            val wobble = wobbleOffset(t)
            StylusSample(
                x = start.x + dx * t + nx * wobble,
                y = start.y + dy * t + ny * wobble,
                pressure = pressureAt(t),
                tiltRadians = tiltAt(t),
                orientationRadians = 0f,
                distance = 0f,
                timestampMs = (t * durationMs).toLong()
            )
        }
        return EvalStroke(samples)
    }

    private fun polylineStroke(
        points: List<EvalPoint>,
        durationMs: Long = 500L,
        pressureAt: (Float) -> Float = { 0.6f },
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        tiltRadians: Float = 0.3f,
        jitterPx: (Int) -> Float = { 0f }
    ): EvalStroke {
        val samples = points.mapIndexed { idx, pt ->
            val t = idx.toFloat() / (points.size - 1).coerceAtLeast(1).toFloat()
            StylusSample(
                x = pt.x + offsetX + jitterPx(idx),
                y = pt.y + offsetY + jitterPx(idx) * 0.7f,
                pressure = pressureAt(t),
                tiltRadians = tiltRadians,
                orientationRadians = 0f,
                distance = 0f,
                timestampMs = (t * durationMs).toLong()
            )
        }
        return EvalStroke(samples)
    }

    @Test
    fun drillConfigHasLockedV1Defaults() {
        assertEquals(5, DrillConfig.repsFor("T1.1", stageIndex = 0))
        assertEquals(5, DrillConfig.repsFor("T1.4", stageIndex = 1))
        assertEquals(5, DrillConfig.repsFor("T2.1", stageIndex = 2))
        assertEquals(3, DrillConfig.repsFor("T2.2", stageIndex = 0))
        assertEquals(3, DrillConfig.repsFor("T2.3", stageIndex = 1))
        assertEquals(3, DrillConfig.repsFor("T3.1", stageIndex = 0))
        assertEquals(3, DrillConfig.repsFor("T3.4", stageIndex = 2))
        assertEquals(1, DrillConfig.repsFor("T1.4", stageIndex = 3)) // Boss
        assertEquals(3, DrillConfig.REQUIRED_HOVER_PASSES)
        assertFalse(DrillConfig.BOSS_TIMED_BY_DEFAULT)
        assertEquals(3, DrillConfig.BOSS_SOFT_RESET_ATTEMPTS)
    }

    @Test
    fun guideFactoryBuildsAllElevenDrillsAcrossBothOrientationsAndStages() {
        val drills = listOf(
            "T1.1" to "HOVER_GHOSTING",
            "T1.2" to "POINT_TO_POINT",
            "T1.3" to "SUPERIMPOSED_TRACKS",
            "T1.4" to "CURVE_FLOW",
            "T2.1" to "TAPERED_STROKES",
            "T2.2" to "LINE_WEIGHT_HIERARCHY",
            "T2.3" to "TILTED_HATCHING",
            "T3.1" to "ELLIPSES_IN_PLANES",
            "T3.2" to "ROTATING_BOXES",
            "T3.3" to "CYLINDERS_CONES",
            "T3.4" to "ORGANIC_RIBBONS"
        )
        val viewports = listOf(1280f to 800f, 800f to 1280f) // Landscape & Portrait
        for ((w, h) in viewports) {
            for ((nodeId, evalType) in drills) {
                for (stage in 0..3) {
                    val g = DrillGuideFactory.buildGuide(nodeId, evalType, stage, repIndex = 0, w, h)
                    assertTrue("$nodeId stage $stage should have primitives", g.primitives.isNotEmpty())
                    val a = DrillGuideFactory.buildGuide(nodeId, evalType, stage, repIndex = 0, w, h)
                    assertEquals("Guides must be deterministic", g, a)
                }
            }
        }
    }

    @Test
    fun emptyStrokeReturnsGracefulFailureWithAnchorCue() {
        val guide = DrillGuideFactory.buildGuide("T1.1", "HOVER_GHOSTING", 0, 0, 1280f, 800f)
        val result = DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, emptyList(), hoverPassCount = 0))
        assertFalse(result.passed)
        assertTrue(result.driftCues.isNotEmpty())
        assertNotNull(result.softHint)
    }

    @Test
    fun t1_1_hoverGhostingChecksPassCountAndDeviation() {
        val guide = DrillGuideFactory.buildGuide("T1.1", "HOVER_GHOSTING", 0, 0, 1280f, 800f)
        val seg = guide.primitives.filterIsInstance<GuidePrimitive.LineSegment>().first()

        val goodStroke = lineStroke(seg.start, seg.end, durationMs = 400L)
        val passResult = DrillEvaluatorEngine.evaluate(
            DrillEvaluationInput(guide, listOf(goodStroke), hoverPassCount = 3)
        )
        assertTrue("Expected pass with 3 hover passes and clean line", passResult.passed)

        val missingHoverResult = DrillEvaluatorEngine.evaluate(
            DrillEvaluationInput(guide, listOf(goodStroke), hoverPassCount = 1)
        )
        assertFalse("Expected fail when hover passes < 3", missingHoverResult.passed)
        assertTrue(missingHoverResult.driftCues.isNotEmpty())

        val driftedStroke = lineStroke(seg.start, seg.end, wobbleOffset = { t -> sin(t * PI).toFloat() * 90f })
        val driftResult = DrillEvaluatorEngine.evaluate(
            DrillEvaluationInput(guide, listOf(driftedStroke), hoverPassCount = 3)
        )
        assertFalse("Expected fail on large arc drift", driftResult.passed)
        assertTrue(driftResult.driftCues.isNotEmpty())
    }

    @Test
    fun t1_2_pointToPointFlagsSlowWobbleAndRewardsFastShot() {
        val guide = DrillGuideFactory.buildGuide("T1.2", "POINT_TO_POINT", 0, 0, 1280f, 800f)
        val seg = guide.primitives.filterIsInstance<GuidePrimitive.LineSegment>().first()

        val fastShot = lineStroke(seg.start, seg.end, durationMs = 350L)
        assertTrue(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, listOf(fastShot))).passed)

        val slowDrag = lineStroke(seg.start, seg.end, durationMs = 5000L)
        val slowResult = DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, listOf(slowDrag)))
        assertFalse("Slow drag should be flagged", slowResult.passed)
        assertTrue(slowResult.driftCues.isNotEmpty())
    }

    @Test
    fun t1_3_superimposedTracksEvaluatesStartAndEndFrayVariance() {
        val guide = DrillGuideFactory.buildGuide("T1.3", "SUPERIMPOSED_TRACKS", 0, 0, 1280f, 800f)
        val seg = guide.primitives.filterIsInstance<GuidePrimitive.LineSegment>().first()

        val tightPasses = List(5) { idx ->
            val j = (idx - 2) * 3f
            lineStroke(
                EvalPoint(seg.start.x + j, seg.start.y + j * 0.5f),
                EvalPoint(seg.end.x - j * 0.5f, seg.end.y + j * 0.5f)
            )
        }
        assertTrue(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, tightPasses)).passed)

        val frayedPasses = List(5) { idx ->
            val spread = (idx - 2) * 45f
            lineStroke(
                EvalPoint(seg.start.x, seg.start.y + spread),
                EvalPoint(seg.end.x, seg.end.y - spread)
            )
        }
        val frayResult = DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, frayedPasses))
        assertFalse("Frayed ends should fail", frayResult.passed)
        assertTrue(frayResult.driftCues.isNotEmpty())
    }

    @Test
    fun t1_4_curveFlowValidatesBezierMatchAndSmoothness() {
        val guide = DrillGuideFactory.buildGuide("T1.4", "CURVE_FLOW", 0, 1, 1280f, 800f)
        val poly = guide.primitives.filterIsInstance<GuidePrimitive.Polyline>().first()

        val smooth = polylineStroke(poly.points)
        assertTrue(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, listOf(smooth))).passed)

        val jittery = polylineStroke(poly.points, jitterPx = { idx -> if (idx % 2 == 0) 28f else -28f })
        val jitterResult = DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, listOf(jittery)))
        assertFalse("Jittery curve should fail smoothness check", jitterResult.passed)
        assertTrue(jitterResult.driftCues.isNotEmpty())
    }

    @Test
    fun t2_1_taperedStrokesRequiresMonotonicPressureFalloff() {
        val guide = DrillGuideFactory.buildGuide("T2.1", "TAPERED_STROKES", 0, 0, 1280f, 800f)
        val poly = guide.primitives.filterIsInstance<GuidePrimitive.Polyline>().first()

        val goodTaper = polylineStroke(poly.points, pressureAt = { t -> (0.90f - 0.80f * t).coerceIn(0.05f, 1f) })
        assertTrue(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, listOf(goodTaper))).passed)

        val flatPressure = polylineStroke(poly.points, pressureAt = { 0.6f })
        val flatResult = DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, listOf(flatPressure)))
        assertFalse("Flat pressure stroke should fail taper check", flatResult.passed)
        assertTrue(flatResult.driftCues.isNotEmpty())

        val reverseTaper = polylineStroke(poly.points, pressureAt = { t -> 0.1f + 0.8f * t })
        assertFalse(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, listOf(reverseTaper))).passed)
    }

    @Test
    fun t2_2_lineWeightHierarchyComparesForegroundVsLitPressure() {
        val guide = DrillGuideFactory.buildGuide("T2.2", "LINE_WEIGHT_HIERARCHY", 0, 0, 1280f, 800f)
        val segs = guide.primitives.filterIsInstance<GuidePrimitive.LineSegment>()
        val fg = segs.filter { it.role == GuideRole.FOREGROUND_SHADOW }
        val lit = segs.filter { it.role == GuideRole.LIT_EDGE }

        val goodStrokes = fg.map { lineStroke(it.start, it.end, pressureAt = { 0.82f }) } +
            lit.map { lineStroke(it.start, it.end, pressureAt = { 0.28f }) }
        assertTrue(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, goodStrokes)).passed)

        val invertedStrokes = fg.map { lineStroke(it.start, it.end, pressureAt = { 0.25f }) } +
            lit.map { lineStroke(it.start, it.end, pressureAt = { 0.80f }) }
        val invertedResult = DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, invertedStrokes))
        assertFalse("Inverted line weight should fail", invertedResult.passed)
        assertTrue(invertedResult.driftCues.isNotEmpty())
    }

    @Test
    fun t2_3_tiltedHatchingValidatesBarrelTiltAndDensityGradient() {
        val guide = DrillGuideFactory.buildGuide("T2.3", "TILTED_HATCHING", 0, 0, 1280f, 800f)
        val band = guide.primitives.filterIsInstance<GuidePrimitive.HatchBand>().first()
        val w = band.right - band.left

        // More strokes packed toward the right (shadow) side with strong barrel tilt
        val xFractions = listOf(0.10f, 0.30f, 0.50f, 0.62f, 0.72f, 0.80f, 0.88f, 0.94f)
        val goodHatch = xFractions.map { f ->
            val x = band.left + w * f
            lineStroke(
                EvalPoint(x - 16f, band.bottom),
                EvalPoint(x + 16f, band.top),
                tiltAt = { 0.72f }
            )
        }
        assertTrue(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, goodHatch)).passed)

        // Upright stylus (no tilt) fails
        val uprightHatch = xFractions.map { f ->
            val x = band.left + w * f
            lineStroke(
                EvalPoint(x - 16f, band.bottom),
                EvalPoint(x + 16f, band.top),
                tiltAt = { 0.05f }
            )
        }
        assertFalse(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, uprightHatch)).passed)
    }

    @Test
    fun t3_1_ellipsesInPlanesChecksClosureAndMidpointTangency() {
        val guide = DrillGuideFactory.buildGuide("T3.1", "ELLIPSES_IN_PLANES", 0, 0, 1280f, 800f)
        val idealEllipse = guide.primitives
            .filterIsInstance<GuidePrimitive.Polyline>()
            .first { it.role == GuideRole.PRIMARY }
        val closedPoints = idealEllipse.points + idealEllipse.points.first()
        val goodStroke = polylineStroke(closedPoints)
        assertTrue(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, listOf(goodStroke))).passed)

        // Open half-ellipse should fail closure & tangency
        val openHalf = polylineStroke(idealEllipse.points.take(idealEllipse.points.size / 2))
        val failResult = DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, listOf(openHalf)))
        assertFalse(failResult.passed)
        assertTrue(failResult.driftCues.isNotEmpty())
    }

    @Test
    fun t3_2_rotatingBoxesEvaluatesStraightEdgesAndVpConvergence() {
        val guide = DrillGuideFactory.buildGuide("T3.2", "ROTATING_BOXES", 0, 1, 1280f, 800f) // 2-pt perspective
        val primarySegs = guide.primitives
            .filterIsInstance<GuidePrimitive.LineSegment>()
            .filter { it.role == GuideRole.PRIMARY }
        val goodEdges = primarySegs.map { lineStroke(it.start, it.end) }
        assertTrue(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, goodEdges)).passed)

        // Curved/wobbly edges fail straightness
        val bentEdges = primarySegs.map {
            lineStroke(it.start, it.end, wobbleOffset = { t -> sin(t * PI).toFloat() * 85f })
        }
        val bentResult = DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, bentEdges))
        assertFalse(bentResult.passed)
        assertTrue(bentResult.driftCues.isNotEmpty())
    }

    @Test
    fun t3_3_cylindersConesChecksMinorAxisAlignmentAndWalls() {
        val guide = DrillGuideFactory.buildGuide("T3.3", "CYLINDERS_CONES", 0, 0, 1280f, 800f)
        val caps = guide.primitives.filterIsInstance<GuidePrimitive.Polyline>()
        val walls = guide.primitives
            .filterIsInstance<GuidePrimitive.LineSegment>()
            .filter { it.role == GuideRole.PRIMARY }

        val goodStrokes = caps.map { polylineStroke(it.points + it.points.first()) } +
            walls.map { lineStroke(it.start, it.end) }
        assertTrue(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, goodStrokes)).passed)

        // Missing opposing end-cap fails
        val oneCap = listOf(polylineStroke(caps.first().points + caps.first().points.first()))
        assertFalse(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, oneCap)).passed)
    }

    @Test
    fun t3_4_organicRibbonsValidatesSilhouettesAndContourWraps() {
        val guide = DrillGuideFactory.buildGuide("T3.4", "ORGANIC_RIBBONS", 0, 0, 1280f, 800f)
        val silhouettes = guide.primitives
            .filterIsInstance<GuidePrimitive.Polyline>()
            .filter { it.role == GuideRole.PRIMARY }
        val wraps = guide.primitives
            .filterIsInstance<GuidePrimitive.Polyline>()
            .filter { it.role == GuideRole.CONTOUR_WRAP }

        val goodStrokes = silhouettes.map { polylineStroke(it.points) } +
            wraps.map { polylineStroke(it.points) }
        assertTrue(DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, goodStrokes)).passed)

        // Missing cross-contour wraps fails
        val noWraps = silhouettes.map { polylineStroke(it.points) }
        val failResult = DrillEvaluatorEngine.evaluate(DrillEvaluationInput(guide, noWraps))
        assertFalse("Ribbon without cross-contour wraps should fail", failResult.passed)
        assertTrue(failResult.driftCues.isNotEmpty())
    }
}
