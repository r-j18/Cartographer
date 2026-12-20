package com.cartographer.app.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartographer.app.ui.theme.BezelSafetyMargin
import com.cartographer.app.ui.theme.CartographerColors

/**
 * One-time skippable parchment S Pen Check overlay shown on first launch.
 *
 * Lets the user verify:
 * 1. Live S Pen hover ring (`2-5mm` above glass)
 * 2. Side button press (`BUTTON_STYLUS_PRIMARY`)
 * Includes a quiet reminder to turn off One UI Air Command's pen-button shortcut,
 * and can be skipped in 1 tap.
 */
@Composable
fun SPenCheckOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var hoverDetected by remember { mutableStateOf(false) }
    var sideButtonDetected by remember { mutableStateOf(false) }
    var hoverPos by remember { mutableStateOf<Offset?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CartographerColors.ParchmentScrim)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull() ?: continue
                        val isStylus = change.type == PointerType.Stylus
                        val isStylusHover = isStylus && !change.pressed
                        if (isStylus && event.buttons.isSecondaryPressed) {
                            sideButtonDetected = true
                        }
                        when (event.type) {
                            PointerEventType.Enter, PointerEventType.Move -> {
                                if (isStylusHover || (event.type == PointerEventType.Move && !change.pressed)) {
                                    if (isStylus) {
                                        hoverDetected = true
                                    }
                                    hoverPos = change.position
                                }
                            }
                            PointerEventType.Exit -> hoverPos = null
                            else -> Unit
                        }
                    }
                }
            }
            .padding(BezelSafetyMargin),
        contentAlignment = Alignment.Center
    ) {
        // Live hairline hover cursor preview across the overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pos = hoverPos
            if (pos != null) {
                drawCircle(
                    color = CartographerColors.AccentSage.copy(alpha = 0.25f),
                    radius = 28f,
                    center = pos
                )
                drawCircle(
                    color = CartographerColors.AccentSage,
                    radius = 18f,
                    center = pos,
                    style = Stroke(width = 2.2f)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = CartographerColors.DraftingSheet.copy(alpha = 0.98f),
            border = BorderStroke(1.2.dp, CartographerColors.ParchmentCrease),
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Welcome, Cartographer",
                    style = MaterialTheme.typography.headlineMedium,
                    color = CartographerColors.InkSepia
                )
                Text(
                    text = "Take a moment to test your S Pen over this sheet, or skip straight to the town map.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontStyle = FontStyle.Italic,
                        color = CartographerColors.InkGraphite.copy(alpha = 0.85f)
                    )
                )

                // Interactive test surface
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CartographerColors.ParchmentBase.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CheckRow(
                            label = "Hover nib 2–5mm above the screen",
                            checked = hoverDetected
                        )
                        CheckRow(
                            label = "Tap the S Pen side button while hovering",
                            checked = sideButtonDetected
                        )
                    }
                }

                // Quiet One UI reminder
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CartographerColors.ParchmentElevated,
                    border = BorderStroke(1.dp, CartographerColors.ParchmentCrease.copy(alpha = 0.8f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tip for Samsung One UI: disable Settings → Advanced features → S Pen → Air Command → Open Air command with pen button so hover taps stay inside Cartographer.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontStyle = FontStyle.Italic,
                            color = CartographerColors.InkSepia.copy(alpha = 0.82f),
                            fontSize = 12.sp
                        ),
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "Skip",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = CartographerColors.PencilFaint
                            )
                        )
                    }

                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CartographerColors.AccentSage,
                            contentColor = CartographerColors.DraftingSheet
                        ),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text(
                            text = if (hoverDetected && sideButtonDetected) "Enter Atlas" else "Continue to Map",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = CartographerColors.DraftingSheet
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(
    label: String,
    checked: Boolean
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = if (checked) CartographerColors.AccentSage else CartographerColors.DraftingSheet,
            border = BorderStroke(
                1.dp,
                if (checked) CartographerColors.AccentSage else CartographerColors.ParchmentCrease
            ),
            modifier = Modifier.size(22.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (checked) Icons.Outlined.Check else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (checked) CartographerColors.DraftingSheet else CartographerColors.PencilFaint,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = if (checked) CartographerColors.InkSepia else CartographerColors.InkGraphite.copy(alpha = 0.78f)
            )
        )
    }
}
