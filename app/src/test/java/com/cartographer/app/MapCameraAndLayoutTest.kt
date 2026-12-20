package com.cartographer.app

import androidx.compose.ui.geometry.Offset
import com.cartographer.app.data.LessonNodeSpec
import com.cartographer.app.data.db.NodeProgressEntity
import com.cartographer.app.domain.NodeState
import com.cartographer.app.ui.map.MapAmbientLayout
import com.cartographer.app.ui.map.MapCameraMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapCameraAndLayoutTest {

    private fun sampleNodes(): List<LessonNodeSpec> = listOf(
        LessonNodeSpec(
            id = "T1.1", districtId = "hub", unitId = "T1",
            title = "Hover Ghosting", focusNote = "",
            worldX = 1660f, worldY = 2120f,
            prerequisiteIds = emptyList(),
            evaluatorType = "HOVER_GHOSTING", assetKey = "lm_t1_1_surveyor_post"
        ),
        LessonNodeSpec(
            id = "T1.2", districtId = "hub", unitId = "T1",
            title = "Point-to-Point Shots", focusNote = "",
            worldX = 1770f, worldY = 1980f,
            prerequisiteIds = listOf("T1.1"),
            evaluatorType = "POINT_TO_POINT", assetKey = "lm_t1_2_stone_arch"
        ),
        LessonNodeSpec(
            id = "T1.4", districtId = "hub", unitId = "T1",
            title = "C-Curves & S-Curves", focusNote = "",
            worldX = 2030f, worldY = 1960f,
            prerequisiteIds = listOf("T1.2"),
            evaluatorType = "CURVE_FLOW", isBoss = true,
            assetKey = "lm_t1_4_courtyard_fountain"
        ),
        LessonNodeSpec(
            id = "A1.1", districtId = "anatomy", unitId = "A1",
            title = "Sculptor's Gate", focusNote = "",
            worldX = 2000f, worldY = 820f,
            prerequisiteIds = listOf("T1.4"),
            evaluatorType = "STUB_LOCKED", assetKey = "lm_stub_anatomy"
        )
    )

    @Test
    fun clampZoomRespectsSpecBounds() {
        assertEquals(MapCameraMath.MIN_ZOOM, MapCameraMath.clampZoom(0.1f), 0.0001f)
        assertEquals(MapCameraMath.MAX_ZOOM, MapCameraMath.clampZoom(9.0f), 0.0001f)
        assertEquals(1.2f, MapCameraMath.clampZoom(1.2f), 0.0001f)
    }

    @Test
    fun screenWorldConversionRoundTripsAccurately() {
        val viewportW = 1280f
        val viewportH = 800f
        val centerX = 1920f
        val centerY = 2050f
        val zoom = 1.2f
        val screenPt = Offset(412f, 289f)

        val worldPt = MapCameraMath.screenToWorld(screenPt, centerX, centerY, zoom, viewportW, viewportH)
        val backToScreen = MapCameraMath.worldToScreen(worldPt, centerX, centerY, zoom, viewportW, viewportH)

        assertEquals(screenPt.x, backToScreen.x, 0.01f)
        assertEquals(screenPt.y, backToScreen.y, 0.01f)
    }

    @Test
    fun clampCenterPreventsShowingVoidBeyondWorldEdges() {
        val viewportW = 1000f
        val viewportH = 600f
        val zoom = 1.0f

        val clampedLow = MapCameraMath.clampCenter(-500f, -200f, zoom, viewportW, viewportH)
        assertEquals(500f, clampedLow.x, 0.01f)
        assertEquals(300f, clampedLow.y, 0.01f)

        val clampedHigh = MapCameraMath.clampCenter(4500f, 4500f, zoom, viewportW, viewportH)
        assertEquals(3500f, clampedHigh.x, 0.01f)
        assertEquals(3700f, clampedHigh.y, 0.01f)
    }

    @Test
    fun pinchZoomKeepsWorldPointUnderCentroidStable() {
        val viewportW = 1200f
        val viewportH = 800f
        val centroid = Offset(720f, 340f)
        val before = MapCameraMath.screenToWorld(centroid, 2000f, 2000f, 1.2f, viewportW, viewportH)

        val (newCenter, newZoom) = MapCameraMath.applyTransform(
            centerX = 2000f,
            centerY = 2000f,
            zoom = 1.2f,
            centroid = centroid,
            pan = Offset.Zero,
            zoomChange = 1.5f,
            viewportWidth = viewportW,
            viewportHeight = viewportH
        )
        val after = MapCameraMath.screenToWorld(centroid, newCenter.x, newCenter.y, newZoom, viewportW, viewportH)

        assertEquals(1.8f, newZoom, 0.001f)
        assertEquals(before.x, after.x, 0.05f)
        assertEquals(before.y, after.y, 0.05f)
    }

    @Test
    fun singleGuideTargetPointsDownstreamOnFreshLaunch() {
        val nodes = sampleNodes()
        val playable = nodes.filter { it.districtId == "hub" }
        val t11 = playable.first()

        val target = MapAmbientLayout.resolveSingleGuideTarget(
            owlNode = t11,
            recommendedNode = t11,
            playableNodes = playable
        )
        assertNotNull(target)
        assertEquals("T1.2", target?.id)
    }

    @Test
    fun singleGuideTargetPrefersDifferentRecommendedNode() {
        val nodes = sampleNodes()
        val playable = nodes.filter { it.districtId == "hub" }

        val target = MapAmbientLayout.resolveSingleGuideTarget(
            owlNode = playable[0],
            recommendedNode = playable[2],
            playableNodes = playable
        )
        assertEquals("T1.4", target?.id)
    }

    @Test
    fun ambientPropsGrowWithPracticeDaysAndProgress() {
        val nodes = sampleNodes()
        val roads = MapAmbientLayout.buildRoads(nodes, setOf("hub"))
        val day0 = MapAmbientLayout.buildAmbientProps(roads, practiceDayCount = 0, progressMap = emptyMap())
        val day5 = MapAmbientLayout.buildAmbientProps(
            roads = roads,
            practiceDayCount = 5,
            progressMap = mapOf(
                "T1.1" to NodeProgressEntity("T1.1", state = NodeState.COMPLETED, stagesClearedMask = 15),
                "T1.2" to NodeProgressEntity("T1.2", state = NodeState.IN_PROGRESS, stagesClearedMask = 3)
            )
        )
        assertTrue(day5.size > day0.size)
    }

    @Test
    fun findNodeAtWorldPointHitsNearestLandmarkWithinRadius() {
        val nodes = sampleNodes()
        assertEquals("T1.1", MapAmbientLayout.findNodeAtWorldPoint(Offset(1670f, 2110f), nodes)?.id)
        assertEquals("T1.4", MapAmbientLayout.findNodeAtWorldPoint(Offset(2030f, 2020f), nodes)?.id)
        assertNull(MapAmbientLayout.findNodeAtWorldPoint(Offset(500f, 500f), nodes))
    }
}
