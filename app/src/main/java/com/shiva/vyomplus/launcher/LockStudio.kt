package com.shiva.vyomplus.launcher

import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Rect
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LockStudio(repo: AppRepo, apps: List<AppInfo>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val config = LockStore.load(ctx)
    fun change(next: LockConfig) = LockStore.save(ctx, next)
    val screen = ctx.resources.displayMetrics
    val previewW = 360
    val previewH = previewW * screen.heightPixels / screen.widthPixels
    val layers = remember(config.wall, config.photo, config.depth, LockStore.revision) { LockStore.layers(ctx, config, previewW, previewH) }
    val navigation by VyomPlusA11y.enabled.collectAsState()
    var message by remember { mutableStateOf("") }
    var choosing by remember { mutableStateOf<String?>(null) } // "left" or "right"

    fun cut() { message = "Finding the subject…"; LockStore.cutOut(ctx) { message = it } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { LockStore.importPhoto(ctx, uri) }
            if (ok) { change(LockStore.load(ctx).copy(photo = true)); if (config.depth) cut() } else message = "Could not read that picture"
        }
    }

    VxCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mono("Vyom+ lock screen", Vx.Ivory, 13, 0f, Modifier.weight(1f))
            Switch(config.enabled, { change(config.copy(enabled = it)) })
        }
        if (config.enabled && !navigation) {
            Mono("One step left: turn on Vyom+ Navigation so the lock screen can appear when the screen goes off. If Android greys it out, open App info, the three dots, Allow restricted settings.", LocalAccent.current, 11)
            VxButton("Turn on Vyom+ Navigation", Modifier.fillMaxWidth(), accent = true) { open(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        Mono("Your phone's PIN and fingerprint still protect the phone. Xiaomi, Oppo, Vivo and Realme may also need permission to show on the lock screen.", Vx.Dim, 10)
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.width(230.dp).aspectRatio(previewW / previewH.toFloat()).clip(RoundedCornerShape(30.dp)).border(2.dp, Vx.Edge, RoundedCornerShape(30.dp))) {
            LockFace(config, layers.first.asImageBitmap(), layers.second?.asImageBitmap(), preview = true)
        }
    }
    VxButton("Try it full screen", Modifier.fillMaxWidth()) { ctx.startActivity(Intent(ctx, LockActivity::class.java)) }
    VxCard {
        Mono("Wallpaper", LocalAccent.current, 11)
        WallStrip(if (config.photo) -1 else config.wall) { change(config.copy(wall = it, photo = false)) }
        VxButton("Use my own photo", Modifier.fillMaxWidth(), accent = config.photo) { picker.launch(arrayOf("image/*")) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mono("Depth effect (clock behind the subject)", Vx.Ivory, 12, 0f, Modifier.weight(1f))
            Switch(config.depth, { change(config.copy(depth = it)); if (it && config.photo && !LockStore.hasCutout(ctx)) cut() })
        }
        if (config.photo && config.depth && !LockStore.hasCutout(ctx)) VxButton("Create depth from my photo", Modifier.fillMaxWidth()) { cut() }
        if (message.isNotEmpty()) Mono(message, Vx.Ivory, 11)
        Mono("Dim ${config.dim}%", Vx.Ivory, 12)
        Slider(config.dim.toFloat(), { change(config.copy(dim = it.toInt())) }, valueRange = 0f..60f)
    }
    VxCard {
        Mono("Clock", LocalAccent.current, 11)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LOCK_CLOCKS.forEachIndexed { i, name -> VxButton(name, accent = config.clock == i) { change(config.copy(clock = i)) } }
        }
        ColorRow("Clock colour", config.color, Color.White) { change(config.copy(color = it)) }
        Mono("Size ${config.size}%", Vx.Ivory, 12)
        Slider(config.size.toFloat(), { change(config.copy(size = it.toInt())) }, valueRange = 60f..140f)
        Mono("Height on screen", Vx.Ivory, 12)
        Slider(config.top.toFloat(), { change(config.copy(top = it.toInt())) }, valueRange = 5f..40f)
    }
    VxCard {
        Mono("Shortcuts and text", LocalAccent.current, 11)
        fun name(key: String) = when (key) {
            "" -> "None"; "torch" -> "Flashlight"; "camera" -> "Camera"
            else -> apps.firstOrNull { it.pkg == key }?.let { repo.label(it) } ?: "App"
        }
        VxButton("Left: ${name(config.left)}", Modifier.fillMaxWidth()) { choosing = "left" }
        VxButton("Right: ${name(config.right)}", Modifier.fillMaxWidth()) { choosing = "right" }
        SearchBar(config.text, { change(config.copy(text = it.take(80))) }, "Name or quote on the lock screen", search = false)
    }
    VxButton("Also set this picture as Android's lock wallpaper", Modifier.fillMaxWidth()) {
        scope.launch {
            val ok = withContext(Dispatchers.Default) {
                try {
                    val now = LockStore.load(ctx).copy(depth = false)
                    val source = LockStore.layers(ctx, now, screen.widthPixels, screen.heightPixels).first
                    // Cropped to the shape of the screen, as the preview shows it.
                    val scale = maxOf(screen.widthPixels / source.width.toFloat(), screen.heightPixels / source.height.toFloat())
                    val w = (screen.widthPixels / scale).toInt().coerceIn(1, source.width)
                    val h = (screen.heightPixels / scale).toInt().coerceIn(1, source.height)
                    val crop = Rect((source.width - w) / 2, (source.height - h) / 2, (source.width + w) / 2, (source.height + h) / 2)
                    WallpaperManager.getInstance(ctx).setBitmap(source, crop, true, WallpaperManager.FLAG_LOCK)
                    true
                } catch (e: Exception) { false }
            }
            toast(ctx, if (ok) "Lock wallpaper set" else "This phone did not allow the change")
        }
    }

    choosing?.let { side ->
        fun pick(key: String) {
            change(if (side == "left") config.copy(left = key) else config.copy(right = key))
            choosing = null
        }
        val options = listOf("" to "None", "torch" to "Flashlight", "camera" to "Camera") +
            apps.filter { it.pkg !in LP.hidden && it.pkg !in LP.lockedApps && !isCloneKey(it.pkg) }.map { it.pkg to repo.label(it) }
        AlertDialog(
            onDismissRequest = { choosing = null }, containerColor = Vx.Panel,
            title = { Text("Shortcut", color = Vx.Ivory) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(options) { (key, label) -> Box(Modifier.fillMaxWidth().clickable { pick(key) }.padding(vertical = 13.dp)) { Mono(label, Vx.Ivory, 13) } }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = null }) { Text("CANCEL") } },
        )
    }
}

/** Small pictures of the built-in wallpapers. */
@Composable
fun WallStrip(selected: Int, onPick: (Int) -> Unit) {
    val thumbs = remember { WALL_NAMES.indices.map { renderWall(it, 180, 390).asImageBitmap() } }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        thumbs.forEachIndexed { i, picture ->
            val shape = RoundedCornerShape(16.dp)
            Column(Modifier.clickable { onPick(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Image(picture, WALL_NAMES[i], Modifier.width(66.dp).height(143.dp).clip(shape).border(2.dp, if (i == selected) LocalAccent.current else Vx.Edge, shape))
                Mono(WALL_NAMES[i], if (i == selected) Vx.Ivory else Vx.Dim, 10)
            }
        }
    }
}
