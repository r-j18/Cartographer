package com.cartographer.app.ui.canvas

import android.graphics.RenderEffect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.ui.map.MapReturnEvent
import com.cartographer.app.ui.theme.BezelSafetyMargin
import com.cartographer.app.ui.theme.CartographerColors
import com.cartographer.app.ui.theme.ParchmentShaders

/**
 * Full-bleed Drawing UI screen hosting the low-latency `androidx.ink` S Pen canvas,
 * Stage 3 draggable side-by-side split pane, AGSL grayscale value-check filter,
 * slim `24dp`-inset Top Bar, movable auto-hiding Toolbar, hover-tap Radial Wheel,
 * floating Recenter pill, and subtle Check comparison Retry / Move On pill.
 */
@Composable
fun DraftingScreen(
    viewModel: DraftingViewModel,
    resolver: AssetResolver,
    onExitToMap: (MapReturnEvent?) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val strokes by viewModel.strokes.collectAsState()
    val canvasController = remember { DraftingCanvasController() }

    val grayscaleRenderEffect = remember {
        val shader = ParchmentShaders.createGrayscaleValueCheckShader()
        RenderEffect.createRuntimeShaderEffect(shader, "uContent").asComposeRenderEffect()
    }

    val exitWithReturnEvent = {
        onExitToMap(viewModel.buildExitReturnEvent())
    }

    BackHandler(enabled = true) {
        when {
            uiState.isHsvPickerOpen -> viewModel.setHsvPickerOpen(false)
            uiState.isRadialWheelOpen -> viewModel.dismissRadialWheel()
            uiState.isLayersPopoverOpen -> viewModel.dismissLayersPopover()
            else -> exitWithReturnEvent()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Drafting surface (with optional 1-tap AGSL Grayscale value check)
        val surfaceModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                renderEffect = if (uiState.isGrayscaleEnabled) grayscaleRenderEffect else null
            }

        val inkCanvasContent: @Composable () -> Unit = {
            InkDraftingCanvas(
                uiState = uiState,
                strokes = strokes,
                resolver = resolver,
                controller = canvasController,
                allocateStrokeId = { viewModel.allocateStrokeId() },
                onStrokeCommitted = { viewModel.onStrokeCommitted(it) },
                onStrokesErased = { viewModel.onStrokesErased(it) },
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                onStylusDownChanged = { viewModel.setStylusDown(it) },
                onHoldEraserChanged = { viewModel.setHoldEraserActive(it) },
                onToggleRadialWheel = { anchor -> viewModel.toggleRadialWheelAt(anchor) },
                onHoverCursorChanged = { viewModel.updateHoverCursor(it) },
                onHoverPassCountChanged = { viewModel.updateHoverPassCount(it) },
                onCanvasTransformedChanged = { viewModel.setCanvasTransformed(it) },
                onViewportChanged = { w, h -> viewModel.updateViewportSize(w, h) },
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(modifier = surfaceModifier) {
            if (uiState.isSplitMode) {
                SplitReferenceContainer(
                    node = uiState.node,
                    resolver = resolver,
                    splitFraction = uiState.splitFraction,
                    isSwapped = uiState.isSplitSwapped,
                    guideOpacity = uiState.guideOpacity,
                    onSplitFractionChanged = { viewModel.setSplitFraction(it) },
                    onSwap = { viewModel.swapSplitPane() },
                    canvasContent = inkCanvasContent
                )
            } else {
                inkCanvasContent()
            }
        }

        // 2. Slim 24dp-inset Top Bar
        DraftingTopBar(
            uiState = uiState,
            onExit = exitWithReturnEvent,
            onGuideOpacityChanged = { viewModel.setGuideOpacity(it) },
            onToggleGrayscale = { viewModel.toggleGrayscale() },
            onToggleHorizontalFlip = { viewModel.toggleHorizontalFlip() },
            onToggleLayersPopover = { viewModel.toggleLayersPopover() },
            onToggleCheck = { viewModel.toggleCheckOverlay() },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // 3. Contextual Layers popover (only visible if active lesson uses layers)
        AnimatedVisibility(
            visible = uiState.effectiveLayersVisible && uiState.isLayersPopoverOpen && !uiState.isStylusDown,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 80.dp, end = BezelSafetyMargin)
        ) {
            LayersPopover(
                layers = uiState.layers,
                activeLayerId = uiState.activeLayerId,
                onSelectLayer = { viewModel.selectLayer(it) },
                onToggleVisibility = { viewModel.toggleLayerVisibility(it) },
                onSetOpacity = { id, op -> viewModel.setLayerOpacity(id, op) }
            )
        }

        // 4. Movable, auto-hiding parchment Toolbar (right edge default)
        MovableToolbar(
            uiState = uiState,
            onSelectTool = { viewModel.selectTool(it) },
            onToggleEraser = { viewModel.toggleEraserOrCycleMode() },
            onSelectEraserMode = { viewModel.setEraserMode(it) },
            onSelectColor = { viewModel.selectColor(it) },
            onOpenHsvPicker = { viewModel.setHsvPickerOpen(true) },
            onBrushSizeChanged = { viewModel.setBrushSize(it) },
            onBrushOpacityChanged = { viewModel.setBrushOpacity(it) },
            onUndo = { viewModel.undo() },
            onRedo = { viewModel.redo() },
            onToggleCanvasLock = { viewModel.toggleCanvasLock() },
            onToggleCollapsed = { viewModel.setToolbarCollapsed(!uiState.isToolbarCollapsed) },
            onPersistDock = { edge, fx, fy -> viewModel.persistToolbarDock(edge, fx, fy) }
        )

        // 5. Unobtrusive floating Recenter Pill (visible only when zoomed/rotated/panned)
        AnimatedVisibility(
            visible = uiState.isCanvasTransformed && !uiState.isStylusDown && !uiState.isCheckOverlayVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = BezelSafetyMargin, bottom = BezelSafetyMargin)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CartographerColors.DraftingSheet.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
                shadowElevation = 3.dp,
                onClick = { canvasController.resetView() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CenterFocusStrong,
                        contentDescription = "Recenter canvas",
                        tint = CartographerColors.InkSepia,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Recenter",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 12.sp,
                            color = CartographerColors.InkSepia
                        )
                    )
                }
            }
        }

        // 6. Subtle bottom Retry / Move On pill when Check overlay is active
        AnimatedVisibility(
            visible = uiState.isCheckOverlayVisible && !uiState.isStylusDown,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = BezelSafetyMargin)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val hint = uiState.evaluationResult?.softHint
                if (!hint.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CartographerColors.DraftingSheet.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
                        shadowElevation = 2.dp
                    ) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                color = CartographerColors.InkSepia.copy(alpha = 0.88f)
                            ),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = CartographerColors.DraftingSheet.copy(alpha = 0.97f),
                    border = BorderStroke(1.2.dp, CartographerColors.ParchmentCrease),
                    shadowElevation = 5.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = CartographerColors.ParchmentBase,
                            border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
                            onClick = {
                                canvasController.resetHoverPasses()
                                viewModel.clearSheetForRetry()
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Retry",
                                    tint = CartographerColors.InkSepia,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Retry",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 13.sp,
                                        color = CartographerColors.InkSepia
                                    )
                                )
                            }
                        }

                        if (uiState.totalReps > 1) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                repeat(uiState.totalReps) { idx ->
                                    val filled = idx <= uiState.repIndex
                                    Surface(
                                        shape = CircleShape,
                                        color = if (filled) {
                                            CartographerColors.AccentSage
                                        } else {
                                            CartographerColors.ParchmentCrease.copy(alpha = 0.55f)
                                        },
                                        modifier = Modifier.size(if (idx == uiState.repIndex) 8.dp else 6.dp)
                                    ) {}
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = CartographerColors.AccentSage,
                            onClick = {
                                canvasController.resetHoverPasses()
                                viewModel.advanceStageOrFinish(
                                    captureBossSnapshot = { canvasController.captureCanvasBitmap() },
                                    onExitToMap = onExitToMap
                                )
                            }
                        ) {
                            Text(
                                text = when {
                                    uiState.hasMoreRepsInStage -> "Move On"
                                    uiState.stageIndex < 3 -> "Move On"
                                    else -> "Finish"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    color = CartographerColors.DraftingSheet
                                ),
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // 7. S Pen hover-tap Radial Wheel centered at nib coordinates
        if (uiState.isRadialWheelOpen) {
            RadialWheelOverlay(
                anchorPx = uiState.radialWheelAnchor,
                activeTool = uiState.effectiveTool,
                activeColor = uiState.activeColor,
                activeSize = uiState.brushSize,
                onSelectTool = { viewModel.selectTool(it) },
                onSelectSize = { viewModel.setBrushSize(it) },
                onSelectColor = { viewModel.selectColor(it) },
                onOpenHsvPicker = { viewModel.setHsvPickerOpen(true) },
                onDismiss = { viewModel.dismissRadialWheel() }
            )
        }

        // 8. Expandable parchment HSV Color Picker dialog
        if (uiState.isHsvPickerOpen) {
            HsvColorPickerDialog(
                initialColor = uiState.activeColor,
                onConfirm = { color ->
                    viewModel.selectColor(color)
                    viewModel.setHsvPickerOpen(false)
                },
                onDismiss = { viewModel.setHsvPickerOpen(false) }
            )
        }
    }
}
