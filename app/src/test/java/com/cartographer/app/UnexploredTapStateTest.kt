package com.cartographer.app

import com.cartographer.app.domain.NodeState
import com.cartographer.app.domain.UnexploredTapState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnexploredTapStateTest {

    @Test
    fun `two taps on same unexplored node show cue first then open field note`() {
        val initial = UnexploredTapState()

        val first = initial.onNodeTapped("T1.1", NodeState.UNEXPLORED)
        assertTrue(first is UnexploredTapState.TapOutcome.ShowUnexploredCue)
        val primed = (first as UnexploredTapState.TapOutcome.ShowUnexploredCue).nextState
        assertEquals("T1.1", primed.primedNodeId)

        val second = primed.onNodeTapped("T1.1", NodeState.UNEXPLORED)
        assertTrue(second is UnexploredTapState.TapOutcome.OpenFieldNote)
        val reset = (second as UnexploredTapState.TapOutcome.OpenFieldNote).nextState
        assertNull(reset.primedNodeId)
    }

    @Test
    fun `tapping different unexplored node switches primed node instead of opening`() {
        val initial = UnexploredTapState()
        val first = initial.onNodeTapped("T1.1", NodeState.UNEXPLORED) as UnexploredTapState.TapOutcome.ShowUnexploredCue

        val switched = first.nextState.onNodeTapped("T1.2", NodeState.UNEXPLORED)
        assertTrue(switched is UnexploredTapState.TapOutcome.ShowUnexploredCue)
        assertEquals("T1.2", (switched as UnexploredTapState.TapOutcome.ShowUnexploredCue).nextState.primedNodeId)
    }

    @Test
    fun `single tap on in-progress or completed node opens field note immediately`() {
        val initial = UnexploredTapState(primedNodeId = "T1.1")

        val inProgressOutcome = initial.onNodeTapped("T1.2", NodeState.IN_PROGRESS)
        assertTrue(inProgressOutcome is UnexploredTapState.TapOutcome.OpenFieldNote)
        assertNull((inProgressOutcome as UnexploredTapState.TapOutcome.OpenFieldNote).nextState.primedNodeId)

        val completedOutcome = initial.onNodeTapped("T1.3", NodeState.COMPLETED)
        assertTrue(completedOutcome is UnexploredTapState.TapOutcome.OpenFieldNote)
    }
}
