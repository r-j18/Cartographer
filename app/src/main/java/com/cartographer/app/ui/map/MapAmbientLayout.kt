package com.cartographer.app.ui.map

import androidx.compose.ui.geometry.Offset
import com.cartographer.app.assets.AssetResolver.Keys
import com.cartographer.app.data.LessonNodeSpec
import com.cartographer.app.data.db.NodeProgressEntity
import com.cartographer.app.domain.NodeState
import kotlin.math.hypot

data class RoadEdge(
    val fromNodeId: String,
    val toNodeId: String,
    val start: Offset,
    val control: Offset,
    val end: Offset,
    val isPlayableTrail: Boolean
)

data class AmbientPropPlacement(
    val propKey: String,
    val position: Offset,
    val sizePx: Float,
    val minPracticeDays: Int,
    val alpha: Float = 0.52f,
    val requiredNodeId: String? = null
)

/**
 * Pure deterministic layout helpers for roads, ambient town growth props,
 * faint border hills, compass rose, and landmark hit-testing.
 */
object MapAmbientLayout {

    const val LANDMARK_WORLD_SIZE = 104f
    const val BOSS_LANDMARK_WORLD_SIZE = 122f
    const val STUB_LANDMARK_WORLD_SIZE = 114f
    const val HIT_RADIUS_DEFAULT = 68f
    const val HIT_RADIUS_BOSS = 78f

    val COMPASS_ROSE_CENTER = Offset(2560f, 2400f)
    const val COMPASS_ROSE_RADIUS = 130f

    val BORDER_HILLS: List<Pair<Offset, Float>> = listOf(
        Offset(520f, 520f) to 280f,
        Offset(960f, 440f) to 230f,
        Offset(3080f, 470f) to 260f,
        Offset(3510f, 640f) to 290f,
        Offset(460f, 2140f) to 240f,
        Offset(3550f, 2240f) to 250f,
        Offset(560f, 3420f) to 270f,
        Offset(3440f, 3480f) to 290f,
        Offset(1520f, 3620f) to 220f,
        Offset(2520f, 3580f) to 240f
    )

    fun landmarkSizeFor(node: LessonNodeSpec, isPlayable: Boolean): Float = when {
        !isPlayable -> STUB_LANDMARK_WORLD_SIZE
        node.isBoss -> BOSS_LANDMARK_WORLD_SIZE
        else -> LANDMARK_WORLD_SIZE
    }

    fun hitRadiusFor(node: LessonNodeSpec): Float =
        if (node.isBoss) HIT_RADIUS_BOSS else HIT_RADIUS_DEFAULT

    /**
     * Generates smooth quadratic winding road edges matching the syllabus DAG.
     */
    fun buildRoads(
        nodes: List<LessonNodeSpec>,
        playableDistrictIds: Set<String>
    ): List<RoadEdge> {
        val byId = nodes.associateBy { it.id }
        val edges = mutableListOf<RoadEdge>()
        for (node in nodes) {
            val end = Offset(node.worldX, node.worldY)
            for (prereqId in node.prerequisiteIds) {
                val prereq = byId[prereqId] ?: continue
                val start = Offset(prereq.worldX, prereq.worldY)
                val isPlayable = node.districtId in playableDistrictIds && prereq.districtId in playableDistrictIds
                val control = computeWindingControlPoint(start, end, node.id.hashCode())
                edges += RoadEdge(
                    fromNodeId = prereq.id,
                    toNodeId = node.id,
                    start = start,
                    control = control,
                    end = end,
                    isPlayableTrail = isPlayable
                )
            }
        }
        return edges
    }

    fun computeWindingControlPoint(start: Offset, end: Offset, seed: Int): Offset {
        val midX = (start.x + end.x) * 0.5f
        val midY = (start.y + end.y) * 0.5f
        val dx = end.x - start.x
        val dy = end.y - start.y
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val perpX = -dy / len
        val perpY = dx / len
        val sign = if (seed % 2 == 0) 1f else -1f
        val bend = (len * 0.16f).coerceIn(18f, 68f) * sign
        return Offset(midX + perpX * bend, midY + perpY * bend)
    }

    fun evaluateQuadraticBezier(start: Offset, control: Offset, end: Offset, t: Float): Offset {
        val clamped = t.coerceIn(0f, 1f)
        val inv = 1f - clamped
        val x = inv * inv * start.x + 2f * inv * clamped * control.x + clamped * clamped * end.x
        val y = inv * inv * start.y + 2f * inv * clamped * control.y + clamped * clamped * end.y
        return Offset(x, y)
    }

    /**
     * Generates subtle environmental props that quietly ink along Basics Courtyard roads
     * as practice days accumulate—never showing streak numbers on the map.
     */
    fun buildAmbientProps(
        roads: List<RoadEdge>,
        practiceDayCount: Int,
        progressMap: Map<String, NodeProgressEntity>
    ): List<AmbientPropPlacement> {
        val playableRoads = roads.filter { it.isPlayableTrail }
        val placements = mutableListOf<AmbientPropPlacement>()
        val propCycle = listOf(
            Keys.PROP_TREE_01,
            Keys.PROP_HEDGE_01,
            Keys.PROP_TREE_02,
            Keys.PROP_LAMPPOST
        )

        playableRoads.forEachIndexed { index, road ->
            val dx = road.end.x - road.start.x
            val dy = road.end.y - road.start.y
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val perpX = -dy / len
            val perpY = dx / len

            // Place 2 quiet props beside each courtyard path at staggered thresholds
            val p1Anchor = evaluateQuadraticBezier(road.start, road.control, road.end, 0.36f)
            val side1 = if (index % 2 == 0) 1f else -1f
            val minDays1 = (index % 3) // 0, 1, 2 days unlock subtle scenery early
            val propKey1 = propCycle[index % propCycle.size]
            placements += AmbientPropPlacement(
                propKey = propKey1,
                position = Offset(p1Anchor.x + perpX * 42f * side1, p1Anchor.y + perpY * 42f * side1),
                sizePx = if (propKey1 == Keys.PROP_LAMPPOST) 30f else 36f,
                minPracticeDays = minDays1,
                alpha = 0.44f,
                requiredNodeId = if (minDays1 > 0) road.fromNodeId else null
            )

            val p2Anchor = evaluateQuadraticBezier(road.start, road.control, road.end, 0.68f)
            val side2 = -side1
            val minDays2 = 1 + ((index + 1) % 4)
            val propKey2 = propCycle[(index + 2) % propCycle.size]
            placements += AmbientPropPlacement(
                propKey = propKey2,
                position = Offset(p2Anchor.x + perpX * 48f * side2, p2Anchor.y + perpY * 48f * side2),
                sizePx = if (propKey2 == Keys.PROP_HEDGE_01) 34f else 38f,
                minPracticeDays = minDays2,
                alpha = 0.40f,
                requiredNodeId = road.fromNodeId
            )
        }

        // Subtle permanent courtyard perimeter trees for immediate hand-drawn atmosphere
        val courtyardTrees = listOf(
            AmbientPropPlacement(Keys.PROP_TREE_01, Offset(1540f, 1980f), 44f, 0, 0.34f),
            AmbientPropPlacement(Keys.PROP_TREE_02, Offset(1610f, 1840f), 42f, 0, 0.32f),
            AmbientPropPlacement(Keys.PROP_TREE_01, Offset(2390f, 2060f), 46f, 0, 0.34f),
            AmbientPropPlacement(Keys.PROP_TREE_02, Offset(2360f, 1740f), 40f, 0, 0.32f),
            AmbientPropPlacement(Keys.PROP_HEDGE_01, Offset(1980f, 2220f), 44f, 0, 0.30f),
            AmbientPropPlacement(Keys.PROP_TREE_01, Offset(1720f, 1590f), 44f, 0, 0.30f),
            AmbientPropPlacement(Keys.PROP_TREE_02, Offset(2140f, 1560f), 42f, 0, 0.30f)
        )

        val unlockedRoadProps = placements.filter { prop ->
            val daysOk = practiceDayCount >= prop.minPracticeDays
            val nodeOk = prop.requiredNodeId == null ||
                (progressMap[prop.requiredNodeId]?.state ?: NodeState.UNEXPLORED) != NodeState.UNEXPLORED
            daysOk && (nodeOk || practiceDayCount >= prop.minPracticeDays + 2)
        }

        return courtyardTrees + unlockedRoadProps
    }

    /**
     * Resolves the landmark hit by a world coordinate within its generous touch/hover radius.
     * Picks the closest match when radii overlap.
     */
    fun findNodeAtWorldPoint(
        worldPoint: Offset,
        nodes: List<LessonNodeSpec>,
        extraRadiusPx: Float = 0f
    ): LessonNodeSpec? {
        var bestNode: LessonNodeSpec? = null
        var bestDist = Float.MAX_VALUE
        for (node in nodes) {
            val dist = hypot(worldPoint.x - node.worldX, worldPoint.y - node.worldY)
            val radius = hitRadiusFor(node) + extraRadiusPx
            if (dist <= radius && dist < bestDist) {
                bestDist = dist
                bestNode = node
            }
        }
        return bestNode
    }

    /**
     * Resolves the single downstream guide target node from the owl's perch when the owl is
     * already perched on the recommended node (e.g., fresh launch on T1.1 points faintly toward T1.2).
     */
    fun resolveSingleGuideTarget(
        owlNode: LessonNodeSpec?,
        recommendedNode: LessonNodeSpec?,
        playableNodes: List<LessonNodeSpec>
    ): LessonNodeSpec? {
        if (owlNode == null) return null
        if (recommendedNode != null && recommendedNode.id != owlNode.id) {
            return recommendedNode
        }
        return playableNodes.firstOrNull { candidate ->
            candidate.id != owlNode.id && owlNode.id in candidate.prerequisiteIds
        }
    }
}
