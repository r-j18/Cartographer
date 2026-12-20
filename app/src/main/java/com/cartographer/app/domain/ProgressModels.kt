package com.cartographer.app.domain

import kotlinx.serialization.Serializable

@Serializable
enum class NodeState {
    UNEXPLORED,
    IN_PROGRESS,
    COMPLETED
}

/**
 * Bitmask constants for the 4 stages of a lesson node:
 * 1 = Ghost Trace, 2 = Anchor-Only, 4 = Side-by-Side, 8 = Boss Challenge.
 */
object StageMask {
    const val GHOST_TRACE = 1
    const val ANCHOR_ONLY = 2
    const val SIDE_BY_SIDE = 4
    const val BOSS = 8
    const val ALL_CLEARED = GHOST_TRACE or ANCHOR_ONLY or SIDE_BY_SIDE or BOSS

    fun clearedCount(mask: Int): Int {
        var count = 0
        if (mask and GHOST_TRACE != 0) count++
        if (mask and ANCHOR_ONLY != 0) count++
        if (mask and SIDE_BY_SIDE != 0) count++
        if (mask and BOSS != 0) count++
        return count
    }

    fun fillFraction(mask: Int): Float = (clearedCount(mask) / 4f).coerceIn(0f, 1f)
}

/**
 * 2-tap unexplored flow state for TownMapScreen:
 * - First tap on an UNEXPLORED landmark surfaces the "Landmark unexplored" cue.
 * - Second tap on that same UNEXPLORED landmark opens the Field Note Card.
 */
data class UnexploredTapState(
    val primedNodeId: String? = null
) {
    sealed interface TapOutcome {
        data class ShowUnexploredCue(val nodeId: String, val nextState: UnexploredTapState) : TapOutcome
        data class OpenFieldNote(val nodeId: String, val nextState: UnexploredTapState) : TapOutcome
    }

    fun onNodeTapped(nodeId: String, nodeState: NodeState): TapOutcome {
        return if (nodeState == NodeState.UNEXPLORED) {
            if (primedNodeId == nodeId) {
                TapOutcome.OpenFieldNote(nodeId, UnexploredTapState(primedNodeId = null))
            } else {
                TapOutcome.ShowUnexploredCue(nodeId, UnexploredTapState(primedNodeId = nodeId))
            }
        } else {
            TapOutcome.OpenFieldNote(nodeId, UnexploredTapState(primedNodeId = null))
        }
    }
}
