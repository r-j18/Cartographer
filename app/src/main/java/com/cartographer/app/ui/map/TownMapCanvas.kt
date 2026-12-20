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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private const val HOME_LANDMARK_ID = "__home__"
private val HOME_LANDMARK_POS = Offset(1320f, 2480f)
private const val HOME_HIT_RADIUS = 68f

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
    onOpenHome: () -> Unit = {},
    onBackgroundTapped: () -> Unit,
    onHoveredNodeChanged: (String?) -> Unit,
    fillOverrideNodeId: String? = null,
    fillOverrideFraction: Float? = null,
    holdOwlAtNodeId: String? = null,
    guideReplayToken: Int = 0,
    carriedItem: ImageBitmap? = null,
    debugOverlayEnabled: Boolean = false,
    debugPoseOverride: OwlDebugPose = OwlDebugPose.LIVE,
    modifier: Modifier = Modifier
) {
    // Shaders & optional real texture overrides
    val parchmentShader = remember { ParchmentShaders.createParchmentWorldShader() }
    val creaseOverlayShader = remember { ParchmentShaders.createCreaseOverlayShader() }
    val watercolorWashShader = remember { ParchmentShaders.createWatercolorWashShader() }
    val parchmentTileShader = remember(resolver) { ParchmentShaders.loadParchmentTileShader(resolver) }
    val creasesBitmap = remember(resolver) { resolver.loadImageBitmap(Keys.TEX_PARCHMENT_CREASES) }
    val owlRigAssets = rememberOwlRigAssets(resolver)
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

    // Modular snowy owl rig state
    var owlAnimState by remember { mutableStateOf(OwlAnimState.PERCHED) }
    var owlFacing by remember { mutableStateOf(OwlFacing.FRONT) }
    var owlTalonMode by remember { mutableStateOf(OwlTalonMode.PERCH) }
    var owlWingMode by remember { mutableStateOf(OwlWingMode.NONE) }
    var owlFacingLeft by remember { mutableStateOf(false) }
    val owlTorsoPitchAnim = remember { Animatable(0f) }
    var wingDegOverride by remember { mutableStateOf<Float?>(null) }
    var owlEyeState by remember { mutableStateOf(OwlEyeState.OPEN) }
    var manualBlinkToken by remember { mutableStateOf(0) }
    var wingPhaseRad by remember { mutableStateOf(0f) }
    val headTiltAnim = remember { Animatable(0f) }
    val bodyScaleYAnim = remember { Animatable(1f) }
    val wingOpenAnim = remember { Animatable(0f) }

    // Continuous ~3.5 Hz sine wingbeat phase while FLYING (or FLY/CARRY debug poses)
    LaunchedEffect(owlAnimState, debugPoseOverride) {
        val shouldFlap = owlAnimState == OwlAnimState.FLYING ||
            debugPoseOverride == OwlDebugPose.FLY ||
            debugPoseOverride == OwlDebugPose.CARRY
        if (!shouldFlap) {
            wingPhaseRad = 0f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    wingPhaseRad += dt * OWL_FLAP_OMEGA_RAD_PER_SEC
                }
                lastNanos = frameNanos
            }
        }
    }

    // Manual blink when tapped directly on the owl
    LaunchedEffect(manualBlinkToken) {
        if (manualBlinkToken == 0) return@LaunchedEffect
        owlEyeState = OwlEyeState.BLINK
        delay(140L)
        owlEyeState = OwlEyeState.OPEN
    }

    // Ambient blinking coroutine every 3.5–6s for 120–140ms; occasional brief SHUT when perched
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(3500L, 6001L))
            if (owlAnimState == OwlAnimState.PERCHED && Random.nextInt(5) == 0) {
                owlEyeState = OwlEyeState.SHUT
                delay(Random.nextLong(320L, 520L))
            } else {
                owlEyeState = OwlEyeState.BLINK
                delay(Random.nextLong(120L, 141L))
            }
            owlEyeState = OwlEyeState.OPEN
        }
    }

    // Periodic curious look-around while PERCHED: FRONT <-> THREE_Q_R / THREE_Q_L with gentle ±5° tilt
    LaunchedEffect(owlAnimState) {
        if (owlAnimState != OwlAnimState.PERCHED) return@LaunchedEffect
        owlFacing = OwlFacing.FRONT
        owlTalonMode = OwlTalonMode.PERCH
        owlWingMode = OwlWingMode.NONE
        owlFacingLeft = false
        owlTorsoPitchAnim.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
        wingDegOverride = null
        headTiltAnim.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
        while (owlAnimState == OwlAnimState.PERCHED) {
            delay(Random.nextLong(3400L, 5800L))
            if (owlAnimState != OwlAnimState.PERCHED) break
            val lookLeft = Random.nextBoolean()
            val tiltSign = if (lookLeft) -1f else 1f
            owlFacing = if (lookLeft) OwlFacing.THREE_Q_R else OwlFacing.THREE_Q_L
            headTiltAnim.animateTo(tiltSign * 5f, tween(240, easing = FastOutSlowInEasing))
            delay(Random.nextLong(1100L, 1800L))
            if (owlAnimState != OwlAnimState.PERCHED) break
            owlFacing = OwlFacing.FRONT
            headTiltAnim.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
        }
    }

    // Desired perch target (follows displayedOwlNode by default, or wherever the user taps: Home / any lesson)
    var desiredOwlKey by remember { mutableStateOf(displayedOwlNode?.id ?: "") }
    var desiredOwlPos by remember {
        mutableStateOf(
            displayedOwlNode?.let { Offset(it.worldX, it.worldY) }
                ?: Offset(MapCameraMath.WORLD_SIZE * 0.5f, MapCameraMath.WORLD_SIZE * 0.5f)
        )
    }
    var desiredOwlNodeSize by remember {
        mutableStateOf(
            displayedOwlNode?.let {
                MapAmbientLayout.landmarkSizeFor(it, uiState.isNodePlayable(it))
            } ?: MapAmbientLayout.LANDMARK_WORLD_SIZE
        )
    }

    LaunchedEffect(displayedOwlNode?.id) {
        val node = displayedOwlNode ?: return@LaunchedEffect
        desiredOwlKey = node.id
        desiredOwlPos = Offset(node.worldX, node.worldY)
        desiredOwlNodeSize = MapAmbientLayout.landmarkSizeFor(node, uiState.isNodePlayable(node))
    }

    // Smooth owl flight along an elevated quadratic Bézier arc when the owl's perch changes
    var previousOwlPos by remember { mutableStateOf(desiredOwlPos) }
    var targetOwlPos by remember { mutableStateOf(desiredOwlPos) }
    val owlGlideProgress = remember { Animatable(1f) }

    LaunchedEffect(desiredOwlKey, desiredOwlPos) {
        val nextPos = desiredOwlPos
        if (nextPos != targetOwlPos) {
            val currentT = owlGlideProgress.value.coerceIn(0f, 1f)
            val startPos = Offset(
                x = previousOwlPos.x + (targetOwlPos.x - previousOwlPos.x) * currentT,
                y = previousOwlPos.y + (targetOwlPos.y - previousOwlPos.y) * currentT
            )
            previousOwlPos = startPos
            targetOwlPos = nextPos
            owlFacingLeft = nextPos.x < startPos.x

            val distance = hypot(nextPos.x - startPos.x, nextPos.y - startPos.y)
            val flightDurationMs = (680f + (distance / 600f) * 520f)
                .coerceIn(680f, 1300f)
                .roundToInt()

            // TAKING_OFF (~360ms): anticipation crouch squash (0.90) -> smooth wing unfurl out of shoulders -> pitch
            owlGlideProgress.snapTo(0f)
            owlAnimState = OwlAnimState.TAKING_OFF
            owlFacing = OwlFacing.THREE_Q_R
            owlTalonMode = OwlTalonMode.PERCH
            owlWingMode = OwlWingMode.NONE
            wingDegOverride = null
            owlTorsoPitchAnim.snapTo(0f)
            wingOpenAnim.snapTo(0f)
            resolver.playSfx(Keys.SFX_OWL_HOP, enabled = uiState.preferences.audioEnabled, volume = 0.45f)
            bodyScaleYAnim.animateTo(0.90f, tween(130, easing = FastOutSlowInEasing))

            owlTalonMode = if (carriedItem != null) OwlTalonMode.GRAB else OwlTalonMode.TUCKED
            launch {
                headTiltAnim.animateTo(0f, tween(120, easing = FastOutSlowInEasing))
            }
            launch {
                owlTorsoPitchAnim.animateTo(-4f, tween(180, easing = FastOutSlowInEasing))
            }
            launch {
                bodyScaleYAnim.animateTo(1.0f, tween(150, easing = FastOutSlowInEasing))
            }
            wingOpenAnim.animateTo(1f, tween(230, easing = FastOutSlowInEasing))

            // FLYING: elevated quadratic Bézier arc with continuous smooth single-silhouette wingbeat
            owlAnimState = OwlAnimState.FLYING
            owlFacing = OwlFacing.THREE_Q_R
            owlWingMode = OwlWingMode.NONE
            owlTalonMode = if (carriedItem != null) OwlTalonMode.GRAB else OwlTalonMode.TUCKED
            wingDegOverride = null
            owlGlideProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = flightDurationMs, easing = FastOutSlowInEasing)
            )

            // LANDING (~380ms): smooth wing fold back into torso -> claws extend -> soft touchdown squash
            owlAnimState = OwlAnimState.LANDING
            owlFacing = OwlFacing.THREE_Q_R
            owlWingMode = OwlWingMode.NONE
            owlTalonMode = OwlTalonMode.GRAB
            wingDegOverride = null
            launch {
                owlTorsoPitchAnim.animateTo(6f, tween(120, easing = FastOutSlowInEasing))
                owlTorsoPitchAnim.animateTo(0f, tween(180, easing = FastOutSlowInEasing))
            }
            wingOpenAnim.animateTo(0f, tween(260, easing = FastOutSlowInEasing))

            owlTalonMode = OwlTalonMode.PERCH
            bodyScaleYAnim.animateTo(0.92f, tween(60, easing = FastOutSlowInEasing))
            bodyScaleYAnim.animateTo(1.0f, tween(80, easing = FastOutSlowInEasing))

            owlFacing = OwlFacing.FRONT
            owlTalonMode = OwlTalonMode.PERCH
            owlFacingLeft = false
            owlAnimState = OwlAnimState.PERCHED
        }
    }

    val flightT = owlGlideProgress.value.coerceIn(0f, 1f)
    val isOwlGliding = owlAnimState != OwlAnimState.PERCHED
    val flightDistance = hypot(targetOwlPos.x - previousOwlPos.x, targetOwlPos.y - previousOwlPos.y)
    val arcPeakHeight = (flightDistance * 0.24f).coerceIn(52f, 150f)
    val owlGroundBasePos = Offset(
        x = previousOwlPos.x + (targetOwlPos.x - previousOwlPos.x) * flightT,
        y = previousOwlPos.y + (targetOwlPos.y - previousOwlPos.y) * flightT
    )
    // Quadratic Bézier vertical lift: 4t(1-t) * peakHeight (exact Bézier with control point at midpoint - 2*peakHeight)
    val owlArcLift = if (isOwlGliding) 4f * flightT * (1f - flightT) * arcPeakHeight else 0f
    val owlWorldBasePos = Offset(owlGroundBasePos.x, owlGroundBasePos.y - owlArcLift)
    val currentOwlWorldBasePos by rememberUpdatedState(owlWorldBasePos)
    val currentOwlAnimState by rememberUpdatedState(owlAnimState)
    val currentDesiredOwlNodeSize by rememberUpdatedState(desiredOwlNodeSize)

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
                                    val isOverHome = hypot(
                                        worldPt.x - HOME_LANDMARK_POS.x,
                                        worldPt.y - HOME_LANDMARK_POS.y
                                    ) <= HOME_HIT_RADIUS + extra
                                    onHoveredNodeChanged(
                                        when {
                                            hit != null -> hit.id
                                            isOverHome -> HOME_LANDMARK_ID
                                            else -> null
                                        }
                                    )
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
            // Tap handling for owl blink, landmarks (moves owl there), Home (moves owl there), & background dismissal
            .pointerInput(uiState.nodes) {
                detectTapGestures { screenOffset ->
                    val worldPt = cameraState.screenToWorld(screenOffset)

                    // Check direct tap on the owl first so clicking it blinks (perched or mid-flight)
                    val owlPerchOffsetY = -currentDesiredOwlNodeSize * 0.34f
                    val owlFeet = Offset(currentOwlWorldBasePos.x, currentOwlWorldBasePos.y + owlPerchOffsetY)
                    val isTapOnOwl =
                        abs(worldPt.x - owlFeet.x) <= 64f &&
                        worldPt.y >= owlFeet.y - 165f &&
                        worldPt.y <= owlFeet.y + 12f

                    if (isTapOnOwl) {
                        manualBlinkToken += 1
                        return@detectTapGestures
                    }

                    val hit = MapAmbientLayout.findNodeAtWorldPoint(worldPt, uiState.nodes)
                    if (hit != null) {
                        desiredOwlKey = hit.id
                        desiredOwlPos = Offset(hit.worldX, hit.worldY)
                        desiredOwlNodeSize = MapAmbientLayout.landmarkSizeFor(hit, uiState.isNodePlayable(hit))
                        onNodeTapped(hit)
                    } else if (hypot(
                            worldPt.x - HOME_LANDMARK_POS.x,
                            worldPt.y - HOME_LANDMARK_POS.y
                        ) <= HOME_HIT_RADIUS
                    ) {
                        desiredOwlKey = HOME_LANDMARK_ID
                        desiredOwlPos = HOME_LANDMARK_POS
                        desiredOwlNodeSize = 104f
                        onOpenHome()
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
                        dstSize = IntSize(
                            MapCameraMath.WORLD_SIZE.roundToInt(),
                            MapCameraMath.WORLD_SIZE.roundToInt()
                        ),
                        alpha = 0.55f,
                        blendMode = BlendMode.Multiply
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

            // Home landmark at bottom-left of the starting Hub
            drawHomeLandmark(
                center = HOME_LANDMARK_POS,
                isHovered = uiState.hoveredNodeId == HOME_LANDMARK_ID
            )

            // 2D modular Snowy Owl puppet rig (or procedural fallback if assets are absent)
            val owlNodeSize = desiredOwlNodeSize
            val perchOffsetY = -owlNodeSize * 0.34f
            val shadowCenter = Offset(owlGroundBasePos.x, owlGroundBasePos.y + perchOffsetY + 2f)
            val feetAnchor = Offset(owlWorldBasePos.x, owlWorldBasePos.y + perchOffsetY)
            val heightRatio = if (arcPeakHeight > 0f) (owlArcLift / arcPeakHeight).coerceIn(0f, 1f) else 0f

            if (owlRigAssets.isReady) {
                val breathingScaleY = if (owlAnimState == OwlAnimState.PERCHED) {
                    1f + owlBreath * 0.012f
                } else {
                    1f
                }
                val liveState = OwlRigState(
                    animState = owlAnimState,
                    facing = owlFacing,
                    eyeState = owlEyeState,
                    talonMode = owlTalonMode,
                    wingMode = owlWingMode,
                    facingLeft = owlFacingLeft,
                    bodyScaleY = bodyScaleYAnim.value * breathingScaleY,
                    torsoPitchDeg = owlTorsoPitchAnim.value,
                    headTiltDegrees = headTiltAnim.value,
                    wingPhaseRad = wingPhaseRad,
                    wingOpenProgress = wingOpenAnim.value,
                    wingDegOverride = wingDegOverride,
                    carriedItem = carriedItem
                )
                val effectiveState = when (debugPoseOverride) {
                    OwlDebugPose.LIVE -> liveState
                    OwlDebugPose.PERCHED -> OwlRigState(
                        animState = OwlAnimState.PERCHED,
                        facing = OwlFacing.FRONT,
                        eyeState = OwlEyeState.OPEN,
                        talonMode = OwlTalonMode.PERCH,
                        wingMode = OwlWingMode.NONE
                    )
                    OwlDebugPose.BLINK -> OwlRigState(
                        animState = OwlAnimState.PERCHED,
                        facing = OwlFacing.FRONT,
                        eyeState = OwlEyeState.BLINK,
                        talonMode = OwlTalonMode.PERCH
                    )
                    OwlDebugPose.TAKEOFF -> OwlRigState(
                        animState = OwlAnimState.TAKING_OFF,
                        facing = OwlFacing.THREE_Q_R,
                        eyeState = OwlEyeState.OPEN,
                        talonMode = OwlTalonMode.PERCH,
                        wingMode = OwlWingMode.MID,
                        bodyScaleY = 0.90f,
                        wingDegOverride = -12f
                    )
                    OwlDebugPose.FLY -> OwlRigState(
                        animState = OwlAnimState.FLYING,
                        facing = OwlFacing.THREE_Q_R,
                        eyeState = OwlEyeState.OPEN,
                        talonMode = OwlTalonMode.TUCKED,
                        wingPhaseRad = wingPhaseRad,
                        torsoPitchDeg = -4f
                    )
                    OwlDebugPose.LAND -> OwlRigState(
                        animState = OwlAnimState.LANDING,
                        facing = OwlFacing.THREE_Q_R,
                        eyeState = OwlEyeState.OPEN,
                        talonMode = OwlTalonMode.GRAB,
                        wingMode = OwlWingMode.SPREAD,
                        wingDegOverride = -22f,
                        torsoPitchDeg = 8f
                    )
                    OwlDebugPose.FLIP -> OwlRigState(
                        animState = OwlAnimState.PERCHED,
                        facing = OwlFacing.THREE_Q_R,
                        eyeState = OwlEyeState.OPEN,
                        talonMode = OwlTalonMode.PERCH,
                        facingLeft = true
                    )
                    OwlDebugPose.CARRY -> OwlRigState(
                        animState = OwlAnimState.FLYING,
                        facing = OwlFacing.THREE_Q_R,
                        eyeState = OwlEyeState.OPEN,
                        talonMode = OwlTalonMode.GRAB,
                        wingPhaseRad = wingPhaseRad,
                        torsoPitchDeg = -4f,
                        carriedItem = carriedItem ?: owlRigAssets.headFrontOpen
                    )
                }
                drawOwlPuppet(
                    assets = owlRigAssets,
                    state = effectiveState,
                    perchPos = feetAnchor,
                    shadowCenter = shadowCenter,
                    heightRatio = heightRatio,
                    debugOverlay = debugOverlayEnabled
                )
            } else {
                // Fallback to procedural owl only if modular rig assets cannot be loaded
                val owlSize = 54f
                val owlCenter = Offset(owlWorldBasePos.x, owlWorldBasePos.y - owlNodeSize * 0.44f)
                val owlKey = when {
                    isOwlGliding -> Keys.OWL_GLIDE
                    owlEyeState != OwlEyeState.OPEN -> Keys.OWL_PERCH_BLINK
                    else -> Keys.OWL_PERCH_IDLE
                }
                val tiltDegrees = if (isOwlGliding) {
                    if (owlFacingLeft) -6f else 6f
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

private fun DrawScope.drawHomeLandmark(
    center: Offset,
    isHovered: Boolean
) {
    val radius = 52f
    if (isHovered) {
        drawCircle(
            color = CartographerColors.AccentSage.copy(alpha = 0.22f),
            radius = radius * 1.24f,
            center = center
        )
        drawCircle(
            color = CartographerColors.AccentSage,
            radius = radius * 1.15f,
            center = center,
            style = Stroke(width = 2.4f)
        )
    }

    // Soft parchment medallion base
    drawCircle(
        color = CartographerColors.DraftingSheet.copy(alpha = 0.94f),
        radius = radius,
        center = center
    )
    drawCircle(
        color = CartographerColors.InkSepia.copy(alpha = 0.72f),
        radius = radius,
        center = center,
        style = Stroke(width = 2.2f)
    )

    // Cottage walls
    val wallLeft = center.x - 22f
    val wallRight = center.x + 22f
    val wallTop = center.y - 4f
    val wallBottom = center.y + 24f
    drawRect(
        color = CartographerColors.ParchmentElevated,
        topLeft = Offset(wallLeft, wallTop),
        size = Size(wallRight - wallLeft, wallBottom - wallTop)
    )
    drawRect(
        color = CartographerColors.InkSepia,
        topLeft = Offset(wallLeft, wallTop),
        size = Size(wallRight - wallLeft, wallBottom - wallTop),
        style = Stroke(width = 2.2f)
    )

    // Chimney
    drawRect(
        color = CartographerColors.AccentSienna.copy(alpha = 0.55f),
        topLeft = Offset(center.x + 9f, center.y - 26f),
        size = Size(8f, 16f)
    )
    drawRect(
        color = CartographerColors.InkSepia,
        topLeft = Offset(center.x + 9f, center.y - 26f),
        size = Size(8f, 16f),
        style = Stroke(width = 1.8f)
    )

    // Pitched roof
    val roofPath = Path().apply {
        moveTo(center.x - 30f, wallTop + 2f)
        lineTo(center.x, center.y - 28f)
        lineTo(center.x + 30f, wallTop + 2f)
        close()
    }
    drawPath(
        path = roofPath,
        color = CartographerColors.AccentSage.copy(alpha = 0.45f)
    )
    drawPath(
        path = roofPath,
        color = CartographerColors.InkSepia,
        style = Stroke(width = 2.4f, cap = StrokeCap.Round)
    )

    // Door
    drawRect(
        color = CartographerColors.AccentSienna.copy(alpha = 0.65f),
        topLeft = Offset(center.x - 6f, center.y + 8f),
        size = Size(12f, 16f)
    )
    drawRect(
        color = CartographerColors.InkSepia,
        topLeft = Offset(center.x - 6f, center.y + 8f),
        size = Size(12f, 16f),
        style = Stroke(width = 1.8f)
    )
}
