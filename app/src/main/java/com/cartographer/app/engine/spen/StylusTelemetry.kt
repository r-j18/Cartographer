package com.cartographer.app.engine.spen

import android.view.MotionEvent
import androidx.ink.strokes.Stroke
import kotlin.math.hypot

/**
 * Captured raw EMR S Pen telemetry sample (historical + current + optional hover/predicted).
 * Consumed directly by the hover cursor UI now and by Phase 4 drill evaluators.
 */
data class StylusSample(
    val x: Float,
    val y: Float,
    val pressure: Float,
    val tiltRadians: Float,
    val orientationRadians: Float,
    val distance: Float,
    val timestampMs: Long,
    val isPredicted: Boolean = false,
    val isHover: Boolean = false
)

/**
 * State driving the hairline S Pen hover cursor & tilt indicator above the glass.
 */
data class HoverCursorState(
    val isVisible: Boolean = false,
    val screenX: Float = 0f,
    val screenY: Float = 0f,
    val tiltRadians: Float = 0f,
    val orientationRadians: Float = 0f,
    val distance: Float = 0f,
    val isSideButtonPressed: Boolean = false
)

/**
 * A committed dry stroke stored inside a drafting layer for rendering, hit-testing, and evaluation.
 */
data class CommittedStroke(
    val id: Long,
    val stroke: Stroke,
    val tool: DraftingTool,
    val layerId: Int,
    val isAreaEraser: Boolean,
    val samples: List<StylusSample>
)

/**
 * Tracks continuous hover-ghosting passes (`AXIS_DISTANCE > 0`) above the glass
 * so Stage 1 Hover Ghosting (`T1.1`) gets deterministic pass counts cleanly.
 */
class HoverPassTracker(
    private val minPassDistancePx: Float = 64f,
    private val directionFlipThresholdPx: Float = 18f
) {
    private var anchorX: Float? = null
    private var anchorY: Float? = null
    private var lastDirSign: Int = 0
    private var maxSpanThisLeg: Float = 0f
    private var lastX: Float = 0f
    private var lastY: Float = 0f

    var passCount: Int = 0
        private set

    fun recordHoverPoint(x: Float, y: Float, distance: Float) {
        if (distance <= 0f) return
        if (anchorX == null || anchorY == null) {
            anchorX = x
            anchorY = y
            lastX = x
            lastY = y
            return
        }
        val dx = x - lastX
        val dy = y - lastY
        if (hypot(dx, dy) < 2f) return

        val dominantDelta = if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) dx else dy
        val sign = when {
            dominantDelta > 1.5f -> 1
            dominantDelta < -1.5f -> -1
            else -> 0
        }

        val spanFromAnchor = hypot(x - anchorX!!, y - anchorY!!)
        if (spanFromAnchor > maxSpanThisLeg) {
            maxSpanThisLeg = spanFromAnchor
        }

        if (sign != 0 && lastDirSign != 0 && sign != lastDirSign) {
            if (maxSpanThisLeg >= minPassDistancePx && hypot(x - lastX, y - lastY) <= directionFlipThresholdPx * 6f) {
                passCount += 1
                anchorX = lastX
                anchorY = lastY
                maxSpanThisLeg = 0f
            }
        } else if (sign != 0 && lastDirSign == 0) {
            lastDirSign = sign
        }

        if (sign != 0) lastDirSign = sign
        lastX = x
        lastY = y
    }

    fun reset() {
        anchorX = null
        anchorY = null
        lastDirSign = 0
        maxSpanThisLeg = 0f
        lastX = 0f
        lastY = 0f
        passCount = 0
    }
}

/**
 * Pure stylus routing & palm-rejection helpers.
 */
object StylusInputRouter {

    /**
     * Strict palm rejection: only genuine EMR stylus (`TOOL_TYPE_STYLUS`) emits ink strokes.
     */
    fun isStylusToolType(toolType: Int): Boolean = toolType == MotionEvent.TOOL_TYPE_STYLUS

    fun isFingerToolType(toolType: Int): Boolean = toolType == MotionEvent.TOOL_TYPE_FINGER

    fun findStylusPointerIndex(event: MotionEvent): Int {
        for (i in 0 until event.pointerCount) {
            if (isStylusToolType(event.getToolType(i))) return i
        }
        return -1
    }

    fun hasPrimaryButton(buttonState: Int): Boolean =
        (buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0

    /**
     * Extracts all historical + current samples for a stylus pointer in chronological order.
     */
    fun extractSamples(
        event: MotionEvent,
        pointerIndex: Int,
        isHover: Boolean = false,
        isPredicted: Boolean = false,
        transformPoint: ((Float, Float) -> Pair<Float, Float>)? = null
    ): List<StylusSample> {
        val result = ArrayList<StylusSample>(event.historySize + 1)
        val tilt = event.getAxisValue(MotionEvent.AXIS_TILT, pointerIndex)
        val orientation = event.getAxisValue(MotionEvent.AXIS_ORIENTATION, pointerIndex)
        val distance = event.getAxisValue(MotionEvent.AXIS_DISTANCE, pointerIndex)

        if (!isHover && !isPredicted) {
            for (h in 0 until event.historySize) {
                val rawX = event.getHistoricalX(pointerIndex, h)
                val rawY = event.getHistoricalY(pointerIndex, h)
                val (wx, wy) = transformPoint?.invoke(rawX, rawY) ?: (rawX to rawY)
                result.add(
                    StylusSample(
                        x = wx,
                        y = wy,
                        pressure = event.getHistoricalPressure(pointerIndex, h),
                        tiltRadians = event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, pointerIndex, h),
                        orientationRadians = event.getHistoricalAxisValue(MotionEvent.AXIS_ORIENTATION, pointerIndex, h),
                        distance = event.getHistoricalAxisValue(MotionEvent.AXIS_DISTANCE, pointerIndex, h),
                        timestampMs = event.getHistoricalEventTime(h),
                        isPredicted = false,
                        isHover = false
                    )
                )
            }
        }

        val rawX = event.getX(pointerIndex)
        val rawY = event.getY(pointerIndex)
        val (wx, wy) = transformPoint?.invoke(rawX, rawY) ?: (rawX to rawY)
        result.add(
            StylusSample(
                x = wx,
                y = wy,
                pressure = event.getPressure(pointerIndex),
                tiltRadians = tilt,
                orientationRadians = orientation,
                distance = distance,
                timestampMs = event.eventTime,
                isPredicted = isPredicted,
                isHover = isHover
            )
        )
        return result
    }
}
