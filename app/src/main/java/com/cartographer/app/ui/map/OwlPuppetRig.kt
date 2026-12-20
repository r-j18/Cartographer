package com.cartographer.app.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.ui.theme.CartographerColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class OwlAnimState {
    PERCHED,
    TAKING_OFF,
    FLYING,
    LANDING
}

enum class OwlFacing {
    FRONT,
    THREE_Q_R,
    THREE_Q_L
}

enum class OwlEyeState {
    OPEN,
    BLINK,
    SHUT
}

enum class OwlTalonMode {
    PERCH,
    TUCKED,
    GRAB
}

enum class OwlWingMode {
    NONE,
    FOLDED,
    MID,
    SPREAD
}

/** Debug-only pose override cycled by the TownMapScreen rig debug toggle. */
enum class OwlDebugPose(val label: String) {
    LIVE("LIVE"),
    PERCHED("PERCHED"),
    BLINK("BLINK"),
    TAKEOFF("TAKEOFF"),
    FLY("FLY"),
    LAND("LAND"),
    FLIP("FLIP"),
    CARRY("CARRY")
}

@Immutable
data class OwlPartPlacement(
    val bodyAnchor: Offset,
    val partPivot: Offset,
    val scale: Float,
    val zOrder: Int,
    val flipX: Boolean = false
)

@Immutable
data class OwlPoseAnchors(
    val footContactY: Float,
    val head: OwlPartPlacement,
    val talonsA: OwlPartPlacement,
    val talonsB: OwlPartPlacement,
    val shoulderL: Offset,
    val shoulderR: Offset
)

/**
 * Exact verified anchor coordinates calibrated via `tools/verify_owl_rig.py`
 * and visually inspected on `tools/owl_rig_verify.png` (3 iterations against `owl_ref_*`).
 *
 * All `bodyAnchor` values are normalized `(0f..1f)` inside the active torso bitmap.
 * All `partPivot` values are normalized `(0f..1f)` inside each part bitmap.
 * `scale` is multiplied by the base `rigScale` (torso = `1.0f`).
 */
object OwlRigAnchors {
    /** Base uniform rig scale for TownMapScreen (torso height ~474px * 0.24f ≈ 114px world). */
    const val DEFAULT_RIG_SCALE = 0.24f

    val FRONT = OwlPoseAnchors(
        footContactY = 1.072f,
        head = OwlPartPlacement(
            bodyAnchor = Offset(0.50f, 0.095f),
            partPivot = Offset(0.50f, 0.50f),
            scale = 1.92f,
            zOrder = 10
        ),
        talonsA = OwlPartPlacement(
            bodyAnchor = Offset(0.34f, 0.72f),
            partPivot = Offset(0.50f, 0.12f),
            scale = 0.45f,
            zOrder = 5
        ),
        talonsB = OwlPartPlacement(
            bodyAnchor = Offset(0.66f, 0.72f),
            partPivot = Offset(0.50f, 0.12f),
            scale = 0.45f,
            zOrder = 5
        ),
        shoulderL = Offset(0.17f, 0.24f),
        shoulderR = Offset(0.83f, 0.24f)
    )

    val THREE_Q_R = OwlPoseAnchors(
        footContactY = 1.064f,
        head = OwlPartPlacement(
            bodyAnchor = Offset(0.37f, 0.095f),
            partPivot = Offset(0.52f, 0.50f),
            scale = 1.90f,
            zOrder = 10
        ),
        talonsA = OwlPartPlacement(
            bodyAnchor = Offset(0.34f, 0.72f),
            partPivot = Offset(0.54f, 0.12f),
            scale = 0.44f,
            zOrder = -3 // far leg behind belly
        ),
        talonsB = OwlPartPlacement(
            bodyAnchor = Offset(0.58f, 0.72f),
            partPivot = Offset(0.50f, 0.12f),
            scale = 0.44f,
            zOrder = 5 // near leg in front of belly
        ),
        shoulderL = Offset(0.18f, 0.23f),
        shoulderR = Offset(0.62f, 0.25f)
    )

    val THREE_Q_L = OwlPoseAnchors(
        footContactY = 1.064f,
        head = OwlPartPlacement(
            bodyAnchor = Offset(0.63f, 0.095f),
            partPivot = Offset(0.48f, 0.50f),
            scale = 1.92f,
            zOrder = 10
        ),
        talonsA = OwlPartPlacement(
            bodyAnchor = Offset(0.42f, 0.72f),
            partPivot = Offset(0.50f, 0.12f),
            scale = 0.44f,
            zOrder = 5,
            flipX = true
        ),
        talonsB = OwlPartPlacement(
            bodyAnchor = Offset(0.66f, 0.72f),
            partPivot = Offset(0.54f, 0.12f),
            scale = 0.44f,
            zOrder = -3,
            flipX = true
        ),
        shoulderL = Offset(0.38f, 0.25f),
        shoulderR = Offset(0.82f, 0.23f)
    )

    // Wing pivots & scales (relative to torso unit scale)
    // r1 faces RIGHT (shoulder root on left); r2 ALREADY faces LEFT (shoulder root on right — do NOT mirror!)
    val WING_SPREAD_R1_PIVOT = Offset(0.12f, 0.38f)
    val WING_SPREAD_R2_PIVOT = Offset(0.88f, 0.38f)
    const val WING_SPREAD_SCALE = 0.88f

    val WING_MID_R1_PIVOT = Offset(0.16f, 0.16f)
    val WING_MID_R2_PIVOT = Offset(0.84f, 0.16f)
    const val WING_MID_SCALE = 0.86f

    val WING_FOLDED_L_PIVOT = Offset(0.68f, 0.12f)
    val WING_FOLDED_R_PIVOT = Offset(0.32f, 0.12f)
    const val WING_FOLDED_SCALE = 0.72f

    // Flight talons
    val TALONS_TUCKED_A = OwlPartPlacement(
        bodyAnchor = Offset(0.36f, 0.74f),
        partPivot = Offset(0.48f, 0.14f),
        scale = 0.35f,
        zOrder = -2
    )
    val TALONS_TUCKED_B = OwlPartPlacement(
        bodyAnchor = Offset(0.56f, 0.74f),
        partPivot = Offset(0.48f, 0.14f),
        scale = 0.35f,
        zOrder = 4
    )

    // Grab talons & carry slot (scroll draws at z=2 between back claw a=-2 and front claw b=6)
    val TALONS_GRAB_A = OwlPartPlacement(
        bodyAnchor = Offset(0.36f, 0.72f),
        partPivot = Offset(0.44f, 0.14f),
        scale = 0.38f,
        zOrder = -2
    )
    val TALONS_GRAB_B = OwlPartPlacement(
        bodyAnchor = Offset(0.56f, 0.72f),
        partPivot = Offset(0.44f, 0.14f),
        scale = 0.38f,
        zOrder = 6
    )
    val CARRY_ANCHOR = Offset(0.48f, 0.72f + 0.29f)

    fun poseAnchorsFor(facing: OwlFacing): OwlPoseAnchors = when (facing) {
        OwlFacing.FRONT -> FRONT
        OwlFacing.THREE_Q_R -> THREE_Q_R
        OwlFacing.THREE_Q_L -> THREE_Q_L
    }
}

@Immutable
data class OwlRigAssets(
    val torsoFront: ImageBitmap?,
    val torso3qR: ImageBitmap?,
    val torso3qL: ImageBitmap?,
    val headFrontOpen: ImageBitmap?,
    val headFrontBlink: ImageBitmap?,
    val headFrontShut: ImageBitmap?,
    val head3qROpen: ImageBitmap?,
    val head3qRBlink: ImageBitmap?,
    val head3qRShut: ImageBitmap?,
    val head3qLOpen: ImageBitmap?,
    val head3qLBlink: ImageBitmap?,
    val head3qLShut: ImageBitmap?,
    val talonsFrontA: ImageBitmap?,
    val talonsFrontB: ImageBitmap?,
    val talons3qRA: ImageBitmap?,
    val talons3qRB: ImageBitmap?,
    val talonsTuckedA: ImageBitmap?,
    val talonsTuckedB: ImageBitmap?,
    val talonsGrabA: ImageBitmap?,
    val talonsGrabB: ImageBitmap?,
    val wingFoldedL: ImageBitmap?,
    val wingFoldedR: ImageBitmap?,
    val wingSpreadR1: ImageBitmap?,
    val wingSpreadR2: ImageBitmap?,
    val wingMidR1: ImageBitmap?,
    val wingMidR2: ImageBitmap?
) {
    val isReady: Boolean
        get() = torsoFront != null &&
            torso3qR != null &&
            torso3qL != null &&
            headFrontOpen != null &&
            head3qROpen != null &&
            head3qLOpen != null &&
            talonsFrontA != null &&
            talonsFrontB != null &&
            wingSpreadR1 != null &&
            wingSpreadR2 != null

    fun torsoFor(facing: OwlFacing): ImageBitmap? = when (facing) {
        OwlFacing.FRONT -> torsoFront
        OwlFacing.THREE_Q_R -> torso3qR
        OwlFacing.THREE_Q_L -> torso3qL
    }

    fun headFor(facing: OwlFacing, eyeState: OwlEyeState): ImageBitmap? = when (facing) {
        OwlFacing.FRONT -> when (eyeState) {
            OwlEyeState.OPEN -> headFrontOpen
            OwlEyeState.BLINK -> headFrontBlink ?: headFrontOpen
            OwlEyeState.SHUT -> headFrontShut ?: headFrontBlink ?: headFrontOpen
        }
        OwlFacing.THREE_Q_R -> when (eyeState) {
            OwlEyeState.OPEN -> head3qROpen
            OwlEyeState.BLINK -> head3qRBlink ?: head3qROpen
            OwlEyeState.SHUT -> head3qRShut ?: head3qRBlink ?: head3qROpen
        }
        OwlFacing.THREE_Q_L -> when (eyeState) {
            OwlEyeState.OPEN -> head3qLOpen
            OwlEyeState.BLINK -> head3qLBlink ?: head3qLOpen
            OwlEyeState.SHUT -> head3qLShut ?: head3qLBlink ?: head3qLOpen
        }
    }
}

@Immutable
data class OwlRigState(
    val animState: OwlAnimState = OwlAnimState.PERCHED,
    val facing: OwlFacing = OwlFacing.FRONT,
    val eyeState: OwlEyeState = OwlEyeState.OPEN,
    val talonMode: OwlTalonMode = OwlTalonMode.PERCH,
    val wingMode: OwlWingMode = OwlWingMode.NONE,
    val facingLeft: Boolean = false,
    val bodyScaleY: Float = 1f,            // crouch/touchdown squash (~0.90f -> 1.0f) & subtle breathing
    val torsoPitchDeg: Float = 0f,
    val headTiltDegrees: Float = 0f,       // gentle ±6° curiosity / flight tilt around neck pivot
    val wingPhaseRad: Float = 0f,          // continuous ~1.85 Hz sine phase while flying
    val wingOpenProgress: Float = 0f,      // 0f = tucked in torso, 1f = fully unfurled (smooth takeoff/landing)
    val wingDegOverride: Float? = null,    // explicit takeoff / landing flare angles
    val carriedItem: ImageBitmap? = null
)

@Composable
fun rememberOwlRigAssets(resolver: AssetResolver): OwlRigAssets = remember(resolver) {
    OwlRigAssets(
        torsoFront = resolver.loadImageBitmap("owl_torso_front"),
        torso3qR = resolver.loadImageBitmap("owl_torso_3q_r"),
        torso3qL = resolver.loadImageBitmap("owl_torso_3q_l"),
        headFrontOpen = resolver.loadImageBitmap("owl_head_front_open"),
        headFrontBlink = resolver.loadImageBitmap("owl_head_front_blink"),
        headFrontShut = resolver.loadImageBitmap("owl_head_front_shut"),
        head3qROpen = resolver.loadImageBitmap("owl_head_3q_r_open"),
        head3qRBlink = resolver.loadImageBitmap("owl_head_3q_r_blink"),
        head3qRShut = resolver.loadImageBitmap("owl_head_3q_r_shut"),
        head3qLOpen = resolver.loadImageBitmap("owl_head_3q_l_open"),
        head3qLBlink = resolver.loadImageBitmap("owl_head_3q_l_blink"),
        head3qLShut = resolver.loadImageBitmap("owl_head_3q_l_shut"),
        talonsFrontA = resolver.loadImageBitmap("owl_talons_front_a"),
        talonsFrontB = resolver.loadImageBitmap("owl_talons_front_b"),
        talons3qRA = resolver.loadImageBitmap("owl_talons_3q_r_a"),
        talons3qRB = resolver.loadImageBitmap("owl_talons_3q_r_b"),
        talonsTuckedA = resolver.loadImageBitmap("owl_talons_tucked_a"),
        talonsTuckedB = resolver.loadImageBitmap("owl_talons_tucked_b"),
        talonsGrabA = resolver.loadImageBitmap("owl_talons_grab_a"),
        talonsGrabB = resolver.loadImageBitmap("owl_talons_grab_b"),
        wingFoldedL = resolver.loadImageBitmap("owl_wing_folded_l"),
        wingFoldedR = resolver.loadImageBitmap("owl_wing_folded_r"),
        wingSpreadR1 = resolver.loadImageBitmap("owl_wing_spread_r1"),
        wingSpreadR2 = resolver.loadImageBitmap("owl_wing_spread_r2"),
        wingMidR1 = resolver.loadImageBitmap("owl_wing_mid_r1"),
        wingMidR2 = resolver.loadImageBitmap("owl_wing_mid_r2")
    )
}

private data class RigDrawCmd(
    val zOrder: Int,
    val image: ImageBitmap,
    val worldPivot: Offset,
    val partPivot: Offset,
    val scaleX: Float,
    val scaleY: Float,
    val rotationDeg: Float,
    val alpha: Float = 1f
)

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Draws the calibrated modular snowy owl rig using exact pivot transforms:
 *   translate(worldJointAnchor) -> rotate(degrees, Zero) -> scale(sx, sy, Zero) -> drawImage(-partPivot * size)
 *
 * Horizontal mirroring pivots strictly around `perchPos.x` so left/right flips never teleport.
 */
fun DrawScope.drawOwlPuppet(
    assets: OwlRigAssets,
    state: OwlRigState,
    perchPos: Offset,
    shadowCenter: Offset,
    heightRatio: Float,
    rigScale: Float = OwlRigAnchors.DEFAULT_RIG_SCALE,
    debugOverlay: Boolean = false
) {
    val torsoBmp = assets.torsoFor(state.facing) ?: return
    val anchors = OwlRigAnchors.poseAnchorsFor(state.facing)

    val isFlying = state.animState == OwlAnimState.FLYING
    val flap = sin(state.wingPhaseRad)
    val flapCos = cos(state.wingPhaseRad)

    // Smooth unfurl/fold factor: 0f (hidden in torso) -> 1f (fully spread)
    val open = when {
        state.wingMode == OwlWingMode.SPREAD || state.wingMode == OwlWingMode.MID -> 1f
        isFlying -> state.wingOpenProgress.coerceIn(0f, 1f).let { if (it <= 0f) 1f else it }
        else -> state.wingOpenProgress.coerceIn(0f, 1f)
    }
    val foldSweepDeg = (1f - open) * 38f
    val wingDeg = state.wingDegOverride ?: if (isFlying) {
        flap * 26f
    } else {
        foldSweepDeg
    }

    // Use a single clean wing silhouette during takeoff, flight, and landing
    // (zero swap-pop, zero crossfade ghosting) with smooth shoulder unfurl & skeletal foreshortening.
    val showMidOnly = state.wingMode == OwlWingMode.MID && !isFlying
    val showSpread = !showMidOnly && state.wingMode != OwlWingMode.FOLDED && open > 0.01f
    val wingAlpha = smoothstep(0f, 0.35f, open)
    val unfurlX = 0.22f + 0.78f * open
    val unfurlY = 0.72f + 0.28f * open
    val wingForeshortenY = unfurlY * (if (isFlying) 0.90f + 0.10f * flapCos else 1f)
    val wingForeshortenX = unfurlX * (if (isFlying) 0.96f + 0.04f * flapCos else 1f)

    // Gentle counter-phase vertical bob and pitch while flying
    val bobY = if (isFlying) flapCos * 2.0f * density else 0f
    val pitchDeg = state.torsoPitchDeg + if (isFlying) flap * 2.0f else 0f

    // 1. Soft sepia elliptical ground shadow (shrinks/fades with arc altitude)
    val alt = heightRatio.coerceIn(0f, 1f)
    val shadowScale = 1f - alt * 0.42f
    val shadowAlpha = 0.24f * (1f - alt * 0.65f)
    val shadowRadius = 50f * shadowScale
    withTransform({
        scale(scaleX = 1f, scaleY = 0.34f, pivot = shadowCenter)
    }) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    CartographerColors.InkSepia.copy(alpha = shadowAlpha),
                    CartographerColors.InkSepia.copy(alpha = shadowAlpha * 0.42f),
                    Color.Transparent
                ),
                center = shadowCenter,
                radius = shadowRadius
            ),
            radius = shadowRadius,
            center = shadowCenter
        )
    }

    val tw = torsoBmp.width * rigScale
    val th = torsoBmp.height * rigScale * state.bodyScaleY
    val torsoLeftX = perchPos.x - tw * 0.5f
    val torsoTopY = perchPos.y - th * anchors.footContactY + bobY

    fun worldPt(anchor: Offset): Offset = Offset(
        x = torsoLeftX + tw * anchor.x,
        y = torsoTopY + th * anchor.y
    )

    val commands = ArrayList<RigDrawCmd>(8)
    val debugPivots = if (debugOverlay) ArrayList<Pair<Offset, Color>>(6) else null
    val torsoCenterWorld = worldPt(Offset(0.5f, 0.5f))

    // Torso (z=0) — pitchDeg is applied to the ENTIRE rig transform below so head,
    // wings, and talons stay locked to their sockets during takeoff, flight, and landing.
    commands += RigDrawCmd(
        zOrder = 0,
        image = torsoBmp,
        worldPivot = torsoCenterWorld,
        partPivot = Offset(0.5f, 0.5f),
        scaleX = rigScale,
        scaleY = rigScale * state.bodyScaleY,
        rotationDeg = 0f
    )

    // Head
    val headBmp = assets.headFor(state.facing, state.eyeState)
    if (headBmp != null) {
        val neckWorld = worldPt(anchors.head.bodyAnchor)
        commands += RigDrawCmd(
            zOrder = anchors.head.zOrder,
            image = headBmp,
            worldPivot = neckWorld,
            partPivot = anchors.head.partPivot,
            scaleX = rigScale * anchors.head.scale,
            scaleY = rigScale * anchors.head.scale,
            rotationDeg = state.headTiltDegrees
        )
        debugPivots?.add(neckWorld to Color(0xFFFF3CB4))
    }

    // Talons
    when (state.talonMode) {
        OwlTalonMode.PERCH -> {
            val (bmpA, bmpB) = when (state.facing) {
                OwlFacing.FRONT -> assets.talonsFrontA to assets.talonsFrontB
                OwlFacing.THREE_Q_R -> assets.talons3qRA to assets.talons3qRB
                OwlFacing.THREE_Q_L -> assets.talons3qRB to assets.talons3qRA
            }
            if (bmpA != null) {
                val wp = worldPt(anchors.talonsA.bodyAnchor)
                val sx = (if (anchors.talonsA.flipX) -1f else 1f) * rigScale * anchors.talonsA.scale
                commands += RigDrawCmd(
                    zOrder = anchors.talonsA.zOrder,
                    image = bmpA,
                    worldPivot = wp,
                    partPivot = anchors.talonsA.partPivot,
                    scaleX = sx,
                    scaleY = rigScale * anchors.talonsA.scale,
                    rotationDeg = 0f
                )
                debugPivots?.add(wp to Color(0xFF28A0FF))
            }
            if (bmpB != null) {
                val wp = worldPt(anchors.talonsB.bodyAnchor)
                val sx = (if (anchors.talonsB.flipX) -1f else 1f) * rigScale * anchors.talonsB.scale
                commands += RigDrawCmd(
                    zOrder = anchors.talonsB.zOrder,
                    image = bmpB,
                    worldPivot = wp,
                    partPivot = anchors.talonsB.partPivot,
                    scaleX = sx,
                    scaleY = rigScale * anchors.talonsB.scale,
                    rotationDeg = 0f
                )
                debugPivots?.add(wp to Color(0xFF28A0FF))
            }
        }
        OwlTalonMode.TUCKED -> {
            assets.talonsTuckedA?.let { bmp ->
                val p = OwlRigAnchors.TALONS_TUCKED_A
                val wp = worldPt(p.bodyAnchor)
                commands += RigDrawCmd(p.zOrder, bmp, wp, p.partPivot, rigScale * p.scale, rigScale * p.scale, 0f)
                debugPivots?.add(wp to Color(0xFF28A0FF))
            }
            assets.talonsTuckedB?.let { bmp ->
                val p = OwlRigAnchors.TALONS_TUCKED_B
                val wp = worldPt(p.bodyAnchor)
                commands += RigDrawCmd(p.zOrder, bmp, wp, p.partPivot, rigScale * p.scale, rigScale * p.scale, 0f)
                debugPivots?.add(wp to Color(0xFF28A0FF))
            }
        }
        OwlTalonMode.GRAB -> {
            assets.talonsGrabA?.let { bmp ->
                val p = OwlRigAnchors.TALONS_GRAB_A
                val wp = worldPt(p.bodyAnchor)
                commands += RigDrawCmd(p.zOrder, bmp, wp, p.partPivot, rigScale * p.scale, rigScale * p.scale, 0f)
                debugPivots?.add(wp to Color(0xFF28A0FF))
            }
            state.carriedItem?.let { item ->
                val carryWp = worldPt(OwlRigAnchors.CARRY_ANCHOR)
                val swayDeg = if (isFlying) sin(state.wingPhaseRad * 0.5f) * 8f else 4f
                commands += RigDrawCmd(
                    zOrder = 2,
                    image = item,
                    worldPivot = carryWp,
                    partPivot = Offset(0.5f, 0.5f),
                    scaleX = rigScale * 1.1f,
                    scaleY = rigScale * 1.1f,
                    rotationDeg = swayDeg
                )
                debugPivots?.add(carryWp to Color(0xFFFFA500))
            }
            assets.talonsGrabB?.let { bmp ->
                val p = OwlRigAnchors.TALONS_GRAB_B
                val wp = worldPt(p.bodyAnchor)
                commands += RigDrawCmd(p.zOrder, bmp, wp, p.partPivot, rigScale * p.scale, rigScale * p.scale, 0f)
                debugPivots?.add(wp to Color(0xFF28A0FF))
            }
        }
    }

    // Wings: single clean silhouette during FLYING with continuous skeletal rotation & subtle foreshortening
    if (state.wingMode == OwlWingMode.FOLDED) {
        val shL = worldPt(anchors.shoulderL)
        val shR = worldPt(anchors.shoulderR)
        assets.wingFoldedL?.let { bmp ->
            commands += RigDrawCmd(
                zOrder = 3,
                image = bmp,
                worldPivot = shL,
                partPivot = OwlRigAnchors.WING_FOLDED_L_PIVOT,
                scaleX = rigScale * OwlRigAnchors.WING_FOLDED_SCALE,
                scaleY = rigScale * OwlRigAnchors.WING_FOLDED_SCALE,
                rotationDeg = 0f
            )
        }
        assets.wingFoldedR?.let { bmp ->
            commands += RigDrawCmd(
                zOrder = 3,
                image = bmp,
                worldPivot = shR,
                partPivot = OwlRigAnchors.WING_FOLDED_R_PIVOT,
                scaleX = rigScale * OwlRigAnchors.WING_FOLDED_SCALE,
                scaleY = rigScale * OwlRigAnchors.WING_FOLDED_SCALE,
                rotationDeg = 0f
            )
        }
    } else if (showSpread) {
        val shNear = worldPt(anchors.shoulderR)
        val shFar = worldPt(anchors.shoulderL)
        assets.wingSpreadR2?.let { bmp ->
            commands += RigDrawCmd(
                zOrder = -10,
                image = bmp,
                worldPivot = shFar,
                partPivot = OwlRigAnchors.WING_SPREAD_R2_PIVOT,
                scaleX = rigScale * OwlRigAnchors.WING_SPREAD_SCALE * wingForeshortenX,
                scaleY = rigScale * OwlRigAnchors.WING_SPREAD_SCALE * wingForeshortenY,
                rotationDeg = -wingDeg,
                alpha = wingAlpha
            )
        }
        assets.wingSpreadR1?.let { bmp ->
            commands += RigDrawCmd(
                zOrder = 8,
                image = bmp,
                worldPivot = shNear,
                partPivot = OwlRigAnchors.WING_SPREAD_R1_PIVOT,
                scaleX = rigScale * OwlRigAnchors.WING_SPREAD_SCALE * wingForeshortenX,
                scaleY = rigScale * OwlRigAnchors.WING_SPREAD_SCALE * wingForeshortenY,
                rotationDeg = wingDeg,
                alpha = wingAlpha
            )
        }
        debugPivots?.add(shFar to Color(0xFF28C85A))
        debugPivots?.add(shNear to Color(0xFF28C85A))
    } else if (showMidOnly) {
        val shNear = worldPt(anchors.shoulderR)
        val shFar = worldPt(anchors.shoulderL)
        assets.wingMidR2?.let { bmp ->
            commands += RigDrawCmd(
                zOrder = -10,
                image = bmp,
                worldPivot = shFar,
                partPivot = OwlRigAnchors.WING_MID_R2_PIVOT,
                scaleX = rigScale * OwlRigAnchors.WING_MID_SCALE,
                scaleY = rigScale * OwlRigAnchors.WING_MID_SCALE,
                rotationDeg = -wingDeg
            )
        }
        assets.wingMidR1?.let { bmp ->
            commands += RigDrawCmd(
                zOrder = 8,
                image = bmp,
                worldPivot = shNear,
                partPivot = OwlRigAnchors.WING_MID_R1_PIVOT,
                scaleX = rigScale * OwlRigAnchors.WING_MID_SCALE,
                scaleY = rigScale * OwlRigAnchors.WING_MID_SCALE,
                rotationDeg = wingDeg
            )
        }
        debugPivots?.add(shFar to Color(0xFF28C85A))
        debugPivots?.add(shNear to Color(0xFF28C85A))
    }

    commands.sortBy { it.zOrder }

    // Whole-rig horizontal flip strictly around perchPos.x, followed by unified torso pitch
    // around torsoCenterWorld so head, wings, and talons never detach during pitch changes.
    withTransform({
        if (state.facingLeft) {
            scale(scaleX = -1f, scaleY = 1f, pivot = perchPos)
        }
        if (pitchDeg != 0f) {
            rotate(degrees = pitchDeg, pivot = torsoCenterWorld)
        }
    }) {
        for (cmd in commands) {
            val absW = (cmd.image.width * kotlin.math.abs(cmd.scaleX)).roundToInt().coerceAtLeast(1)
            val absH = (cmd.image.height * kotlin.math.abs(cmd.scaleY)).roundToInt().coerceAtLeast(1)
            val flipX = if (cmd.scaleX < 0f) -1f else 1f
            val flipY = if (cmd.scaleY < 0f) -1f else 1f
            withTransform({
                translate(left = cmd.worldPivot.x, top = cmd.worldPivot.y)
                if (cmd.rotationDeg != 0f) {
                    rotate(degrees = cmd.rotationDeg, pivot = Offset.Zero)
                }
                if (flipX < 0f || flipY < 0f) {
                    scale(scaleX = flipX, scaleY = flipY, pivot = Offset.Zero)
                }
            }) {
                drawImage(
                    image = cmd.image,
                    dstOffset = IntOffset(
                        x = (-cmd.partPivot.x * absW).roundToInt(),
                        y = (-cmd.partPivot.y * absH).roundToInt()
                    ),
                    dstSize = IntSize(absW, absH),
                    alpha = cmd.alpha,
                    filterQuality = FilterQuality.Medium
                )
            }
        }

        if (debugOverlay && debugPivots != null) {
            for ((pt, color) in debugPivots) {
                drawCircle(color = color, radius = 4f, center = pt)
                drawLine(color, Offset(pt.x - 7f, pt.y), Offset(pt.x + 7f, pt.y), strokeWidth = 1.5f)
                drawLine(color, Offset(pt.x, pt.y - 7f), Offset(pt.x, pt.y + 7f), strokeWidth = 1.5f)
            }
        }
    }

    if (debugOverlay) {
        val perchColor = Color(0xFFD23232)
        drawLine(
            color = perchColor,
            start = Offset(perchPos.x - 80f, perchPos.y),
            end = Offset(perchPos.x + 80f, perchPos.y),
            strokeWidth = 2f
        )
        drawLine(
            color = perchColor.copy(alpha = 0.65f),
            start = Offset(perchPos.x, perchPos.y - 160f),
            end = Offset(perchPos.x, perchPos.y + 20f),
            strokeWidth = 1.5f
        )
        drawCircle(color = perchColor, radius = 5f, center = perchPos)
    }
}

/** Graceful ~1.85 Hz radian angular velocity for fluid snowy owl wing flapping. */
const val OWL_FLAP_OMEGA_RAD_PER_SEC = (2.0 * PI * 1.85).toFloat()
