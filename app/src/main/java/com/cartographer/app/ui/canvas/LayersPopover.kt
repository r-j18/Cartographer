package com.cartographer.app.ui.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartographer.app.ui.theme.CartographerColors

/**
 * Lightweight contextual layers popover (shown only when `node.usesLayers == true`).
 * Capped at 4 layers (Underdrawing, Ink, Colour, Shadow) with visibility toggles and opacity slider.
 */
@Composable
fun LayersPopover(
    layers: List<DraftingLayer>,
    activeLayerId: Int,
    onSelectLayer: (Int) -> Unit,
    onToggleVisibility: (Int) -> Unit,
    onSetOpacity: (Int, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CartographerColors.DraftingSheet.copy(alpha = 0.98f),
        border = BorderStroke(1.2.dp, CartographerColors.ParchmentCrease),
        shadowElevation = 6.dp,
        modifier = modifier.width(236.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Layers",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    color = CartographerColors.InkSepia
                )
            )

            layers.asReversed().forEach { layer ->
                val isSelected = layer.id == activeLayerId
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) {
                        CartographerColors.AccentSage.copy(alpha = 0.14f)
                    } else {
                        CartographerColors.ParchmentBase.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.2.dp else 0.8.dp,
                        color = if (isSelected) {
                            CartographerColors.AccentSage
                        } else {
                            CartographerColors.ParchmentCrease
                        }
                    ),
                    onClick = { onSelectLayer(layer.id) }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = layer.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.sp,
                                    color = if (layer.isVisible) {
                                        CartographerColors.InkSepia
                                    } else {
                                        CartographerColors.PencilFaint
                                    }
                                )
                            )
                            IconButton(
                                onClick = { onToggleVisibility(layer.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (layer.isVisible) {
                                        Icons.Outlined.Visibility
                                    } else {
                                        Icons.Outlined.VisibilityOff
                                    },
                                    contentDescription = if (layer.isVisible) "Hide layer" else "Show layer",
                                    tint = if (layer.isVisible) {
                                        CartographerColors.InkSepia
                                    } else {
                                        CartographerColors.PencilFaint
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        if (isSelected) {
                            Slider(
                                value = layer.opacity,
                                onValueChange = { onSetOpacity(layer.id, it) },
                                valueRange = 0.05f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = CartographerColors.AccentSage,
                                    activeTrackColor = CartographerColors.AccentSage,
                                    inactiveTrackColor = CartographerColors.ParchmentCrease
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
