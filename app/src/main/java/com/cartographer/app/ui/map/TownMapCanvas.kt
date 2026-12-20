package com.cartographer.app.ui.map

import android.graphics.Matrix
import android.graphics.Path as AndroidPath
import android.graphics.PathMeasure as AndroidPathMeasure
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.assets.AssetResolver.Keys
import com.cartographer.app.assets.LandmarkAssetRegistry
import com.cartographer.app.data.LessonNodeSpec
import com.cartographer.app.domain.NodeState
import com.cartographer.app.ui.theme.CartographerColors
import com.cartographer.app.ui.theme.ParchmentShaders
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Interactive full-bleed `4000 x 4000` virtual town map canvas.
 *
 * Strictly zero text labels, XP bars, or counters floating on the parchment.
 * Renders:
 * - World-pinned AGSL parchment/crease shader (auto-prefers `tex_parchment_tile` / `tex_parchment_creases`)
 * - Winding sepia/faint roads, border contour hills, compass rose, ambient growth props
 * - 2-layer 3/4 oblique landmarks with ragged AGSL watercolor wash + cross-hatching + Boss wax seals
 * - Single faint dotted sage guide line animated via `PathMeasure`
 * - Owl mascot with idle blink/tilt and smooth glide animation between perches
 */
@Composable
fun TownMapCanvas(
    uiState: TownMapUiState,
    cameraState: MapCameraState,
    resolver: AssetResolver,
    onNodeTapped: (LessonNodeSpec) -> Unit,
    onBackgroundTapped: () -> Unit,
    onHoveredNodeChanged: (String?) -> Unit,
    fillOverrideNodeId: String? = null,
    fillOverrideFraction: Float? = null,
    holdOwlAtNodeId: String? = null,
    guideReplayToken: Int = 0,
    modifier: Modifier = Modifier
) {
    // Shaders & optional real texture overrides
    val parchmentShader = remember { ParchmentShaders.createParchmentWorldShader() }
    val creaseOverlayShader = remember { ParchmentShaders.createCreaseOverlayShader() }
    val watercolorWashShader = remember { ParchmentShaders.createWatercolorWashShader() }
    val parchmentTileShader = remember(resolver) { ParchmentShaders.loadParchmentTileShader(resolver) }
    val creasesBitmap = remember(resolver) { resolver.loadImageBitmap(Keys.TEX_PARCHMENT_CREASES) }
    val tileMatrix = remember { Matrix() }

    val displayedOwlNode = remember(holdOwlAtNodeId, uiState.owlNode, uiState.nodes) {
        if (holdOwlAtNodeId != null) {
            uiState.nodes.firstOrNull { it.id == holdOwlAtNodeId } ?: uiState.owlNode
        } else {
            uiState.owlNode
        }
    }

    // Guide line PathMeasure reveal animation
    val guideReveal = remember { Animatable(0f) }
    val guideKey = "${displayedOwlNode?.id}->${uiState.guideTargetNode?.id}:$guideReplayToken"
    LaunchedEffect(guideKey) {
        guideReveal.snapTo(0f)
        guideReveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1250, easing = FastOutSlowInEasing)
        )
    }

    // Subtle travelling phase on the single faint dotted sage line
    val infinite = rememberInfiniteTransition(label = "map_ambient")
    val dashPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 44f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "guide_dash_phase"
    )
    val owlBreath by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "owl_tilt"
    )

    // Subtle periodic blink every ~4.6s
    var isOwlBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(4400L)
            isOwlBlinking = true
            delay(170L)
            isOwlBlinking = false
        }
    }

    // Smooth owl glide along a gentle curved arc when the owl's perch changes
    var previousOwlPos by remember {
        mutableStateOf(
            displayedOwlNode?.let { Offset(it.worldX, it.worldY) }
                ?: Offset(MapCameraMath.WORLD_SIZE * 0.5f, MapCameraMath.WORLD_SIZE * 0.5f)
        )
    }
    var targetOwlPos by remember { mutableStateOf(previousOwlPos) }
    val owlGlideProgress = remember { Animatable(1f) }

    LaunchedEffect(displayedOwlNode?.id) {
        val nextNode = displayedOwlNode ?: return@LaunchedEffect
        val nextPos = Offset(nextNode.worldX, nextNode.worldY)
        if (nextPos != targetOwlPos) {
            previousOwlPos = targetOwlPos
            targetOwlPos = nextPos
            owlGlideProgress.snapTo(0f)
            resolver.playSfx(Keys.SFX_OWL_HOP, enabled = uiState.preferences.audioEnabled, volume = 0.45f)
            owlGlideProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
            )
        }
    }

    val isOwlGliding = owlGlideProgress.value < 0.99f
    val owlWorldBasePos = remember(previousOwlPos, targetOwlPos, owlGlideProgress.value) {
        val t = owlGlideProgress.value
        val linear = Offset(
            x = previousOwlPos.x + (targetOwlPos.x - previousOwlPos.x) * t,
            y = previousOwlPos.y + (targetOwlPos.y - previousOwlPos.y) * t
        )
        // Gentle hop arc while gliding
        val arcLift = sin(t * Math.PI.toFloat()) * 42f
        Offset(linear.x, linear.y - arcLift)
    }

    // Reusable native Path + PathMeasure for the single animated guide line
    val nativeGuidePath = remember { AndroidPath() }
    val nativeGuideSubPath = remember { AndroidPath() }
    val nativePathMeasure = remember { AndroidPathMeasure() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { cameraState.updateViewport(it) }
            // S Pen hover highlight (2-5mm above glass, non-consuming, zero text)
            .pointerInput(uiState.nodes, uiState.preferences.hoverSensitivity) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull() ?: continue
                        val isStylusOrHover = change.type == PointerType.Stylus ||
                            event.type == PointerEventType.Enter ||
                            event.type == PointerEventType.Exit ||
                            (!change.pressed && event.type == PointerEventType.Move)

                        if (!isStylusOrHover) continue

                        when (event.type) {
                            PointerEventType.Exit -> onHoveredNodeChanged(null)
                            PointerEventType.Enter, PointerEventType.Move -> {
                                if (!change.pressed) {
                                    val worldPt = cameraState.screenToWorld(change.position)
                                    val extra = ((uiState.preferences.hoverSensitivity - 1f) * 18f)
                                        .coerceIn(-10f, 26f)
                                    val hit = MapAmbientLayout.findNodeAtWorldPoint(
                                        worldPoint = worldPt,
                                        nodes = uiState.nodes,
                                        extraRadiusPx = extra
                                    )
                                    onHoveredNodeChanged(hit?.id)
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
            // Tap handling for landmarks & background dismissal
            .pointerInput(uiState.nodes) {
                detectTapGestures { screenOffset ->
                    val worldPt = cameraState.screenToWorld(screenOffset)
                    val hit = MapAmbientLayout.findNodeAtWorldPoint(worldPt, uiState.nodes)
                    if (hit != null) {
                        onNodeTapped(hit)
                    } else {
                        onBackgroundTapped()
                    }
                }
            }
            // Smooth pinch-zoom (0.4x - 2.5x) & one-finger / S Pen drag panning
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, gestureZoom, _ ->
                    cameraState.applyGesture(
                        centroid = centroid,
                        pan = pan,
                        zoomChange = gestureZoom
                    )
                }
            }
    ) {
        val topLeftWorld = cameraState.worldTopLeft()
        val zoom = cameraState.zoom

        // 1. World-pinned parchment surface
        if (parchmentTileShader != null) {
            ParchmentShaders.updateTileShaderMatrix(
                shader = parchmentTileShader,
                worldOffsetX = topLeftWorld.x,
                worldOffsetY = topLeftWorld.y,
                zoom = zoom,
                matrix = tileMatrix
            )
            drawRect(brush = ShaderBrush(parchmentTileShader))
            if (creasesBitmap != null) {
                withTransform({
                    scale(scaleX = zoom, scaleY = zoom, pivot = Offset.Zero)
                    translate(left = -topLeftWorld.x, top = -topLeftWorld.y)
                }) {
                    drawImage(
                        image = creasesBitmap,
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(MapCameraMath.WORLD_SIZE.roundToInt(), MapCameraMath.WORLD_SIZE.roundToInt()),
                        alpha = 0.52f
                    )
                }
            } else {
                ParchmentShaders.configureCreaseOverlayShader(
                    shader = creaseOverlayShader,
                    worldOffsetX = topLeftWorld.x,
                    worldOffsetY = topLeftWorld.y,
                    zoom = zoom,
                    worldSize = MapCameraMath.WORLD_SIZE
                )
                drawRect(brush = ShaderBrush(creaseOverlayShader))
            }
        } else {
            ParchmentShaders.configureParchmentWorldShader(
                shader = parchmentShader,
                worldOffsetX = topLeftWorld.x,
                worldOffsetY = topLeftWorld.y,
                zoom = zoom,
                worldSize = MapCameraMath.WORLD_SIZE,
                hasTile = false
            )
            drawRect(brush = ShaderBrush(parchmentShader))
        }

        // 2. Transform into 4000 x 4000 virtual world space
        withTransform({
            scale(scaleX = zoom, scaleY = zoom, pivot = Offset.Zero)
            translate(left = -topLeftWorld.x, top = -topLeftWorld.y)
        }) {
            // Subtle contour hills around the uncharted atlas borders
            for ((hillCenter, hillSize) in MapAmbientLayout.BORDER_HILLS) {
                LandmarkAssetRegistry.drawAmbientProp(
                    drawScope = this,
                    resolver = resolver,
                    propKey = Keys.PROP_HILLS_FAINT,
                    center = hillCenter,
                    sizePx = hillSize,
                    alpha = 0.24f
                )
            }

            // Quiet cartographic compass rose in a peaceful corner
            LandmarkAssetRegistry.drawCompassRose(
                drawScope = this,
                resolver = resolver,
                center = MapAmbientLayout.COMPASS_ROSE_CENTER,
                radius = MapAmbientLayout.COMPASS_ROSE_RADIUS,
                tint = CartographerColors.PencilFaint.copy(alpha = 0.36f)
            )

            // Faint decorative courtyard stone circle around Basics Courtyard center (2000, 2000)
            drawCircle(
                color = CartographerColors.PencilFaint.copy(alpha = 0.14f),
                radius = 490f,
                center = Offset(2000f, 1890f),
                style = Stroke(
                    width = 2.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f), 0f)
                )
            )

            // Winding roads connecting landmarks
            drawMapRoads(uiState)

            // Ambient environmental growth props along roads (no streak numbers!)
            for (prop in uiState.ambientProps) {
                LandmarkAssetRegistry.drawAmbientProp(
                    drawScope = this,
                    resolver = resolver,
                    propKey = prop.propKey,
                    center = prop.position,
                    sizePx = prop.sizePx,
                    alpha = prop.alpha
                )
            }

            // Single faint dotted sage guide line (ONLY one, zero text, animated with PathMeasure)
            val owlNode = displayedOwlNode
            val targetNode = uiState.guideTargetNode
            if (owlNode != null && targetNode != null && owlNode.id != targetNode.id) {
                val start = Offset(owlNode.worldX, owlNode.worldY)
                val end = Offset(targetNode.worldX, targetNode.worldY)
                val matchingRoad = uiState.roads.firstOrNull {
                    (it.fromNodeId == owlNode.id && it.toNodeId == targetNode.id) ||
                        (it.fromNodeId == targetNode.id && it.toNodeId == owlNode.id)
                }
                val control = if (matchingRoad != null) {
                    matchingRoad.control
                } else {
                    MapAmbientLayout.computeWindingControlPoint(start, end, owlNode.id.hashCode())
                }

                nativeGuidePath.reset()
                nativeGuidePath.moveTo(start.x, start.y)
                nativeGuidePath.quadTo(control.x, control.y, end.x, end.y)
                nativePathMeasure.setPath(nativeGuidePath, false)
                val totalLen = nativePathMeasure.length
                val stopLen = totalLen * guideReveal.value
                nativeGuideSubPath.reset()
                if (stopLen > 1f) {
                    nativePathMeasure.getSegment(0f, stopLen, nativeGuideSubPath, true)
                    drawPath(
                        path = nativeGuideSubPath.asComposePath(),
                        color = CartographerColors.AccentSage.copy(alpha = 0.52f),
                        style = Stroke(
                            width = 4.5f,
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 20f), -dashPhase)
                        )
                    )
                }
            }

            // 2-Layer 3/4 oblique landmarks (sorted by Y for authentic oblique depth overlap)
            val sortedNodes = uiState.nodes.sortedBy { it.worldY }
            for (node in sortedNodes) {
                val isPlayable = uiState.isNodePlayable(node)
                val nodeState = uiState.stateFor(node.id)
                val baseFill = uiState.fillFractionFor(node.id)
                val fill = if (node.id == fillOverrideNodeId && fillOverrideFraction != null) {
                    fillOverrideFraction.coerceIn(0f, 1f)
                } else {
                    baseFill
                }
                val renderState = if (node.id == fillOverrideNodeId && fillOverrideFraction != null && fill < 0.99f && nodeState == NodeState.COMPLETED) {
                    NodeState.IN_PROGRESS
                } else {
                    nodeState
                }
                val size = MapAmbientLayout.landmarkSizeFor(node, isPlayable)
                val half = size * 0.5f
                val bounds = Rect(
                    left = node.worldX - half,
                    top = node.worldY - half,
                    right = node.worldX + half,
                    bottom = node.worldY + half
                )
                val isHovered = uiState.hoveredNodeId == node.id
                val isCuePrimed = uiState.unexploredCueNodeId == node.id

                // Gentle sage selection pulse ring when first-tapped unexplored
                if (isCuePrimed) {
                    drawCircle(
                        color = CartographerColors.AccentSage.copy(alpha = 0.25f),
                        radius = half * 1.18f,
                        center = Offset(node.worldX, node.worldY),
                        style = Stroke(
                            width = 2.4f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), dashPhase * 0.5f)
                        )
                    )
                }

                LandmarkAssetRegistry.drawLandmark(
                    drawScope = this,
                    resolver = resolver,
                    assetKey = node.assetKey,
                    fillFraction = fill,
                    state = renderState,
                    bounds = bounds,
                    isBoss = node.isBoss && isPlayable && renderState == NodeState.COMPLETED,
                    isHovered = isHovered,
                    washShader = watercolorWashShader
                )
            }

            // Perched / gliding Owl Mascot
            val owlNodeSize = displayedOwlNode?.let {
                MapAmbientLayout.landmarkSizeFor(it, uiState.isNodePlayable(it))
            } ?: MapAmbientLayout.LANDMARK_WORLD_SIZE
            val owlSize = 54f
            val perchOffsetY = if (isOwlGliding) -owlNodeSize * 0.50f else -owlNodeSize * 0.44f
            val owlCenter = Offset(owlWorldBasePos.x, owlWorldBasePos.y + perchOffsetY)
            val owlKey = when {
                isOwlGliding -> Keys.OWL_GLIDE
                isOwlBlinking -> Keys.OWL_PERCH_BLINK
                else -> Keys.OWL_PERCH_IDLE
            }
            val tiltDegrees = if (isOwlGliding) {
                if (targetOwlPos.x >= previousOwlPos.x) 6f else -6f
            } else {
                owlBreath * 3.2f
            }

            withTransform({
                rotate(degrees = tiltDegrees, pivot = owlCenter)
            }) {
                LandmarkAssetRegistry.drawOwl(
                    drawScope = this,
                    resolver = resolver,
                    owlKey = owlKey,
                    center = owlCenter,
                    sizePx = owlSize
                )
            }
        }
    }
}

private fun DrawScope.drawMapRoads(uiState: TownMapUiState) {
    val path = Path()
    for (road in uiState.roads) {
        path.reset()
        path.moveTo(road.start.x, road.start.y)
        path.quadraticTo(road.control.x, road.control.y, road.end.x, road.end.y)

        val fromState = uiState.stateFor(road.fromNodeId)
        val toState = uiState.stateFor(road.toNodeId)
        val isCompletedRoad = fromState == NodeState.COMPLETED && toState == NodeState.COMPLETED
        val isInkedRoad = road.isPlayableTrail &&
            (fromState != NodeState.UNEXPLORED || toState != NodeState.UNEXPLORED)

        when {
            isCompletedRoad -> {
                // Soft earth road wash under inked sepia path
                drawPath(
                    path = path,
                    color = CartographerColors.ParchmentCrease.copy(alpha = 0.55f),
                    style = Stroke(width = 14f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = path,
                    color = CartographerColors.InkSepia.copy(alpha = 0.62f),
                    style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            isInkedRoad -> {
                drawPath(
                    path = path,
                    color = CartographerColors.ParchmentCrease.copy(alpha = 0.42f),
                    style = Stroke(width = 12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = path,
                    color = CartographerColors.InkSepia.copy(alpha = 0.36f),
                    style = Stroke(
                        width = 2.6f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                    )
                )
            }
            road.isPlayableTrail -> {
                drawPath(
                    path = path,
                    color = CartographerColors.PencilFaint.copy(alpha = 0.28f),
                    style = Stroke(
                        width = 2.4f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 12f), 0f)
                    )
                )
            }
            else -> {
                // Faint horizon trail out to v2 districts
                drawPath(
                    path = path,
                    color = CartographerColors.PencilFaint.copy(alpha = 0.16f),
                    style = Stroke(
                        width = 2.0f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 18f), 0f)
                    )
                )
            }
        }
    }
}
