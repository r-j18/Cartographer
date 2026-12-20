package com.cartographer.app.ui.map

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.assets.AssetResolver.Keys
import com.cartographer.app.assets.LandmarkAssetRegistry
import com.cartographer.app.data.DistrictSpec
import com.cartographer.app.ui.theme.BezelSafetyMargin
import com.cartographer.app.ui.theme.CartographerColors
import com.cartographer.app.ui.theme.LocalCartographerFonts
import kotlin.math.roundToInt

/**
 * Minimal floating HUD for TownMapScreen.
 *
 * Hard UX invariants:
 * - Every interactive control stays inset at least `24dp` (`BezelSafetyMargin`).
 * - Zero visible XP, streaks, or percentage numbers by default.
 * - Percentages appear ONLY inside the top-right Pencil Progress Peek popover.
 * - Quiet *"Landmark unexplored"* cue appears inline only after the 1st tap on an unexplored node.
 */
@Composable
fun MapHud(
    uiState: TownMapUiState,
    cameraState: MapCameraState,
    resolver: AssetResolver,
    onOpenLedger: () -> Unit,
    onToggleProgressPeek: () -> Unit,
    onSelectPeekMode: (ProgressPeekMode) -> Unit,
    onRecenterOwl: () -> Unit,
    onOpenSettings: () -> Unit,
    onJumpToDistrict: (DistrictSpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val density = LocalDensity.current

    // Exclude "capstones" from main 6-pill jump bar (Hub + 5 districts) per Spec §4
    val jumpDistricts = uiState.districts.filter { it.id != "capstones" }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(BezelSafetyMargin)
    ) {
        val innerWidthPx = with(density) { maxWidth.toPx() }
        val innerHeightPx = with(density) { maxHeight.toPx() }
        val insetPx = with(density) { BezelSafetyMargin.toPx() }

        // Top-Left: Field Ledger stitched-notebook icon
        HudIconButton(
            resolver = resolver,
            iconKey = Keys.IC_LEDGER_BOOK,
            contentDescription = "Field Ledger",
            tint = CartographerColors.InkSepia,
            onClick = {
                resolver.playSfx(Keys.SFX_PAPER_TAP, enabled = uiState.preferences.audioEnabled)
                onOpenLedger()
            },
            modifier = Modifier.align(Alignment.TopStart)
        )

        // Top-Right: Utility Trio (Pencil Progress Peek, Recenter Compass, Settings Gear)
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HudIconButton(
                    resolver = resolver,
                    iconKey = Keys.IC_PENCIL_PEEK,
                    contentDescription = "Progress Peek",
                    isActive = uiState.isProgressPeekOpen,
                    tint = if (uiState.isProgressPeekOpen) CartographerColors.AccentSage else CartographerColors.InkSepia,
                    onClick = {
                        resolver.playSfx(Keys.SFX_PAPER_TAP, enabled = uiState.preferences.audioEnabled)
                        onToggleProgressPeek()
                    }
                )
                HudIconButton(
                    resolver = resolver,
                    iconKey = Keys.IC_COMPASS_RECENTER,
                    contentDescription = "Recenter on Owl",
                    tint = CartographerColors.InkSepia,
                    onClick = {
                        resolver.playSfx(Keys.SFX_PENCIL_TICK, enabled = uiState.preferences.audioEnabled)
                        onRecenterOwl()
                    }
                )
                HudIconButton(
                    resolver = resolver,
                    iconKey = Keys.IC_SETTINGS_GEAR,
                    contentDescription = "Settings",
                    tint = CartographerColors.InkSepia,
                    onClick = {
                        resolver.playSfx(Keys.SFX_PAPER_TAP, enabled = uiState.preferences.audioEnabled)
                        onOpenSettings()
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Hidden Progress Peek Popover (ONLY place percentages appear!)
            AnimatedVisibility(
                visible = uiState.isProgressPeekOpen,
                enter = fadeIn() + scaleIn(initialScale = 0.94f),
                exit = fadeOut() + scaleOut(targetScale = 0.94f)
            ) {
                ProgressPeekPopover(
                    unitId = uiState.currentUnitId,
                    unitPercent = uiState.currentUnitPercent,
                    totalPercent = uiState.totalProgressPercent,
                    mode = uiState.progressPeekMode,
                    onModeSelected = onSelectPeekMode
                )
            }
        }

        // Inline quiet cue after 1st tap on an UNEXPLORED landmark
        val cueNode = uiState.unexploredCueNodeId?.let { id ->
            uiState.nodes.firstOrNull { it.id == id }
        }
        AnimatedVisibility(
            visible = cueNode != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            if (cueNode != null) {
                val screenPos = cameraState.worldToScreen(Offset(cueNode.worldX, cueNode.worldY))
                val approxHalfW = with(density) { 86.dp.toPx() }
                val offsetY = with(density) { 58.dp.toPx() }
                val targetX = (screenPos.x - insetPx - approxHalfW)
                    .coerceIn(0f, (innerWidthPx - approxHalfW * 2f).coerceAtLeast(0f))
                val targetY = (screenPos.y - insetPx - offsetY)
                    .coerceIn(with(density) { 56.dp.toPx() }, (innerHeightPx - with(density) { 96.dp.toPx() }).coerceAtLeast(56f))

                Box(
                    modifier = Modifier.offset {
                        IntOffset(targetX.roundToInt(), targetY.roundToInt())
                    }
                ) {
                    Surface(
                        color = CartographerColors.ParchmentElevated.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
                        shadowElevation = 2.dp
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "Landmark unexplored",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontStyle = FontStyle.Italic,
                                    color = CartographerColors.InkSepia
                                )
                            )
                            Text(
                                text = "Tap again to inspect",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = LocalCartographerFonts.current.serif,
                                    color = CartographerColors.PencilFaint,
                                    fontSize = 10.sp
                                )
                            )
                        }
                    }
                }
            }
        }

        // Transient status whisper (export/import feedback or Phase 3 notice)
        AnimatedVisibility(
            visible = uiState.statusMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp)
        ) {
            Surface(
                color = CartographerColors.ParchmentElevated.copy(alpha = 0.96f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
                shadowElevation = 2.dp
            ) {
                Text(
                    text = uiState.statusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = CartographerColors.InkSepia,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // Bottom-Center: Minimal District Jump Bar (Hub + 5 districts)
        AnimatedVisibility(
            visible = uiState.selectedFieldNoteNode == null || isLandscape,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            DistrictJumpBar(
                districts = jumpDistricts,
                activeDistrictId = uiState.activeDistrictId,
                isLandscape = isLandscape,
                onJumpToDistrict = { district ->
                    resolver.playSfx(Keys.SFX_PAPER_TAP, enabled = uiState.preferences.audioEnabled, volume = 0.5f)
                    onJumpToDistrict(district)
                }
            )
        }
    }
}

@Composable
private fun HudIconButton(
    resolver: AssetResolver,
    iconKey: String,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isActive) {
            CartographerColors.DraftingSheet
        } else {
            CartographerColors.ParchmentElevated.copy(alpha = 0.92f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) CartographerColors.AccentSage else CartographerColors.ParchmentCrease
        ),
        shadowElevation = 2.dp,
        modifier = modifier.size(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = LandmarkAssetRegistry.iconPainter(resolver, iconKey),
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun ProgressPeekPopover(
    unitId: String,
    unitPercent: Int,
    totalPercent: Int,
    mode: ProgressPeekMode,
    onModeSelected: (ProgressPeekMode) -> Unit
) {
    val fonts = LocalCartographerFonts.current
    val shownPercent = when (mode) {
        ProgressPeekMode.CURRENT_UNIT -> unitPercent
        ProgressPeekMode.TOTAL_PROGRESS -> totalPercent
    }
    val subtitle = when (mode) {
        ProgressPeekMode.CURRENT_UNIT -> "Unit $unitId · Basics Courtyard"
        ProgressPeekMode.TOTAL_PROGRESS -> "Total Trial Progress"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CartographerColors.DraftingSheet.copy(alpha = 0.98f),
        border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
        shadowElevation = 4.dp,
        modifier = Modifier.width(236.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Segmented toggle: Current Unit vs Total Progress
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CartographerColors.ParchmentBase)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PeekToggleChip(
                    label = "Current Unit",
                    selected = mode == ProgressPeekMode.CURRENT_UNIT,
                    onClick = { onModeSelected(ProgressPeekMode.CURRENT_UNIT) },
                    modifier = Modifier.weight(1f)
                )
                PeekToggleChip(
                    label = "Total",
                    selected = mode == ProgressPeekMode.TOTAL_PROGRESS,
                    onClick = { onModeSelected(ProgressPeekMode.TOTAL_PROGRESS) },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = CartographerColors.PencilFaint,
                        fontStyle = FontStyle.Italic
                    )
                )
                Text(
                    text = "$shownPercent%",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = fonts.mono,
                        fontWeight = FontWeight.Normal,
                        color = CartographerColors.InkSepia
                    )
                )
            }

            LinearProgressIndicator(
                progress = { shownPercent / 100f },
                color = CartographerColors.AccentSage,
                trackColor = CartographerColors.ParchmentCrease.copy(alpha = 0.6f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }
    }
}

@Composable
private fun PeekToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) CartographerColors.DraftingSheet else androidx.compose.ui.graphics.Color.Transparent,
        border = if (selected) BorderStroke(1.dp, CartographerColors.ParchmentCrease) else null,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.sp,
                    color = if (selected) CartographerColors.InkSepia else CartographerColors.PencilFaint
                )
            )
        }
    }
}

@Composable
private fun DistrictJumpBar(
    districts: List<DistrictSpec>,
    activeDistrictId: String,
    isLandscape: Boolean,
    onJumpToDistrict: (DistrictSpec) -> Unit
) {
    val rowModifier = if (isLandscape) {
        Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
    } else {
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = CartographerColors.ParchmentElevated.copy(alpha = 0.93f),
        border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
        shadowElevation = 2.dp,
        modifier = Modifier.widthIn(max = if (isLandscape) 680.dp else 360.dp)
    ) {
        Row(
            modifier = rowModifier,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (district in districts) {
                val isSelected = district.id == activeDistrictId
                val shortLabel = shortDistrictLabel(district)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) {
                        CartographerColors.AccentSage.copy(alpha = 0.16f)
                    } else {
                        androidx.compose.ui.graphics.Color.Transparent
                    },
                    border = if (isSelected) {
                        BorderStroke(1.dp, CartographerColors.AccentSage.copy(alpha = 0.55f))
                    } else {
                        null
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onJumpToDistrict(district) }
                ) {
                    Text(
                        text = shortLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            color = when {
                                isSelected -> CartographerColors.InkSepia
                                district.isTrialEnabled -> CartographerColors.InkSepia
                                else -> CartographerColors.PencilFaint
                            }
                        ),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

private fun shortDistrictLabel(district: DistrictSpec): String = when (district.id) {
    "hub" -> "Hub"
    "anatomy" -> "Sculptor"
    "sketching" -> "Atelier"
    "colouring" -> "Pigment"
    "objects" -> "Workshop"
    "environments" -> "Gardens"
    else -> district.name
}
