package com.cartographer.app

import com.cartographer.app.data.LessonNodeSpec
import com.cartographer.app.data.db.NodeProgressEntity
import com.cartographer.app.domain.DagEngine
import com.cartographer.app.domain.NodeState
import com.cartographer.app.domain.StageMask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DagEngineTest {

    private val engine = DagEngine()

    private val sampleNodes = listOf(
        LessonNodeSpec("T1.1", "hub", "T1", "Hover Ghosting", "", 100f, 100f, emptyList(), emptyList(), "HOVER_GHOSTING", false, false, "lm_t1_1_surveyor_post"),
        LessonNodeSpec("T1.2", "hub", "T1", "Point-to-Point", "", 200f, 100f, listOf("T1.1"), emptyList(), "POINT_TO_POINT", false, false, "lm_t1_2_stone_arch"),
        LessonNodeSpec("T1.3", "hub", "T1", "Superimposed", "", 300f, 100f, listOf("T1.2"), emptyList(), "SUPERIMPOSED_TRACKS", false, false, "lm_t1_3_timber_bridge"),
        LessonNodeSpec("T1.4", "hub", "T1", "C & S Curves", "", 400f, 100f, listOf("T1.3"), emptyList(), "CURVE_FLOW", false, true, "lm_t1_4_courtyard_fountain"),
        LessonNodeSpec("T2.1", "hub", "T2", "Tapered Strokes", "", 500f, 100f, listOf("T1.4"), emptyList(), "TAPERED_STROKES", false, false, "lm_t2_1_reed_shrine"),
        LessonNodeSpec("A1.1", "anatomy", "A1", "Stub", "", 600f, 100f, listOf("T1.4"), emptyList(), "STUB_LOCKED", false, false, "lm_stub_anatomy")
    )

    @Test
    fun `fresh start recommends T1_1 and locks T1_2`() {
        val progress = emptyMap<String, NodeProgressEntity>()
        val next = engine.resolveRecommendedNextNode(sampleNodes, progress)
        assertEquals("T1.1", next?.id)
        assertTrue(engine.isNodeUnlocked(sampleNodes[0], progress))
        assertFalse(engine.isNodeUnlocked(sampleNodes[1], progress))
    }

    @Test
    fun `in-progress node takes priority over unexplored unlocked node`() {
        val progress = mapOf(
            "T1.1" to NodeProgressEntity("T1.1", NodeState.COMPLETED, StageMask.ALL_CLEARED),
            "T1.2" to NodeProgressEntity("T1.2", NodeState.IN_PROGRESS, StageMask.GHOST_TRACE)
        )
        val next = engine.resolveRecommendedNextNode(sampleNodes, progress)
        assertEquals("T1.2", next?.id)
    }

    @Test
    fun `all playable completed returns null and ignores non-playable stub`() {
        val progress = sampleNodes
            .filter { it.districtId == "hub" }
            .associate { it.id to NodeProgressEntity(it.id, NodeState.COMPLETED, StageMask.ALL_CLEARED) }

        val next = engine.resolveRecommendedNextNode(sampleNodes, progress)
        assertNull(next)
        assertEquals(100, engine.calculateTotalProgressPercent(sampleNodes, progress))
    }

    @Test
    fun `unit and total progress percentages compute accurately from stage bitmasks`() {
        // Unit T1 has 4 nodes = 16 stages total.
        // T1.1 completed (4 stages), T1.2 has Ghost+Anchor (2 stages) => 6 / 16 = 37.5% -> 38%
        val progress = mapOf(
            "T1.1" to NodeProgressEntity("T1.1", NodeState.COMPLETED, StageMask.ALL_CLEARED),
            "T1.2" to NodeProgressEntity("T1.2", NodeState.IN_PROGRESS, StageMask.GHOST_TRACE or StageMask.ANCHOR_ONLY)
        )
        assertEquals(38, engine.calculateUnitProgressPercent("T1", sampleNodes, progress))
        assertEquals(0, engine.calculateUnitProgressPercent("T2", sampleNodes, progress))
        // Total playable (hub) has 5 nodes = 20 stages total => 6 / 20 = 30%
        assertEquals(30, engine.calculateTotalProgressPercent(sampleNodes, progress))
        assertEquals(0.5f, engine.fillFractionForNode("T1.2", progress), 0.001f)
    }

    @Test
    fun `markStageCleared transitions UNEXPLORED to IN_PROGRESS and then COMPLETED`() {
        val s1 = engine.markStageCleared(null, "T1.1", StageMask.GHOST_TRACE, 1000L)
        assertEquals(NodeState.IN_PROGRESS, s1.state)
        assertEquals(0.25f, StageMask.fillFraction(s1.stagesClearedMask), 0.001f)

        val s2 = engine.markStageCleared(s1, "T1.1", StageMask.ANCHOR_ONLY, 2000L)
        val s3 = engine.markStageCleared(s2, "T1.1", StageMask.SIDE_BY_SIDE, 3000L)
        val s4 = engine.markStageCleared(s3, "T1.1", StageMask.BOSS, 4000L, bossSnapshotPath = "/tmp/boss.png")

        assertEquals(NodeState.COMPLETED, s4.state)
        assertEquals(StageMask.ALL_CLEARED, s4.stagesClearedMask)
        assertEquals("/tmp/boss.png", s4.bossSnapshotPath)
    }
}
