package com.shiva.vyomplus.launcher

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.*

/** A row showing a colour setting; opens a full hue / saturation / brightness picker. */
@Composable
fun ColorRow(label: String, value: Int, fallback: Color, onPick: (Int) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Found(label) { Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { picking = true }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mono(label, Vx.Ivory, 12, 0f, Modifier.weight(1f))
        Mono(if (value == 0) "Default" else "#%06X".format(value and 0xFFFFFF), Vx.Dim, 10)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(30.dp).clip(CircleShape).background(if (value == 0) fallback else Color(value)).border(1.dp, Vx.Edge, CircleShape))
    } }
    if (picking) ColorDialog(label, if (value == 0) fallback.toArgb() else value, onDismiss = { picking = false }) { onPick(it); picking = false }
}

@Composable
private fun ColorDialog(title: String, start: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start, it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var brightness by remember { mutableFloatStateOf(hsv[2]) }
    var hex by remember { mutableStateOf("%06X".format(start and 0xFFFFFF)) }
    val argb = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))
    fun fromSliders() { hex = "%06X".format(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness)) and 0xFFFFFF) }

    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Vx.Panel,
        title = { Text(title, color = Vx.Ivory) },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(Color(argb)))
                Mono("Hue", Vx.Dim, 10)
                Slider(hue, { hue = it; fromSliders() }, valueRange = 0f..360f)
                Mono("Saturation", Vx.Dim, 10)
                Slider(saturation, { saturation = it; fromSliders() })
                Mono("Brightness", Vx.Dim, 10)
                Slider(brightness, { brightness = it; fromSliders() })
                OutlinedTextField(
                    hex, { typed ->
                        hex = typed.filter { it.isDigit() || it.uppercaseChar() in 'A'..'F' }.take(6).uppercase()
                        if (hex.length == 6) {
                            val next = FloatArray(3)
                            android.graphics.Color.colorToHSV(0xFF000000.toInt() or hex.toInt(16), next)
                            hue = next[0]; saturation = next[1]; brightness = next[2]
                        }
                    },
                    label = { Text("Hex code") }, singleLine = true,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onPick(argb) }) { Text("USE") } },
        dismissButton = { TextButton(onClick = { onPick(0) }) { Text("DEFAULT") } },
    )
}
