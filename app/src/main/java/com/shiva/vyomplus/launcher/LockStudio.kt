package com.shiva.vyomplus.launcher

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything drawn into the lock wallpaper. Positions and size are fractions of the screen. */
private data class LockDesign(
    val image: String, val top: Int, val bottom: Int, val blur: Int, val dim: Int,
    val text: String, val x: Float, val y: Float, val size: Float, val color: Int, val font: Int,
)

private fun load(ctx: Context): LockDesign {
    val p = ctx.getSharedPreferences("vyomplus_lockstudio", Context.MODE_PRIVATE)
    return LockDesign(
        p.getString("image", "").orEmpty(), p.getInt("top", 0xFF1B1B2F.toInt()), p.getInt("bottom", 0xFF0B0B0C.toInt()),
        p.getInt("blur", 0), p.getInt("dim", 0), p.getString("text", "").orEmpty(),
        p.getFloat("x", .5f), p.getFloat("y", .65f), p.getFloat("size", .06f), p.getInt("color", -1), p.getInt("font", 0),
    )
}

private fun save(ctx: Context, d: LockDesign) =
    ctx.getSharedPreferences("vyomplus_lockstudio", Context.MODE_PRIVATE).edit()
        .putString("image", d.image).putInt("top", d.top).putInt("bottom", d.bottom).putInt("blur", d.blur).putInt("dim", d.dim)
        .putString("text", d.text).putFloat("x", d.x).putFloat("y", d.y).putFloat("size", d.size).putInt("color", d.color)
        .putInt("font", d.font).apply()

private fun photo(ctx: Context, uri: String): Bitmap? = if (uri.isBlank()) null else try {
    fun stream() = ctx.contentResolver.openInputStream(Uri.parse(uri))
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    stream()?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2600) sample *= 2
    stream()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
} catch (e: Exception) { null }

/** One renderer for both the preview and the real wallpaper, so what you see is what is set. */
private fun render(d: LockDesign, image: Bitmap?, width: Int, height: Int): Bitmap {
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    if (image != null) {
        // centre crop, then soften by shrinking and stretching back
        val scale = maxOf(width / image.width.toFloat(), height / image.height.toFloat())
        val w = (width / scale).toInt().coerceIn(1, image.width)
        val h = (height / scale).toInt().coerceIn(1, image.height)
        val from = Rect((image.width - w) / 2, (image.height - h) / 2, (image.width + w) / 2, (image.height + h) / 2)
        if (d.blur == 0) canvas.drawBitmap(image, from, Rect(0, 0, width, height), paint)
        else {
            val across = (220 - d.blur * 7).coerceAtLeast(8)
            val small = Bitmap.createBitmap(across, (across * height / width).coerceAtLeast(8), Bitmap.Config.ARGB_8888)
            Canvas(small).drawBitmap(image, from, Rect(0, 0, small.width, small.height), paint)
            canvas.drawBitmap(small, null, Rect(0, 0, width, height), paint)
        }
    } else {
        paint.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), d.top, d.bottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }
    if (d.dim > 0) canvas.drawColor(android.graphics.Color.argb(d.dim * 255 / 100, 0, 0, 0))
    if (d.text.isNotBlank()) {
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = d.color
            textSize = d.size * width
            textAlign = Paint.Align.CENTER
            typeface = when (d.font) { 1 -> Typeface.SANS_SERIF; 2 -> Typeface.SERIF; 3 -> Typeface.create("cursive", Typeface.NORMAL); else -> Typeface.MONOSPACE }
            setShadowLayer(textSize * .12f, 0f, textSize * .06f, 0x99000000.toInt())
        }
        d.text.split('\n').forEachIndexed { i, line -> canvas.drawText(line, d.x * width, d.y * height + i * text.textSize * 1.25f, text) }
    }
    return out
}

@Composable
fun LockStudio() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var design by remember { mutableStateOf(load(ctx)) }
    fun change(next: LockDesign) { design = next; save(ctx, next) }
    val screen = ctx.resources.displayMetrics
    val image = remember(design.image) { photo(ctx, design.image) }
    val preview = remember(design, image) { render(design, image, 360, 360 * screen.heightPixels / screen.widthPixels).asImageBitmap() }
    var busy by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            change(design.copy(image = uri.toString()))
        }
    }

    VxCard {
        Mono("Preview · drag your text to move it", Vx.Dim, 10)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(
                preview, "Lock wallpaper preview",
                Modifier.width(220.dp).aspectRatio(preview.width / preview.height.toFloat()).clip(RoundedCornerShape(22.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(onDragEnd = { save(ctx, design) }) { touch, amount ->
                            touch.consume()
                            design = design.copy(
                                x = (design.x + amount.x / size.width).coerceIn(0f, 1f),
                                y = (design.y + amount.y / size.height).coerceIn(.05f, .97f),
                            )
                        }
                    },
            )
        }
    }
    VxCard {
        Mono("Ready designs", LocalAccent.current, 11)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "Obsidian" to (0xFF1C1C22 to 0xFF050506), "Dusk" to (0xFF3B2A4F to 0xFF0C0812),
                "Ocean" to (0xFF123A4A to 0xFF040C12), "Sand" to (0xFF6B5A48 to 0xFF1A140F),
            ).forEach { (name, colors) ->
                VxButton(name, Modifier.weight(1f)) { change(design.copy(image = "", top = colors.first.toInt(), bottom = colors.second.toInt(), dim = 0)) }
            }
        }
    }
    VxCard {
        Mono("Background", LocalAccent.current, 11)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("Choose photo", Modifier.weight(1f)) { picker.launch(arrayOf("image/*")) }
            VxButton("Colours", Modifier.weight(1f), accent = design.image.isBlank()) { change(design.copy(image = "")) }
        }
        if (design.image.isBlank()) {
            ColorRow("Top colour", design.top, Color(0xFF1B1B2F)) { change(design.copy(top = if (it == 0) 0xFF1B1B2F.toInt() else it)) }
            ColorRow("Bottom colour", design.bottom, Color(0xFF0B0B0C)) { change(design.copy(bottom = if (it == 0) 0xFF0B0B0C.toInt() else it)) }
        } else {
            Mono("Blur ${design.blur}", Vx.Ivory, 12)
            Slider(design.blur.toFloat(), { change(design.copy(blur = it.toInt())) }, valueRange = 0f..30f)
        }
        Mono("Dim ${design.dim}%", Vx.Ivory, 12)
        Slider(design.dim.toFloat(), { change(design.copy(dim = it.toInt())) }, valueRange = 0f..80f)
    }
    VxCard {
        Mono("Your text", LocalAccent.current, 11)
        OutlinedTextField(design.text, { change(design.copy(text = it.take(120))) }, Modifier.fillMaxWidth(), placeholder = { Mono("Name, quote, anything", Vx.Dim, 12) })
        Mono("Size", Vx.Ivory, 12)
        Slider(design.size, { change(design.copy(size = it)) }, valueRange = .03f..(.16f))
        ColorRow("Text colour", design.color, Color.White) { change(design.copy(color = if (it == 0) -1 else it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Mono", "Sans", "Serif", "Script").forEachIndexed { i, name ->
                VxButton(name, Modifier.weight(1f), accent = design.font == i) { change(design.copy(font = i)) }
            }
        }
    }
    VxButton(if (busy) "Setting…" else "Set as lock screen wallpaper", Modifier.fillMaxWidth(), accent = true) {
        if (busy) return@VxButton
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) {
                try {
                    val full = render(design, image, screen.widthPixels, screen.heightPixels)
                    WallpaperManager.getInstance(ctx).setBitmap(full, null, true, WallpaperManager.FLAG_LOCK)
                    true
                } catch (e: Exception) { false }
            }
            busy = false
            toast(ctx, if (ok) "Lock screen wallpaper set" else "This phone did not allow the change")
        }
    }
    Mono("This changes the lock screen picture. The lock screen clock, shortcuts, widgets and notifications belong to Android and are set in your phone's own settings.", Vx.Dim, 10)
}
