package com.cartographer.app.ui.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartographer.app.ui.theme.BezelSafetyMargin
import com.cartographer.app.ui.theme.CartographerColors

/**
 * Slim floating Top Bar inset `24dp` from physical screen edges:
 * - Left: Exit (`×`) + 4 visual stage pips (Ghost -> Anchor -> Split -> Boss; zero numeric clutter)
 * - Right: Guide Opacity slider, 1-tap AGSL Grayscale check, Horizontal Flip,
 *   contextual Layers toggle (hidden unless `usesLayers == true`), and Check.
 */
@Composable
fun DraftingTopBar(
    uiState: DraftingUiState,
    onExit: () -> Unit,
    onGuideOpacityChanged: (Float) -> Unit,
    onToggleGrayscale: () -> Unit,
    onToggleHorizontalFlip: () -> Unit,
    onToggleLayersPopover: () -> Unit,
    onToggleCheck: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = BezelSafetyMargin, vertical = BezelSafetyMargin)
            .alpha(if (uiState.isStylusDown) 0.25f else 1.0f),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left pill: Exit (×) + 4 visual stage pips
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = CartographerColors.DraftingSheet.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onExit,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Back to Map",
                        tint = CartographerColors.InkSepia,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(CartographerColors.ParchmentCrease)
                )

                // 4 visual stage pips (Ghost -> Anchor -> Split -> Boss), no numbers
                Row(
                    modifier = Modifier.padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(4) { idx ->
                        val isActive = idx == uiState.stageIndex
                        val isDone = idx < uiState.stageIndex
                        Surface(
                            shape = CircleShape,
                            color = when {
                                isActive -> CartographerColors.AccentSage
                                isDone -> CartographerColors.AccentSage.copy(alpha = 0.45f)
                                else -> CartographerColors.ParchmentBase
                            },
                            border = BorderStroke(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive || isDone) {
                                    CartographerColors.AccentSage
                                } else {
                                    CartographerColors.InkSepia.copy(alpha = 0.35f)
                                }
                            ),
                            modifier = Modifier.size(if (isActive) 13.dp else 10.dp)
                        ) {}
                    }
                }

                // Optional Boss timer (hidden by default; shown only when user enables it in Settings)
                val bossSeconds = uiState.bossSecondsRemaining
                if (uiState.isBossStage && uiState.bossTimerEnabled && bossSeconds != null) {
                    val mins = bossSeconds / 60
                    val secs = bossSeconds % 60
                    Text(
                        text = "%d:%02d".format(mins, secs),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 12.sp,
                            color = if (bossSeconds <= 15) {
                                CartographerColors.AccentSienna
                            } else {
                                CartographerColors.InkSepia
                            }
                        ),
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            }
        }

        // Right pill: Guide opacity slider, Grayscale, Flip, contextual Layers, Check
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = CartographerColors.DraftingSheet.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Slider(
                    value = uiState.guideOpacity,
                    onValueChange = onGuideOpacityChanged,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = CartographerColors.AccentSage,
                        activeTrackColor = CartographerColors.AccentSage.copy(alpha = 0.72f),
                        inactiveTrackColor = CartographerColors.ParchmentCrease.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier
                        .widthIn(min = 72.dp, max = 96.dp)
                        .height(28.dp)
                )

                Spacer(modifier = Modifier.width(2.dp))

                TopBarToggleIcon(
                    icon = Icons.Outlined.Contrast,
                    contentDescription = "Grayscale value check",
                    isActive = uiState.isGrayscaleEnabled,
                    onClick = onToggleGrayscale
                )

                TopBarToggleIcon(
                    icon = Icons.Outlined.Flip,
                    contentDescription = "Horizontal flip",
                    isActive = uiState.isHorizontalFlipEnabled,
                    onClick = onToggleHorizontalFlip
                )

                if (uiState.effectiveLayersVisible) {
                    TopBarToggleIcon(
                        icon = Icons.Outlined.Layers,
                        contentDescription = "Layers",
                        isActive = uiState.isLayersPopoverOpen,
                        onClick = onToggleLayersPopover
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (uiState.isCheckOverlayVisible) {
                        CartographerColors.AccentSage
                    } else {
                        CartographerColors.ParchmentElevated
                    },
                    border = BorderStroke(
                        1.dp,
                        if (uiState.isCheckOverlayVisible) {
                            CartographerColors.AccentSage
                        } else {
                            CartographerColors.InkSepia.copy(alpha = 0.4f)
                        }
                    ),
                    onClick = onToggleCheck
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Check drawing",
                            tint = if (uiState.isCheckOverlayVisible) {
                                CartographerColors.DraftingSheet
                            } else {
                                CartographerColors.InkSepia
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Check",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 12.sp,
                                color = if (uiState.isCheckOverlayVisible) {
                                    CartographerColors.DraftingSheet
                                } else {
                                    CartographerColors.InkSepia
                                }
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBarToggleIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (isActive) {
            CartographerColors.AccentSage.copy(alpha = 0.2f)
        } else {
            CartographerColors.DraftingSheet.copy(alpha = 0f)
        },
        border = if (isActive) BorderStroke(1.dp, CartographerColors.AccentSage) else null,
        onClick = onClick,
        modifier = Modifier.size(34.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isActive) CartographerColors.AccentSage else CartographerColors.InkSepia,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}
