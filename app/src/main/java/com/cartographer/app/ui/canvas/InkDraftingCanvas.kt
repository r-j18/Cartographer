package com.cartographer.app.ui.canvas

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RuntimeShader
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.geometry.AffineTransform
import androidx.ink.geometry.Intersection.intersects
import androidx.ink.geometry.MutableSegment
import androidx.ink.geometry.MutableVec
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import androidx.input.motionprediction.MotionEventPredictor
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.engine.eval.DrillConfig
import com.cartographer.app.engine.eval.DrillEvaluationResult
import com.cartographer.app.engine.eval.DrillGuideSpec
import com.cartographer.app.engine.eval.GuideCanvasRenderer
import com.cartographer.app.engine.gestures.FingerGestureDetector
import com.cartographer.app.engine.gestures.FingerGestureListener
import com.cartographer.app.engine.spen.CanvasTransformState
import com.cartographer.app.engine.spen.CommittedStroke
import com.cartographer.app.engine.spen.DraftingBrushFactory
import com.cartographer.app.engine.spen.DraftingTool
import com.cartographer.app.engine.spen.HoverCursorState
import com.cartographer.app.engine.spen.HoverPassTracker
import com.cartographer.app.engine.spen.ProceduralBrushTextureStore
import com.cartographer.app.engine.spen.StylusButtonEffect
import com.cartographer.app.engine.spen.StylusButtonStateMachine
import com.cartographer.app.engine.spen.StylusInputRouter
import com.cartographer.app.engine.spen.StylusSample
import com.cartographer.app.engine.spen.computeHoverRingRadius
import com.cartographer.app.ui.theme.CartographerColors
import com.cartographer.app.ui.theme.ParchmentShaders
import kotlin.math.cos
import kotlin.math.sin

/**
 * Controller exposed to Compose chrome so the Recenter Pill can reset zoom/pan/rotation immediately.
 */
class DraftingCanvasController {
    internal var onResetView: (() -> Unit)? = null
    internal var onResetHoverPasses: (() -> Unit)? = null
    internal var onCaptureBitmap: (() -> Bitmap?)? = null

    fun resetView() {
        onResetView?.invoke()
    }

    fun resetHoverPasses() {
        onResetHoverPasses?.invoke()
    }

    fun captureCanvasBitmap(): Bitmap? = onCaptureBitmap?.invoke()
}

/**
 * Low-latency `androidx.ink` 1.0.0 drafting canvas stack:
 * 1. Cream drafting sheet (`#F7F2E7` AGSL tooth grain shader or `tex_drafting_grain`).
 * 2. Subtle stage guide placeholder (ready for Phase 4 T1–T3 deterministic guides).
 * 3. [DryInkLayerView] rendering committed strokes with per-layer opacity & `DST_OUT` Area Eraser.
 * 4. [InProgressStrokesView] hardware front-buffer wet ink with [MotionEventPredictor].
 * 5. [HoverCursorOverlayView] crisp hairline hover ring + tilt angle vector.
 *
 * Strict palm rejection: ONLY `TOOL_TYPE_STYLUS` emits ink strokes.
 * Multi-touch finger gestures are isolated inside [FingerGestureDetector].
 */
@Composable
fun InkDraftingCanvas(
    uiState: DraftingUiState,
    strokes: List<CommittedStroke>,
    resolver: AssetResolver,
    controller: DraftingCanvasController,
    allocateStrokeId: () -> Long,
    onStrokeCommitted: (CommittedStroke) -> Unit,
    onStrokesErased: (Set<Long>) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onStylusDownChanged: (Boolean) -> Unit,
    onHoldEraserChanged: (Boolean) -> Unit,
    onToggleRadialWheel: (Offset) -> Unit,
    onHoverCursorChanged: (HoverCursorState) -> Unit,
    onHoverPassCountChanged: (Int) -> Unit,
    onCanvasTransformedChanged: (Boolean) -> Unit,
    onViewportChanged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestState by rememberUpdatedState(uiState)
    val latestStrokes by rememberUpdatedState(strokes)
    val latestOnStrokeCommitted by rememberUpdatedState(onStrokeCommitted)
    val latestOnStrokesErased by rememberUpdatedState(onStrokesErased)
    val latestOnUndo by rememberUpdatedState(onUndo)
    val latestOnRedo by rememberUpdatedState(onRedo)
    val latestOnStylusDown by rememberUpdatedState(onStylusDownChanged)
    val latestOnHoldEraser by rememberUpdatedState(onHoldEraserChanged)
    val latestOnRadialWheel by rememberUpdatedState(onToggleRadialWheel)
    val latestOnHoverCursor by rememberUpdatedState(onHoverCursorChanged)
    val latestOnHoverPasses by rememberUpdatedState(onHoverPassCountChanged)
    val latestOnTransformed by rememberUpdatedState(onCanvasTransformedChanged)
    val latestOnViewportChanged by rememberUpdatedState(onViewportChanged)

    val hostRef = remember { arrayOfNulls<DraftingSurfaceContainer>(1) }

    DisposableEffect(controller) {
        controller.onResetView = { hostRef[0]?.resetView() }
        controller.onResetHoverPasses = { hostRef[0]?.resetHoverPasses() }
        controller.onCaptureBitmap = { hostRef[0]?.captureCleanSnapshot() }
        onDispose {
            controller.onResetView = null
            controller.onResetHoverPasses = null
            controller.onCaptureBitmap = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            DraftingSurfaceContainer(
                context = context,
                resolver = resolver,
                callbacks = object : DraftingSurfaceCallbacks {
                    override fun currentState() = latestState
                    override fun currentStrokes() = latestStrokes
                    override fun allocateId() = allocateStrokeId()
                    override fun onStrokeCommitted(stroke: CommittedStroke) = latestOnStrokeCommitted(stroke)
                    override fun onStrokesErased(ids: Set<Long>) = latestOnStrokesErased(ids)
                    override fun onUndo() = latestOnUndo()
                    override fun onRedo() = latestOnRedo()
                    override fun onStylusDownChanged(down: Boolean) = latestOnStylusDown(down)
                    override fun onHoldEraserChanged(active: Boolean) = latestOnHoldEraser(active)
                    override fun onToggleRadialWheel(anchor: Offset) = latestOnRadialWheel(anchor)
                    override fun onHoverCursorChanged(cursor: HoverCursorState) = latestOnHoverCursor(cursor)
                    override fun onHoverPassCountChanged(count: Int) = latestOnHoverPasses(count)
                    override fun onCanvasTransformedChanged(transformed: Boolean) = latestOnTransformed(transformed)
                    override fun onViewportChanged(widthPx: Float, heightPx: Float) = latestOnViewportChanged(widthPx, heightPx)
                }
            ).also { hostRef[0] = it }
        },
        update = { container ->
            container.syncState(uiState, strokes)
        }
    )
}

private interface DraftingSurfaceCallbacks {
    fun currentState(): DraftingUiState
    fun currentStrokes(): List<CommittedStroke>
    fun allocateId(): Long
    fun onStrokeCommitted(stroke: CommittedStroke)
    fun onStrokesErased(ids: Set<Long>)
    fun onUndo()
    fun onRedo()
    fun onStylusDownChanged(down: Boolean)
    fun onHoldEraserChanged(active: Boolean)
    fun onToggleRadialWheel(anchor: Offset)
    fun onHoverCursorChanged(cursor: HoverCursorState)
    fun onHoverPassCountChanged(count: Int)
    fun onCanvasTransformedChanged(transformed: Boolean)
    fun onViewportChanged(widthPx: Float, heightPx: Float)
}

@SuppressLint("ViewConstructor")
private class DraftingSurfaceContainer(
    context: Context,
    resolver: AssetResolver,
    private val callbacks: DraftingSurfaceCallbacks
) : FrameLayout(context) {

    private val textureStore = ProceduralBrushTextureStore()
    private val brushFactory = DraftingBrushFactory()
    private val strokeRenderer = CanvasStrokeRenderer.create(textureStore)
    private val transformState = CanvasTransformState()
    private val buttonStateMachine = StylusButtonStateMachine()
    private val hoverPassTracker = HoverPassTracker(
        minPassDistancePx = DrillConfig.HOVER_MIN_PASS_DISTANCE_PX,
        directionFlipThresholdPx = DrillConfig.HOVER_DIRECTION_FLIP_THRESHOLD_PX
    )
    private val guideRenderer = GuideCanvasRenderer()

    private val sheetView = DraftingSheetBackgroundView(context, resolver, transformState, guideRenderer)
    private val dryInkView = DryInkLayerView(context, strokeRenderer, transformState)
    private val evalOverlayView = EvaluationOverlayView(context, transformState, guideRenderer)
    private val wetInkView = InProgressStrokesView(context).apply {
        textureBitmapStore = textureStore
        rendererFactory = { CanvasStrokeRenderer.create(textureStore) }
        handoffDebounceTimeMs = 120L
    }
    private val hoverCursorView = HoverCursorOverlayView(context, transformState)

    private val motionEventPredictor: MotionEventPredictor = MotionEventPredictor.newInstance(wetInkView)

    private val worldToViewMatrix = Matrix()
    private val identityMatrix = Matrix()

    // Active stylus stroke tracking
    private var activePointerId: Int = -1
    private var activeInProgressId: InProgressStrokeId? = null
    private var activeToolForStroke: DraftingTool = DraftingTool.GRAPHITE_PENCIL
    private var activeLayerForStroke: Int = 0
    private var activeSamples = mutableListOf<StylusSample>()
    private val pendingStrokeMeta = mutableMapOf<InProgressStrokeId, PendingStrokeMeta>()

    // Stroke eraser state
    private var isStrokeErasing = false
    private var lastEraserWorldX = 0f
    private var lastEraserWorldY = 0f
    private val erasedIdsThisDrag = mutableSetOf<Long>()

    private data class PendingStrokeMeta(
        val tool: DraftingTool,
        val layerId: Int,
        val samples: List<StylusSample>
    )

    private val fingerGestureDetector = FingerGestureDetector(
        listener = object : FingerGestureListener {
            override fun onTransformDelta(
                zoomFactor: Float,
                rotationDeltaDegrees: Float,
                panDeltaX: Float,
                panDeltaY: Float,
                focalX: Float,
                focalY: Float
            ) {
                val snap = transformState.applyGesture(
                    zoomFactor = zoomFactor,
                    rotationDeltaDegrees = rotationDeltaDegrees,
                    panDeltaX = panDeltaX,
                    panDeltaY = panDeltaY,
                    focalX = focalX,
                    focalY = focalY
                )
                if (snap.didSnapToCardinal && callbacks.currentState().hapticsEnabled) {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                refreshTransforms()
                callbacks.onCanvasTransformedChanged(transformState.isTransformed)
            }

            override fun onTwoFingerTapUndo() {
                if (callbacks.currentState().hapticsEnabled) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
                callbacks.onUndo()
            }

            override fun onThreeFingerTapRedo() {
                if (callbacks.currentState().hapticsEnabled) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
                callbacks.onRedo()
            }
        }
    )

    private val finishedListener = object : InProgressStrokesFinishedListener {
        override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
            val handedOffIds = strokes.keys.toSet()
            for ((inProgressId, finishedStroke) in strokes) {
                val meta = pendingStrokeMeta.remove(inProgressId) ?: continue
                val committed = CommittedStroke(
                    id = callbacks.allocateId(),
                    stroke = finishedStroke,
                    tool = meta.tool,
                    layerId = meta.layerId,
                    isAreaEraser = meta.tool == DraftingTool.AREA_ERASER,
                    samples = meta.samples
                )
                callbacks.onStrokeCommitted(committed)
            }
            // Remove from wet buffer after dry ink commit callback so there is zero blink frame.
            wetInkView.removeFinishedStrokes(handedOffIds)
        }
    }

    init {
        clipChildren = true
        clipToPadding = true
        setWillNotDraw(true)
        isFocusable = true
        isFocusableInTouchMode = true

        addView(sheetView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(dryInkView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(wetInkView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(evalOverlayView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(hoverCursorView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        wetInkView.addFinishedStrokesListener(finishedListener)
        wetInkView.eagerInit()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val fw = w.toFloat().coerceAtLeast(1f)
        val fh = h.toFloat().coerceAtLeast(1f)
        transformState.viewportWidth = fw
        transformState.viewportHeight = fh
        callbacks.onViewportChanged(fw, fh)
        refreshTransforms()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    override fun onDetachedFromWindow() {
        wetInkView.removeFinishedStrokesListener(finishedListener)
        super.onDetachedFromWindow()
    }

    fun syncState(state: DraftingUiState, strokes: List<CommittedStroke>) {
        if (transformState.isFlippedHorizontal != state.isHorizontalFlipEnabled) {
            transformState.setHorizontalFlip(state.isHorizontalFlipEnabled)
            refreshTransforms()
        }
        sheetView.updateGuide(
            guideOpacity = state.guideOpacity,
            stageIndex = state.stageIndex,
            guide = state.activeGuide
        )
        evalOverlayView.updateOverlay(
            visible = state.isCheckOverlayVisible,
            guide = state.activeGuide,
            result = state.evaluationResult
        )
        dryInkView.updateContent(
            strokes = strokes,
            layers = state.layers
        )
        hoverCursorView.updateStyle(
            cursor = state.hoverCursor,
            brushSize = state.brushSize,
            isEraser = state.effectiveTool.isEraser,
            colorArgb = state.activeColor.toArgb()
        )
    }

    /**
     * Renders a clean Boss snapshot bitmap (cream drafting sheet + committed dry ink strokes,
     * with no UI chrome, hover ring, or evaluation guide overlay).
     */
    fun captureCleanSnapshot(): Bitmap? {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return null
        return runCatching {
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(CartographerColors.DraftingSheet.toArgb())
            dryInkView.draw(canvas)
            bitmap
        }.getOrNull()
    }

    fun resetView() {
        transformState.resetView()
        refreshTransforms()
        callbacks.onCanvasTransformedChanged(false)
    }

    fun resetHoverPasses() {
        hoverPassTracker.reset()
        callbacks.onHoverPassCountChanged(0)
    }

    private fun refreshTransforms() {
        transformState.buildWorldToViewMatrix(worldToViewMatrix)
        sheetView.invalidate()
        dryInkView.invalidate()
        evalOverlayView.invalidate()
        hoverCursorView.invalidate()
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val stylusIndex = StylusInputRouter.findStylusPointerIndex(event)
        if (stylusIndex < 0) {
            if (event.actionMasked == MotionEvent.ACTION_HOVER_EXIT) {
                handleHoverExit()
            }
            return super.onHoverEvent(event)
        }

        val x = event.getX(stylusIndex)
        val y = event.getY(stylusIndex)
        val tilt = event.getAxisValue(MotionEvent.AXIS_TILT, stylusIndex)
        val orientation = event.getAxisValue(MotionEvent.AXIS_ORIENTATION, stylusIndex)
        val distance = event.getAxisValue(MotionEvent.AXIS_DISTANCE, stylusIndex)
        val buttonPressed = StylusInputRouter.hasPrimaryButton(event.buttonState)

        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER,
            MotionEvent.ACTION_HOVER_MOVE -> {
                val (wx, wy) = transformState.screenToWorld(x, y)
                hoverPassTracker.recordHoverPoint(wx, wy, distance)
                callbacks.onHoverPassCountChanged(hoverPassTracker.passCount)

                val effect = buttonStateMachine.onHoverEvent(buttonPressed, x, y, event.eventTime)
                applyButtonEffect(effect)

                val cursor = HoverCursorState(
                    isVisible = true,
                    screenX = x,
                    screenY = y,
                    tiltRadians = tilt,
                    orientationRadians = orientation,
                    distance = distance,
                    isSideButtonPressed = buttonPressed
                )
                hoverCursorView.updateCursor(cursor)
                callbacks.onHoverCursorChanged(cursor)
                return true
            }

            MotionEvent.ACTION_HOVER_EXIT -> {
                handleHoverExit()
                return true
            }
        }
        return super.onHoverEvent(event)
    }

    private fun handleHoverExit() {
        val effect = buttonStateMachine.onHoverExit()
        applyButtonEffect(effect)
        val hidden = HoverCursorState(isVisible = false)
        hoverCursorView.updateCursor(hidden)
        callbacks.onHoverCursorChanged(hidden)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val stylusIndex = StylusInputRouter.findStylusPointerIndex(event)

        // Route stylus strictly to ink/eraser; route fingers strictly to multi-touch detector.
        if (stylusIndex >= 0) {
            return handleStylusTouchEvent(event, stylusIndex)
        } else {
            // Strict palm rejection: never emit ink from finger/palm events.
            fingerGestureDetector.onTouchEvent(event, callbacks.currentState().isCanvasLocked)
            return true
        }
    }

    private fun handleStylusTouchEvent(event: MotionEvent, stylusIndex: Int): Boolean {
        val action = event.actionMasked
        val pointerId = event.getPointerId(stylusIndex)
        val buttonPressed = StylusInputRouter.hasPrimaryButton(event.buttonState)

        // Hide hover cursor while nib is touching glass
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            hoverCursorView.updateCursor(HoverCursorState(isVisible = false))
            callbacks.onHoverCursorChanged(HoverCursorState(isVisible = false))
            callbacks.onStylusDownChanged(true)

            val effect = buttonStateMachine.onStylusDown(buttonPressed)
            applyButtonEffect(effect)

            val state = callbacks.currentState()
            val effectiveTool = if (buttonStateMachine.isUsingHoldEraser) {
                state.eraserMode.toTool()
            } else {
                state.activeTool
            }

            activePointerId = pointerId
            activeToolForStroke = effectiveTool
            activeLayerForStroke = state.activeLayerId

            if (effectiveTool == DraftingTool.STROKE_ERASER) {
                isStrokeErasing = true
                erasedIdsThisDrag.clear()
                val (wx, wy) = transformState.screenToWorld(event.getX(stylusIndex), event.getY(stylusIndex))
                lastEraserWorldX = wx
                lastEraserWorldY = wy
                hitTestStrokeEraser(wx, wy, wx, wy)
            } else {
                isStrokeErasing = false
                motionEventPredictor.record(event)
                activeSamples = StylusInputRouter.extractSamples(
                    event = event,
                    pointerIndex = stylusIndex,
                    transformPoint = { sx, sy -> transformState.screenToWorld(sx, sy) }
                ).toMutableList()

                transformState.buildWorldToViewMatrix(worldToViewMatrix)
                // Scale brush size gently into sheet-world coordinates so zooming in gives crisp fine detail.
                val worldBrushSize = (state.brushSize / transformState.zoom.coerceAtLeast(0.5f))
                val brush = brushFactory.createBrush(
                    tool = effectiveTool,
                    colorArgb = state.activeColor.toArgb(),
                    size = worldBrushSize,
                    opacity = state.brushOpacity
                )
                activeInProgressId = wetInkView.startStroke(
                    event = event,
                    pointerId = pointerId,
                    brush = brush,
                    motionEventToWorldTransform = identityMatrix,
                    strokeToWorldTransform = worldToViewMatrix
                )
            }
            return true
        }

        if (pointerId != activePointerId) {
            return true
        }

        when (action) {
            MotionEvent.ACTION_MOVE -> {
                buttonStateMachine.onStylusMove(buttonPressed)
                if (isStrokeErasing) {
                    for (h in 0 until event.historySize) {
                        val (hx, hy) = transformState.screenToWorld(
                            event.getHistoricalX(stylusIndex, h),
                            event.getHistoricalY(stylusIndex, h)
                        )
                        hitTestStrokeEraser(lastEraserWorldX, lastEraserWorldY, hx, hy)
                        lastEraserWorldX = hx
                        lastEraserWorldY = hy
                    }
                    val (wx, wy) = transformState.screenToWorld(event.getX(stylusIndex), event.getY(stylusIndex))
                    hitTestStrokeEraser(lastEraserWorldX, lastEraserWorldY, wx, wy)
                    lastEraserWorldX = wx
                    lastEraserWorldY = wy
                } else {
                    val strokeId = activeInProgressId ?: return true
                    motionEventPredictor.record(event)
                    val predicted = motionEventPredictor.predict()
                    try {
                        wetInkView.addToStroke(event, pointerId, strokeId, predicted)
                    } finally {
                        predicted?.recycle()
                    }
                    activeSamples.addAll(
                        StylusInputRouter.extractSamples(
                            event = event,
                            pointerIndex = stylusIndex,
                            transformPoint = { sx, sy -> transformState.screenToWorld(sx, sy) }
                        )
                    )
                }
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_UP -> {
                if (isStrokeErasing) {
                    if (erasedIdsThisDrag.isNotEmpty()) {
                        callbacks.onStrokesErased(erasedIdsThisDrag.toSet())
                        erasedIdsThisDrag.clear()
                    }
                    isStrokeErasing = false
                } else {
                    val strokeId = activeInProgressId
                    if (strokeId != null) {
                        activeSamples.addAll(
                            StylusInputRouter.extractSamples(
                                event = event,
                                pointerIndex = stylusIndex,
                                transformPoint = { sx, sy -> transformState.screenToWorld(sx, sy) }
                            )
                        )
                        pendingStrokeMeta[strokeId] = PendingStrokeMeta(
                            tool = activeToolForStroke,
                            layerId = activeLayerForStroke,
                            samples = activeSamples.toList()
                        )
                        wetInkView.finishStroke(event, pointerId, strokeId)
                    }
                    activeInProgressId = null
                    activeSamples = mutableListOf()
                }
                activePointerId = -1
                callbacks.onStylusDownChanged(false)
                val effect = buttonStateMachine.onStylusUp(buttonPressed)
                applyButtonEffect(effect)
            }

            MotionEvent.ACTION_CANCEL -> {
                val strokeId = activeInProgressId
                if (strokeId != null) {
                    wetInkView.cancelStroke(strokeId, event)
                    pendingStrokeMeta.remove(strokeId)
                    activeInProgressId = null
                }
                isStrokeErasing = false
                erasedIdsThisDrag.clear()
                activePointerId = -1
                callbacks.onStylusDownChanged(false)
                val effect = buttonStateMachine.onStylusUp(false)
                applyButtonEffect(effect)
            }
        }
        return true
    }

    private fun applyButtonEffect(effect: StylusButtonEffect) {
        when (effect) {
            StylusButtonEffect.None -> Unit
            StylusButtonEffect.EnterHoldEraser -> callbacks.onHoldEraserChanged(true)
            StylusButtonEffect.ExitHoldEraser -> callbacks.onHoldEraserChanged(false)
            is StylusButtonEffect.ToggleRadialWheel -> {
                if (callbacks.currentState().hapticsEnabled) {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                callbacks.onToggleRadialWheel(Offset(effect.x, effect.y))
            }
        }
    }

    private fun hitTestStrokeEraser(x0: Float, y0: Float, x1: Float, y1: Float) {
        val segment = MutableSegment(MutableVec(x0, y0), MutableVec(x1, y1))
        val activeLayer = callbacks.currentState().activeLayerId
        val visibleLayers = callbacks.currentState().layers.filter { it.isVisible }.map { it.id }.toSet()
        val usesLayers = callbacks.currentState().effectiveLayersVisible

        val hits = callbacks.currentStrokes().filter { item ->
            if (item.id in erasedIdsThisDrag || item.isAreaEraser) return@filter false
            if (usesLayers && (item.layerId != activeLayer || item.layerId !in visibleLayers)) return@filter false
            item.stroke.shape.intersects(segment, AffineTransform.IDENTITY)
        }
        if (hits.isNotEmpty()) {
            hits.forEach { erasedIdsThisDrag.add(it.id) }
            if (callbacks.currentState().hapticsEnabled) {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            // Instant visual preview removal happens once the drag commits via onStrokesErased,
            // or immediately per-hit for responsive feel:
            callbacks.onStrokesErased(hits.map { it.id }.toSet())
        }
    }
}

/**
 * Clean cream drafting paper surface (`#F7F2E7`) with faint procedural AGSL tooth grain
 * (or `tex_drafting_grain` when dropped into `res/drawable-nodpi/`) plus deterministic
 * T1–T3 construction guides rendered via [GuideCanvasRenderer].
 */
@SuppressLint("ViewConstructor")
private class DraftingSheetBackgroundView(
    context: Context,
    resolver: AssetResolver,
    private val transformState: CanvasTransformState,
    private val guideRenderer: GuideCanvasRenderer
) : View(context) {

    private val sheetShader: RuntimeShader = ParchmentShaders.createDraftingSheetShader()
    private val grainTileShader: BitmapShader? = ParchmentShaders.loadDraftingGrainTileShader(resolver)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tileMatrix = Matrix()
    private val frameBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        color = CartographerColors.ParchmentCrease.toArgb()
    }
    private val worldToView = Matrix()

    private var guideOpacity: Float = 0.35f
    private var stageIndex: Int = 0
    private var activeGuide: DrillGuideSpec? = null

    fun updateGuide(guideOpacity: Float, stageIndex: Int, guide: DrillGuideSpec?) {
        if (this.guideOpacity != guideOpacity || this.stageIndex != stageIndex || this.activeGuide !== guide) {
            this.guideOpacity = guideOpacity
            this.stageIndex = stageIndex
            this.activeGuide = guide
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()

        // World-pinned grain background
        val hasTile = grainTileShader != null
        if (hasTile && grainTileShader != null) {
            tileMatrix.reset()
            tileMatrix.postScale(transformState.zoom, transformState.zoom)
            tileMatrix.postTranslate(transformState.panX, transformState.panY)
            grainTileShader.setLocalMatrix(tileMatrix)
            bgPaint.shader = grainTileShader
            canvas.drawRect(0f, 0f, w, h, bgPaint)
        } else {
            ParchmentShaders.configureDraftingSheetShader(
                shader = sheetShader,
                offsetX = -transformState.panX,
                offsetY = -transformState.panY,
                zoom = transformState.zoom,
                hasGrainTile = false
            )
            bgPaint.shader = sheetShader
            canvas.drawRect(0f, 0f, w, h, bgPaint)
        }

        // Subtle sheet framing margin in world coords
        transformState.buildWorldToViewMatrix(worldToView)
        canvas.save()
        canvas.concat(worldToView)

        val insetX = w * 0.08f
        val insetY = h * 0.12f
        frameBorderPaint.alpha = 110
        canvas.drawRect(insetX, insetY, w - insetX, h - insetY, frameBorderPaint)

        // Real T1–T3 construction guides (Stage 0 Ghost / Stage 1 Anchor)
        val guide = activeGuide
        if (guide != null) {
            guideRenderer.drawBackgroundGuide(
                canvas = canvas,
                guide = guide,
                stageIndex = stageIndex,
                guideOpacity = guideOpacity
            )
        }

        canvas.restore()
    }
}

/**
 * Calm fade-in overlay positioned *above* dry ink strokes so Check comparison renders the
 * ideal `AccentSage` (`#5A7562`) guide with whisper-soft `AccentSienna` (`#A14A36`) drift cues.
 */
@SuppressLint("ViewConstructor")
private class EvaluationOverlayView(
    context: Context,
    private val transformState: CanvasTransformState,
    private val guideRenderer: GuideCanvasRenderer
) : View(context) {

    private var activeGuide: DrillGuideSpec? = null
    private var evaluationResult: DrillEvaluationResult? = null
    private var targetVisible: Boolean = false
    private var revealAlpha: Float = 0f
    private var animator: ValueAnimator? = null
    private val worldToView = Matrix()

    fun updateOverlay(visible: Boolean, guide: DrillGuideSpec?, result: DrillEvaluationResult?) {
        val guideChanged = activeGuide !== guide || evaluationResult !== result
        activeGuide = guide
        evaluationResult = result

        if (targetVisible != visible) {
            targetVisible = visible
            animator?.cancel()
            val end = if (visible) 1f else 0f
            animator = ValueAnimator.ofFloat(revealAlpha, end).apply {
                duration = if (visible) 320L else 180L
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    revealAlpha = anim.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else if (guideChanged && revealAlpha > 0.01f) {
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val guide = activeGuide ?: return
        if (revealAlpha <= 0.01f) return

        transformState.buildWorldToViewMatrix(worldToView)
        canvas.save()
        canvas.concat(worldToView)
        guideRenderer.drawComparisonOverlay(
            canvas = canvas,
            guide = guide,
            result = evaluationResult,
            revealAlpha = revealAlpha
        )
        canvas.restore()
    }
}

/**
 * Renders committed dry `androidx.ink` strokes organized by layer, using `DST_OUT` compositing
 * for Area Eraser strokes so the cream drafting sheet tooth grain stays intact beneath.
 */
@SuppressLint("ViewConstructor")
private class DryInkLayerView(
    context: Context,
    private val renderer: CanvasStrokeRenderer,
    private val transformState: CanvasTransformState
) : View(context) {

    private var strokes: List<CommittedStroke> = emptyList()
    private var layers: List<DraftingLayer> = emptyList()

    private val worldToView = Matrix()
    private val layerAlphaPaint = Paint()
    private val eraserSaveLayerPaint = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }

    fun updateContent(strokes: List<CommittedStroke>, layers: List<DraftingLayer>) {
        if (this.strokes !== strokes || this.layers != layers) {
            this.strokes = strokes
            this.layers = layers
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (strokes.isEmpty()) return

        transformState.buildWorldToViewMatrix(worldToView)
        val w = width.toFloat()
        val h = height.toFloat()

        val layerList = if (layers.isEmpty()) {
            listOf(DraftingLayer(id = 0, name = "Sheet"))
        } else {
            layers
        }

        for (layer in layerList) {
            if (!layer.isVisible) continue
            val layerStrokes = strokes.filter { it.layerId == layer.id }
            if (layerStrokes.isEmpty()) continue

            layerAlphaPaint.alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).toInt()
            val layerSave = canvas.saveLayer(0f, 0f, w, h, layerAlphaPaint)

            var i = 0
            while (i < layerStrokes.size) {
                val item = layerStrokes[i]
                if (!item.isAreaEraser) {
                    renderer.draw(canvas, item.stroke, worldToView)
                    i++
                } else {
                    // Batch consecutive Area Eraser strokes inside one DST_OUT layer.
                    val eraseSave = canvas.saveLayer(0f, 0f, w, h, eraserSaveLayerPaint)
                    while (i < layerStrokes.size && layerStrokes[i].isAreaEraser) {
                        renderer.draw(canvas, layerStrokes[i].stroke, worldToView)
                        i++
                    }
                    canvas.restoreToCount(eraseSave)
                }
            }

            canvas.restoreToCount(layerSave)
        }
    }
}

/**
 * Hairline S Pen hover cursor (`ACTION_HOVER_MOVE`) showing brush diameter + tilt angle vector
 * above the glass without any text popups or clutter.
 */
@SuppressLint("ViewConstructor")
private class HoverCursorOverlayView(
    context: Context,
    private val transformState: CanvasTransformState
) : View(context) {

    private var cursor = HoverCursorState()
    private var brushSize = 6f
    private var isEraser = false
    private var colorArgb = CartographerColors.InkGraphite.toArgb()

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tiltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f
        strokeCap = Paint.Cap.ROUND
    }

    fun updateStyle(cursor: HoverCursorState, brushSize: Float, isEraser: Boolean, colorArgb: Int) {
        this.cursor = cursor
        this.brushSize = brushSize
        this.isEraser = isEraser
        this.colorArgb = colorArgb
        invalidate()
    }

    fun updateCursor(cursor: HoverCursorState) {
        this.cursor = cursor
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!cursor.isVisible) return

        val radius = computeHoverRingRadius(brushSize, 1f, cursor.tiltRadians)
        val cx = cursor.screenX
        val cy = cursor.screenY

        val baseColor = when {
            isEraser -> CartographerColors.AccentSienna.toArgb()
            cursor.isSideButtonPressed -> CartographerColors.AccentSienna.toArgb()
            else -> CartographerColors.InkSepia.toArgb()
        }

        ringPaint.color = baseColor
        ringPaint.alpha = if (cursor.isSideButtonPressed) 205 else 145
        canvas.drawCircle(cx, cy, radius, ringPaint)

        // Inner nib pinpoint
        dotPaint.color = if (isEraser) CartographerColors.AccentSienna.toArgb() else colorArgb
        dotPaint.alpha = 180
        canvas.drawCircle(cx, cy, 2.2f, dotPaint)

        // Subtle tilt vector indicator showing S Pen barrel lean direction & magnitude
        val tiltNorm = (cursor.tiltRadians / 1.25f).coerceIn(0f, 1f)
        if (tiltNorm > 0.14f) {
            val indicatorLen = radius + 6f + tiltNorm * 14f
            val angle = cursor.orientationRadians - (Math.PI / 2.0).toFloat()
            val tx = cx + cos(angle) * indicatorLen
            val ty = cy + sin(angle) * indicatorLen
            val sx = cx + cos(angle) * (radius + 2f)
            val sy = cy + sin(angle) * (radius + 2f)
            tiltPaint.color = CartographerColors.AccentSage.toArgb()
            tiltPaint.alpha = (tiltNorm * 190f).toInt().coerceIn(50, 195)
            canvas.drawLine(sx, sy, tx, ty, tiltPaint)
        }
    }
}
