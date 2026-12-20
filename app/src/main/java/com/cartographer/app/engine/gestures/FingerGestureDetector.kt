package com.cartographer.app.engine.gestures

import android.view.MotionEvent
import com.cartographer.app.engine.spen.StylusInputRouter
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

interface FingerGestureListener {
    fun onTransformDelta(
        zoomFactor: Float,
        rotationDeltaDegrees: Float,
        panDeltaX: Float,
        panDeltaY: Float,
        focalX: Float,
        focalY: Float
    )
    fun onTwoFingerTapUndo()
    fun onThreeFingerTapRedo()
}

/**
 * Pure multi-touch gesture detector isolated strictly to `MotionEvent.TOOL_TYPE_FINGER`.
 * Never processes `TOOL_TYPE_STYLUS`, ensuring zero interference with S Pen strokes.
 */
class FingerGestureDetector(
    private val listener: FingerGestureListener,
    private val tapMaxDurationMs: Long = 280L,
    private val tapMaxMovePx: Float = 28f
) {
    private var maxFingerCountThisSequence = 0
    private var sequenceStartTimeMs = 0L
    private var sequenceMovedTooFar = false
    private val fingerDownPositions = mutableMapOf<Int, Pair<Float, Float>>()

    // Active 2-finger pinch/rotate/pan anchor
    private var prevPointerIdA = -1
    private var prevPointerIdB = -1
    private var prevFocalX = 0f
    private var prevFocalY = 0f
    private var prevSpan = 0f
    private var prevAngleDeg = 0f
    private var hasTwoFingerAnchor = false

    fun onTouchEvent(event: MotionEvent, isCanvasLocked: Boolean) {
        val action = event.actionMasked

        // Collect strictly finger pointers
        val fingerIndices = ArrayList<Int>(event.pointerCount)
        for (i in 0 until event.pointerCount) {
            if (StylusInputRouter.isFingerToolType(event.getToolType(i))) {
                fingerIndices.add(i)
            }
        }

        // Ignore sequences that carry no finger pointers
        if (fingerIndices.isEmpty()) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                reset()
            }
            return
        }

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                reset()
                sequenceStartTimeMs = event.eventTime
                maxFingerCountThisSequence = fingerIndices.size
                recordDownPositions(event, fingerIndices)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (sequenceStartTimeMs == 0L) {
                    sequenceStartTimeMs = event.eventTime
                }
                if (fingerIndices.size > maxFingerCountThisSequence) {
                    maxFingerCountThisSequence = fingerIndices.size
                }
                recordDownPositions(event, fingerIndices)
                if (fingerIndices.size == 2) {
                    captureTwoFingerAnchor(event, fingerIndices[0], fingerIndices[1])
                } else {
                    hasTwoFingerAnchor = false
                }
            }

            MotionEvent.ACTION_MOVE -> {
                for (idx in fingerIndices) {
                    val id = event.getPointerId(idx)
                    val down = fingerDownPositions[id]
                    if (down != null) {
                        val moved = hypot(event.getX(idx) - down.first, event.getY(idx) - down.second)
                        if (moved > tapMaxMovePx) {
                            sequenceMovedTooFar = true
                        }
                    }
                }

                if (!isCanvasLocked && fingerIndices.size == 2) {
                    val idxA = fingerIndices[0]
                    val idxB = fingerIndices[1]
                    val idA = event.getPointerId(idxA)
                    val idB = event.getPointerId(idxB)

                    if (!hasTwoFingerAnchor || idA != prevPointerIdA || idB != prevPointerIdB) {
                        captureTwoFingerAnchor(event, idxA, idxB)
                    } else {
                        val ax = event.getX(idxA)
                        val ay = event.getY(idxA)
                        val bx = event.getX(idxB)
                        val by = event.getY(idxB)

                        val focalX = (ax + bx) * 0.5f
                        val focalY = (ay + by) * 0.5f
                        val span = hypot(bx - ax, by - ay).coerceAtLeast(1f)
                        val angleDeg = Math.toDegrees(atan2((by - ay).toDouble(), (bx - ax).toDouble())).toFloat()

                        val zoomFactor = if (prevSpan > 12f) {
                            (span / prevSpan).coerceIn(0.6f, 1.6f)
                        } else {
                            1f
                        }

                        var rotDelta = angleDeg - prevAngleDeg
                        while (rotDelta > 180f) rotDelta -= 360f
                        while (rotDelta < -180f) rotDelta += 360f
                        // Suppress tiny jitter on pure pinches
                        if (abs(rotDelta) > 45f) rotDelta = 0f

                        val panDX = focalX - prevFocalX
                        val panDY = focalY - prevFocalY

                        listener.onTransformDelta(
                            zoomFactor = zoomFactor,
                            rotationDeltaDegrees = rotDelta,
                            panDeltaX = panDX,
                            panDeltaY = panDY,
                            focalX = focalX,
                            focalY = focalY
                        )

                        prevFocalX = focalX
                        prevFocalY = focalY
                        prevSpan = span
                        prevAngleDeg = angleDeg
                    }
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val liftedIndex = event.actionIndex
                val liftedId = event.getPointerId(liftedIndex)
                if (liftedId == prevPointerIdA || liftedId == prevPointerIdB) {
                    hasTwoFingerAnchor = false
                }
            }

            MotionEvent.ACTION_UP -> {
                val duration = event.eventTime - sequenceStartTimeMs
                if (!sequenceMovedTooFar && duration in 0..tapMaxDurationMs) {
                    when (maxFingerCountThisSequence) {
                        2 -> listener.onTwoFingerTapUndo()
                        3 -> listener.onThreeFingerTapRedo()
                    }
                }
                reset()
            }

            MotionEvent.ACTION_CANCEL -> {
                reset()
            }
        }
    }

    private fun recordDownPositions(event: MotionEvent, fingerIndices: List<Int>) {
        for (idx in fingerIndices) {
            val id = event.getPointerId(idx)
            if (id !in fingerDownPositions) {
                fingerDownPositions[id] = event.getX(idx) to event.getY(idx)
            }
        }
    }

    private fun captureTwoFingerAnchor(event: MotionEvent, idxA: Int, idxB: Int) {
        val ax = event.getX(idxA)
        val ay = event.getY(idxA)
        val bx = event.getX(idxB)
        val by = event.getY(idxB)
        prevPointerIdA = event.getPointerId(idxA)
        prevPointerIdB = event.getPointerId(idxB)
        prevFocalX = (ax + bx) * 0.5f
        prevFocalY = (ay + by) * 0.5f
        prevSpan = hypot(bx - ax, by - ay).coerceAtLeast(1f)
        prevAngleDeg = Math.toDegrees(atan2((by - ay).toDouble(), (bx - ax).toDouble())).toFloat()
        hasTwoFingerAnchor = true
    }

    fun reset() {
        maxFingerCountThisSequence = 0
        sequenceStartTimeMs = 0L
        sequenceMovedTooFar = false
        fingerDownPositions.clear()
        hasTwoFingerAnchor = false
        prevPointerIdA = -1
        prevPointerIdB = -1
    }
}
