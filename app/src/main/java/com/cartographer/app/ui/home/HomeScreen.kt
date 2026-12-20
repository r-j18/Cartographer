package com.cartographer.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.assets.AssetResolver.Keys
import com.cartographer.app.assets.LandmarkAssetRegistry
import com.cartographer.app.domain.NodeState
import com.cartographer.app.ui.map.MapViewModel
import com.cartographer.app.ui.map.ProgressPeekMode
import com.cartographer.app.ui.theme.BezelSafetyMargin
import com.cartographer.app.ui.theme.CartographerColors
import com.cartographer.app.ui.theme.LocalCartographerFonts

/**
 * Home hub screen where the user returns from the Town Map to inspect
 * their Pencil progress and access upcoming home features.
 */
@Composable
fun HomeScreen(
    viewModel: MapViewModel,
    resolver: AssetResolver,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val fonts = LocalCartographerFonts.current

    val playableNodes = uiState.nodes.filter { it.districtId in uiState.playableDistrictIds }
    val completedCount = playableNodes.count { uiState.stateFor(it.id) == NodeState.COMPLETED }
    val shownPercent = when (uiState.progressPeekMode) {
        ProgressPeekMode.CURRENT_UNIT -> uiState.currentUnitPercent
        ProgressPeekMode.TOTAL_PROGRESS -> uiState.totalProgressPercent
    }
    val subtitle = when (uiState.progressPeekMode) {
        ProgressPeekMode.CURRENT_UNIT -> "Unit ${uiState.currentUnitId} · Basics Courtyard"
        ProgressPeekMode.TOTAL_PROGRESS -> "Total Trial Progress"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CartographerColors.ParchmentBase)
            .padding(BezelSafetyMargin),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Cartographer Home",
                    style = MaterialTheme.typography.headlineLarge,
                    color = CartographerColors.InkSepia
                )
                Text(
                    text = "Return here anytime to check your atlas progress.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontStyle = FontStyle.Italic,
                        color = CartographerColors.InkGraphite.copy(alpha = 0.78f)
                    )
                )
            }

            // Pencil Progress Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = CartographerColors.DraftingSheet,
                border = BorderStroke(1.2.dp, CartographerColors.ParchmentCrease),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = CartographerColors.ParchmentElevated,
                            border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = LandmarkAssetRegistry.iconPainter(resolver, Keys.IC_PENCIL_PEEK),
                                    contentDescription = "Pencil Progress",
                                    tint = CartographerColors.AccentSage,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pencil Progress",
                                style = MaterialTheme.typography.titleMedium,
                                color = CartographerColors.InkSepia
                            )
                            Text(
                                text = "$completedCount of ${playableNodes.size} landmarks completed",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = CartographerColors.PencilFaint,
                                    fontStyle = FontStyle.Italic
                                )
                            )
                        }
                    }

                    // Mode toggle: Current Unit vs Total
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CartographerColors.ParchmentBase)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        HomeModeChip(
                            label = "Current Unit",
                            selected = uiState.progressPeekMode == ProgressPeekMode.CURRENT_UNIT,
                            onClick = { viewModel.setProgressPeekMode(ProgressPeekMode.CURRENT_UNIT) },
                            modifier = Modifier.weight(1f)
                        )
                        HomeModeChip(
                            label = "Total",
                            selected = uiState.progressPeekMode == ProgressPeekMode.TOTAL_PROGRESS,
                            onClick = { viewModel.setProgressPeekMode(ProgressPeekMode.TOTAL_PROGRESS) },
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
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = CartographerColors.PencilFaint,
                                fontStyle = FontStyle.Italic
                            )
                        )
                        Text(
                            text = "$shownPercent%",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = fonts.mono,
                                fontWeight = FontWeight.Normal,
                                color = CartographerColors.InkSepia
                            )
                        )
                    }

                    LinearProgressIndicator(
                        progress = { (shownPercent / 100f).coerceIn(0f, 1f) },
                        color = CartographerColors.AccentSage,
                        trackColor = CartographerColors.ParchmentCrease.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            // Primary action: Open Town Map
            Button(
                onClick = {
                    resolver.playSfx(Keys.SFX_PAPER_TAP, enabled = uiState.preferences.audioEnabled)
                    onOpenMap()
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CartographerColors.AccentSage,
                    contentColor = CartographerColors.DraftingSheet
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Explore,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = "Open Town Map",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = CartographerColors.DraftingSheet
                    )
                )
            }

            // Placeholder card for future Home features
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CartographerColors.ParchmentElevated.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, CartographerColors.ParchmentCrease.copy(alpha = 0.8f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Study Bench",
                        style = MaterialTheme.typography.titleSmall,
                        color = CartographerColors.InkSepia
                    )
                    Text(
                        text = "More home features will be added here later.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontStyle = FontStyle.Italic,
                            color = CartographerColors.PencilFaint,
                            fontSize = 13.sp
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeModeChip(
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
            modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp)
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
