package com.cartographer.app.engine.eval

import com.cartographer.app.engine.spen.StylusSample
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure deterministic geometry & telemetry math utilities shared by all T1–T3 evaluators.
 */
object DrillGeometryMath {

    fun distance(a: EvalPoint, b: EvalPoint): Float = hypot(b.x - a.x, b.y - a.y)

    fun distance(ax: Float, ay: Float, bx: Float, by: Float): Float = hypot(bx - ax, by - ay)

    fun pointToSegmentDistance(p: EvalPoint, a: EvalPoint, b: EvalPoint): Float {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val lenSq = abx * abx + aby * aby
        if (lenSq <= 1e-6f) return distance(p, a)
        val t = (((p.x - a.x) * abx + (p.y - a.y) * aby) / lenSq).coerceIn(0f, 1f)
        val projX = a.x + t * abx
        val projY = a.y + t * aby
        return hypot(p.x - projX, p.y - projY)
    }

    fun projectParameter(p: EvalPoint, a: EvalPoint, b: EvalPoint): Float {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val lenSq = abx * abx + aby * aby
        if (lenSq <= 1e-6f) return 0f
        return ((p.x - a.x) * abx + (p.y - a.y) * aby) / lenSq
    }

    fun closestPointOnSegment(p: EvalPoint, a: EvalPoint, b: EvalPoint): EvalPoint {
        val t = projectParameter(p, a, b).coerceIn(0f, 1f)
        return EvalPoint(a.x + t * (b.x - a.x), a.y + t * (b.y - a.y))
    }

    fun pointToPolylineDistance(p: EvalPoint, polyline: List<EvalPoint>, isClosed: Boolean = false): Float {
        if (polyline.isEmpty()) return Float.MAX_VALUE
        if (polyline.size == 1) return distance(p, polyline[0])
        var best = Float.MAX_VALUE
        for (i in 0 until polyline.size - 1) {
            val d = pointToSegmentDistance(p, polyline[i], polyline[i + 1])
            if (d < best) best = d
        }
        if (isClosed && polyline.size >= 3) {
            val d = pointToSegmentDistance(p, polyline.last(), polyline.first())
            if (d < best) best = d
        }
        return best
    }

    fun closestPointOnPolyline(p: EvalPoint, polyline: List<EvalPoint>, isClosed: Boolean = false): EvalPoint {
        if (polyline.isEmpty()) return p
        if (polyline.size == 1) return polyline[0]
        var bestDist = Float.MAX_VALUE
        var bestPoint = polyline[0]
        val segCount = if (isClosed && polyline.size >= 3) polyline.size else polyline.size - 1
        for (i in 0 until segCount) {
            val a = polyline[i]
            val b = polyline[(i + 1) % polyline.size]
            val c = closestPointOnSegment(p, a, b)
            val d = distance(p, c)
            if (d < bestDist) {
                bestDist = d
                bestPoint = c
            }
        }
        return bestPoint
    }

    fun sampleQuadraticBezier(
        p0: EvalPoint,
        p1: EvalPoint,
        p2: EvalPoint,
        steps: Int = 36
    ): List<EvalPoint> {
        val n = steps.coerceAtLeast(4)
        return List(n + 1) { i ->
            val t = i.toFloat() / n.toFloat()
            val mt = 1f - t
            EvalPoint(
                x = mt * mt * p0.x + 2f * mt * t * p1.x + t * t * p2.x,
                y = mt * mt * p0.y + 2f * mt * t * p1.y + t * t * p2.y
            )
        }
    }

    fun sampleCubicBezier(
        p0: EvalPoint,
        p1: EvalPoint,
        p2: EvalPoint,
        p3: EvalPoint,
        steps: Int = 44
    ): List<EvalPoint> {
        val n = steps.coerceAtLeast(6)
        return List(n + 1) { i ->
            val t = i.toFloat() / n.toFloat()
            val mt = 1f - t
            EvalPoint(
                x = mt * mt * mt * p0.x + 3f * mt * mt * t * p1.x + 3f * mt * t * t * p2.x + t * t * t * p3.x,
                y = mt * mt * mt * p0.y + 3f * mt * mt * t * p1.y + 3f * mt * t * t * p2.y + t * t * t * p3.y
            )
        }
    }

    fun sampleEllipse(
        center: EvalPoint,
        rx: Float,
        ry: Float,
        rotationRadians: Float = 0f,
        steps: Int = 48
    ): List<EvalPoint> {
        val n = steps.coerceAtLeast(12)
        val c = cos(rotationRadians)
        val s = sin(rotationRadians)
        return List(n) { i ->
            val theta = (2.0 * PI * i.toDouble() / n.toDouble()).toFloat()
            val lx = rx * cos(theta)
            val ly = ry * sin(theta)
            EvalPoint(
                x = center.x + lx * c - ly * s,
                y = center.y + lx * s + ly * c
            )
        }
    }

    fun strokePoints(samples: List<StylusSample>): List<EvalPoint> =
        samples.map { EvalPoint(it.x, it.y) }

    fun strokeLength(samples: List<StylusSample>): Float {
        if (samples.size < 2) return 0f
        var len = 0f
        for (i in 1 until samples.size) {
            len += hypot(samples[i].x - samples[i - 1].x, samples[i].y - samples[i - 1].y)
        }
        return len
    }

    fun polylineLength(points: List<EvalPoint>, isClosed: Boolean = false): Float {
        if (points.size < 2) return 0f
        var len = 0f
        for (i in 1 until points.size) {
            len += distance(points[i - 1], points[i])
        }
        if (isClosed && points.size >= 3) {
            len += distance(points.last(), points.first())
        }
        return len
    }

    fun averageSpeedPxPerSec(samples: List<StylusSample>): Float {
        if (samples.size < 2) return 0f
        val durationMs = (samples.last().timestampMs - samples.first().timestampMs).coerceAtLeast(1L)
        val len = strokeLength(samples)
        return (len / durationMs.toFloat()) * 1000f
    }

    fun mean(values: List<Float>): Float {
        if (values.isEmpty()) return 0f
        var sum = 0f
        for (v in values) sum += v
        return sum / values.size.toFloat()
    }

    fun variance(values: List<Float>): Float {
        if (values.size < 2) return 0f
        val m = mean(values)
        var sumSq = 0f
        for (v in values) {
            val d = v - m
            sumSq += d * d
        }
        return sumSq / values.size.toFloat()
    }

    fun stdDev(values: List<Float>): Float = sqrt(variance(values).coerceAtLeast(0f))

    fun pointSpreadStdDev(points: List<EvalPoint>): Float {
        if (points.size < 2) return 0f
        val cx = mean(points.map { it.x })
        val cy = mean(points.map { it.y })
        val dists = points.map { hypot(it.x - cx, it.y - cy) }
        return sqrt(mean(dists.map { it * it }).coerceAtLeast(0f))
    }

    /**
     * Measures curvature jerk/jitter as the variance of step-to-step turning angles
     * across evenly spaced segments (ignores micro-noise below 6px).
     */
    fun computeCurvatureJerkVariance(points: List<EvalPoint>, minStepPx: Float = 8f): Float {
        val filtered = ArrayList<EvalPoint>(points.size)
        for (pt in points) {
            if (filtered.isEmpty() || distance(filtered.last(), pt) >= minStepPx) {
                filtered.add(pt)
            }
        }
        if (filtered.size < 4) return 0f
        val turningAngles = ArrayList<Float>(filtered.size - 2)
        for (i in 1 until filtered.size - 1) {
            val v1x = filtered[i].x - filtered[i - 1].x
            val v1y = filtered[i].y - filtered[i - 1].y
            val v2x = filtered[i + 1].x - filtered[i].x
            val v2y = filtered[i + 1].y - filtered[i].y
            val a1 = atan2(v1y, v1x)
            val a2 = atan2(v2y, v2x)
            turningAngles.add(normalizeAngleRadians(a2 - a1))
        }
        val deltas = ArrayList<Float>(turningAngles.size)
        for (i in 1 until turningAngles.size) {
            deltas.add(normalizeAngleRadians(turningAngles[i] - turningAngles[i - 1]))
        }
        return variance(deltas)
    }

    fun normalizeAngleRadians(angle: Float): Float {
        var a = angle
        while (a > PI.toFloat()) a -= (2.0 * PI).toFloat()
        while (a < -PI.toFloat()) a += (2.0 * PI).toFloat()
        return a
    }

    /**
     * Smallest undirected angle difference between two line directions in degrees (`0..90`).
     */
    fun undirectedLineAngleErrorDegrees(angle1Rad: Float, angle2Rad: Float): Float {
        val diff = abs(normalizeAngleRadians(angle1Rad - angle2Rad))
        val folded = if (diff > (PI / 2.0).toFloat()) PI.toFloat() - diff else diff
        return Math.toDegrees(folded.toDouble()).toFloat()
    }

    fun lineDirectionAngle(a: EvalPoint, b: EvalPoint): Float = atan2(b.y - a.y, b.x - a.x)

    /**
     * Straightness deviation measured as max perpendicular distance from the chord connecting
     * the stroke's first and last points.
     */
    fun straightnessMaxDeviation(points: List<EvalPoint>): Float {
        if (points.size < 3) return 0f
        val start = points.first()
        val end = points.last()
        var maxD = 0f
        for (i in 1 until points.size - 1) {
            val d = pointToSegmentDistance(points[i], start, end)
            if (d > maxD) maxD = d
        }
        return maxD
    }

    /**
     * Computes the fraction of non-increasing pressure steps along a stroke (allowing small
     * sensor jitter epsilon), used to validate tapered lifts (`T2.1`).
     */
    fun monotonicDecreaseRatio(values: List<Float>, jitterEpsilon: Float = 0.03f): Float {
        if (values.size < 2) return 0f
        var ok = 0
        for (i in 1 until values.size) {
            if (values[i] <= values[i - 1] + jitterEpsilon) ok++
        }
        return ok.toFloat() / (values.size - 1).toFloat()
    }

    /**
     * Point-in-convex-polygon test (used for checking ellipses inside tilted perspective quads).
     */
    fun isPointInsidePolygon(p: EvalPoint, polygon: List<EvalPoint>, marginPx: Float = 0f): Boolean {
        if (polygon.size < 3) return false
        var pos = 0
        var neg = 0
        for (i in polygon.indices) {
            val a = polygon[i]
            val b = polygon[(i + 1) % polygon.size]
            val cross = (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x)
            val edgeLen = distance(a, b).coerceAtLeast(1e-4f)
            val signedDist = cross / edgeLen
            if (signedDist > -marginPx) pos++
            if (signedDist < marginPx) neg++
        }
        return pos == polygon.size || neg == polygon.size
    }

    /**
     * Estimates the major/minor axes and centroid of a closed stroke using PCA on point covariance.
     * Returns `(centroid, majorAngleRad, majorStd, minorStd)`.
     */
    data class PrincipalAxes(
        val centroid: EvalPoint,
        val majorAngleRad: Float,
        val minorAngleRad: Float,
        val majorStd: Float,
        val minorStd: Float
    )

    fun computePrincipalAxes(points: List<EvalPoint>): PrincipalAxes {
        val cx = mean(points.map { it.x })
        val cy = mean(points.map { it.y })
        var sxx = 0f
        var syy = 0f
        var sxy = 0f
        for (p in points) {
            val dx = p.x - cx
            val dy = p.y - cy
            sxx += dx * dx
            syy += dy * dy
            sxy += dx * dy
        }
        val n = points.size.coerceAtLeast(1).toFloat()
        sxx /= n
        syy /= n
        sxy /= n

        val trace = sxx + syy
        val disc = sqrt(((sxx - syy) * (sxx - syy) + 4f * sxy * sxy).coerceAtLeast(0f))
        val lambda1 = ((trace + disc) * 0.5f).coerceAtLeast(0f)
        val lambda2 = ((trace - disc) * 0.5f).coerceAtLeast(0f)
        val majorAngle = 0.5f * atan2(2f * sxy, sxx - syy)
        val minorAngle = majorAngle + (PI / 2.0).toFloat()

        return PrincipalAxes(
            centroid = EvalPoint(cx, cy),
            majorAngleRad = majorAngle,
            minorAngleRad = minorAngle,
            majorStd = sqrt(lambda1),
            minorStd = sqrt(lambda2)
        )
    }

    /**
     * Computes angle error (degrees) between the line `strokeStart->strokeEnd` and the ideal
     * ray from the stroke midpoint to [vanishingPoint].
     */
    fun convergenceAngleErrorDegrees(
        strokeStart: EvalPoint,
        strokeEnd: EvalPoint,
        vanishingPoint: EvalPoint
    ): Float {
        val mid = EvalPoint((strokeStart.x + strokeEnd.x) * 0.5f, (strokeStart.y + strokeEnd.y) * 0.5f)
        val strokeAngle = lineDirectionAngle(strokeStart, strokeEnd)
        val vpAngle = lineDirectionAngle(mid, vanishingPoint)
        return undirectedLineAngleErrorDegrees(strokeAngle, vpAngle)
    }

    fun dot(ax: Float, ay: Float, bx: Float, by: Float): Float = ax * bx + ay * by

    fun angleBetweenVectorsDegrees(ax: Float, ay: Float, bx: Float, by: Float): Float {
        val la = hypot(ax, ay)
        val lb = hypot(bx, by)
        if (la < 1e-4f || lb < 1e-4f) return 0f
        val cosTheta = (dot(ax, ay, bx, by) / (la * lb)).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(cosTheta.toDouble())).toFloat()
    }
}
