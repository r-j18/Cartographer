package com.cartographer.app.ui.map

import android.content.pm.ApplicationInfo
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.assets.AssetResolver.Keys
import com.cartographer.app.data.LessonNodeSpec
import com.cartographer.app.ui.ledger.FieldLedgerSheet
import com.cartographer.app.ui.ledger.SettingsSheet
import com.cartographer.app.ui.theme.CartographerColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Root Opening UI screen: full-bleed zoomable parchment town map with zero clutter,
 * single faint dotted sage guide line, owl mascot, S Pen hover highlight,
 * 2-tap unexplored flow, responsive Field Note Card, 24dp-inset HUD,
 * Field Ledger modal, Settings sheet, and one-time S Pen Check overlay.
 */
@Composable
fun TownMapScreen(
    viewModel: MapViewModel,
    resolver: AssetResolver,
    pendingReturnEvent: MapReturnEvent? = null,
    onConsumeReturnEvent: () -> Unit = {},
    onStartNode: (LessonNodeSpec, Int) -> Unit,
    onOpenHome: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val cameraState = remember { MapCameraState() }
    val coroutineScope = rememberCoroutineScope()
    val cameraAnimJob = remember { arrayOfNulls<Job>(1) }

    // Post-drill return sequence state
    var fillOverrideNodeId by remember { mutableStateOf<String?>(null) }
    var fillOverrideFraction by remember { mutableStateOf<Float?>(null) }
    var holdOwlAtNodeId by remember { mutableStateOf<String?>(null) }
    var guideReplayToken by remember { mutableIntStateOf(0) }

    // Debug-only owl rig overlay toggle (default false)
    val context = LocalContext.current
    val isDebugBuild = remember(context) {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }
    var owlDebugOverlay by remember { mutableStateOf(false) }
    var owlDebugPose by remember { mutableStateOf(OwlDebugPose.LIVE) }

    // Frame launch state once data is ready: 1.2x centered on the Owl mascot's perch
    LaunchedEffect(uiState.isReady, uiState.owlNode?.id) {
        if (!uiState.isReady) return@LaunchedEffect
        val owl = uiState.owlNode
        if (owl != null && pendingReturnEvent == null) {
            cameraState.initializeToIfNeeded(
                targetX = owl.worldX,
                targetY = owl.worldY,
                targetZoom = MapCameraMath.DEFAULT_ZOOM
            )
        }
    }

    fun glideCameraTo(targetX: Float, targetY: Float, targetZoom: Float) {
        cameraAnimJob[0]?.cancel()
        cameraAnimJob[0] = coroutineScope.launch {
            val startX = cameraState.centerX
            val startY = cameraState.centerY
            val startZoom = cameraState.zoom
            val anim = Animatable(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
            ) {
                val t = value
                cameraState.snapTo(
                    targetX = startX + (targetX - startX) * t,
                    targetY = startY + (targetY - startY) * t,
                    targetZoom = startZoom + (targetZoom - startZoom) * t
                )
            }
        }
    }

    // Sequenced post-drill return choreography:
    // 1. Hold camera on the practiced landmark
    // 2. Animate proportional watercolor fill bleed
    // 3. Reveal next single dotted sage guide via PathMeasure
    // 4. Hop/glide the Owl mascot to the new perch & gently frame it
    LaunchedEffect(pendingReturnEvent, uiState.isReady) {
        val event = pendingReturnEvent ?: return@LaunchedEffect
        if (!uiState.isReady) return@LaunchedEffect
        val practicedNode = uiState.nodes.firstOrNull { it.id == event.nodeId }
        if (practicedNode != null) {
            // 1. Hold camera & owl on the practiced landmark
            holdOwlAtNodeId = practicedNode.id
            cameraState.snapTo(
                targetX = practicedNode.worldX,
                targetY = practicedNode.worldY,
                targetZoom = MapCameraMath.DEFAULT_ZOOM
            )
            fillOverrideNodeId = practicedNode.id
            fillOverrideFraction = event.previousFillFraction

            delay(220L)

            // 2. Watercolor fill bleed animation
            val fillAnim = Animatable(event.previousFillFraction)
            resolver.playSfx(Keys.SFX_WATERCOLOR_FILL, enabled = uiState.preferences.audioEnabled, volume = 0.5f)
            fillAnim.animateTo(
                targetValue = event.targetFillFraction,
                animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing)
            ) {
                fillOverrideFraction = value
            }
            fillOverrideNodeId = null
            fillOverrideFraction = null

            // 3. Replay single dotted sage guide PathMeasure animation
            guideReplayToken += 1
            delay(480L)

            // 4. Release Owl to hop/glide to its next recommended perch (read latest StateFlow value)
            holdOwlAtNodeId = null
            val nextOwl = viewModel.uiState.value.owlNode
            if (nextOwl != null && nextOwl.id != practicedNode.id) {
                delay(240L)
                glideCameraTo(nextOwl.worldX, nextOwl.worldY, MapCameraMath.DEFAULT_ZOOM)
            }
        }
        onConsumeReturnEvent()
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Full-bleed 4000 x 4000 interactive map canvas
        TownMapCanvas(
            uiState = uiState,
            cameraState = cameraState,
            resolver = resolver,
            onNodeTapped = { node -> viewModel.onNodeTapped(node) },
            onOpenHome = onOpenHome,
            onBackgroundTapped = { viewModel.onMapBackgroundTapped() },
            onHoveredNodeChanged = { nodeId -> viewModel.onHoveredNodeChanged(nodeId) },
            fillOverrideNodeId = fillOverrideNodeId,
            fillOverrideFraction = fillOverrideFraction,
            holdOwlAtNodeId = holdOwlAtNodeId,
            guideReplayToken = guideReplayToken,
            debugOverlayEnabled = owlDebugOverlay,
            debugPoseOverride = if (owlDebugOverlay) owlDebugPose else OwlDebugPose.LIVE
        )

        // 2. Minimal floating HUD (24dp bezel safety inset)
        MapHud(
            uiState = uiState,
            cameraState = cameraState,
            resolver = resolver,
            onOpenLedger = { viewModel.setLedgerOpen(true) },
            onRecenterOwl = {
                val owl = uiState.owlNode
                if (owl != null) {
                    viewModel.setActiveDistrict(owl.districtId)
                    glideCameraTo(owl.worldX, owl.worldY, MapCameraMath.DEFAULT_ZOOM)
                }
            },
            onOpenSettings = { viewModel.setSettingsOpen(true) },
            onJumpToDistrict = { district ->
                viewModel.setActiveDistrict(district.id)
                val targetZoom = if (district.isTrialEnabled) {
                    MapCameraMath.DEFAULT_ZOOM
                } else {
                    MapCameraMath.OVERVIEW_ZOOM
                }
                glideCameraTo(district.centerX, district.centerY, targetZoom)
            }
        )

        // 3. Responsive Field Note Card (right side panel in landscape, bottom sheet in portrait)
        val selected = uiState.selectedFieldNoteNode
        FieldNoteCard(
            node = selected,
            nodeState = selected?.let { uiState.stateFor(it.id) } ?: com.cartographer.app.domain.NodeState.UNEXPLORED,
            fillFraction = selected?.let { uiState.fillFractionFor(it.id) } ?: 0f,
            stagesClearedMask = selected?.let { uiState.clearedMaskFor(it.id) } ?: 0,
            isPlayable = selected?.let { uiState.isNodePlayable(it) } ?: false,
            resolver = resolver,
            audioEnabled = uiState.preferences.audioEnabled,
            onDismiss = { viewModel.dismissFieldNote() },
            onStart = { node, stageIndex ->
                viewModel.dismissFieldNote()
                onStartNode(node, stageIndex)
            }
        )

        // 4. Field Ledger modal sheet (top-left icon)
        if (uiState.isLedgerOpen) {
            FieldLedgerSheet(
                entries = uiState.ledgerEntries(),
                practiceDays = uiState.practiceDays,
                resolver = resolver,
                onExportSnapshot = { viewModel.exportBossSnapshotToGallery(it) },
                onDismiss = { viewModel.setLedgerOpen(false) }
            )
        }

        // 5. Settings modal sheet (top-right gear icon)
        if (uiState.isSettingsOpen) {
            SettingsSheet(
                preferences = uiState.preferences,
                resolver = resolver,
                onDockEdgeChanged = { viewModel.setToolbarDockEdge(it) },
                onHoverSensitivityChanged = { viewModel.setHoverSensitivity(it) },
                onAudioChanged = { viewModel.setAudioEnabled(it) },
                onHapticsChanged = { viewModel.setHapticsEnabled(it) },
                onBossTimerChanged = { viewModel.setBossTimerEnabled(it) },
                onExportJson = { viewModel.exportProgressJson(it) },
                onImportJson = { viewModel.importProgressJson(it) },
                onOpenSPenCheck = { viewModel.openSPenCheck() },
                onDismiss = { viewModel.setSettingsOpen(false) }
            )
        }

        // 6. One-time skippable parchment S Pen Check overlay on first launch
        if (uiState.showSPenCheckOverlay) {
            SPenCheckOverlay(onDismiss = { viewModel.completeSPenCheck() })
        }

        // 7. Debug-only owl rig calibration overlay toggle & pose cycler (default OFF)
        if (isDebugBuild) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (owlDebugOverlay) Color(0xFFD23232).copy(alpha = 0.88f)
                            else CartographerColors.ParchmentBase.copy(alpha = 0.72f)
                        )
                        .border(1.dp, CartographerColors.InkSepia.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .clickable { owlDebugOverlay = !owlDebugOverlay }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (owlDebugOverlay) "Rig Debug: ON" else "Rig Debug",
                        color = if (owlDebugOverlay) Color.White else CartographerColors.InkSepia,
                        fontSize = 11.sp
                    )
                }
                if (owlDebugOverlay) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(CartographerColors.ParchmentBase.copy(alpha = 0.88f))
                            .border(1.dp, CartographerColors.InkSepia.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable {
                                val values = OwlDebugPose.entries
                                val nextIdx = (owlDebugPose.ordinal + 1) % values.size
                                owlDebugPose = values[nextIdx]
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Pose: ${owlDebugPose.label}",
                            color = CartographerColors.InkSepia,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}
