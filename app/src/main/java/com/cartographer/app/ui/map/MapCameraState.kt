package com.cartographer.app.ui.map

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize

/**
 * Pure camera math and Compose state holder for the `4000 x 4000` virtual parchment town map.
 *
 * Launch default: `zoom = 1.2f`, centered on the Owl mascot's perch.
 * Zoom bounds: `0.4f` (full-town overview) to `2.5f` (close-up).
 */
object MapCameraMath {
    const val WORLD_SIZE = 4000f
    const val MIN_ZOOM = 0.4f
    const val MAX_ZOOM = 2.5f
    const val DEFAULT_ZOOM = 1.2f
    const val OVERVIEW_ZOOM = 0.85f

    fun clampZoom(zoom: Float): Float = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)

    /**
     * Clamps the world coordinate currently at the center of the viewport so the user
     * can pan freely across the entire town without revealing empty void past parchment edges.
     */
    fun clampCenter(
        centerX: Float,
        centerY: Float,
        zoom: Float,
        viewportWidth: Float,
        viewportHeight: Float
    ): Offset {
        val safeZoom = clampZoom(zoom)
        val halfVisibleW = (viewportWidth / safeZoom) * 0.5f
        val halfVisibleH = (viewportHeight / safeZoom) * 0.5f

        val minX = halfVisibleW.coerceAtMost(WORLD_SIZE * 0.5f)
        val maxX = (WORLD_SIZE - halfVisibleW).coerceAtLeast(WORLD_SIZE * 0.5f)
        val minY = halfVisibleH.coerceAtMost(WORLD_SIZE * 0.5f)
        val maxY = (WORLD_SIZE - halfVisibleH).coerceAtLeast(WORLD_SIZE * 0.5f)

        return Offset(
            x = centerX.coerceIn(minX, maxX),
            y = centerY.coerceIn(minY, maxY)
        )
    }

    /**
     * World coordinate rendered at screen pixel `(0, 0)`.
     */
    fun worldTopLeft(
        centerX: Float,
        centerY: Float,
        zoom: Float,
        viewportWidth: Float,
        viewportHeight: Float
    ): Offset {
        val safeZoom = clampZoom(zoom)
        return Offset(
            x = centerX - (viewportWidth * 0.5f) / safeZoom,
            y = centerY - (viewportHeight * 0.5f) / safeZoom
        )
    }

    fun screenToWorld(
        screenPoint: Offset,
        centerX: Float,
        centerY: Float,
        zoom: Float,
        viewportWidth: Float,
        viewportHeight: Float
    ): Offset {
        val safeZoom = clampZoom(zoom)
        val topLeft = worldTopLeft(centerX, centerY, safeZoom, viewportWidth, viewportHeight)
        return Offset(
            x = topLeft.x + screenPoint.x / safeZoom,
            y = topLeft.y + screenPoint.y / safeZoom
        )
    }

    fun worldToScreen(
        worldPoint: Offset,
        centerX: Float,
        centerY: Float,
        zoom: Float,
        viewportWidth: Float,
        viewportHeight: Float
    ): Offset {
        val safeZoom = clampZoom(zoom)
        val topLeft = worldTopLeft(centerX, centerY, safeZoom, viewportWidth, viewportHeight)
        return Offset(
            x = (worldPoint.x - topLeft.x) * safeZoom,
            y = (worldPoint.y - topLeft.y) * safeZoom
        )
    }

    /**
     * Computes updated `(center, zoom)` after a simultaneous pan + pinch-zoom around [centroid].
     */
    fun applyTransform(
        centerX: Float,
        centerY: Float,
        zoom: Float,
        centroid: Offset,
        pan: Offset,
        zoomChange: Float,
        viewportWidth: Float,
        viewportHeight: Float
    ): Pair<Offset, Float> {
        val oldZoom = clampZoom(zoom)
        val newZoom = clampZoom(oldZoom * zoomChange)

        val previousCentroid = centroid - pan
        val worldBefore = screenToWorld(previousCentroid, centerX, centerY, oldZoom, viewportWidth, viewportHeight)
        val newTopLeftX = worldBefore.x - centroid.x / newZoom
        val newTopLeftY = worldBefore.y - centroid.y / newZoom
        val rawCenterX = newTopLeftX + (viewportWidth * 0.5f) / newZoom
        val rawCenterY = newTopLeftY + (viewportHeight * 0.5f) / newZoom

        val clamped = clampCenter(rawCenterX, rawCenterY, newZoom, viewportWidth, viewportHeight)
        return clamped to newZoom
    }
}

@Stable
class MapCameraState(
    initialCenterX: Float = MapCameraMath.WORLD_SIZE * 0.5f,
    initialCenterY: Float = MapCameraMath.WORLD_SIZE * 0.5f,
    initialZoom: Float = MapCameraMath.DEFAULT_ZOOM
) {
    var centerX by mutableFloatStateOf(initialCenterX)
        private set

    var centerY by mutableFloatStateOf(initialCenterY)
        private set

    var zoom by mutableFloatStateOf(MapCameraMath.clampZoom(initialZoom))
        private set

    var viewportSize: IntSize = IntSize.Zero
        private set

    private var hasInitializedCenter: Boolean = false

    fun updateViewport(size: IntSize) {
        if (size == viewportSize || size.width <= 0 || size.height <= 0) return
        viewportSize = size
        val clamped = MapCameraMath.clampCenter(
            centerX = centerX,
            centerY = centerY,
            zoom = zoom,
            viewportWidth = size.width.toFloat(),
            viewportHeight = size.height.toFloat()
        )
        centerX = clamped.x
        centerY = clamped.y
    }

    fun initializeToIfNeeded(targetX: Float, targetY: Float, targetZoom: Float = MapCameraMath.DEFAULT_ZOOM) {
        if (hasInitializedCenter) return
        hasInitializedCenter = true
        snapTo(targetX, targetY, targetZoom)
    }

    fun snapTo(targetX: Float, targetY: Float, targetZoom: Float = zoom) {
        val clampedZoom = MapCameraMath.clampZoom(targetZoom)
        zoom = clampedZoom
        if (viewportSize.width > 0 && viewportSize.height > 0) {
            val clamped = MapCameraMath.clampCenter(
                centerX = targetX,
                centerY = targetY,
                zoom = clampedZoom,
                viewportWidth = viewportSize.width.toFloat(),
                viewportHeight = viewportSize.height.toFloat()
            )
            centerX = clamped.x
            centerY = clamped.y
        } else {
            centerX = targetX.coerceIn(0f, MapCameraMath.WORLD_SIZE)
            centerY = targetY.coerceIn(0f, MapCameraMath.WORLD_SIZE)
        }
    }

    fun applyGesture(centroid: Offset, pan: Offset, zoomChange: Float) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return
        val (newCenter, newZoom) = MapCameraMath.applyTransform(
            centerX = centerX,
            centerY = centerY,
            zoom = zoom,
            centroid = centroid,
            pan = pan,
            zoomChange = zoomChange,
            viewportWidth = viewportSize.width.toFloat(),
            viewportHeight = viewportSize.height.toFloat()
        )
        centerX = newCenter.x
        centerY = newCenter.y
        zoom = newZoom
    }

    fun screenToWorld(screenPoint: Offset): Offset =
        MapCameraMath.screenToWorld(
            screenPoint = screenPoint,
            centerX = centerX,
            centerY = centerY,
            zoom = zoom,
            viewportWidth = viewportSize.width.toFloat().coerceAtLeast(1f),
            viewportHeight = viewportSize.height.toFloat().coerceAtLeast(1f)
        )

    fun worldToScreen(worldPoint: Offset): Offset =
        MapCameraMath.worldToScreen(
            worldPoint = worldPoint,
            centerX = centerX,
            centerY = centerY,
            zoom = zoom,
            viewportWidth = viewportSize.width.toFloat().coerceAtLeast(1f),
            viewportHeight = viewportSize.height.toFloat().coerceAtLeast(1f)
        )

    fun worldTopLeft(): Offset =
        MapCameraMath.worldTopLeft(
            centerX = centerX,
            centerY = centerY,
            zoom = zoom,
            viewportWidth = viewportSize.width.toFloat().coerceAtLeast(1f),
            viewportHeight = viewportSize.height.toFloat().coerceAtLeast(1f)
        )
}
