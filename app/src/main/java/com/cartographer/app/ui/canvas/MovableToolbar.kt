package com.cartographer.app.ui.canvas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartographer.app.data.prefs.ToolbarDockEdge
import com.cartographer.app.engine.spen.DraftingTool
import com.cartographer.app.engine.spen.EraserMode
import com.cartographer.app.engine.spen.PaperInkSwatches
import com.cartographer.app.ui.theme.BezelSafetyMargin
import com.cartographer.app.ui.theme.CartographerColors
import kotlin.math.roundToInt

/**
 * Movable, auto-hiding parchment & sepia Drafting Toolbar:
 * - Defaults to the right edge (`24dp` bezel safety inset).
 * - Drag top grip to snap to `RIGHT`, `LEFT`, `TOP`, `BOTTOM`, or `FLOATING`.
 * - Tap grip once to collapse into a minimal nib dot.
 * - Fades out smoothly on stylus `ACTION_DOWN` and returns after `ACTION_UP`.
 */
@Composable
fun MovableToolbar(
    uiState: DraftingUiState,
    onSelectTool: (DraftingTool) -> Unit,
    onToggleEraser: () -> Unit,
    onSelectEraserMode: (EraserMode) -> Unit,
    onSelectColor: (Color) -> Unit,
    onOpenHsvPicker: () -> Unit,
    onBrushSizeChanged: (Float) -> Unit,
    onBrushOpacityChanged: (Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleCanvasLock: () -> Unit,
    onToggleCollapsed: () -> Unit,
    onPersistDock: (ToolbarDockEdge, Float?, Float?) -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragPositionPx by remember { mutableStateOf(Offset.Zero) }
    var showScrubbers by remember { mutableStateOf(false) }

    val autoHideAlpha by animateFloatAsState(
        targetValue = if (uiState.isStylusDown) 0.0f else 1.0f,
        animationSpec = tween(durationMillis = if (uiState.isStylusDown) 110 else 220),
        label = "toolbarAutoHide"
    )

    val isHorizontal = uiState.toolbarDockEdge == ToolbarDockEdge.TOP ||
        uiState.toolbarDockEdge == ToolbarDockEdge.BOTTOM

    val density = LocalDensity.current
    val marginPx = with(density) { BezelSafetyMargin.toPx() }
    val topBarClearancePx = with(density) { 80.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = autoHideAlpha }
    ) {
        val parentW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val parentH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val dockModifier: Modifier = when {
            isDragging -> Modifier.offset {
                IntOffset(
                    dragPositionPx.x.roundToInt().coerceIn(marginPx.roundToInt(), (parentW - marginPx - 80f).roundToInt().coerceAtLeast(0)),
                    dragPositionPx.y.roundToInt().coerceIn(topBarClearancePx.roundToInt(), (parentH - marginPx - 80f).roundToInt().coerceAtLeast(0))
                )
            }

            uiState.toolbarDockEdge == ToolbarDockEdge.RIGHT -> Modifier
                .align(Alignment.CenterEnd)
                .padding(end = BezelSafetyMargin, top = 76.dp, bottom = BezelSafetyMargin)

            uiState.toolbarDockEdge == ToolbarDockEdge.LEFT -> Modifier
                .align(Alignment.CenterStart)
                .padding(start = BezelSafetyMargin, top = 76.dp, bottom = BezelSafetyMargin)

            uiState.toolbarDockEdge == ToolbarDockEdge.TOP -> Modifier
                .align(Alignment.TopCenter)
                .padding(top = 82.dp, start = BezelSafetyMargin, end = BezelSafetyMargin)

            uiState.toolbarDockEdge == ToolbarDockEdge.BOTTOM -> Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = BezelSafetyMargin, start = BezelSafetyMargin, end = BezelSafetyMargin)

            else -> {
                val fx = (uiState.toolbarFloatX * parentW).roundToInt()
                    .coerceIn(marginPx.roundToInt(), (parentW - marginPx - 90f).roundToInt().coerceAtLeast(0))
                val fy = (uiState.toolbarFloatY * parentH).roundToInt()
                    .coerceIn(topBarClearancePx.roundToInt(), (parentH - marginPx - 90f).roundToInt().coerceAtLeast(0))
                Modifier.offset { IntOffset(fx, fy) }
            }
        }

        val gripModifier = Modifier.pointerInput(parentW, parentH, uiState.toolbarDockEdge, uiState.toolbarFloatX, uiState.toolbarFloatY) {
            detectDragGestures(
                onDragStart = { startOffset ->
                    isDragging = true
                    dragPositionPx = when (uiState.toolbarDockEdge) {
                        ToolbarDockEdge.RIGHT -> Offset(parentW - marginPx - 90f, parentH * 0.3f)
                        ToolbarDockEdge.LEFT -> Offset(marginPx, parentH * 0.3f)
                        ToolbarDockEdge.TOP -> Offset(parentW * 0.35f, topBarClearancePx)
                        ToolbarDockEdge.BOTTOM -> Offset(parentW * 0.35f, parentH - marginPx - 90f)
                        ToolbarDockEdge.FLOATING -> Offset(
                            uiState.toolbarFloatX * parentW,
                            uiState.toolbarFloatY * parentH
                        )
                    } + startOffset
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    dragPositionPx = Offset(
                        (dragPositionPx.x + dragAmount.x).coerceIn(marginPx, (parentW - marginPx).coerceAtLeast(marginPx)),
                        (dragPositionPx.y + dragAmount.y).coerceIn(topBarClearancePx, (parentH - marginPx).coerceAtLeast(topBarClearancePx))
                    )
                },
                onDragEnd = {
                    val nx = (dragPositionPx.x / parentW).coerceIn(0.05f, 0.95f)
                    val ny = (dragPositionPx.y / parentH).coerceIn(0.05f, 0.95f)
                    val snapEdge = when {
                        nx > 0.84f -> ToolbarDockEdge.RIGHT
                        nx < 0.16f -> ToolbarDockEdge.LEFT
                        ny < 0.20f -> ToolbarDockEdge.TOP
                        ny > 0.84f -> ToolbarDockEdge.BOTTOM
                        else -> ToolbarDockEdge.FLOATING
                    }
                    isDragging = false
                    onPersistDock(snapEdge, nx, ny)
                },
                onDragCancel = {
                    isDragging = false
                }
            )
        }

        if (uiState.isToolbarCollapsed) {
            // Collapsed minimal nib dot
            Surface(
                shape = CircleShape,
                color = CartographerColors.DraftingSheet.copy(alpha = 0.96f),
                border = BorderStroke(1.4.dp, CartographerColors.InkSepia.copy(alpha = 0.55f)),
                shadowElevation = 5.dp,
                modifier = dockModifier
                    .size(46.dp)
                    .then(gripModifier)
                    .clickable(enabled = !uiState.isStylusDown) { onToggleCollapsed() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = toolIcon(uiState.effectiveTool),
                        contentDescription = "Expand toolbar",
                        tint = if (uiState.effectiveTool.isEraser) {
                            CartographerColors.AccentSienna
                        } else {
                            uiState.activeColor
                        },
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        } else {
            // Main toolbar body + optional inline slide-out size/opacity scrubber card
            val contentLayout: @Composable () -> Unit = {
                if (isHorizontal) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimatedVisibility(visible = showScrubbers && !uiState.isStylusDown, enter = fadeIn(), exit = fadeOut()) {
                            SizeOpacityScrubberCard(
                                uiState = uiState,
                                onBrushSizeChanged = onBrushSizeChanged,
                                onBrushOpacityChanged = onBrushOpacityChanged,
                                onSelectEraserMode = onSelectEraserMode
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = CartographerColors.DraftingSheet.copy(alpha = 0.96f),
                            border = BorderStroke(1.2.dp, CartographerColors.ParchmentCrease),
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ToolbarGripHandle(
                                    isHorizontal = true,
                                    gripModifier = gripModifier,
                                    onCollapse = onToggleCollapsed
                                )
                                ToolbarItemsRow(
                                    uiState = uiState,
                                    showScrubbers = showScrubbers,
                                    onSelectTool = onSelectTool,
                                    onToggleEraser = onToggleEraser,
                                    onToggleScrubbers = { showScrubbers = !showScrubbers },
                                    onSelectColor = onSelectColor,
                                    onOpenHsvPicker = onOpenHsvPicker,
                                    onUndo = onUndo,
                                    onRedo = onRedo,
                                    onToggleCanvasLock = onToggleCanvasLock
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (uiState.toolbarDockEdge != ToolbarDockEdge.LEFT) {
                            AnimatedVisibility(visible = showScrubbers && !uiState.isStylusDown, enter = fadeIn(), exit = fadeOut()) {
                                SizeOpacityScrubberCard(
                                    uiState = uiState,
                                    onBrushSizeChanged = onBrushSizeChanged,
                                    onBrushOpacityChanged = onBrushOpacityChanged,
                                    onSelectEraserMode = onSelectEraserMode
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = CartographerColors.DraftingSheet.copy(alpha = 0.96f),
                            border = BorderStroke(1.2.dp, CartographerColors.ParchmentCrease),
                            shadowElevation = 6.dp
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ToolbarGripHandle(
                                    isHorizontal = false,
                                    gripModifier = gripModifier,
                                    onCollapse = onToggleCollapsed
                                )
                                ToolbarItemsColumn(
                                    uiState = uiState,
                                    showScrubbers = showScrubbers,
                                    onSelectTool = onSelectTool,
                                    onToggleEraser = onToggleEraser,
                                    onToggleScrubbers = { showScrubbers = !showScrubbers },
                                    onSelectColor = onSelectColor,
                                    onOpenHsvPicker = onOpenHsvPicker,
                                    onUndo = onUndo,
                                    onRedo = onRedo,
                                    onToggleCanvasLock = onToggleCanvasLock
                                )
                            }
                        }
                        if (uiState.toolbarDockEdge == ToolbarDockEdge.LEFT) {
                            AnimatedVisibility(visible = showScrubbers && !uiState.isStylusDown, enter = fadeIn(), exit = fadeOut()) {
                                SizeOpacityScrubberCard(
                                    uiState = uiState,
                                    onBrushSizeChanged = onBrushSizeChanged,
                                    onBrushOpacityChanged = onBrushOpacityChanged,
                                    onSelectEraserMode = onSelectEraserMode
                                )
                            }
                        }
                    }
                }
            }

            Box(modifier = dockModifier) {
                contentLayout()
            }
        }
    }
}

@Composable
private fun ToolbarGripHandle(
    isHorizontal: Boolean,
    gripModifier: Modifier,
    onCollapse: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = (if (isHorizontal) Modifier.size(28.dp, 34.dp) else Modifier.size(34.dp, 24.dp))
            .then(gripModifier)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onCollapse() })
            }
    ) {
        Icon(
            imageVector = Icons.Outlined.DragIndicator,
            contentDescription = "Drag to dock toolbar or tap to collapse",
            tint = CartographerColors.PencilFaint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ToolbarItemsColumn(
    uiState: DraftingUiState,
    showScrubbers: Boolean,
    onSelectTool: (DraftingTool) -> Unit,
    onToggleEraser: () -> Unit,
    onToggleScrubbers: () -> Unit,
    onSelectColor: (Color) -> Unit,
    onOpenHsvPicker: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleCanvasLock: () -> Unit
) {
    val active = uiState.effectiveTool

    ToolIconButton(
        icon = Icons.Outlined.Edit,
        contentDescription = "Graphite Pencil",
        isActive = active == DraftingTool.GRAPHITE_PENCIL,
        onClick = { onSelectTool(DraftingTool.GRAPHITE_PENCIL) }
    )
    ToolIconButton(
        icon = Icons.Outlined.Create,
        contentDescription = "Ink Pen",
        isActive = active == DraftingTool.INK_PEN,
        onClick = { onSelectTool(DraftingTool.INK_PEN) }
    )
    ToolIconButton(
        icon = Icons.Outlined.Straighten,
        contentDescription = "Monoline Guide",
        isActive = active == DraftingTool.MONOLINE_GUIDE,
        onClick = { onSelectTool(DraftingTool.MONOLINE_GUIDE) }
    )
    ToolIconButton(
        icon = Icons.Outlined.WaterDrop,
        contentDescription = "Flat / Wash Brush",
        isActive = active == DraftingTool.FLAT_WASH,
        onClick = { onSelectTool(DraftingTool.FLAT_WASH) }
    )
    ToolIconButton(
        icon = Icons.Outlined.AutoFixHigh,
        contentDescription = if (uiState.eraserMode == EraserMode.AREA) "Area Eraser" else "Stroke Eraser",
        isActive = active.isEraser,
        activeTint = CartographerColors.AccentSienna,
        onClick = onToggleEraser
    )

    ToolbarDivider(isHorizontal = false)

    // Pinned paper-friendly swatches + HSV picker button
    PaperInkSwatches.forEach { swatch ->
        val selected = !active.isEraser && uiState.activeColor == swatch.color
        SwatchDot(
            color = swatch.color,
            isSelected = selected,
            onClick = { onSelectColor(swatch.color) }
        )
    }
    ToolIconButton(
        icon = Icons.Outlined.Palette,
        contentDescription = "HSV Color Picker",
        isActive = uiState.isHsvPickerOpen,
        onClick = onOpenHsvPicker
    )

    ToolIconButton(
        icon = Icons.Outlined.Tune,
        contentDescription = "Size and opacity",
        isActive = showScrubbers,
        onClick = onToggleScrubbers
    )

    ToolbarDivider(isHorizontal = false)

    IconButton(
        onClick = onUndo,
        enabled = uiState.canUndo,
        modifier = Modifier.size(34.dp)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.Undo,
            contentDescription = "Undo",
            tint = CartographerColors.InkSepia.copy(alpha = if (uiState.canUndo) 0.9f else 0.3f),
            modifier = Modifier.size(18.dp)
        )
    }
    IconButton(
        onClick = onRedo,
        enabled = uiState.canRedo,
        modifier = Modifier.size(34.dp)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.Redo,
            contentDescription = "Redo",
            tint = CartographerColors.InkSepia.copy(alpha = if (uiState.canRedo) 0.9f else 0.3f),
            modifier = Modifier.size(18.dp)
        )
    }
    ToolIconButton(
        icon = if (uiState.isCanvasLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
        contentDescription = if (uiState.isCanvasLocked) "Unlock canvas" else "Lock canvas",
        isActive = uiState.isCanvasLocked,
        activeTint = CartographerColors.AccentSienna,
        onClick = onToggleCanvasLock
    )
}

@Composable
private fun ToolbarItemsRow(
    uiState: DraftingUiState,
    showScrubbers: Boolean,
    onSelectTool: (DraftingTool) -> Unit,
    onToggleEraser: () -> Unit,
    onToggleScrubbers: () -> Unit,
    onSelectColor: (Color) -> Unit,
    onOpenHsvPicker: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleCanvasLock: () -> Unit
) {
    val active = uiState.effectiveTool

    ToolIconButton(Icons.Outlined.Edit, "Graphite Pencil", active == DraftingTool.GRAPHITE_PENCIL) {
        onSelectTool(DraftingTool.GRAPHITE_PENCIL)
    }
    ToolIconButton(Icons.Outlined.Create, "Ink Pen", active == DraftingTool.INK_PEN) {
        onSelectTool(DraftingTool.INK_PEN)
    }
    ToolIconButton(Icons.Outlined.Straighten, "Monoline Guide", active == DraftingTool.MONOLINE_GUIDE) {
        onSelectTool(DraftingTool.MONOLINE_GUIDE)
    }
    ToolIconButton(Icons.Outlined.WaterDrop, "Flat / Wash", active == DraftingTool.FLAT_WASH) {
        onSelectTool(DraftingTool.FLAT_WASH)
    }
    ToolIconButton(Icons.Outlined.AutoFixHigh, "Eraser", active.isEraser, CartographerColors.AccentSienna, onToggleEraser)

    ToolbarDivider(isHorizontal = true)

    PaperInkSwatches.forEach { swatch ->
        SwatchDot(
            color = swatch.color,
            isSelected = !active.isEraser && uiState.activeColor == swatch.color,
            onClick = { onSelectColor(swatch.color) }
        )
    }
    ToolIconButton(Icons.Outlined.Palette, "HSV Picker", uiState.isHsvPickerOpen, onClick = onOpenHsvPicker)
    ToolIconButton(Icons.Outlined.Tune, "Size & opacity", showScrubbers, onClick = onToggleScrubbers)

    ToolbarDivider(isHorizontal = true)

    IconButton(onClick = onUndo, enabled = uiState.canUndo, modifier = Modifier.size(34.dp)) {
        Icon(
            Icons.AutoMirrored.Outlined.Undo,
            contentDescription = "Undo",
            tint = CartographerColors.InkSepia.copy(alpha = if (uiState.canUndo) 0.9f else 0.3f),
            modifier = Modifier.size(18.dp)
        )
    }
    IconButton(onClick = onRedo, enabled = uiState.canRedo, modifier = Modifier.size(34.dp)) {
        Icon(
            Icons.AutoMirrored.Outlined.Redo,
            contentDescription = "Redo",
            tint = CartographerColors.InkSepia.copy(alpha = if (uiState.canRedo) 0.9f else 0.3f),
            modifier = Modifier.size(18.dp)
        )
    }
    ToolIconButton(
        icon = if (uiState.isCanvasLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
        contentDescription = "Canvas lock",
        isActive = uiState.isCanvasLocked,
        activeTint = CartographerColors.AccentSienna,
        onClick = onToggleCanvasLock
    )
}

@Composable
private fun SizeOpacityScrubberCard(
    uiState: DraftingUiState,
    onBrushSizeChanged: (Float) -> Unit,
    onBrushOpacityChanged: (Float) -> Unit,
    onSelectEraserMode: (EraserMode) -> Unit
) {
    val tool = uiState.effectiveTool
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CartographerColors.DraftingSheet.copy(alpha = 0.98f),
        border = BorderStroke(1.2.dp, CartographerColors.ParchmentCrease),
        shadowElevation = 6.dp,
        modifier = Modifier.width(196.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = tool.label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.sp,
                    color = CartographerColors.InkSepia
                )
            )

            // Size scrubber
            Column {
                Text(
                    text = "Size",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        color = CartographerColors.PencilFaint
                    )
                )
                Slider(
                    value = uiState.brushSize.coerceIn(tool.minSize, tool.maxSize),
                    onValueChange = onBrushSizeChanged,
                    valueRange = tool.minSize..tool.maxSize,
                    colors = SliderDefaults.colors(
                        thumbColor = CartographerColors.AccentSage,
                        activeTrackColor = CartographerColors.AccentSage,
                        inactiveTrackColor = CartographerColors.ParchmentCrease
                    ),
                    modifier = Modifier.height(24.dp)
                )
            }

            if (!tool.isEraser) {
                Column {
                    Text(
                        text = "Opacity",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            color = CartographerColors.PencilFaint
                        )
                    )
                    Slider(
                        value = uiState.brushOpacity.coerceIn(0.08f, 1.0f),
                        onValueChange = onBrushOpacityChanged,
                        valueRange = 0.08f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = CartographerColors.InkSepia,
                            activeTrackColor = CartographerColors.InkSepia.copy(alpha = 0.6f),
                            inactiveTrackColor = CartographerColors.ParchmentCrease
                        ),
                        modifier = Modifier.height(24.dp)
                    )
                }
            } else {
                // Area vs Stroke eraser toggle
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EraserModeChip(
                        label = "Area",
                        selected = uiState.eraserMode == EraserMode.AREA,
                        onClick = { onSelectEraserMode(EraserMode.AREA) },
                        modifier = Modifier.weight(1f)
                    )
                    EraserModeChip(
                        label = "Stroke",
                        selected = uiState.eraserMode == EraserMode.STROKE,
                        onClick = { onSelectEraserMode(EraserMode.STROKE) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun EraserModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) CartographerColors.AccentSienna.copy(alpha = 0.16f) else CartographerColors.ParchmentBase,
        border = BorderStroke(1.dp, if (selected) CartographerColors.AccentSienna else CartographerColors.ParchmentCrease),
        onClick = onClick,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 11.sp,
                    color = if (selected) CartographerColors.AccentSienna else CartographerColors.InkSepia
                )
            )
        }
    }
}

@Composable
private fun ToolIconButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    activeTint: Color = CartographerColors.AccentSage,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (isActive) activeTint.copy(alpha = 0.18f) else Color.Transparent,
        border = if (isActive) BorderStroke(1.2.dp, activeTint) else null,
        onClick = onClick,
        modifier = Modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isActive) activeTint else CartographerColors.InkSepia,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun SwatchDot(
    color: Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        border = if (isSelected) BorderStroke(1.6.dp, CartographerColors.AccentSage) else null,
        onClick = onClick,
        modifier = Modifier.size(26.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = CircleShape,
                color = color,
                border = BorderStroke(1.dp, CartographerColors.InkSepia.copy(alpha = 0.35f)),
                modifier = Modifier.size(if (isSelected) 16.dp else 18.dp)
            ) {}
        }
    }
}

@Composable
private fun ToolbarDivider(isHorizontal: Boolean) {
    Box(
        modifier = if (isHorizontal) {
            Modifier
                .padding(horizontal = 3.dp)
                .width(1.dp)
                .height(22.dp)
                .background(CartographerColors.ParchmentCrease)
        } else {
            Modifier
                .padding(vertical = 3.dp)
                .width(22.dp)
                .height(1.dp)
                .background(CartographerColors.ParchmentCrease)
        }
    )
}

private fun toolIcon(tool: DraftingTool): ImageVector = when (tool) {
    DraftingTool.GRAPHITE_PENCIL -> Icons.Outlined.Edit
    DraftingTool.INK_PEN -> Icons.Outlined.Create
    DraftingTool.MONOLINE_GUIDE -> Icons.Outlined.Straighten
    DraftingTool.FLAT_WASH -> Icons.Outlined.WaterDrop
    DraftingTool.AREA_ERASER, DraftingTool.STROKE_ERASER -> Icons.Outlined.AutoFixHigh
}
