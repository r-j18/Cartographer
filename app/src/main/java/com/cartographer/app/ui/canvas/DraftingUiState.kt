package com.cartographer.app.ui.canvas

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.cartographer.app.data.LessonNodeSpec
import com.cartographer.app.data.prefs.ToolbarDockEdge
import com.cartographer.app.engine.eval.DrillConfig
import com.cartographer.app.engine.eval.DrillEvaluationResult
import com.cartographer.app.engine.eval.DrillGuideSpec
import com.cartographer.app.engine.spen.DraftingTool
import com.cartographer.app.engine.spen.EraserMode
import com.cartographer.app.engine.spen.HoverCursorState
import com.cartographer.app.ui.theme.CartographerColors

@Immutable
data class DraftingLayer(
    val id: Int,
    val name: String,
    val isVisible: Boolean = true,
    val opacity: Float = 1.0f
)

fun defaultLayersForNode(usesLayers: Boolean): List<DraftingLayer> = if (usesLayers) {
    listOf(
        DraftingLayer(id = 0, name = "Underdrawing", isVisible = true, opacity = 0.7f),
        DraftingLayer(id = 1, name = "Ink", isVisible = true, opacity = 1.0f),
        DraftingLayer(id = 2, name = "Colour", isVisible = true, opacity = 1.0f),
        DraftingLayer(id = 3, name = "Shadow", isVisible = true, opacity = 0.85f)
    )
} else {
    listOf(DraftingLayer(id = 0, name = "Sheet", isVisible = true, opacity = 1.0f))
}

@Immutable
data class DraftingUiState(
    val node: LessonNodeSpec,
    val stageIndex: Int = 0, // 0=Ghost, 1=Anchor, 2=Split, 3=Boss
    val activeTool: DraftingTool = DraftingTool.GRAPHITE_PENCIL,
    val previousNonEraserTool: DraftingTool = DraftingTool.GRAPHITE_PENCIL,
    val eraserMode: EraserMode = EraserMode.AREA,
    val isHoldEraserActive: Boolean = false,
    val activeColor: Color = CartographerColors.InkGraphite,
    val brushSize: Float = DraftingTool.GRAPHITE_PENCIL.defaultSize,
    val brushOpacity: Float = DraftingTool.GRAPHITE_PENCIL.defaultOpacity,
    val guideOpacity: Float = 0.35f,
    val isGrayscaleEnabled: Boolean = false,
    val isHorizontalFlipEnabled: Boolean = false,
    val isCanvasLocked: Boolean = false,
    val layers: List<DraftingLayer> = defaultLayersForNode(node.usesLayers),
    val activeLayerId: Int = 0,
    val isLayersPopoverOpen: Boolean = false,
    val isStylusDown: Boolean = false,
    val hoverCursor: HoverCursorState = HoverCursorState(),
    val hoverPassCount: Int = 0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isCanvasTransformed: Boolean = false,
    val toolbarDockEdge: ToolbarDockEdge = ToolbarDockEdge.RIGHT,
    val toolbarFloatX: Float = 0.85f,
    val toolbarFloatY: Float = 0.5f,
    val isToolbarCollapsed: Boolean = false,
    val isRadialWheelOpen: Boolean = false,
    val radialWheelAnchor: Offset = Offset.Zero,
    val isHsvPickerOpen: Boolean = false,
    val isSplitSwapped: Boolean = false,
    val splitFraction: Float = 0.38f,
    val isCheckOverlayVisible: Boolean = false,
    val repIndex: Int = 0,
    val totalReps: Int = DrillConfig.repsFor(node.id, stageIndex),
    val evaluationResult: DrillEvaluationResult? = null,
    val activeGuide: DrillGuideSpec? = null,
    val bossAttemptsUsed: Int = 0,
    val bossTimerEnabled: Boolean = DrillConfig.BOSS_TIMED_BY_DEFAULT,
    val bossSecondsRemaining: Int? = null,
    val hapticsEnabled: Boolean = true,
    val audioEnabled: Boolean = true,
    val strokeCount: Int = 0
) {
    val isSplitMode: Boolean get() = stageIndex == 2
    val isBossStage: Boolean get() = stageIndex == 3
    val effectiveTool: DraftingTool get() = if (isHoldEraserActive) eraserMode.toTool() else activeTool
    val effectiveLayersVisible: Boolean get() = node.usesLayers
    val hasMoreRepsInStage: Boolean get() = repIndex + 1 < totalReps
    val stagesClearedMaskPreview: Int
        get() = when (stageIndex) {
            0 -> 0
            1 -> 1
            2 -> 3
            else -> 7
        }
}
