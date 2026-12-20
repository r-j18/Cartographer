package com.cartographer.app

import android.view.MotionEvent
import com.cartographer.app.engine.spen.CanvasTransformState
import com.cartographer.app.engine.spen.DraftingCommand
import com.cartographer.app.engine.spen.DraftingUndoStack
import com.cartographer.app.engine.spen.HoverPassTracker
import com.cartographer.app.engine.spen.StylusButtonEffect
import com.cartographer.app.engine.spen.StylusButtonStateMachine
import com.cartographer.app.engine.spen.StylusInputRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3EngineTest {

    @Test
    fun stylusButtonHoverTapOpensRadialWheel() {
        val sm = StylusButtonStateMachine(maxTapDurationMs = 350L)

        // Button pressed while hovering
        val e1 = sm.onHoverEvent(buttonPressed = true, x = 420f, y = 310f, eventTimeMs = 1000L)
        assertEquals(StylusButtonEffect.None, e1)

        // Button released shortly after -> ToggleRadialWheel at nib coordinates
        val e2 = sm.onHoverEvent(buttonPressed = false, x = 424f, y = 312f, eventTimeMs = 1180L)
        assertTrue(e2 is StylusButtonEffect.ToggleRadialWheel)
        val wheel = e2 as StylusButtonEffect.ToggleRadialWheel
        assertEquals(420f, wheel.x, 0.01f)
        assertEquals(310f, wheel.y, 0.01f)
        assertFalse(sm.isUsingHoldEraser)
    }

    @Test
    fun stylusButtonHoldAndTouchEntersEraserAndSnapsBack() {
        val sm = StylusButtonStateMachine()

        // Hover press then touch glass -> instant eraser
        assertEquals(StylusButtonEffect.None, sm.onHoverEvent(true, 100f, 100f, 1000L))
        assertEquals(StylusButtonEffect.EnterHoldEraser, sm.onStylusDown(buttonPressed = true))
        assertTrue(sm.isUsingHoldEraser)

        // Release side button mid-stroke -> stays eraser until lift
        assertEquals(StylusButtonEffect.None, sm.onStylusMove(buttonPressed = false))
        assertTrue(sm.isUsingHoldEraser)

        // Lift nib -> snap straight back to previous brush
        assertEquals(StylusButtonEffect.ExitHoldEraser, sm.onStylusUp(buttonPressed = false))
        assertFalse(sm.isUsingHoldEraser)
    }

    @Test
    fun strictPalmRejectionAcceptsOnlyStylus() {
        assertTrue(StylusInputRouter.isStylusToolType(MotionEvent.TOOL_TYPE_STYLUS))
        assertFalse(StylusInputRouter.isStylusToolType(MotionEvent.TOOL_TYPE_FINGER))
        assertFalse(StylusInputRouter.isStylusToolType(MotionEvent.TOOL_TYPE_UNKNOWN))
        assertTrue(StylusInputRouter.isFingerToolType(MotionEvent.TOOL_TYPE_FINGER))
        assertFalse(StylusInputRouter.isFingerToolType(MotionEvent.TOOL_TYPE_STYLUS))
    }

    @Test
    fun hoverPassTrackerCountsBackAndForthRehearsals() {
        val tracker = HoverPassTracker(minPassDistancePx = 50f)
        // Pass 1: move right
        tracker.recordHoverPoint(100f, 200f, 4f)
        tracker.recordHoverPoint(150f, 200f, 4f)
        tracker.recordHoverPoint(200f, 200f, 4f)
        // Turn left -> completes pass 1
        tracker.recordHoverPoint(190f, 200f, 4f)
        assertEquals(1, tracker.passCount)

        // Pass 2: move left
        tracker.recordHoverPoint(140f, 200f, 4f)
        tracker.recordHoverPoint(100f, 200f, 4f)
        // Turn right -> completes pass 2
        tracker.recordHoverPoint(110f, 200f, 4f)
        assertEquals(2, tracker.passCount)

        // Contact on glass (distance = 0) ignored
        tracker.recordHoverPoint(200f, 200f, 0f)
        tracker.recordHoverPoint(100f, 200f, 0f)
        assertEquals(2, tracker.passCount)
    }

    @Test
    fun canvasTransformClampsZoomAndSnapsCardinalAngles() {
        val t = CanvasTransformState().apply {
            viewportWidth = 1000f
            viewportHeight = 800f
        }
        assertFalse(t.isTransformed)

        // Clamp upper zoom bound at 8x
        t.applyGesture(zoomFactor = 20f, rotationDeltaDegrees = 0f, panDeltaX = 0f, panDeltaY = 0f, focalX = 500f, focalY = 400f)
        assertEquals(CanvasTransformState.MAX_ZOOM, t.zoom, 0.001f)
        assertTrue(t.isTransformed)

        // Clamp lower zoom bound at 0.5x
        t.applyGesture(zoomFactor = 0.01f, rotationDeltaDegrees = 0f, panDeltaX = 0f, panDeltaY = 0f, focalX = 500f, focalY = 400f)
        assertEquals(CanvasTransformState.MIN_ZOOM, t.zoom, 0.001f)

        // Snap near 90° triggers haptic tick once
        val snap = t.applyGesture(zoomFactor = 1f, rotationDeltaDegrees = 88f, panDeltaX = 0f, panDeltaY = 0f, focalX = 500f, focalY = 400f)
        assertTrue(snap.didSnapToCardinal)
        assertEquals(90f, t.rotationDegrees, 0.001f)

        // Reset restores clean default state
        t.resetView()
        assertFalse(t.isTransformed)
        assertEquals(1f, t.zoom, 0.001f)
        assertEquals(0f, t.rotationDegrees, 0.001f)
    }

    @Test
    fun undoStackSupportsAddRemoveAndClearCommands() {
        val stack = DraftingUndoStack<String>()
        var items = listOf<String>()

        stack.record(DraftingCommand.AddItems(listOf("s1")))
        items = items + "s1"
        stack.record(DraftingCommand.AddItems(listOf("s2")))
        items = items + "s2"

        // Stroke eraser removes s1 at index 0
        stack.record(DraftingCommand.RemoveItems(listOf(0 to "s1")))
        items = listOf("s2")

        // Undo restores s1 at original index 0
        items = stack.undo(items)!!
        assertEquals(listOf("s1", "s2"), items)

        // Undo removes s2
        items = stack.undo(items)!!
        assertEquals(listOf("s1"), items)

        // Redo adds s2 back
        items = stack.redo(items)!!
        assertEquals(listOf("s1", "s2"), items)

        // Clear via ReplaceAll and undo back
        stack.record(DraftingCommand.ReplaceAll(previous = items, next = emptyList()))
        items = emptyList()
        assertFalse(stack.canRedo)
        items = stack.undo(items)!!
        assertEquals(listOf("s1", "s2"), items)
    }
}
