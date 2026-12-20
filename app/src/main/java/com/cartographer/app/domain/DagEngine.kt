package com.cartographer.app.domain

import com.cartographer.app.data.LessonNodeSpec
import com.cartographer.app.data.db.NodeProgressEntity
import kotlin.math.roundToInt

/**
 * Pure-Kotlin curriculum DAG resolver and hidden-progress calculator.
 */
class DagEngine {

    fun isNodeUnlocked(
        node: LessonNodeSpec,
        progressMap: Map<String, NodeProgressEntity>
    ): Boolean {
        return node.prerequisiteIds.all { prereqId ->
            progressMap[prereqId]?.state == NodeState.COMPLETED
        }
    }

    /**
     * Resolves the single recommended next node for the Owl mascot & dotted sage guide line.
     * Prioritizes any unlocked `IN_PROGRESS` node first, then the earliest unlocked `UNEXPLORED` node.
     */
    fun resolveRecommendedNextNode(
        nodes: List<LessonNodeSpec>,
        progressMap: Map<String, NodeProgressEntity>,
        playableDistrictIds: Set<String> = setOf("hub")
    ): LessonNodeSpec? {
        val candidates = nodes.filter { node ->
            node.districtId in playableDistrictIds &&
                (progressMap[node.id]?.state ?: NodeState.UNEXPLORED) != NodeState.COMPLETED &&
                isNodeUnlocked(node, progressMap)
        }

        val inProgress = candidates.firstOrNull { node ->
            progressMap[node.id]?.state == NodeState.IN_PROGRESS
        }
        return inProgress ?: candidates.firstOrNull()
    }

    /**
     * Calculates hidden percentage (0..100) for a single unit (e.g., "T1", "T2", "T3").
     */
    fun calculateUnitProgressPercent(
        unitId: String,
        nodes: List<LessonNodeSpec>,
        progressMap: Map<String, NodeProgressEntity>
    ): Int {
        val unitNodes = nodes.filter { it.unitId == unitId }
        return calculateStagePercent(unitNodes, progressMap)
    }

    /**
     * Calculates hidden total progress percentage (0..100) across all playable nodes.
     */
    fun calculateTotalProgressPercent(
        nodes: List<LessonNodeSpec>,
        progressMap: Map<String, NodeProgressEntity>,
        playableDistrictIds: Set<String> = setOf("hub")
    ): Int {
        val playableNodes = nodes.filter { it.districtId in playableDistrictIds }
        return calculateStagePercent(playableNodes, progressMap)
    }

    fun fillFractionForNode(
        nodeId: String,
        progressMap: Map<String, NodeProgressEntity>
    ): Float {
        val entry = progressMap[nodeId] ?: return 0f
        return when (entry.state) {
            NodeState.UNEXPLORED -> 0f
            NodeState.COMPLETED -> 1f
            NodeState.IN_PROGRESS -> StageMask.fillFraction(entry.stagesClearedMask)
        }
    }

    /**
     * Returns an updated [NodeProgressEntity] after clearing [stageBit].
     */
    fun markStageCleared(
        existing: NodeProgressEntity?,
        nodeId: String,
        stageBit: Int,
        nowEpochMs: Long,
        bossSnapshotPath: String? = null
    ): NodeProgressEntity {
        val currentMask = existing?.stagesClearedMask ?: 0
        val newMask = currentMask or stageBit
        val isComplete = (newMask and StageMask.ALL_CLEARED) == StageMask.ALL_CLEARED
        val nextState = if (isComplete) NodeState.COMPLETED else NodeState.IN_PROGRESS

        return NodeProgressEntity(
            nodeId = nodeId,
            state = nextState,
            stagesClearedMask = newMask,
            lastPracticedEpochMs = nowEpochMs,
            bossSnapshotPath = bossSnapshotPath ?: existing?.bossSnapshotPath
        )
    }

    private fun calculateStagePercent(
        targetNodes: List<LessonNodeSpec>,
        progressMap: Map<String, NodeProgressEntity>
    ): Int {
        if (targetNodes.isEmpty()) return 0
        val totalStages = targetNodes.size * 4
        var clearedStages = 0
        for (node in targetNodes) {
            val progress = progressMap[node.id] ?: continue
            clearedStages += when (progress.state) {
                NodeState.COMPLETED -> 4
                NodeState.UNEXPLORED -> 0
                NodeState.IN_PROGRESS -> StageMask.clearedCount(progress.stagesClearedMask)
            }
        }
        return ((clearedStages.toFloat() / totalStages.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }
}
