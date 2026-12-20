package com.cartographer.app.engine.spen

import android.graphics.Matrix
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Result of applying a two-finger pinch/rotate/pan delta with cardinal magnetic angle snaps.
 */
data class SnapTickResult(
    val didSnapToCardinal: Boolean,
    val snappedAngleDegrees: Float?
)

/**
 * Pure math + mutable state for the drafting canvas transform:
 * - Zoom: `0.5x` .. `8.0x`
 * - Rotation: 360° with gentle magnetic snaps at `0°`, `90°`, `180°`, `270°`
 * - Horizontal flip toggle around view center
 * - Converts between view-screen coordinates and sheet-world coordinates
 */
class CanvasTransformState {

    companion object {
        const val MIN_ZOOM = 0.5f
        const val MAX_ZOOM = 8.0f
        const val SNAP_WINDOW_DEGREES = 5.5f
        private val CARDINAL_ANGLES = floatArrayOf(0f, 90f, 180f, 270f)

        fun normalizeAngle(degrees: Float): Float {
            var a = degrees % 360f
            if (a < 0f) a += 360f
            return a
        }

        fun shortestAngleDelta(a: Float, b: Float): Float {
            var diff = (a - b) % 360f
            if (diff > 180f) diff -= 360f
            if (diff < -180f) diff += 360f
            return diff
        }

        fun snapCardinalIfClose(degrees: Float): Pair<Float, Boolean> {
            val norm = normalizeAngle(degrees)
            for (cardinal in CARDINAL_ANGLES) {
                if (abs(shortestAngleDelta(norm, cardinal)) <= SNAP_WINDOW_DEGREES) {
                    return cardinal to true
                }
            }
            return norm to false
        }
    }

    var zoom: Float = 1.0f
        private set

    /** Unsnapped raw rotation tracked continuously so users can break free of magnetic snaps. */
    private var rawRotationDegrees: Float = 0f

    /** Active displayed/rendered rotation (snapped when near 0°/90°/180°/270°). */
    var rotationDegrees: Float = 0f
        private set

    var panX: Float = 0f
        private set

    var panY: Float = 0f
        private set

    var isFlippedHorizontal: Boolean = false
        private set

    var viewportWidth: Float = 1f
    var viewportHeight: Float = 1f

    private var lastSnappedCardinal: Float? = 0f

    val isTransformed: Boolean
        get() = abs(zoom - 1f) > 0.015f ||
            abs(shortestAngleDelta(rotationDegrees, 0f)) > 0.5f ||
            abs(panX) > 2f ||
            abs(panY) > 2f

    fun applyGesture(
        zoomFactor: Float,
        rotationDeltaDegrees: Float,
        panDeltaX: Float,
        panDeltaY: Float,
        focalX: Float,
        focalY: Float
    ): SnapTickResult {
        val oldZoom = zoom
        val newZoom = (oldZoom * zoomFactor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val effectiveFactor = if (oldZoom > 0f) newZoom / oldZoom else 1f

        val cx = viewportWidth * 0.5f
        val cy = viewportHeight * 0.5f

        // Translate so focal point stays anchored during pinch zoom and twist
        val fx = focalX - (cx + panX)
        val fy = focalY - (cy + panY)

        rawRotationDegrees = normalizeAngle(rawRotationDegrees + rotationDeltaDegrees)
        val (snappedAngle, isNearCardinal) = snapCardinalIfClose(rawRotationDegrees)
        val effectiveRotDelta = shortestAngleDelta(snappedAngle, rotationDegrees)

        val rad = Math.toRadians(effectiveRotDelta.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()

        val scaledFx = fx * effectiveFactor
        val scaledFy = fy * effectiveFactor
        val rotatedFx = scaledFx * cosR - scaledFy * sinR
        val rotatedFy = scaledFx * sinR + scaledFy * cosR

        panX += (fx - rotatedFx) + panDeltaX
        panY += (fy - rotatedFy) + panDeltaY
        zoom = newZoom
        rotationDegrees = snappedAngle

        val didTick = if (isNearCardinal) {
            val tick = lastSnappedCardinal != snappedAngle
            lastSnappedCardinal = snappedAngle
            tick
        } else {
            lastSnappedCardinal = null
            false
        }

        return SnapTickResult(
            didSnapToCardinal = didTick,
            snappedAngleDegrees = if (isNearCardinal) snappedAngle else null
        )
    }

    fun setHorizontalFlip(flipped: Boolean) {
        isFlippedHorizontal = flipped
    }

    fun resetView() {
        zoom = 1.0f
        rawRotationDegrees = 0f
        rotationDegrees = 0f
        panX = 0f
        panY = 0f
        lastSnappedCardinal = 0f
    }

    /**
     * Builds the sheet-world -> view-screen matrix (centered on the viewport).
     */
    fun buildWorldToViewMatrix(out: Matrix = Matrix()): Matrix {
        val cx = viewportWidth * 0.5f
        val cy = viewportHeight * 0.5f
        out.reset()
        out.postTranslate(-cx, -cy)
        if (isFlippedHorizontal) {
            out.postScale(-1f, 1f)
        }
        out.postScale(zoom, zoom)
        out.postRotate(rotationDegrees)
        out.postTranslate(cx + panX, cy + panY)
        return out
    }

    /**
     * Builds the view-screen -> sheet-world inverse matrix (used by `InProgressStrokesView` and Stroke Eraser).
     */
    fun buildViewToWorldMatrix(out: Matrix = Matrix()): Matrix {
        val forward = buildWorldToViewMatrix()
        forward.invert(out)
        return out
    }

    fun screenToWorld(screenX: Float, screenY: Float): Pair<Float, Float> {
        val pts = floatArrayOf(screenX, screenY)
        buildViewToWorldMatrix().mapPoints(pts)
        return pts[0] to pts[1]
    }
}
