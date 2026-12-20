package com.cartographer.app.assets

import android.graphics.RuntimeShader
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.cartographer.app.assets.AssetResolver.Keys
import com.cartographer.app.domain.NodeState
import com.cartographer.app.ui.theme.CartographerColors
import com.cartographer.app.ui.theme.ParchmentShaders
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Central swappable asset registry mapping every exact `lowercase_snake_case` key in `Assets.md`
 * to runtime `res/` resources when present, or crisp procedural Compose `Path` / icon fallbacks.
 */
object LandmarkAssetRegistry {

    /**
     * Draws a 2-layer map landmark (optional bottom-to-top watercolor wash + ink line art)
     * inside [bounds]. Automatically uses `<assetKey>_line` and `<assetKey>_wash` PNGs from
     * `res/drawable-nodpi/` if present, otherwise renders a bespoke 3/4 oblique procedural Path.
     */
    fun drawLandmark(
        drawScope: DrawScope,
        resolver: AssetResolver?,
        assetKey: String,
        fillFraction: Float,
        state: NodeState,
        bounds: Rect,
        isBoss: Boolean = false,
        isHovered: Boolean = false,
        washShader: RuntimeShader? = null
    ) {
        val clampedFill = fillFraction.coerceIn(0f, 1f)
        val washBitmap = resolver?.loadImageBitmap("${assetKey}_wash")
        val lineBitmap = resolver?.loadImageBitmap("${assetKey}_line")

        val dstOffset = IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt())
        val dstSize = IntSize(bounds.width.roundToInt().coerceAtLeast(1), bounds.height.roundToInt().coerceAtLeast(1))
        val proceduralPath = if (washBitmap == null || lineBitmap == null) {
            buildLandmarkProceduralPath(assetKey, bounds)
        } else {
            null
        }
        val strokeWidth = (bounds.minDimension * 0.032f).coerceIn(1.5f, 4.5f)
        val seed = (abs(assetKey.hashCode()) % 97).toFloat()

        with(drawScope) {
            // 0. Soft ground shadow (3/4 oblique feel) + muted sage S Pen hover glow (zero text)
            if (isHovered) {
                drawCircle(
                    color = CartographerColors.AccentSage.copy(alpha = 0.16f),
                    radius = bounds.maxDimension * 0.56f,
                    center = bounds.center
                )
                drawCircle(
                    color = CartographerColors.AccentSage.copy(alpha = 0.42f),
                    radius = bounds.maxDimension * 0.52f,
                    center = bounds.center,
                    style = Stroke(width = (strokeWidth * 0.9f).coerceAtLeast(1.5f))
                )
            }

            if (state != NodeState.UNEXPLORED) {
                drawOval(
                    color = CartographerColors.ParchmentCrease.copy(alpha = 0.55f),
                    topLeft = Offset(bounds.left + bounds.width * 0.14f, bounds.bottom - bounds.height * 0.22f),
                    size = Size(bounds.width * 0.72f, bounds.height * 0.16f)
                )
            }

            // 1. Wash layer (bottom-to-top ragged watercolor fill based on fillFraction)
            val effectiveFill = when (state) {
                NodeState.UNEXPLORED -> 0f
                NodeState.IN_PROGRESS -> clampedFill
                NodeState.COMPLETED -> 1f
            }

            if (effectiveFill > 0f) {
                if (washBitmap != null) {
                    val clipTop = bounds.bottom - (bounds.height * effectiveFill)
                    clipRect(
                        left = bounds.left,
                        top = clipTop,
                        right = bounds.right,
                        bottom = bounds.bottom
                    ) {
                        drawImage(
                            image = washBitmap,
                            dstOffset = dstOffset,
                            dstSize = dstSize,
                            alpha = 0.85f
                        )
                    }
                } else if (proceduralPath != null) {
                    // Subtle parchment body backing so roads don't bleed visually through active buildings
                    drawPath(
                        path = proceduralPath,
                        color = CartographerColors.ParchmentElevated.copy(alpha = 0.65f)
                    )
                    if (washShader != null) {
                        ParchmentShaders.configureWatercolorWashShader(
                            shader = washShader,
                            bounds = bounds,
                            fillFraction = effectiveFill,
                            seed = seed,
                            washColor = CartographerColors.AccentSage.copy(alpha = 0.42f)
                        )
                        drawPath(
                            path = proceduralPath,
                            brush = ShaderBrush(washShader)
                        )
                    } else {
                        val clipTop = bounds.bottom - (bounds.height * effectiveFill)
                        clipRect(
                            left = bounds.left,
                            top = clipTop,
                            right = bounds.right,
                            bottom = bounds.bottom
                        ) {
                            drawPath(
                                path = proceduralPath,
                                color = CartographerColors.AccentSage.copy(alpha = 0.34f)
                            )
                        }
                    }
                }
            }

            // 1b. Subtle diagonal ink cross-hatching on COMPLETED procedural landmarks
            if (state == NodeState.COMPLETED && lineBitmap == null && proceduralPath != null) {
                clipPath(proceduralPath) {
                    val step = (bounds.minDimension * 0.11f).coerceAtLeast(6f)
                    val hatchColor = CartographerColors.InkSepia.copy(alpha = 0.18f)
                    var start = bounds.left - bounds.height
                    while (start < bounds.right + bounds.height) {
                        drawLine(
                            color = hatchColor,
                            start = Offset(start, bounds.bottom),
                            end = Offset(start + bounds.height * 0.65f, bounds.top),
                            strokeWidth = (strokeWidth * 0.45f).coerceAtLeast(1f)
                        )
                        start += step
                    }
                }
            }

            // 2. Line layer (22% PencilFaint for UNEXPLORED; 100% InkSepia for IN_PROGRESS/COMPLETED)
            val lineTint = when {
                isHovered && state == NodeState.UNEXPLORED -> CartographerColors.AccentSage
                isHovered -> CartographerColors.AccentSage
                state == NodeState.UNEXPLORED -> CartographerColors.PencilFaint
                else -> CartographerColors.InkSepia
            }
            val lineAlpha = when {
                isHovered && state == NodeState.UNEXPLORED -> 0.72f
                state == NodeState.UNEXPLORED -> 0.22f
                else -> 1f
            }

            if (lineBitmap != null) {
                drawImage(
                    image = lineBitmap,
                    dstOffset = dstOffset,
                    dstSize = dstSize,
                    alpha = lineAlpha,
                    colorFilter = ColorFilter.tint(lineTint)
                )
            } else if (proceduralPath != null) {
                drawPath(
                    path = proceduralPath,
                    color = lineTint.copy(alpha = lineAlpha),
                    style = Stroke(
                        width = if (isHovered) strokeWidth * 1.2f else strokeWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // 3. Boss Wax Seal on COMPLETED Boss landmarks
            if (isBoss && state == NodeState.COMPLETED) {
                val sealRadius = bounds.minDimension * 0.16f
                val sealCenter = Offset(bounds.right - sealRadius * 1.0f, bounds.bottom - sealRadius * 1.0f)
                drawWaxSeal(this, resolver, sealCenter, sealRadius)
            }
        }
    }

    fun drawOwl(
        drawScope: DrawScope,
        resolver: AssetResolver?,
        owlKey: String,
        center: Offset,
        sizePx: Float
    ) {
        val bitmap = resolver?.loadImageBitmap(owlKey)
        val half = sizePx / 2f
        val bounds = Rect(center.x - half, center.y - half, center.x + half, center.y + half)

        with(drawScope) {
            if (bitmap != null) {
                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()),
                    dstSize = IntSize(sizePx.roundToInt().coerceAtLeast(1), sizePx.roundToInt().coerceAtLeast(1))
                )
                return
            }

            val strokeWidth = (sizePx * 0.055f).coerceAtLeast(1.8f)
            val body = Path().apply {
                if (owlKey == Keys.OWL_GLIDE) {
                    // Spread wings silhouette
                    moveTo(center.x - half * 0.9f, center.y - half * 0.15f)
                    quadraticTo(center.x - half * 0.4f, center.y - half * 0.55f, center.x, center.y - half * 0.35f)
                    quadraticTo(center.x + half * 0.4f, center.y - half * 0.55f, center.x + half * 0.9f, center.y - half * 0.15f)
                    quadraticTo(center.x + half * 0.45f, center.y + half * 0.25f, center.x, center.y + half * 0.55f)
                    quadraticTo(center.x - half * 0.45f, center.y + half * 0.25f, center.x - half * 0.9f, center.y - half * 0.15f)
                    close()
                } else {
                    // Perched owl silhouette with ear tufts
                    moveTo(center.x - half * 0.42f, center.y - half * 0.65f)
                    lineTo(center.x - half * 0.22f, center.y - half * 0.45f)
                    lineTo(center.x + half * 0.22f, center.y - half * 0.45f)
                    lineTo(center.x + half * 0.42f, center.y - half * 0.65f)
                    quadraticTo(center.x + half * 0.55f, center.y + half * 0.15f, center.x, center.y + half * 0.65f)
                    quadraticTo(center.x - half * 0.55f, center.y + half * 0.15f, center.x - half * 0.42f, center.y - half * 0.65f)
                    close()
                }
            }
            drawPath(body, color = CartographerColors.ParchmentElevated)
            drawPath(
                body,
                color = CartographerColors.InkSepia,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Eyes (open vs blink)
            val eyeY = center.y - half * 0.18f
            val eyeDx = half * 0.18f
            if (owlKey == Keys.OWL_PERCH_BLINK) {
                drawLine(
                    color = CartographerColors.InkSepia,
                    start = Offset(center.x - eyeDx - half * 0.09f, eyeY),
                    end = Offset(center.x - eyeDx + half * 0.09f, eyeY),
                    strokeWidth = strokeWidth
                )
                drawLine(
                    color = CartographerColors.InkSepia,
                    start = Offset(center.x + eyeDx - half * 0.09f, eyeY),
                    end = Offset(center.x + eyeDx + half * 0.09f, eyeY),
                    strokeWidth = strokeWidth
                )
            } else {
                drawCircle(CartographerColors.InkSepia, radius = half * 0.07f, center = Offset(center.x - eyeDx, eyeY))
                drawCircle(CartographerColors.InkSepia, radius = half * 0.07f, center = Offset(center.x + eyeDx, eyeY))
            }
            // Beak
            drawLine(
                color = CartographerColors.AccentSienna,
                start = Offset(center.x, eyeY + half * 0.06f),
                end = Offset(center.x, eyeY + half * 0.22f),
                strokeWidth = strokeWidth
            )
        }
    }

    fun drawWaxSeal(
        drawScope: DrawScope,
        resolver: AssetResolver?,
        center: Offset,
        radius: Float
    ) {
        val bitmap = resolver?.loadImageBitmap(Keys.STAMP_WAX_SEAL)
        with(drawScope) {
            if (bitmap != null) {
                val size = (radius * 2f).roundToInt().coerceAtLeast(1)
                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset((center.x - radius).roundToInt(), (center.y - radius).roundToInt()),
                    dstSize = IntSize(size, size)
                )
                return
            }
            // Scalloped burnt-sienna wax seal fallback
            val path = Path()
            val lobes = 10
            for (i in 0 until lobes * 2) {
                val angle = (i * PI / lobes).toFloat()
                val r = if (i % 2 == 0) radius else radius * 0.86f
                val px = center.x + cos(angle) * r
                val py = center.y + sin(angle) * r
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, color = CartographerColors.AccentSienna)
            drawCircle(
                color = CartographerColors.DraftingSheet.copy(alpha = 0.7f),
                radius = radius * 0.56f,
                center = center,
                style = Stroke(width = (radius * 0.12f).coerceAtLeast(1f))
            )
        }
    }

    fun drawCompassRose(
        drawScope: DrawScope,
        resolver: AssetResolver?,
        center: Offset,
        radius: Float,
        tint: Color = CartographerColors.PencilFaint.copy(alpha = 0.45f)
    ) {
        val bitmap = resolver?.loadImageBitmap(Keys.MAP_COMPASS_ROSE)
        with(drawScope) {
            if (bitmap != null) {
                val size = (radius * 2f).roundToInt().coerceAtLeast(1)
                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset((center.x - radius).roundToInt(), (center.y - radius).roundToInt()),
                    dstSize = IntSize(size, size),
                    alpha = 0.55f
                )
                return
            }
            val stroke = (radius * 0.03f).coerceAtLeast(1.5f)
            drawCircle(color = tint, radius = radius * 0.78f, center = center, style = Stroke(stroke))
            drawCircle(color = tint, radius = radius * 0.68f, center = center, style = Stroke(stroke * 0.7f))
            val star = Path().apply {
                for (i in 0 until 8) {
                    val angle = (i * PI / 4.0 - PI / 2.0).toFloat()
                    val r = if (i % 2 == 0) radius else radius * 0.25f
                    val px = center.x + cos(angle) * r
                    val py = center.y + sin(angle) * r
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(star, color = tint, style = Stroke(stroke))
        }
    }

    fun drawAmbientProp(
        drawScope: DrawScope,
        resolver: AssetResolver?,
        propKey: String,
        center: Offset,
        sizePx: Float,
        alpha: Float = 0.5f
    ) {
        val bitmap = resolver?.loadImageBitmap(propKey)
        val half = sizePx / 2f
        with(drawScope) {
            if (bitmap != null) {
                val size = sizePx.roundToInt().coerceAtLeast(1)
                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset((center.x - half).roundToInt(), (center.y - half).roundToInt()),
                    dstSize = IntSize(size, size),
                    alpha = alpha
                )
                return
            }
            val color = CartographerColors.InkSepia.copy(alpha = alpha)
            val stroke = (sizePx * 0.05f).coerceAtLeast(1.2f)
            when (propKey) {
                Keys.PROP_TREE_01 -> {
                    val p = Path().apply {
                        moveTo(center.x, center.y - half * 0.8f)
                        lineTo(center.x + half * 0.45f, center.y + half * 0.35f)
                        lineTo(center.x - half * 0.45f, center.y + half * 0.35f)
                        close()
                    }
                    drawPath(p, color = color, style = Stroke(stroke, join = StrokeJoin.Round))
                    drawLine(color, Offset(center.x, center.y + half * 0.35f), Offset(center.x, center.y + half * 0.75f), stroke)
                }
                Keys.PROP_TREE_02 -> {
                    drawCircle(color, radius = half * 0.45f, center = Offset(center.x, center.y - half * 0.15f), style = Stroke(stroke))
                    drawLine(color, Offset(center.x, center.y + half * 0.3f), Offset(center.x, center.y + half * 0.75f), stroke)
                }
                Keys.PROP_HEDGE_01 -> {
                    drawArc(
                        color = color,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(center.x - half * 0.7f, center.y - half * 0.25f),
                        size = Size(sizePx * 0.7f, sizePx * 0.5f),
                        style = Stroke(stroke)
                    )
                }
                Keys.PROP_LAMPPOST -> {
                    drawLine(color, Offset(center.x, center.y + half * 0.75f), Offset(center.x, center.y - half * 0.45f), stroke)
                    drawCircle(color, radius = half * 0.18f, center = Offset(center.x, center.y - half * 0.6f), style = Stroke(stroke))
                }
                else -> {
                    // PROP_HILLS_FAINT
                    val hills = Path().apply {
                        moveTo(center.x - half, center.y + half * 0.3f)
                        quadraticTo(center.x - half * 0.4f, center.y - half * 0.5f, center.x, center.y + half * 0.15f)
                        quadraticTo(center.x + half * 0.45f, center.y - half * 0.4f, center.x + half, center.y + half * 0.3f)
                    }
                    drawPath(hills, color = CartographerColors.PencilFaint.copy(alpha = alpha), style = Stroke(stroke))
                }
            }
        }
    }

    /**
     * Resolves an `ic_*` VectorDrawable from `res/drawable/` when present,
     * or falls back to a crisp Material icon painter.
     */
    @Composable
    fun iconPainter(resolver: AssetResolver?, iconKey: String): Painter {
        val resId = resolver?.resolveDrawableId(iconKey) ?: 0
        if (resId != 0) {
            return painterResource(id = resId)
        }
        return rememberVectorPainter(image = fallbackVectorForIcon(iconKey))
    }

    private fun fallbackVectorForIcon(iconKey: String): ImageVector = when (iconKey) {
        Keys.IC_LEDGER_BOOK -> Icons.Outlined.AutoStories
        Keys.IC_PENCIL_PEEK -> Icons.Outlined.Create
        Keys.IC_COMPASS_RECENTER -> Icons.Outlined.Explore
        Keys.IC_SETTINGS_GEAR -> Icons.Outlined.Settings
        Keys.IC_STAGE_PIP_EMPTY -> Icons.Outlined.RadioButtonUnchecked
        Keys.IC_STAGE_PIP_FILLED -> Icons.Outlined.FiberManualRecord
        Keys.IC_BRUSH_GRAPHITE -> Icons.Outlined.Edit
        Keys.IC_BRUSH_INK -> Icons.Outlined.Create
        Keys.IC_BRUSH_MONOLINE -> Icons.Outlined.Create
        Keys.IC_BRUSH_WASH -> Icons.Outlined.Brush
        Keys.IC_ERASER_AREA -> Icons.Outlined.AutoStories
        Keys.IC_ERASER_STROKE -> Icons.Outlined.AutoStories
        Keys.IC_UNDO -> Icons.Outlined.Undo
        Keys.IC_REDO -> Icons.Outlined.Redo
        Keys.IC_CANVAS_LOCK -> Icons.Outlined.Lock
        Keys.IC_GRAYSCALE_CHECK -> Icons.Outlined.Contrast
        Keys.IC_FLIP_HORIZONTAL -> Icons.Outlined.Flip
        Keys.IC_GUIDE_OPACITY -> Icons.Outlined.Opacity
        Keys.IC_LAYERS -> Icons.Outlined.Layers
        Keys.IC_TOOLBAR_GRIP -> Icons.Outlined.DragIndicator
        Keys.IC_NIB_COLLAPSE -> Icons.Outlined.FiberManualRecord
        Keys.IC_SPLIT_SWAP -> Icons.Outlined.SwapHoriz
        Keys.IC_CHECK_DONE -> Icons.Outlined.Check
        Keys.IC_RETRY_LOOP -> Icons.Outlined.Refresh
        else -> Icons.Outlined.Edit
    }

    /**
     * Generates distinct 3/4 oblique architectural silhouettes for every landmark key in `Assets.md`.
     */
    private fun buildLandmarkProceduralPath(assetKey: String, bounds: Rect): Path {
        val l = bounds.left
        val t = bounds.top
        val w = bounds.width
        val h = bounds.height
        val cx = bounds.center.x
        val cy = bounds.center.y

        return Path().apply {
            when (assetKey) {
                Keys.LM_T1_1_SURVEYOR_POST -> {
                    // Lantern post + pitched cap
                    moveTo(cx - w * 0.08f, t + h * 0.85f)
                    lineTo(cx - w * 0.08f, t + h * 0.28f)
                    lineTo(cx + w * 0.26f, t + h * 0.28f)
                    lineTo(cx + w * 0.26f, t + h * 0.45f)
                    lineTo(cx + w * 0.10f, t + h * 0.45f)
                    lineTo(cx + w * 0.10f, t + h * 0.85f)
                    close()
                    addOval(Rect(cx + w * 0.11f, t + h * 0.45f, cx + w * 0.27f, t + h * 0.62f))
                }
                Keys.LM_T1_2_STONE_ARCH -> {
                    // Cobblestone archway
                    moveTo(l + w * 0.18f, t + h * 0.82f)
                    lineTo(l + w * 0.18f, t + h * 0.36f)
                    quadraticTo(cx, t + h * 0.12f, l + w * 0.82f, t + h * 0.36f)
                    lineTo(l + w * 0.82f, t + h * 0.82f)
                    lineTo(l + w * 0.64f, t + h * 0.82f)
                    lineTo(l + w * 0.64f, t + h * 0.48f)
                    quadraticTo(cx, t + h * 0.30f, l + w * 0.36f, t + h * 0.48f)
                    lineTo(l + w * 0.36f, t + h * 0.82f)
                    close()
                }
                Keys.LM_T1_3_TIMBER_BRIDGE -> {
                    // Arched timber footbridge
                    moveTo(l + w * 0.12f, t + h * 0.68f)
                    quadraticTo(cx, t + h * 0.28f, l + w * 0.88f, t + h * 0.68f)
                    lineTo(l + w * 0.88f, t + h * 0.80f)
                    quadraticTo(cx, t + h * 0.42f, l + w * 0.12f, t + h * 0.80f)
                    close()
                }
                Keys.LM_T1_4_COURTYARD_FOUNTAIN -> {
                    // Oblique basin + upper tier
                    addOval(Rect(l + w * 0.14f, t + h * 0.50f, l + w * 0.86f, t + h * 0.84f))
                    addOval(Rect(l + w * 0.32f, t + h * 0.28f, l + w * 0.68f, t + h * 0.50f))
                    moveTo(cx - w * 0.06f, t + h * 0.58f)
                    lineTo(cx - w * 0.06f, t + h * 0.20f)
                    lineTo(cx + w * 0.06f, t + h * 0.20f)
                    lineTo(cx + w * 0.06f, t + h * 0.58f)
                }
                Keys.LM_T2_1_REED_SHRINE -> {
                    // Tapered roof pavilion
                    moveTo(cx, t + h * 0.14f)
                    lineTo(l + w * 0.84f, t + h * 0.48f)
                    lineTo(l + w * 0.72f, t + h * 0.48f)
                    lineTo(l + w * 0.72f, t + h * 0.84f)
                    lineTo(l + w * 0.28f, t + h * 0.84f)
                    lineTo(l + w * 0.28f, t + h * 0.48f)
                    lineTo(l + w * 0.16f, t + h * 0.48f)
                    close()
                }
                Keys.LM_T2_2_INK_WELLHOUSE -> {
                    // Cylindrical well + gable roof
                    addOval(Rect(l + w * 0.24f, t + h * 0.56f, l + w * 0.76f, t + h * 0.84f))
                    moveTo(l + w * 0.22f, t + h * 0.40f)
                    lineTo(cx, t + h * 0.18f)
                    lineTo(l + w * 0.78f, t + h * 0.40f)
                    close()
                }
                Keys.LM_T2_3_DRAFTSMAN_CABIN -> {
                    // Steep-roofed cabin
                    moveTo(l + w * 0.16f, t + h * 0.48f)
                    lineTo(cx, t + h * 0.16f)
                    lineTo(l + w * 0.84f, t + h * 0.48f)
                    lineTo(l + w * 0.80f, t + h * 0.82f)
                    lineTo(l + w * 0.20f, t + h * 0.82f)
                    close()
                }
                Keys.LM_T3_1_SUNDIAL_PLINTH -> {
                    // Square plinth + circular sundial
                    addRect(Rect(l + w * 0.24f, t + h * 0.58f, l + w * 0.76f, t + h * 0.84f))
                    addOval(Rect(l + w * 0.28f, t + h * 0.24f, l + w * 0.72f, t + h * 0.56f))
                    moveTo(cx, t + h * 0.40f)
                    lineTo(cx + w * 0.14f, t + h * 0.20f)
                }
                Keys.LM_T3_2_CLOCK_TOWER -> {
                    // Tall square bell/clock tower
                    moveTo(l + w * 0.30f, t + h * 0.86f)
                    lineTo(l + w * 0.30f, t + h * 0.28f)
                    lineTo(cx, t + h * 0.10f)
                    lineTo(l + w * 0.70f, t + h * 0.28f)
                    lineTo(l + w * 0.70f, t + h * 0.86f)
                    close()
                    addOval(Rect(cx - w * 0.11f, t + h * 0.36f, cx + w * 0.11f, t + h * 0.56f))
                }
                Keys.LM_T3_3_STONE_WINDMILL -> {
                    // Conical cap + tapered tower + sails
                    moveTo(l + w * 0.32f, t + h * 0.84f)
                    lineTo(l + w * 0.38f, t + h * 0.32f)
                    lineTo(cx, t + h * 0.16f)
                    lineTo(l + w * 0.62f, t + h * 0.32f)
                    lineTo(l + w * 0.68f, t + h * 0.84f)
                    close()
                    moveTo(cx - w * 0.26f, t + h * 0.24f)
                    lineTo(cx + w * 0.26f, t + h * 0.62f)
                    moveTo(cx + w * 0.26f, t + h * 0.24f)
                    lineTo(cx - w * 0.26f, t + h * 0.62f)
                }
                Keys.LM_T3_4_GRAND_OBSERVATORY -> {
                    // Domed observatory
                    addRect(Rect(l + w * 0.20f, t + h * 0.48f, l + w * 0.80f, t + h * 0.84f))
                    moveTo(l + w * 0.24f, t + h * 0.48f)
                    quadraticTo(cx, t + h * 0.10f, l + w * 0.76f, t + h * 0.48f)
                    moveTo(cx + w * 0.10f, t + h * 0.26f)
                    lineTo(l + w * 0.86f, t + h * 0.14f)
                }
                else -> {
                    // Outer district stubs & capstone bridge
                    addRect(Rect(l + w * 0.22f, t + h * 0.38f, l + w * 0.78f, t + h * 0.82f))
                    moveTo(l + w * 0.16f, t + h * 0.38f)
                    lineTo(cx, t + h * 0.16f)
                    lineTo(l + w * 0.84f, t + h * 0.38f)
                    close()
                }
            }
        }
    }
}
