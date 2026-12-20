package com.cartographer.app.ui.canvas

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.assets.LandmarkAssetRegistry
import com.cartographer.app.data.LessonNodeSpec
import com.cartographer.app.domain.NodeState
import com.cartographer.app.ui.theme.CartographerColors
import com.cartographer.app.ui.theme.ParchmentShaders

/**
 * Stage 3 Side-by-Side Split container with draggable divider and 1-tap swap button.
 * - Landscape: Reference sheet left, drafting canvas right (or swapped).
 * - Portrait: Reference sheet top, drafting canvas bottom (or swapped).
 */
@Composable
fun SplitReferenceContainer(
    node: LessonNodeSpec,
    resolver: AssetResolver,
    splitFraction: Float,
    isSwapped: Boolean,
    guideOpacity: Float,
    onSplitFractionChanged: (Float) -> Unit,
    onSwap: () -> Unit,
    modifier: Modifier = Modifier,
    canvasContent: @Composable () -> Unit
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalPx = if (isLandscape) constraints.maxWidth.toFloat() else constraints.maxHeight.toFloat()
        val refWeight = splitFraction.coerceIn(0.22f, 0.72f)
        val canvasWeight = (1f - refWeight).coerceAtLeast(0.2f)

        val referencePane: @Composable (Modifier) -> Unit = { paneMod ->
            ReferenceSheetPane(
                node = node,
                resolver = resolver,
                guideOpacity = guideOpacity,
                modifier = paneMod
            )
        }

        val dividerHandle: @Composable () -> Unit = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = (if (isLandscape) {
                    Modifier
                        .fillMaxHeight()
                        .width(18.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                })
                    .background(CartographerColors.ParchmentCrease.copy(alpha = 0.55f))
                    .pointerInput(isLandscape, isSwapped, totalPx) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val deltaPx = if (isLandscape) dragAmount.x else dragAmount.y
                            val signedDelta = if (isSwapped) -deltaPx else deltaPx
                            val safeTotal = totalPx.coerceAtLeast(1f)
                            onSplitFractionChanged((refWeight + signedDelta / safeTotal).coerceIn(0.22f, 0.72f))
                        }
                    }
            ) {
                Surface(
                    shape = CircleShape,
                    color = CartographerColors.DraftingSheet,
                    border = BorderStroke(1.dp, CartographerColors.InkSepia.copy(alpha = 0.4f)),
                    onClick = onSwap,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isLandscape) Icons.Outlined.SwapHoriz else Icons.Outlined.SwapVert,
                            contentDescription = "Swap reference and canvas",
                            tint = CartographerColors.InkSepia,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (isLandscape) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (!isSwapped) {
                    referencePane(Modifier.weight(refWeight).fillMaxHeight())
                    dividerHandle()
                    Box(modifier = Modifier.weight(canvasWeight).fillMaxHeight()) { canvasContent() }
                } else {
                    Box(modifier = Modifier.weight(canvasWeight).fillMaxHeight()) { canvasContent() }
                    dividerHandle()
                    referencePane(Modifier.weight(refWeight).fillMaxHeight())
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                if (!isSwapped) {
                    referencePane(Modifier.weight(refWeight).fillMaxWidth())
                    dividerHandle()
                    Box(modifier = Modifier.weight(canvasWeight).fillMaxWidth()) { canvasContent() }
                } else {
                    Box(modifier = Modifier.weight(canvasWeight).fillMaxWidth()) { canvasContent() }
                    dividerHandle()
                    referencePane(Modifier.weight(refWeight).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ReferenceSheetPane(
    node: LessonNodeSpec,
    resolver: AssetResolver,
    guideOpacity: Float,
    modifier: Modifier = Modifier
) {
    val washShader = remember { ParchmentShaders.createWatercolorWashShader() }

    Surface(
        color = CartographerColors.ParchmentBase,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 84.dp, bottom = 28.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Reference Study",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontStyle = FontStyle.Italic,
                    color = CartographerColors.PencilFaint,
                    fontSize = 12.sp
                )
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CartographerColors.DraftingSheet,
                border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
                modifier = Modifier
                    .padding(top = 10.dp)
                    .size(184.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                ) {
                    LandmarkAssetRegistry.drawLandmark(
                        drawScope = this,
                        resolver = resolver,
                        assetKey = node.assetKey,
                        fillFraction = guideOpacity.coerceIn(0.25f, 1f),
                        state = NodeState.IN_PROGRESS,
                        bounds = Rect(0f, 0f, size.width, size.height),
                        isBoss = node.isBoss,
                        washShader = washShader
                    )
                }
            }
            Text(
                text = node.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = CartographerColors.InkSepia
                ),
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}
