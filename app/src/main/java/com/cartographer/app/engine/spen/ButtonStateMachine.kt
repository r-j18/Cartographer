package com.cartographer.app.engine.spen

/**
 * Actions emitted by [StylusButtonStateMachine] for S Pen side button (`BUTTON_STYLUS_PRIMARY`).
 */
sealed interface StylusButtonEffect {
    data object None : StylusButtonEffect
    data object EnterHoldEraser : StylusButtonEffect
    data object ExitHoldEraser : StylusButtonEffect
    data class ToggleRadialWheel(val x: Float, val y: Float) : StylusButtonEffect
}

/**
 * Pure, deterministic state machine for the S Pen side button (`BUTTON_STYLUS_PRIMARY`):
 * - **Hold button + touch glass** -> Instant Eraser while held; releasing snaps straight back
 *   to the previous brush once the active stroke lifts.
 * - **Tap button while hovering** -> Emits [StylusButtonEffect.ToggleRadialWheel] centered at
 *   the nib coordinates without requiring a trip to the toolbar.
 */
class StylusButtonStateMachine(
    private val maxTapDurationMs: Long = 380L
) {
    enum class State {
        IDLE,
        BUTTON_PRESSED_HOVERING,
        HOLD_ERASER_ACTIVE,
        HOLD_ERASER_PENDING_RELEASE
    }

    var state: State = State.IDLE
        private set

    var isUsingHoldEraser: Boolean = false
        private set

    private var buttonDownTimeMs: Long = 0L
    private var buttonDownX: Float = 0f
    private var buttonDownY: Float = 0f
    private var wasButtonDownLastEvent: Boolean = false

    fun onHoverEvent(
        buttonPressed: Boolean,
        x: Float,
        y: Float,
        eventTimeMs: Long
    ): StylusButtonEffect {
        val justPressed = buttonPressed && !wasButtonDownLastEvent
        val justReleased = !buttonPressed && wasButtonDownLastEvent
        wasButtonDownLastEvent = buttonPressed

        return when (state) {
            State.IDLE -> {
                if (justPressed) {
                    state = State.BUTTON_PRESSED_HOVERING
                    buttonDownTimeMs = eventTimeMs
                    buttonDownX = x
                    buttonDownY = y
                }
                StylusButtonEffect.None
            }

            State.BUTTON_PRESSED_HOVERING -> {
                if (justReleased) {
                    state = State.IDLE
                    val elapsed = eventTimeMs - buttonDownTimeMs
                    if (elapsed in 0..maxTapDurationMs) {
                        StylusButtonEffect.ToggleRadialWheel(buttonDownX, buttonDownY)
                    } else {
                        StylusButtonEffect.None
                    }
                } else {
                    StylusButtonEffect.None
                }
            }

            State.HOLD_ERASER_ACTIVE -> {
                if (!buttonPressed) {
                    state = State.IDLE
                    isUsingHoldEraser = false
                    StylusButtonEffect.ExitHoldEraser
                } else {
                    StylusButtonEffect.None
                }
            }

            State.HOLD_ERASER_PENDING_RELEASE -> {
                state = State.IDLE
                isUsingHoldEraser = false
                StylusButtonEffect.ExitHoldEraser
            }
        }
    }

    fun onHoverExit(): StylusButtonEffect {
        wasButtonDownLastEvent = false
        return when (state) {
            State.BUTTON_PRESSED_HOVERING -> {
                state = State.IDLE
                StylusButtonEffect.None
            }
            State.HOLD_ERASER_ACTIVE,
            State.HOLD_ERASER_PENDING_RELEASE -> {
                state = State.IDLE
                isUsingHoldEraser = false
                StylusButtonEffect.ExitHoldEraser
            }
            State.IDLE -> StylusButtonEffect.None
        }
    }

    fun onStylusDown(buttonPressed: Boolean): StylusButtonEffect {
        wasButtonDownLastEvent = buttonPressed
        return if (buttonPressed || state == State.BUTTON_PRESSED_HOVERING) {
            state = State.HOLD_ERASER_ACTIVE
            isUsingHoldEraser = true
            StylusButtonEffect.EnterHoldEraser
        } else {
            state = State.IDLE
            isUsingHoldEraser = false
            StylusButtonEffect.None
        }
    }

    fun onStylusMove(buttonPressed: Boolean): StylusButtonEffect {
        wasButtonDownLastEvent = buttonPressed
        // Keep eraser consistent for the remainder of the active stroke to avoid mid-stroke brush glitches.
        if (state == State.HOLD_ERASER_ACTIVE && !buttonPressed) {
            state = State.HOLD_ERASER_PENDING_RELEASE
        }
        return StylusButtonEffect.None
    }

    fun onStylusUp(buttonPressed: Boolean): StylusButtonEffect {
        wasButtonDownLastEvent = buttonPressed
        return when (state) {
            State.HOLD_ERASER_PENDING_RELEASE -> {
                state = State.IDLE
                isUsingHoldEraser = false
                StylusButtonEffect.ExitHoldEraser
            }
            State.HOLD_ERASER_ACTIVE -> {
                if (!buttonPressed) {
                    state = State.IDLE
                    isUsingHoldEraser = false
                    StylusButtonEffect.ExitHoldEraser
                } else {
                    // Stay in eraser mode until the user lifts the side button while hovering.
                    StylusButtonEffect.None
                }
            }
            else -> StylusButtonEffect.None
        }
    }

    fun reset() {
        state = State.IDLE
        isUsingHoldEraser = false
        buttonDownTimeMs = 0L
        wasButtonDownLastEvent = false
    }
}
