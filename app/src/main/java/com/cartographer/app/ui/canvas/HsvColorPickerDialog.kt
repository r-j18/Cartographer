package com.cartographer.app.ui.canvas

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cartographer.app.ui.theme.CartographerColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Parchment-styled HSV pigment wheel picker opened from the toolbar or Radial Wheel outer ring.
 */
@Composable
fun HsvColorPickerDialog(
    initialColor: Color,
    onConfirm: (Color) -> Unit,
    onDismiss: () -> Unit
) {
    val initialHsv = remember(initialColor) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialColor.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }

    val selectedColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CartographerColors.DraftingSheet,
            border = BorderStroke(1.2.dp, CartographerColors.ParchmentCrease),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .width(296.dp)
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pigment Wheel",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = CartographerColors.InkSepia
                        )
                    )
                    Surface(
                        shape = CircleShape,
                        color = selectedColor,
                        border = BorderStroke(1.5.dp, CartographerColors.InkSepia.copy(alpha = 0.5f)),
                        modifier = Modifier.size(28.dp)
                    ) {}
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Interactive Hue/Saturation disk
                Box(
                    modifier = Modifier.size(188.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val hueSweepColors = remember {
                        List(13) { i ->
                            Color(AndroidColor.HSVToColor(floatArrayOf((i * 30f) % 360f, 0.78f, 0.88f)))
                        }
                    }

                    Canvas(
                        modifier = Modifier
                            .size(188.dp)
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val r = (minOf(size.width, size.height) / 2f) - 6f
                                    val dx = offset.x - cx
                                    val dy = offset.y - cy
                                    val dist = hypot(dx, dy).coerceAtMost(r)
                                    val angle = ((atan2(dy, dx) * 180.0 / PI) + 360.0) % 360.0
                                    hue = angle.toFloat()
                                    sat = (dist / r).coerceIn(0f, 1f)
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val r = (minOf(size.width, size.height) / 2f) - 6f
                                    val dx = change.position.x - cx
                                    val dy = change.position.y - cy
                                    val dist = hypot(dx, dy).coerceAtMost(r)
                                    val angle = ((atan2(dy, dx) * 180.0 / PI) + 360.0) % 360.0
                                    hue = angle.toFloat()
                                    sat = (dist / r).coerceIn(0f, 1f)
                                }
                            }
                    ) {
                        val radius = size.minDimension / 2f - 6f
                        val center = Offset(size.width / 2f, size.height / 2f)

                        drawCircle(
                            brush = Brush.sweepGradient(hueSweepColors, center = center),
                            radius = radius,
                            center = center
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White.copy(alpha = 0.92f), Color.Transparent),
                                center = center,
                                radius = radius
                            ),
                            radius = radius,
                            center = center
                        )
                        // Subtle sepia outer rim
                        drawCircle(
                            color = CartographerColors.InkSepia.copy(alpha = 0.35f),
                            radius = radius,
                            center = center,
                            style = Stroke(width = 1.5f)
                        )

                        // Active marker reticle
                        val markerAngle = Math.toRadians(hue.toDouble())
                        val markerDist = sat * radius
                        val mx = center.x + (cos(markerAngle) * markerDist).toFloat()
                        val my = center.y + (sin(markerAngle) * markerDist).toFloat()
                        drawCircle(
                            color = selectedColor,
                            radius = 9f,
                            center = Offset(mx, my)
                        )
                        drawCircle(
                            color = CartographerColors.DraftingSheet,
                            radius = 9f,
                            center = Offset(mx, my),
                            style = Stroke(width = 2.5f)
                        )
                        drawCircle(
                            color = CartographerColors.InkSepia.copy(alpha = 0.7f),
                            radius = 10.5f,
                            center = Offset(mx, my),
                            style = Stroke(width = 1.2f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Value (light/dark) slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Value",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = CartographerColors.InkSepia
                        )
                    )
                    Slider(
                        value = value,
                        onValueChange = { value = it },
                        valueRange = 0.08f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = selectedColor,
                            activeTrackColor = CartographerColors.InkSepia.copy(alpha = 0.6f),
                            inactiveTrackColor = CartographerColors.ParchmentCrease
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "Cancel",
                            color = CartographerColors.PencilFaint,
                            fontSize = 13.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = { onConfirm(selectedColor) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CartographerColors.AccentSage,
                            contentColor = CartographerColors.DraftingSheet
                        )
                    ) {
                        Text(text = "Use Ink", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
