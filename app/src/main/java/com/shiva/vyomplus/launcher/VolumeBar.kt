package com.shiva.vyomplus.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.shiva.vyomplus.ui.Motion
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Appears when the volume keys are pressed, and can be dragged. */
@Composable
fun VolumeBar(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var stream by remember { mutableIntStateOf(AudioManager.STREAM_MUSIC) }
    var level by remember { mutableFloatStateOf(0f) }
    var presses by remember { mutableIntStateOf(0) }
    var visible by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val changed = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", AudioManager.STREAM_MUSIC)
                // Android also reports streams that merely follow another one.
                if (changed != AudioManager.STREAM_MUSIC && changed != AudioManager.STREAM_RING) return
                stream = changed
                level = audio.getStreamVolume(changed).toFloat() / audio.getStreamMaxVolume(changed).coerceAtLeast(1)
                presses++
            }
        }
        ContextCompat.registerReceiver(ctx, receiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"), ContextCompat.RECEIVER_EXPORTED)
        onDispose { ctx.unregisterReceiver(receiver) }
    }
    LaunchedEffect(presses) { if (presses > 0) { visible = true; delay(1800); visible = false } }
    val fill by animateFloatAsState(level, Motion.control(), label = "volume")
    AnimatedVisibility(visible, modifier, enter = slideInHorizontally(Motion.panel(androidx.compose.ui.unit.IntOffset(1, 1))) { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) {
        Box(
            Modifier.padding(end = 12.dp).size(44.dp, 190.dp).clip(RoundedCornerShape(22.dp))
                .background(Color(0xE6101014)).border(1.dp, Color.White.copy(alpha = .16f), RoundedCornerShape(22.dp))
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, amount ->
                        change.consume()
                        level = (level - amount / size.height).coerceIn(0f, 1f)
                        try { audio.setStreamVolume(stream, (level * audio.getStreamMaxVolume(stream)).roundToInt(), 0) } catch (e: SecurityException) {}
                        presses++
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(fill.coerceIn(0f, 1f)).background(Color.White.copy(alpha = .85f)))
            Text(if (stream == AudioManager.STREAM_RING) "Ring" else "Media", color = Color(0xFF8A8A90), fontSize = 9.sp, modifier = Modifier.padding(bottom = 10.dp))
        }
    }
}
