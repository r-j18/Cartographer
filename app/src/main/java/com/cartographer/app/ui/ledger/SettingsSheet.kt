package com.cartographer.app.ui.ledger

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.assets.AssetResolver.Keys
import com.cartographer.app.assets.LandmarkAssetRegistry
import com.cartographer.app.data.prefs.ToolbarDockEdge
import com.cartographer.app.data.prefs.UserPreferences
import com.cartographer.app.ui.theme.CartographerColors
import com.cartographer.app.ui.theme.LocalCartographerFonts
import kotlin.math.roundToInt

/**
 * Top-right Settings sheet:
 * - Handedness / Toolbar dock edge (Right, Left, Top, Bottom, Floating)
 * - S Pen hover sensitivity slider
 * - Audio & Haptics toggles + optional Boss Timer toggle
 * - Export / Import Progress JSON via SAF (`ProgressBackupManager`)
 * - One UI Air Command tip + quick button to re-open the S Pen Check overlay
 */
@Composable
fun SettingsSheet(
    preferences: UserPreferences,
    resolver: AssetResolver,
    onDockEdgeChanged: (ToolbarDockEdge) -> Unit,
    onHoverSensitivityChanged: (Float) -> Unit,
    onAudioChanged: (Boolean) -> Unit,
    onHapticsChanged: (Boolean) -> Unit,
    onBossTimerChanged: (Boolean) -> Unit,
    onExportJson: (Uri) -> Unit,
    onImportJson: (Uri) -> Unit,
    onOpenSPenCheck: () -> Unit,
    onDismiss: () -> Unit
) {
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportJson(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportJson(uri)
    }

    val fonts = LocalCartographerFonts.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = CartographerColors.DraftingSheet,
                border = BorderStroke(1.2.dp, CartographerColors.ParchmentCrease),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = LandmarkAssetRegistry.iconPainter(resolver, Keys.IC_SETTINGS_GEAR),
                                contentDescription = null,
                                tint = CartographerColors.InkSepia,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Studio Settings",
                                style = MaterialTheme.typography.headlineMedium,
                                color = CartographerColors.InkSepia
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Close Settings",
                                tint = CartographerColors.InkSepia
                            )
                        }
                    }

                    HorizontalDivider(color = CartographerColors.ParchmentCrease.copy(alpha = 0.7f))

                    // Handedness / Toolbar dock default
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Toolbar Dock & Handedness",
                            style = MaterialTheme.typography.titleMedium,
                            color = CartographerColors.InkSepia
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val options = listOf(
                                ToolbarDockEdge.RIGHT to "Right",
                                ToolbarDockEdge.LEFT to "Left",
                                ToolbarDockEdge.TOP to "Top",
                                ToolbarDockEdge.BOTTOM to "Bottom",
                                ToolbarDockEdge.FLOATING to "Float"
                            )
                            for ((edge, label) in options) {
                                val selected = preferences.toolbarDockEdge == edge
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) {
                                        CartographerColors.AccentSage.copy(alpha = 0.2f)
                                    } else {
                                        CartographerColors.ParchmentBase.copy(alpha = 0.6f)
                                    },
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (selected) {
                                            CartographerColors.AccentSage
                                        } else {
                                            CartographerColors.ParchmentCrease
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onDockEdgeChanged(edge) }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontSize = 12.sp,
                                                color = CartographerColors.InkSepia
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Hover Sensitivity
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "S Pen Hover Sensitivity",
                                style = MaterialTheme.typography.titleMedium,
                                color = CartographerColors.InkSepia
                            )
                            Text(
                                text = "${(preferences.hoverSensitivity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = fonts.mono,
                                    color = CartographerColors.PencilFaint
                                )
                            )
                        }
                        Slider(
                            value = preferences.hoverSensitivity,
                            onValueChange = onHoverSensitivityChanged,
                            valueRange = 0.4f..2.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = CartographerColors.AccentSage,
                                activeTrackColor = CartographerColors.AccentSage,
                                inactiveTrackColor = CartographerColors.ParchmentCrease
                            )
                        )
                    }

                    // Toggles
                    SettingToggleRow(
                        title = "Tactile Audio Cues",
                        subtitle = "Soft paper taps and watercolor sweeps when SFX files are installed.",
                        checked = preferences.audioEnabled,
                        onCheckedChange = onAudioChanged
                    )
                    SettingToggleRow(
                        title = "Haptic Ticks",
                        subtitle = "Gentle vibration on radial selections and 0°/90° canvas snaps.",
                        checked = preferences.hapticsEnabled,
                        onCheckedChange = onHapticsChanged
                    )
                    SettingToggleRow(
                        title = "Optional Boss Timer",
                        subtitle = "Untimed by default for calm motor-control practice.",
                        checked = preferences.bossTimerEnabled,
                        onCheckedChange = onBossTimerChanged
                    )

                    HorizontalDivider(color = CartographerColors.ParchmentCrease.copy(alpha = 0.7f))

                    // Progress Backup JSON
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Progress Backup",
                            style = MaterialTheme.typography.titleMedium,
                            color = CartographerColors.InkSepia
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { exportLauncher.launch("cartographer_progress.json") },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CartographerColors.AccentSage.copy(alpha = 0.65f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Export JSON",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = CartographerColors.InkSepia
                                    )
                                )
                            }
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Import JSON",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = CartographerColors.InkSepia
                                    )
                                )
                            }
                        }
                    }

                    // One UI Air Command tip
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CartographerColors.ParchmentBase.copy(alpha = 0.68f),
                        border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Samsung One UI S Pen Tip",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 14.sp,
                                    color = CartographerColors.AccentSienna
                                )
                            )
                            Text(
                                text = "Disable Settings → Advanced features → S Pen → Air Command → Open Air command with pen button so side-button hover taps reach Cartographer directly.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontStyle = FontStyle.Italic,
                                    color = CartographerColors.InkSepia.copy(alpha = 0.85f)
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Run S Pen Check again",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 12.sp,
                                    color = CartographerColors.AccentSage
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onOpenSPenCheck)
                                    .padding(vertical = 4.dp, horizontal = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                color = CartographerColors.InkSepia
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontStyle = FontStyle.Italic,
                    color = CartographerColors.PencilFaint
                )
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CartographerColors.DraftingSheet,
                checkedTrackColor = CartographerColors.AccentSage,
                uncheckedThumbColor = CartographerColors.InkSepia.copy(alpha = 0.7f),
                uncheckedTrackColor = CartographerColors.ParchmentBase,
                uncheckedBorderColor = CartographerColors.ParchmentCrease
            )
        )
    }
}
