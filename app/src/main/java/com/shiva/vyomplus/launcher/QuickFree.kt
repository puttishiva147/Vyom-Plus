package com.shiva.vyomplus.launcher

/* Free layout for quick settings: every button, slider and music key has its own place and size. */

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.*
import kotlin.math.roundToInt

/** Place and size in dp. */
internal data class Spot(val x: Int, val y: Int, val w: Int, val h: Int)

private val EXTRAS = listOf("title", "prev", "play", "next", "bright", "volume")

private fun saved(): Map<String, Spot> = LP.freeItems.split(';').mapNotNull { part ->
    val f = part.split(':')
    val n = f.drop(1).mapNotNull { it.toIntOrNull() }
    if (f.size == 5 && n.size == 4) f[0] to Spot(n[0], n[1], n[2], n[3]) else null
}.toMap()

private fun keep(spots: Map<String, Spot>) = LP.putString("freeItems", spots.entries.joinToString(";") { "${it.key}:${it.value.x}:${it.value.y}:${it.value.w}:${it.value.h}" })

/** Where everything starts before it has been moved. */
private fun natural(tiles: List<String>, width: Int): Map<String, Spot> {
    val out = LinkedHashMap<String, Spot>()
    val gap = 8
    var y = 0
    out["bright"] = Spot(0, y, width, 50); y += 50 + gap
    out["volume"] = Spot(0, y, width, 50); y += 50 + gap
    val half = (width - gap) / 2
    fun pair(ids: List<String>) = ids.forEachIndexed { i, id -> out[id] = Spot((i % 2) * (half + gap), y + (i / 2) * (56 + gap), half, 56) }
    pair(tiles.take(4)); y += ((minOf(tiles.size, 4) + 1) / 2) * (56 + gap)
    out["title"] = Spot(0, y, width - 176, 56)
    out["prev"] = Spot(width - 168, y + 4, 48, 48)
    out["play"] = Spot(width - 112, y, 56, 56)
    out["next"] = Spot(width - 48, y + 4, 48, 48)
    y += 56 + gap
    val quarter = (width - gap * 3) / 4
    tiles.drop(4).forEachIndexed { i, id -> out[id] = Spot((i % 4) * (quarter + gap), y + (i / 4) * (72 + gap), quarter, 72) }
    return out
}

@Composable
internal fun FreeBoard(all: Map<String, Control>, tiles: List<TileSpec>, tick: Int, canWrite: Boolean, editing: Boolean) {
    val ctx = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth.value.toInt()
        val ids = tiles.map { it.id }
        val base = natural(ids, width)
        val stored = saved()
        var live by remember { mutableStateOf<Pair<String, Spot>?>(null) }
        val spots = (EXTRAS + ids).associateWith { id -> live?.takeIf { it.first == id }?.second ?: stored[id] ?: base.getValue(id) }
        val latest by rememberUpdatedState(spots)
        val high = spots.values.maxOf { it.y + it.h } + if (editing) 240 else 16
        Box(Modifier.fillMaxWidth().height(high.dp)) {
            spots.forEach { (id, spot) ->
                key(id) {
                    Box(Modifier.offset(spot.x.dp, spot.y.dp).size(spot.w.dp, spot.h.dp)) {
                        Piece(id, all[id], spot, tick, canWrite)
                        if (editing) {
                            // The whole piece moves it; the dot in the corner sizes it. Its own action sleeps meanwhile.
                            Box(
                                Modifier.matchParentSize().border(1.5.dp, LocalAccent.current, RoundedCornerShape(14.dp)).pointerInput(id, width) {
                                    var dx = 0f
                                    var dy = 0f
                                    var from = Spot(0, 0, 0, 0)
                                    detectDragGestures(
                                        onDragStart = { dx = 0f; dy = 0f; from = latest.getValue(id) },
                                        onDragEnd = { live?.let { keep(saved() + it) }; live = null },
                                        onDragCancel = { live = null },
                                    ) { change, amount ->
                                        change.consume()
                                        dx += amount.x / density; dy += amount.y / density
                                        live = id to from.copy(
                                            x = (((from.x + dx) / 4).roundToInt() * 4).coerceIn(0, maxOf(0, width - from.w)),
                                            y = (((from.y + dy) / 4).roundToInt() * 4).coerceAtLeast(0),
                                        )
                                    }
                                },
                            )
                            Box(
                                Modifier.align(Alignment.BottomEnd).size(30.dp).pointerInput(id, width) {
                                    var dx = 0f
                                    var dy = 0f
                                    var from = Spot(0, 0, 0, 0)
                                    detectDragGestures(
                                        onDragStart = { dx = 0f; dy = 0f; from = latest.getValue(id) },
                                        onDragEnd = { live?.let { keep(saved() + it) }; live = null },
                                        onDragCancel = { live = null },
                                    ) { change, amount ->
                                        change.consume()
                                        dx += amount.x / density; dy += amount.y / density
                                        live = id to from.copy(
                                            w = (((from.w + dx) / 4).roundToInt() * 4).coerceIn(40, maxOf(40, width - from.x)),
                                            h = (((from.h + dy) / 4).roundToInt() * 4).coerceIn(36, 220),
                                        )
                                    }
                                },
                                contentAlignment = Alignment.BottomEnd,
                            ) { Box(Modifier.size(18.dp).clip(CircleShape).background(LocalAccent.current)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Piece(id: String, control: Control?, spot: Spot, tick: Int, canWrite: Boolean) {
    val ctx = LocalContext.current
    val am = remember { ctx.getSystemService(AudioManager::class.java) }
    fun media(code: Int) { am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code)) }
    val side = minOf(spot.w, spot.h)
    when (id) {
        "bright" -> {
            var value by remember { mutableFloatStateOf(Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128).toFloat()) }
            PillSlider("sun", if (canWrite) "Brightness" else "Allow", if (canWrite) ((value - 1f) / 254f).coerceIn(0f, 1f) else 0f, spot.h.dp) {
                if (!canWrite) open(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                else {
                    value = 1f + it * 254f
                    Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                    Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value.toInt())
                }
            }
        }
        "volume" -> {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            var value by remember { mutableFloatStateOf(am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max) }
            PillSlider("music", "Volume", value, spot.h.dp) {
                value = it
                try { am.setStreamVolume(AudioManager.STREAM_MUSIC, (it * max).roundToInt(), 0) } catch (e: SecurityException) {}
            }
        }
        "title" -> {
            val title = remember(tick) {
                try {
                    ctx.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(ctx, NotifListener::class.java))
                        .firstOrNull { !onTv(it) && it.alive() }?.metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
                } catch (e: SecurityException) { null }
            }
            Row(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(Vx.Panel).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                VIcon("music", LocalAccent.current, 20.dp)
                Spacer(Modifier.width(8.dp))
                Mono(title ?: "Nothing playing", Vx.Ivory, 12, maxLines = 2)
            }
        }
        "prev", "play", "next" -> {
            val playing = remember(tick) { am.isMusicActive }
            Box(
                Modifier.fillMaxSize().clip(CircleShape).background(if (id == "play") LocalAccent.current else Vx.Ghost)
                    .clickable { media(when (id) { "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS; "next" -> KeyEvent.KEYCODE_MEDIA_NEXT; else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE }) },
                contentAlignment = Alignment.Center,
            ) { VIcon(if (id == "play") (if (playing) "pause" else "playSolid") else id, if (id == "play") onColor(LocalAccent.current) else Vx.Ivory, (side * .46f).dp) }
        }
        else -> if (control != null) {
            if (spot.w >= spot.h * 1.8f && spot.w >= 110) WideKey(control, tick, Modifier.fillMaxSize(), spot.h.dp)
            else RoundKey(control, tick, Modifier.fillMaxSize(), maxOf(32, minOf(spot.w, spot.h - 16)).dp) { control.press() }
        }
    }
}
