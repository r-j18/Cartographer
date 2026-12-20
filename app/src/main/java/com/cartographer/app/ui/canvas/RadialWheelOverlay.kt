package com.cartographer.app.ui.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartographer.app.engine.spen.DraftingTool
import com.cartographer.app.engine.spen.PaperInkSwatches
import com.cartographer.app.engine.spen.RadialQuickSizes
import com.cartographer.app.ui.theme.BezelSafetyMargin
import com.cartographer.app.ui.theme.CartographerColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Compact parchment-and-sepia **Radial Wheel** popped right around the S Pen nib coordinates
 * on hover side-button tap:
 * - **Inner ring:** Quick brush presets + size steps (S / M / L)
 * - **Outer ring:** Pinned paper-friendly swatches + 1-tap HSV wheel opener
 * Selecting any item or tapping outside dismisses immediately.
 */
@Composable
fun RadialWheelOverlay(
    anchorPx: Offset,
    activeTool: DraftingTool,
    activeColor: Color,
    activeSize: Float,
    onSelectTool: (DraftingTool) -> Unit,
    onSelectSize: (Float) -> Unit,
    onSelectColor: (Color) -> Unit,
    onOpenHsvPicker: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val wheelRadiusDp = 112.dp
    val wheelDiameterPx = with(density) { (wheelRadiusDp * 2).toPx() }
    val wheelRadiusPx = wheelDiameterPx * 0.5f
    val marginPx = with(density) { BezelSafetyMargin.toPx() }

    val innerRadiusPx = with(density) { 54.dp.toPx() }
    val outerRadiusPx = with(density) { 90.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(CartographerColors.InkSepia.copy(alpha = 0.08f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()

        // Clamp wheel center so outer ring stays comfortably inside 24dp bezel margin
        val cx = anchorPx.x.coerceIn(marginPx + wheelRadiusPx, (maxW - marginPx - wheelRadiusPx).coerceAtLeast(marginPx + wheelRadiusPx))
        val cy = anchorPx.y.coerceIn(marginPx + wheelRadiusPx, (maxH - marginPx - wheelRadiusPx).coerceAtLeast(marginPx + wheelRadiusPx))

        Box(
            modifier = Modifier
                .offset {
                    IntOffset((cx - wheelRadiusPx).roundToInt(), (cy - wheelRadiusPx).roundToInt())
                }
                .size(wheelRadiusDp * 2),
            contentAlignment = Alignment.Center
        ) {
            // Parchment concentric rings backdrop
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    color = CartographerColors.DraftingSheet.copy(alpha = 0.94f),
                    radius = size.minDimension * 0.49f,
                    center = center
                )
                drawCircle(
                    color = CartographerColors.ParchmentCrease,
                    radius = size.minDimension * 0.49f,
                    center = center,
                    style = Stroke(width = 2.2f)
                )
                drawCircle(
                    color = CartographerColors.ParchmentBase.copy(alpha = 0.65f),
                    radius = size.minDimension * 0.31f,
                    center = center
                )
                drawCircle(
                    color = CartographerColors.ParchmentCrease.copy(alpha = 0.85f),
                    radius = size.minDimension * 0.31f,
                    center = center,
                    style = Stroke(width = 1.4f)
                )
            }

            // Center dismiss nib dot
            Surface(
                shape = CircleShape,
                color = CartographerColors.ParchmentElevated,
                border = BorderStroke(1.dp, CartographerColors.InkSepia.copy(alpha = 0.4f)),
                onClick = onDismiss,
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Surface(
                        shape = CircleShape,
                        color = activeColor,
                        modifier = Modifier.size(10.dp)
                    ) {}
                }
            }

            // INNER RING: 5 brushes + 3 quick sizes
            val innerItems: List<@Composable () -> Unit> = listOf(
                {
                    WheelToolButton(Icons.Outlined.Edit, "Pencil", activeTool == DraftingTool.GRAPHITE_PENCIL) {
                        onSelectTool(DraftingTool.GRAPHITE_PENCIL)
                        onDismiss()
                    }
                },
                {
                    WheelToolButton(Icons.Outlined.Create, "Ink", activeTool == DraftingTool.INK_PEN) {
                        onSelectTool(DraftingTool.INK_PEN)
                        onDismiss()
                    }
                },
                {
                    WheelToolButton(Icons.Outlined.Straighten, "Guide", activeTool == DraftingTool.MONOLINE_GUIDE) {
                        onSelectTool(DraftingTool.MONOLINE_GUIDE)
                        onDismiss()
                    }
                },
                {
                    WheelToolButton(Icons.Outlined.WaterDrop, "Wash", activeTool == DraftingTool.FLAT_WASH) {
                        onSelectTool(DraftingTool.FLAT_WASH)
                        onDismiss()
                    }
                },
                {
                    WheelToolButton(
                        Icons.Outlined.AutoFixHigh,
                        "Eraser",
                        activeTool.isEraser,
                        activeTint = CartographerColors.AccentSienna
                    ) {
                        onSelectTool(DraftingTool.AREA_ERASER)
                        onDismiss()
                    }
                },
                {
                    WheelSizeButton("S", RadialQuickSizes[0], activeSize) {
                        onSelectSize(RadialQuickSizes[0])
                        onDismiss()
                    }
                },
                {
                    WheelSizeButton("M", RadialQuickSizes[1], activeSize) {
                        onSelectSize(RadialQuickSizes[1])
                        onDismiss()
                    }
                },
                {
                    WheelSizeButton("L", RadialQuickSizes[2], activeSize) {
                        onSelectSize(RadialQuickSizes[2])
                        onDismiss()
                    }
                }
            )

            innerItems.forEachIndexed { i, item ->
                val angle = -PI / 2.0 + (2.0 * PI * i / innerItems.size)
                val ox = (cos(angle) * innerRadiusPx).roundToInt()
                val oy = (sin(angle) * innerRadiusPx).roundToInt()
                Box(modifier = Modifier.offset { IntOffset(ox, oy) }) {
                    item()
                }
            }

            // OUTER RING: 5 pinned swatches + HSV picker opener
            val outerCount = PaperInkSwatches.size + 1
            PaperInkSwatches.forEachIndexed { i, swatch ->
                val angle = -PI / 2.0 + (2.0 * PI * i / outerCount)
                val ox = (cos(angle) * outerRadiusPx).roundToInt()
                val oy = (sin(angle) * outerRadiusPx).roundToInt()
                val selected = activeColor == swatch.color && !activeTool.isEraser
                Surface(
                    shape = CircleShape,
                    color = swatch.color,
                    border = BorderStroke(
                        width = if (selected) 2.5.dp else 1.2.dp,
                        color = if (selected) CartographerColors.AccentSage else CartographerColors.DraftingSheet
                    ),
                    shadowElevation = 2.dp,
                    onClick = {
                        onSelectColor(swatch.color)
                        onDismiss()
                    },
                    modifier = Modifier
                        .offset { IntOffset(ox, oy) }
                        .size(28.dp)
                ) {}
            }

            // HSV wheel trigger slot at the final outer position
            val hsvAngle = -PI / 2.0 + (2.0 * PI * PaperInkSwatches.size / outerCount)
            val hsvOx = (cos(hsvAngle) * outerRadiusPx).roundToInt()
            val hsvOy = (sin(hsvAngle) * outerRadiusPx).roundToInt()
            Surface(
                shape = CircleShape,
                color = CartographerColors.ParchmentElevated,
                border = BorderStroke(1.2.dp, CartographerColors.InkSepia.copy(alpha = 0.55f)),
                shadowElevation = 2.dp,
                onClick = { onOpenHsvPicker() },
                modifier = Modifier
                    .offset { IntOffset(hsvOx, hsvOy) }
                    .size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = "Open HSV wheel",
                        tint = CartographerColors.InkSepia,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WheelToolButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    activeTint: Color = CartographerColors.AccentSage,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (isActive) activeTint.copy(alpha = 0.2f) else CartographerColors.DraftingSheet,
        border = BorderStroke(1.dp, if (isActive) activeTint else CartographerColors.ParchmentCrease),
        onClick = onClick,
        modifier = Modifier.size(30.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isActive) activeTint else CartographerColors.InkSepia,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun WheelSizeButton(
    label: String,
    sizeValue: Float,
    activeSize: Float,
    onClick: () -> Unit
) {
    val selected = kotlin.math.abs(activeSize - sizeValue) < 1.5f
    Surface(
        shape = CircleShape,
        color = if (selected) CartographerColors.AccentSage.copy(alpha = 0.2f) else CartographerColors.DraftingSheet,
        border = BorderStroke(1.dp, if (selected) CartographerColors.AccentSage else CartographerColors.ParchmentCrease),
        onClick = onClick,
        modifier = Modifier.size(28.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 11.sp,
                    color = if (selected) CartographerColors.AccentSage else CartographerColors.InkSepia
                )
            )
        }
    }
}
