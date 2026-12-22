package com.shiva.vyomplus.launcher

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.Vx

/** Home background. Large photos are downsampled so a big gallery image cannot exhaust memory. */
@Composable
fun Wallpaper(version: Int) {
    val context = LocalContext.current
    val mode = LP.wallpaper
    val uri = LP.customWallpaperUri
    val bitmap = remember(mode, uri, version, HomeSignal.resume) {
        try {
            when (mode) {
                2 -> WallpaperManager.getInstance(context).drawable?.let { d ->
                    val w = d.intrinsicWidth.coerceIn(1, 1600)
                    val h = d.intrinsicHeight.coerceIn(1, 3000)
                    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, w, h); d.draw(android.graphics.Canvas(it)) }
                }
                3 -> if (uri.isBlank()) null else {
                    fun stream() = context.contentResolver.openInputStream(Uri.parse(uri))
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    stream()?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2600) sample *= 2
                    stream()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
                }
                else -> null
            }?.asImageBitmap()
        } catch (_: Throwable) { null } // reading the system wallpaper is refused on newer Android versions
    }
    val dot = Vx.Ghost
    val base = if (LP.cBg2 != 0) Modifier.background(Brush.verticalGradient(listOf(Vx.Graphite, Color(LP.cBg2))))
    else Modifier.background(Vx.Graphite)
    Box(Modifier.fillMaxSize().then(base)) {
        if (bitmap != null) {
            Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = LP.wallpaperDim / 100f)))
        } else if (mode == 0) Canvas(Modifier.fillMaxSize()) {
            val pitch = 26.dp.toPx()
            var y = pitch / 2
            while (y < size.height) {
                var x = pitch / 2
                while (x < size.width) { drawCircle(dot.copy(alpha = .8f), 2.4.dp.toPx(), Offset(x, y)); x += pitch }
                y += pitch
            }
        }
    }
}
