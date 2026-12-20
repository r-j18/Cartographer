package com.cartographer.app.ui.map

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.assets.AssetResolver.Keys
import com.cartographer.app.assets.LandmarkAssetRegistry
import com.cartographer.app.data.LessonNodeSpec
import com.cartographer.app.domain.NodeState
import com.cartographer.app.domain.StageMask
import com.cartographer.app.ui.theme.BezelSafetyMargin
import com.cartographer.app.ui.theme.CartographerColors
import com.cartographer.app.ui.theme.ParchmentShaders

/**
 * Responsive Field Note Card:
 * - Landscape: narrow parchment side panel on the right, keeping the map visible on the left.
 * - Portrait: compact bottom sheet.
 *
 * Displays: enlarged 2-layer landmark sketch (matching watercolor fill), lesson title,
 * one-line focus note, 4 visual stage pips (Ghost -> Anchor -> Split -> Boss),
 * and a single Start (or Practice Again) button.
 */
@Composable
fun FieldNoteCard(
    node: LessonNodeSpec?,
    nodeState: NodeState,
    fillFraction: Float,
    stagesClearedMask: Int,
    isPlayable: Boolean,
    resolver: AssetResolver,
    audioEnabled: Boolean,
    onDismiss: () -> Unit,
    onStart: (LessonNodeSpec, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(BezelSafetyMargin)
    ) {
        AnimatedVisibility(
            visible = node != null,
            enter = if (isLandscape) {
                fadeIn() + slideInHorizontally(initialOffsetX = { it / 2 })
            } else {
                fadeIn() + slideInVertically(initialOffsetY = { it / 2 })
            },
            exit = if (isLandscape) {
                fadeOut() + slideOutHorizontally(targetOffsetX = { it / 2 })
            } else {
                fadeOut() + slideOutVertically(targetOffsetY = { it / 2 })
            },
            modifier = if (isLandscape) {
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = 56.dp, bottom = 60.dp)
            } else {
                Modifier.align(Alignment.BottomCenter)
            }
        ) {
            if (node != null) {
                FieldNoteCardSurface(
                    node = node,
                    nodeState = nodeState,
                    fillFraction = fillFraction,
                    stagesClearedMask = stagesClearedMask,
                    isPlayable = isPlayable,
                    isLandscape = isLandscape,
                    resolver = resolver,
                    audioEnabled = audioEnabled,
                    onDismiss = onDismiss,
                    onStart = onStart
                )
            }
        }
    }
}

@Composable
private fun FieldNoteCardSurface(
    node: LessonNodeSpec,
    nodeState: NodeState,
    fillFraction: Float,
    stagesClearedMask: Int,
    isPlayable: Boolean,
    isLandscape: Boolean,
    resolver: AssetResolver,
    audioEnabled: Boolean,
    onDismiss: () -> Unit,
    onStart: (LessonNodeSpec, Int) -> Unit
) {
    val washShader = remember { ParchmentShaders.createWatercolorWashShader() }
    val nextStageIndex = nextUnclearedStageIndex(stagesClearedMask)
    val buttonLabel = when {
        !isPlayable -> "Preview (v2)"
        nodeState == NodeState.COMPLETED -> "Practice Again"
        else -> "Start"
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = CartographerColors.DraftingSheet.copy(alpha = 0.98f),
        border = BorderStroke(1.2.dp, CartographerColors.ParchmentCrease),
        shadowElevation = 6.dp,
        modifier = if (isLandscape) {
            Modifier.width(304.dp)
        } else {
            Modifier.fillMaxWidth()
        }
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle header row with close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (node.isBoss && isPlayable) "Field Note · Landmark" else "Field Note",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontStyle = FontStyle.Italic,
                        color = if (node.isBoss && isPlayable) {
                            CartographerColors.AccentSienna
                        } else {
                            CartographerColors.PencilFaint
                        }
                    )
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close Field Note",
                        tint = CartographerColors.InkSepia,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Enlarged hand-drawn landmark preview matching its current watercolor fill
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CartographerColors.ParchmentBase.copy(alpha = 0.68f),
                border = BorderStroke(1.dp, CartographerColors.ParchmentCrease.copy(alpha = 0.7f)),
                modifier = Modifier.size(if (isLandscape) 136.dp else 112.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                ) {
                    LandmarkAssetRegistry.drawLandmark(
                        drawScope = this,
                        resolver = resolver,
                        assetKey = node.assetKey,
                        fillFraction = fillFraction,
                        state = if (nodeState == NodeState.UNEXPLORED && !isPlayable) {
                            NodeState.UNEXPLORED
                        } else {
                            nodeState
                        },
                        bounds = Rect(0f, 0f, size.width, size.height),
                        isBoss = node.isBoss && isPlayable,
                        washShader = washShader
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = node.title,
                style = MaterialTheme.typography.titleLarge,
                color = CartographerColors.InkSepia
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = node.focusNote,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontStyle = FontStyle.Italic,
                    color = CartographerColors.InkGraphite.copy(alpha = 0.82f)
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 4 Visual Stage Pips (Ghost -> Anchor -> Split -> Boss), zero numeric scores
            StagePipRow(
                stagesClearedMask = stagesClearedMask,
                resolver = resolver
            )

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    resolver.playSfx(Keys.SFX_PAPER_TAP, enabled = audioEnabled)
                    onStart(node, nextStageIndex)
                },
                enabled = isPlayable,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CartographerColors.AccentSage,
                    contentColor = CartographerColors.DraftingSheet,
                    disabledContainerColor = CartographerColors.ParchmentCrease.copy(alpha = 0.7f),
                    disabledContentColor = CartographerColors.InkSepia.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = buttonLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 15.sp,
                        color = if (isPlayable) {
                            CartographerColors.DraftingSheet
                        } else {
                            CartographerColors.InkSepia.copy(alpha = 0.6f)
                        }
                    )
                )
            }
        }
    }
}

@Composable
fun StagePipRow(
    stagesClearedMask: Int,
    resolver: AssetResolver,
    modifier: Modifier = Modifier
) {
    val stages = listOf(
        StageMask.GHOST_TRACE to "Ghost",
        StageMask.ANCHOR_ONLY to "Anchor",
        StageMask.SIDE_BY_SIDE to "Split",
        StageMask.BOSS to "Boss"
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        for ((bit, label) in stages) {
            val cleared = (stagesClearedMask and bit) != 0
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (cleared) {
                        CartographerColors.AccentSage.copy(alpha = 0.22f)
                    } else {
                        CartographerColors.ParchmentBase.copy(alpha = 0.5f)
                    },
                    border = BorderStroke(
                        width = 1.2.dp,
                        color = if (cleared) {
                            CartographerColors.AccentSage
                        } else {
                            CartographerColors.InkSepia.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier.size(22.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = LandmarkAssetRegistry.iconPainter(
                                resolver,
                                if (cleared) Keys.IC_STAGE_PIP_FILLED else Keys.IC_STAGE_PIP_EMPTY
                            ),
                            contentDescription = label,
                            tint = if (cleared) {
                                CartographerColors.AccentSage
                            } else {
                                CartographerColors.InkSepia.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        fontStyle = FontStyle.Normal,
                        color = if (cleared) CartographerColors.InkSepia else CartographerColors.PencilFaint
                    )
                )
            }
        }
    }
}

private fun nextUnclearedStageIndex(mask: Int): Int = when {
    (mask and StageMask.GHOST_TRACE) == 0 -> 0
    (mask and StageMask.ANCHOR_ONLY) == 0 -> 1
    (mask and StageMask.SIDE_BY_SIDE) == 0 -> 2
    else -> 3
}
