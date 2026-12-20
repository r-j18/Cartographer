package com.cartographer.app.ui.canvas

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cartographer.app.AppContainer
import com.cartographer.app.assets.AssetResolver.Keys
import com.cartographer.app.data.LessonNodeSpec
import com.cartographer.app.data.db.NodeProgressEntity
import com.cartographer.app.data.db.PracticeDayEntity
import com.cartographer.app.data.prefs.ToolbarDockEdge
import com.cartographer.app.domain.NodeState
import com.cartographer.app.domain.StageMask
import com.cartographer.app.engine.eval.DrillConfig
import com.cartographer.app.engine.eval.DrillEvaluationInput
import com.cartographer.app.engine.eval.DrillEvaluatorEngine
import com.cartographer.app.engine.eval.DrillGuideFactory
import com.cartographer.app.engine.eval.EvalStroke
import com.cartographer.app.engine.spen.CommittedStroke
import com.cartographer.app.engine.spen.DraftingCommand
import com.cartographer.app.engine.spen.DraftingTool
import com.cartographer.app.engine.spen.DraftingUndoStack
import com.cartographer.app.engine.spen.EraserMode
import com.cartographer.app.engine.spen.HoverCursorState
import com.cartographer.app.ui.map.MapReturnEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

class DraftingViewModel(
    private val container: AppContainer,
    node: LessonNodeSpec,
    initialStageIndex: Int
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DraftingUiState(
            node = node,
            stageIndex = initialStageIndex.coerceIn(0, 3)
        )
    )
    val uiState: StateFlow<DraftingUiState> = _uiState.asStateFlow()

    private val undoStack = DraftingUndoStack<CommittedStroke>(maxHistory = 120)
    private var nextStrokeId = 1L

    private val _strokes = MutableStateFlow<List<CommittedStroke>>(emptyList())
    val strokes: StateFlow<List<CommittedStroke>> = _strokes.asStateFlow()

    private var viewportWidthPx: Float = 1280f
    private var viewportHeightPx: Float = 800f
    private var initialFillFraction: Float = 0f
    private var latestFillFraction: Float = 0f
    private var didSaveAnyProgressThisSession: Boolean = false
    private var bossTimerJob: Job? = null

    // Remember per-tool size and opacity for seamless switching
    private val toolSizes = mutableMapOf<DraftingTool, Float>().apply {
        DraftingTool.entries.forEach { put(it, it.defaultSize) }
    }
    private val toolOpacities = mutableMapOf<DraftingTool, Float>().apply {
        DraftingTool.entries.forEach { put(it, it.defaultOpacity) }
    }

    init {
        viewModelScope.launch {
            val existing = container.database.nodeProgressDao().getById(node.id)
            initialFillFraction = when (existing?.state) {
                NodeState.COMPLETED -> 1f
                NodeState.IN_PROGRESS -> StageMask.fillFraction(existing.stagesClearedMask)
                else -> 0f
            }
            latestFillFraction = initialFillFraction
        }
        viewModelScope.launch {
            container.userPreferences.preferences.collect { prefs ->
                _uiState.update { state ->
                    state.copy(
                        toolbarDockEdge = prefs.toolbarDockEdge,
                        toolbarFloatX = prefs.toolbarFloatX,
                        toolbarFloatY = prefs.toolbarFloatY,
                        hapticsEnabled = prefs.hapticsEnabled,
                        audioEnabled = prefs.audioEnabled,
                        bossTimerEnabled = prefs.bossTimerEnabled
                    )
                }
                syncBossTimerState()
            }
        }
        rebuildActiveGuide()
    }

    fun updateViewportSize(widthPx: Float, heightPx: Float) {
        val safeW = widthPx.coerceAtLeast(320f)
        val safeH = heightPx.coerceAtLeast(320f)
        if (kotlin.math.abs(safeW - viewportWidthPx) > 4f || kotlin.math.abs(safeH - viewportHeightPx) > 4f) {
            viewportWidthPx = safeW
            viewportHeightPx = safeH
            rebuildActiveGuide()
        }
    }

    private fun rebuildActiveGuide() {
        val state = _uiState.value
        val guide = DrillGuideFactory.buildGuide(
            nodeId = state.node.id,
            evaluatorType = state.node.evaluatorType,
            stageIndex = state.stageIndex,
            repIndex = state.repIndex,
            viewportWidth = viewportWidthPx,
            viewportHeight = viewportHeightPx
        )
        _uiState.update { it.copy(activeGuide = guide) }
    }

    private fun syncBossTimerState() {
        val state = _uiState.value
        if (state.isBossStage && state.bossTimerEnabled) {
            if (bossTimerJob?.isActive != true) {
                startBossTimer()
            }
        } else {
            bossTimerJob?.cancel()
            bossTimerJob = null
            if (state.bossSecondsRemaining != null) {
                _uiState.update { it.copy(bossSecondsRemaining = null) }
            }
        }
    }

    private fun startBossTimer() {
        bossTimerJob?.cancel()
        _uiState.update { it.copy(bossSecondsRemaining = DrillConfig.BOSS_OPTIONAL_TIME_LIMIT_SECONDS) }
        bossTimerJob = viewModelScope.launch {
            var remaining = DrillConfig.BOSS_OPTIONAL_TIME_LIMIT_SECONDS
            while (remaining > 0) {
                delay(1000L)
                remaining -= 1
                _uiState.update { it.copy(bossSecondsRemaining = remaining) }
            }
        }
    }

    fun allocateStrokeId(): Long = nextStrokeId++

    fun onStrokeCommitted(stroke: CommittedStroke) {
        val current = _strokes.value
        val updated = current + stroke
        undoStack.record(DraftingCommand.AddItems(listOf(stroke)))
        _strokes.value = updated
        syncHistoryFlags()

        // Auto-reveal subtle comparison overlay after a single-stroke motor drill finishes
        val state = _uiState.value
        if (!stroke.isAreaEraser &&
            state.stageIndex <= 1 &&
            state.node.evaluatorType in AUTO_EVAL_ON_STROKE_TYPES
        ) {
            runEvaluationAndShowOverlay()
        }
    }

    fun onStrokesErased(erasedIds: Set<Long>) {
        if (erasedIds.isEmpty()) return
        val current = _strokes.value
        val removedIndexed = current.mapIndexedNotNull { index, item ->
            if (item.id in erasedIds) index to item else null
        }
        if (removedIndexed.isEmpty()) return
        undoStack.record(DraftingCommand.RemoveItems(removedIndexed))
        _strokes.value = current.filterNot { it.id in erasedIds }
        syncHistoryFlags()
    }

    fun undo() {
        val next = undoStack.undo(_strokes.value) ?: return
        _strokes.value = next
        syncHistoryFlags()
        playTapSfx()
    }

    fun redo() {
        val next = undoStack.redo(_strokes.value) ?: return
        _strokes.value = next
        syncHistoryFlags()
        playTapSfx()
    }

    fun clearSheetForRetry() {
        val current = _strokes.value
        if (current.isNotEmpty()) {
            undoStack.record(DraftingCommand.ReplaceAll(previous = current, next = emptyList()))
            _strokes.value = emptyList()
        }
        _uiState.update { state ->
            val nextBossAttempts = if (state.isBossStage) {
                val incremented = state.bossAttemptsUsed + 1
                if (incremented >= DrillConfig.BOSS_SOFT_RESET_ATTEMPTS) 0 else incremented
            } else {
                0
            }
            state.copy(
                isCheckOverlayVisible = false,
                evaluationResult = null,
                hoverPassCount = 0,
                bossAttemptsUsed = nextBossAttempts
            )
        }
        syncHistoryFlags()
        playTapSfx()
    }

    private fun syncHistoryFlags() {
        _uiState.update {
            it.copy(
                canUndo = undoStack.canUndo,
                canRedo = undoStack.canRedo,
                strokeCount = _strokes.value.size
            )
        }
    }

    fun selectTool(tool: DraftingTool) {
        _uiState.update { state ->
            val newSize = toolSizes[tool] ?: tool.defaultSize
            val newOpacity = toolOpacities[tool] ?: tool.defaultOpacity
            val newEraserMode = when (tool) {
                DraftingTool.AREA_ERASER -> EraserMode.AREA
                DraftingTool.STROKE_ERASER -> EraserMode.STROKE
                else -> state.eraserMode
            }
            state.copy(
                activeTool = tool,
                previousNonEraserTool = if (!tool.isEraser) tool else state.previousNonEraserTool,
                eraserMode = newEraserMode,
                brushSize = newSize,
                brushOpacity = newOpacity,
                isHoldEraserActive = false
            )
        }
        playTapSfx()
    }

    fun toggleEraserOrCycleMode() {
        val state = _uiState.value
        if (state.activeTool.isEraser) {
            val nextMode = if (state.eraserMode == EraserMode.AREA) EraserMode.STROKE else EraserMode.AREA
            selectTool(nextMode.toTool())
        } else {
            selectTool(state.eraserMode.toTool())
        }
    }

    fun setEraserMode(mode: EraserMode) {
        _uiState.update { state ->
            val switchActive = state.activeTool.isEraser
            val nextTool = if (switchActive) mode.toTool() else state.activeTool
            state.copy(
                eraserMode = mode,
                activeTool = nextTool,
                brushSize = if (switchActive) (toolSizes[nextTool] ?: nextTool.defaultSize) else state.brushSize,
                brushOpacity = if (switchActive) (toolOpacities[nextTool] ?: nextTool.defaultOpacity) else state.brushOpacity
            )
        }
    }

    fun setHoldEraserActive(active: Boolean) {
        _uiState.update { state ->
            if (state.isHoldEraserActive == active) state
            else state.copy(isHoldEraserActive = active)
        }
    }

    fun selectColor(color: Color) {
        _uiState.update { state ->
            val nextTool = if (state.activeTool.isEraser) state.previousNonEraserTool else state.activeTool
            state.copy(
                activeColor = color,
                activeTool = nextTool,
                brushSize = toolSizes[nextTool] ?: nextTool.defaultSize,
                brushOpacity = toolOpacities[nextTool] ?: nextTool.defaultOpacity
            )
        }
    }

    fun setBrushSize(size: Float) {
        _uiState.update { state ->
            val tool = state.effectiveTool
            val clamped = size.coerceIn(tool.minSize, tool.maxSize)
            toolSizes[tool] = clamped
            state.copy(brushSize = clamped)
        }
    }

    fun setBrushOpacity(opacity: Float) {
        _uiState.update { state ->
            val tool = state.effectiveTool
            val clamped = opacity.coerceIn(0.08f, 1.0f)
            toolOpacities[tool] = clamped
            state.copy(brushOpacity = clamped)
        }
    }

    fun setGuideOpacity(opacity: Float) {
        _uiState.update { it.copy(guideOpacity = opacity.coerceIn(0f, 1f)) }
    }

    fun toggleGrayscale() {
        _uiState.update { it.copy(isGrayscaleEnabled = !it.isGrayscaleEnabled) }
        playTapSfx()
    }

    fun toggleHorizontalFlip() {
        _uiState.update { it.copy(isHorizontalFlipEnabled = !it.isHorizontalFlipEnabled) }
        playTapSfx()
    }

    fun toggleCanvasLock() {
        _uiState.update { it.copy(isCanvasLocked = !it.isCanvasLocked) }
        playTapSfx()
    }

    fun toggleLayersPopover() {
        _uiState.update { it.copy(isLayersPopoverOpen = !it.isLayersPopoverOpen) }
    }

    fun dismissLayersPopover() {
        _uiState.update { it.copy(isLayersPopoverOpen = false) }
    }

    fun selectLayer(layerId: Int) {
        _uiState.update { it.copy(activeLayerId = layerId) }
    }

    fun toggleLayerVisibility(layerId: Int) {
        _uiState.update { state ->
            state.copy(
                layers = state.layers.map { layer ->
                    if (layer.id == layerId) layer.copy(isVisible = !layer.isVisible) else layer
                }
            )
        }
    }

    fun setLayerOpacity(layerId: Int, opacity: Float) {
        _uiState.update { state ->
            state.copy(
                layers = state.layers.map { layer ->
                    if (layer.id == layerId) layer.copy(opacity = opacity.coerceIn(0.05f, 1f)) else layer
                }
            )
        }
    }

    fun setStylusDown(down: Boolean) {
        _uiState.update {
            if (it.isStylusDown == down) it
            else it.copy(
                isStylusDown = down,
                isRadialWheelOpen = if (down) false else it.isRadialWheelOpen,
                isLayersPopoverOpen = if (down) false else it.isLayersPopoverOpen
            )
        }
    }

    fun updateHoverCursor(cursor: HoverCursorState) {
        _uiState.update { it.copy(hoverCursor = cursor) }
    }

    fun updateHoverPassCount(count: Int) {
        _uiState.update {
            if (it.hoverPassCount == count) it else it.copy(hoverPassCount = count)
        }
    }

    fun setCanvasTransformed(transformed: Boolean) {
        _uiState.update {
            if (it.isCanvasTransformed == transformed) it else it.copy(isCanvasTransformed = transformed)
        }
    }

    fun setToolbarCollapsed(collapsed: Boolean) {
        _uiState.update { it.copy(isToolbarCollapsed = collapsed) }
    }

    fun persistToolbarDock(edge: ToolbarDockEdge, floatX: Float? = null, floatY: Float? = null) {
        _uiState.update { state ->
            state.copy(
                toolbarDockEdge = edge,
                toolbarFloatX = floatX ?: state.toolbarFloatX,
                toolbarFloatY = floatY ?: state.toolbarFloatY
            )
        }
        viewModelScope.launch {
            container.userPreferences.setToolbarDock(edge, floatX, floatY)
        }
    }

    fun toggleRadialWheelAt(anchor: Offset) {
        _uiState.update { state ->
            if (state.isRadialWheelOpen) {
                state.copy(isRadialWheelOpen = false)
            } else {
                state.copy(
                    isRadialWheelOpen = true,
                    radialWheelAnchor = anchor,
                    isLayersPopoverOpen = false
                )
            }
        }
    }

    fun dismissRadialWheel() {
        _uiState.update { if (it.isRadialWheelOpen) it.copy(isRadialWheelOpen = false) else it }
    }

    fun setHsvPickerOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isHsvPickerOpen = open,
                isRadialWheelOpen = if (open) false else it.isRadialWheelOpen
            )
        }
    }

    fun swapSplitPane() {
        _uiState.update { it.copy(isSplitSwapped = !it.isSplitSwapped) }
    }

    fun setSplitFraction(fraction: Float) {
        _uiState.update { it.copy(splitFraction = fraction.coerceIn(0.22f, 0.72f)) }
    }

    fun toggleCheckOverlay() {
        val currentlyVisible = _uiState.value.isCheckOverlayVisible
        if (currentlyVisible) {
            _uiState.update { it.copy(isCheckOverlayVisible = false, evaluationResult = null) }
            playTapSfx()
            return
        }
        runEvaluationAndShowOverlay()
    }

    fun runEvaluationAndShowOverlay() {
        val state = _uiState.value
        val guide = state.activeGuide ?: DrillGuideFactory.buildGuide(
            nodeId = state.node.id,
            evaluatorType = state.node.evaluatorType,
            stageIndex = state.stageIndex,
            repIndex = state.repIndex,
            viewportWidth = viewportWidthPx,
            viewportHeight = viewportHeightPx
        )
        val evalStrokes = _strokes.value.map { EvalStroke(it.samples, it.isAreaEraser) }
        val result = DrillEvaluatorEngine.evaluate(
            DrillEvaluationInput(
                guide = guide,
                strokes = evalStrokes,
                hoverPassCount = state.hoverPassCount
            )
        )
        _uiState.update {
            it.copy(
                activeGuide = guide,
                evaluationResult = result,
                isCheckOverlayVisible = true
            )
        }
        playTapSfx()
    }

    fun buildExitReturnEvent(): MapReturnEvent? {
        if (!didSaveAnyProgressThisSession) return null
        return MapReturnEvent(
            nodeId = _uiState.value.node.id,
            previousFillFraction = initialFillFraction,
            targetFillFraction = latestFillFraction,
            didCompleteNode = latestFillFraction >= 1f
        )
    }

    fun advanceStageOrFinish(
        captureBossSnapshot: () -> Bitmap?,
        onExitToMap: (MapReturnEvent?) -> Unit
    ) {
        val state = _uiState.value
        val currentStage = state.stageIndex

        // Advance within the current stage if more reps remain
        if (state.hasMoreRepsInStage) {
            clearSheetOnly()
            _uiState.update {
                it.copy(
                    repIndex = state.repIndex + 1,
                    isCheckOverlayVisible = false,
                    evaluationResult = null,
                    hoverPassCount = 0
                )
            }
            rebuildActiveGuide()
            return
        }

        // All reps in this stage done — persist stage bitmask
        val clearedBit = stageBitFor(currentStage)
        if (currentStage < 3) {
            viewModelScope.launch {
                persistStageCleared(state.node.id, clearedBit, isBoss = false, snapshotPath = null)
            }
            val nextStage = currentStage + 1
            clearSheetOnly()
            _uiState.update {
                it.copy(
                    stageIndex = nextStage,
                    repIndex = 0,
                    totalReps = DrillConfig.repsFor(it.node.id, nextStage),
                    isCheckOverlayVisible = false,
                    evaluationResult = null,
                    hoverPassCount = 0,
                    bossAttemptsUsed = 0
                )
            }
            rebuildActiveGuide()
            syncBossTimerState()
        } else {
            // Boss stage complete — capture clean PNG snapshot, save to filesDir + Room, return to Map
            bossTimerJob?.cancel()
            val snapshotBitmap = captureBossSnapshot()
            viewModelScope.launch {
                val savedPath = snapshotBitmap?.let { saveBossSnapshotPng(state.node.id, it) }
                persistStageCleared(
                    nodeId = state.node.id,
                    clearedBit = StageMask.BOSS,
                    isBoss = true,
                    snapshotPath = savedPath
                )
                container.assetResolver.playSfx(
                    Keys.SFX_WAX_STAMP,
                    enabled = state.audioEnabled,
                    volume = 0.65f
                )
                onExitToMap(
                    MapReturnEvent(
                        nodeId = state.node.id,
                        previousFillFraction = initialFillFraction,
                        targetFillFraction = 1f,
                        didCompleteNode = true,
                        didSaveBossSnapshot = savedPath != null
                    )
                )
            }
        }
    }

    private fun clearSheetOnly() {
        val current = _strokes.value
        if (current.isNotEmpty()) {
            undoStack.record(DraftingCommand.ReplaceAll(previous = current, next = emptyList()))
            _strokes.value = emptyList()
            syncHistoryFlags()
        }
    }

    private fun stageBitFor(stageIndex: Int): Int = when (stageIndex) {
        0 -> StageMask.GHOST_TRACE
        1 -> StageMask.ANCHOR_ONLY
        2 -> StageMask.SIDE_BY_SIDE
        else -> StageMask.BOSS
    }

    private suspend fun persistStageCleared(
        nodeId: String,
        clearedBit: Int,
        isBoss: Boolean,
        snapshotPath: String?
    ) {
        val nowMs = System.currentTimeMillis()
        val dao = container.database.nodeProgressDao()
        val existing = dao.getById(nodeId)
        val mergedMask = (existing?.stagesClearedMask ?: 0) or clearedBit
        val nextState = when {
            isBoss || existing?.state == NodeState.COMPLETED || (mergedMask == StageMask.ALL_CLEARED) ->
                NodeState.COMPLETED
            else -> NodeState.IN_PROGRESS
        }
        val finalMask = if (nextState == NodeState.COMPLETED && isBoss) StageMask.ALL_CLEARED else mergedMask
        dao.upsert(
            NodeProgressEntity(
                nodeId = nodeId,
                state = nextState,
                stagesClearedMask = finalMask,
                lastPracticedEpochMs = nowMs,
                bossSnapshotPath = snapshotPath ?: existing?.bossSnapshotPath
            )
        )

        val today = LocalDate.now().toEpochDay()
        val practiceDao = container.database.practiceDayDao()
        val existingDay = practiceDao.getByDay(today)
        practiceDao.upsert(
            PracticeDayEntity(
                epochDay = today,
                drillsCompleted = (existingDay?.drillsCompleted ?: 0) + 1,
                lastPracticedEpochMs = nowMs
            )
        )

        latestFillFraction = if (nextState == NodeState.COMPLETED) 1f else StageMask.fillFraction(finalMask)
        didSaveAnyProgressThisSession = true
    }

    private suspend fun saveBossSnapshotPng(nodeId: String, bitmap: Bitmap): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(container.appFilesDir, "boss_snapshots")
                if (!dir.exists()) dir.mkdirs()
                val safeId = nodeId.lowercase().replace('.', '_')
                val outFile = File(dir, "${safeId}_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
                }
                outFile.absolutePath
            }.getOrNull()
        }

    private fun playTapSfx() {
        container.assetResolver.playSfx(Keys.SFX_PAPER_TAP, enabled = _uiState.value.audioEnabled, volume = 0.45f)
    }

    companion object {
        private val AUTO_EVAL_ON_STROKE_TYPES = setOf(
            "HOVER_GHOSTING",
            "POINT_TO_POINT",
            "CURVE_FLOW",
            "TAPERED_STROKES",
            "ELLIPSES_IN_PLANES"
        )
    }

    class Factory(
        private val container: AppContainer,
        private val node: LessonNodeSpec,
        private val initialStageIndex: Int
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DraftingViewModel(container, node, initialStageIndex) as T
        }
    }
}
