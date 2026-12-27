package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LuxuryColors
import com.example.ui.theme.MonoFont

private val PRESET_SWATCHES = listOf(
    // Skin tones
    "#f2d2be", "#dfbaa3", "#c99a80", "#a67559", "#784d37", "#4c3123",
    // Hair & Brow & Eye
    "#1c1510", "#3b2a1e", "#6d482d", "#b58546", "#d8be7d", "#8e3422",
    "#c9ccd4", "#4a2f19", "#2f5f9e", "#386b47",
    // Wardrobe
    "#2b2b30", "#7a2434", "#9fb7d4", "#8a7350", "#6b3f24", "#e08a2c", "#f2f2f2"
)

fun parseHexColorOrDefault(hex: String, fallback: Color = Color.Gray): Color = try {
    Color(AndroidColor.parseColor(hex))
} catch (_: Exception) {
    fallback
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerDialog(
    title: String,
    initialHex: String,
    onColorChanged: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val initHsv = remember(initialHex) {
        val hsv = FloatArray(3)
        val c = try { AndroidColor.parseColor(initialHex) } catch (_: Exception) { 0xFF808080.toInt() }
        AndroidColor.colorToHSV(c, hsv)
        hsv
    }
    var hue by remember { mutableFloatStateOf(initHsv[0]) }
    var sat by remember { mutableFloatStateOf(initHsv[1]) }
    var value by remember { mutableFloatStateOf(initHsv[2]) }
    var hexText by remember { mutableStateOf(initialHex.lowercase()) }

    fun updateFromHsv(h: Float, s: Float, v: Float) {
        hue = h; sat = s; value = v
        val argb = AndroidColor.HSVToColor(floatArrayOf(h, s, v))
        val formatted = String.format("#%06x", argb and 0xFFFFFF)
        hexText = formatted
        onColorChanged(formatted)
    }

    val previewColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))
    val sliderColors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = LuxuryColors.VioletStart,
        inactiveTrackColor = LuxuryColors.HairlineBorder
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = LuxuryColors.SheetBg,
        titleContentColor = Color.White,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(previewColor)
                            .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    )
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { raw ->
                            hexText = raw
                            if (Regex("^#[0-9a-fA-F]{6}$").matches(raw)) {
                                val hsv = FloatArray(3)
                                AndroidColor.colorToHSV(AndroidColor.parseColor(raw), hsv)
                                hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                                onColorChanged(raw.lowercase())
                            }
                        },
                        singleLine = true,
                        label = { Text("Hex") },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFont),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("color_hex_input")
                    )
                }

                Column {
                    Text(
                        text = "Hue: ${hue.toInt()}°",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = hue,
                        onValueChange = { updateFromHsv(it, sat, value) },
                        valueRange = 0f..360f,
                        colors = sliderColors,
                        modifier = Modifier.testTag("color_hue_slider")
                    )
                    Text(
                        text = "Saturation: ${(sat * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = sat,
                        onValueChange = { updateFromHsv(hue, it, value) },
                        valueRange = 0f..1f,
                        colors = sliderColors,
                        modifier = Modifier.testTag("color_sat_slider")
                    )
                    Text(
                        text = "Brightness: ${(value * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = value,
                        onValueChange = { updateFromHsv(hue, sat, it) },
                        valueRange = 0f..1f,
                        colors = sliderColors,
                        modifier = Modifier.testTag("color_val_slider")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    for (sw in PRESET_SWATCHES) {
                        val c = parseHexColorOrDefault(sw)
                        val isActive = hexText.equals(sw, ignoreCase = true)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    val hsv = FloatArray(3)
                                    AndroidColor.colorToHSV(c.toArgb(), hsv)
                                    updateFromHsv(hsv[0], hsv[1], hsv[2])
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (isActive) 38.dp else 32.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (isActive) {
                                            Modifier.border(2.dp, LuxuryColors.VioletBright, CircleShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(if (isActive) 3.dp else 0.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = 1.dp,
                                        color = if (isActive) Color.White else LuxuryColors.SubtleDivider,
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("color_picker_done")
            ) {
                Text("OK", color = LuxuryColors.VioletBright)
            }
        }
    )
}
