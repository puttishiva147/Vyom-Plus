package com.shiva.vyomplus.launcher

/* The live parts of the lock screen: status icons, music, notifications, charging and the unlock button. */

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

fun hasNotificationAccess(ctx: Context) = ctx.packageName in NotificationManagerCompat.getEnabledListenerPackages(ctx)

private val Glass = Color(0x99101014)

/** The battery broadcast, kept current while on screen. */
@Composable
private fun rememberPower(): Pair<Int, Boolean> {
    val ctx = LocalContext.current
    var power by remember { mutableStateOf(0 to false) }
    DisposableEffect(Unit) {
        fun read(i: Intent?) {
            if (i == null) return
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            power = level to (i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
        }
        val receiver = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = read(i) }
        read(ContextCompat.registerReceiver(ctx, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED))
        onDispose { ctx.unregisterReceiver(receiver) }
    }
    return power
}

private class Status(val carrier: String, val wifi: Boolean, val data: Boolean, val bluetooth: Boolean, val airplane: Boolean, val ringer: Int)

private fun status(ctx: Context): Status {
    fun global(key: String) = Settings.Global.getInt(ctx.contentResolver, key, 0) != 0
    val net = ctx.getSystemService(ConnectivityManager::class.java)
    val caps = net.activeNetwork?.let { net.getNetworkCapabilities(it) }
    return Status(
        ctx.getSystemService(TelephonyManager::class.java)?.networkOperatorName.orEmpty(),
        caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true,
        caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true,
        global("bluetooth_on"), global(Settings.Global.AIRPLANE_MODE_ON),
        ctx.getSystemService(AudioManager::class.java).ringerMode,
    )
}

/** Our own status row, because the lock screen covers the phone's. */
@Composable
fun LockHeader(modifier: Modifier = Modifier, ink: Color = Color.White, showTime: Boolean = false) {
    val ctx = LocalContext.current
    val (level, charging) = rememberPower()
    var now by remember { mutableStateOf(status(ctx)) }
    LaunchedEffect(Unit) { while (true) { delay(2000); now = status(ctx) } }
    Row(modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (showTime) java.text.SimpleDateFormat(if (LP.h24) "HH:mm" else "h:mm", java.util.Locale.getDefault()).format(java.util.Date())
            else if (now.airplane) "Airplane mode" else now.carrier, color = ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (now.ringer != AudioManager.RINGER_MODE_NORMAL) Text(if (now.ringer == AudioManager.RINGER_MODE_SILENT) "Silent" else "Vibrate", color = ink, fontSize = 11.sp)
            if (now.airplane) Glyph("airplane", ink)
            if (now.bluetooth) Glyph("bluetooth", ink)
            if (now.wifi) Glyph("wifi", ink)
            if (now.data) Glyph("data", ink)
            Text((if (charging) "+" else "") + "$level%", color = if (level <= 15 && !charging) Color(0xFFFF6B5E) else ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun Glyph(kind: String, ink: Color) = Canvas(Modifier.size(15.dp)) { glyph(kind, ink) }

private fun DrawScope.glyph(kind: String, ink: Color) {
    val s = size.width
    val line = Stroke(s * .11f, cap = StrokeCap.Round)
    when (kind) {
        "wifi" -> {
            for (i in 1..3) {
                val r = s * .2f * i
                drawArc(ink, 225f, 90f, false, Offset(s / 2 - r, s * .82f - r), Size(r * 2, r * 2), style = line)
            }
            drawCircle(ink, s * .08f, Offset(s / 2, s * .82f))
        }
        "data" -> for (i in 0..3) drawRect(ink, Offset(s * (.06f + .24f * i), s * (.72f - .2f * i)), Size(s * .15f, s * (.2f + .2f * i)))
        "bluetooth" -> drawPath(Path().apply {
            moveTo(s * .25f, s * .28f); lineTo(s * .75f, s * .72f); lineTo(s * .5f, s * .95f); lineTo(s * .5f, s * .05f); lineTo(s * .75f, s * .28f); lineTo(s * .25f, s * .72f)
        }, ink, style = line)
        else -> drawPath(Path().apply {
            moveTo(s * .5f, 0f); lineTo(s * .58f, s * .38f); lineTo(s, s * .62f); lineTo(s * .58f, s * .55f); lineTo(s * .56f, s * .82f)
            lineTo(s * .7f, s); lineTo(s * .5f, s * .92f); lineTo(s * .3f, s); lineTo(s * .44f, s * .82f); lineTo(s * .42f, s * .55f)
            lineTo(0f, s * .62f); lineTo(s * .42f, s * .38f); close()
        }, ink)
    }
}

private class Track(val title: String, val artist: String, val art: Bitmap?, val playing: Boolean, val controller: MediaController)

private fun track(ctx: Context): Track? = try {
    val sessions = ctx.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(ctx, NotifListener::class.java))
    val c = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions.firstOrNull { it.metadata != null }
    val data = c?.metadata
    val title = data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: data?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
    if (c == null || title.isNullOrBlank()) null else Track(
        title, data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
        data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART),
        c.playbackState?.state == PlaybackState.STATE_PLAYING, c,
    )
} catch (e: SecurityException) { null } // notification access has not been given

@Composable
private fun Player() {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(track(ctx)) }
    LaunchedEffect(Unit) { while (true) { delay(800); now = track(ctx) } }
    val t = now ?: return
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Glass).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (t.art != null) Image(t.art.asImageBitmap(), null, Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(t.title, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(t.artist, color = Color.White.copy(alpha = .7f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        MediaButton("previous") { t.controller.transportControls.skipToPrevious() }
        MediaButton(if (t.playing) "pause" else "play") { if (t.playing) t.controller.transportControls.pause() else t.controller.transportControls.play() }
        MediaButton("next") { t.controller.transportControls.skipToNext() }
    }
}

@Composable
private fun MediaButton(kind: String, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(18.dp)) {
            val s = size.width
            fun triangle(from: Float, to: Float) = drawPath(Path().apply { moveTo(from, s * .1f); lineTo(to, s / 2); lineTo(from, s * .9f); close() }, Color.White)
            fun bar(x: Float) = drawRect(Color.White, Offset(x, s * .1f), Size(s * .18f, s * .8f))
            when (kind) {
                "play" -> triangle(s * .15f, s * .95f)
                "pause" -> { bar(s * .18f); bar(s * .64f) }
                "next" -> { triangle(s * .05f, s * .75f); bar(s * .78f) }
                else -> { triangle(s * .95f, s * .25f); bar(s * .04f) }
            }
        }
    }
}

/** @param mode 1 shows only which app, 2 shows the message too. Hidden apps never appear; locked apps never show text. */
@Composable
private fun Notes(repo: AppRepo, mode: Int, onOpen: (String, PendingIntent?) -> Unit) {
    val all by NotifCounts.notes.collectAsState()
    val apps by repo.apps.collectAsState()
    val shown = all.filter { it.pkg !in LP.hidden }
    shown.take(3).forEach { note ->
        val name = apps.firstOrNull { it.pkg == note.pkg }?.let { repo.label(it) } ?: note.app
        val private = mode == 1 || note.private || note.pkg in LP.lockedApps
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Glass).clickable { onOpen(note.pkg, note.open) }.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(repo, note.pkg, 34.dp)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(if (private || note.title.isBlank()) name else note.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (private) "New notification" else note.text, color = Color.White.copy(alpha = .78f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (shown.size > 3) Text("+${shown.size - 3} more", color = Color.White.copy(alpha = .8f), fontSize = 11.sp)
}

/** A filling ring with a soft pulse while the phone is on charge. */
@Composable
private fun Charging() {
    val (level, plugged) = rememberPower()
    if (!plugged) return
    val pulse = rememberInfiniteTransition(label = "charge")
    val wave by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "wave")
    val green = Color(0xFF7CF58A)
    Row(Modifier.clip(CircleShape).background(Glass).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(34.dp)) {
            val r = size.width / 2
            drawCircle(green.copy(alpha = (1f - wave) * .5f), r * (.55f + wave * .45f))
            drawArc(Color.White.copy(alpha = .2f), 0f, 360f, false, style = Stroke(r * .18f))
            drawArc(green, -90f, 3.6f * level, false, style = Stroke(r * .18f, cap = StrokeCap.Round))
            drawPath(Path().apply {
                moveTo(r * 1.1f, r * .5f); lineTo(r * .7f, r * 1.1f); lineTo(r, r * 1.1f); lineTo(r * .9f, r * 1.5f); lineTo(r * 1.3f, r * .9f); lineTo(r, r * .9f); close()
            }, green)
        }
        Text(if (level >= 100) "  Fully charged" else "  Charging $level%", color = Color.White, fontSize = 13.sp)
    }
}

/** Tapping it asks the phone to unlock without a swipe. */
@Composable
private fun FingerButton(onClick: () -> Unit) {
    Box(Modifier.size(58.dp).clip(CircleShape).background(Glass).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(30.dp)) {
            val s = size.width
            for (i in 1..4) {
                val r = s * .12f * i
                drawArc(Color.White, 150f + i * 12f, 260f - i * 8f, false, Offset(s / 2 - r, s / 2 - r), Size(r * 2, r * 2), style = Stroke(s * .05f, cap = StrokeCap.Round))
            }
        }
    }
}

/** Everything that sits in the lower half, above the shortcuts. */
@Composable
fun BoxScope.LockLive(repo: AppRepo, height: androidx.compose.ui.unit.Dp, onOpen: (String, PendingIntent?) -> Unit, onUnlock: () -> Unit) {
    val ctx = LocalContext.current
    val notes = LockStore.option(ctx, "notes", 2)
    Column(
        Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp).padding(bottom = height * .14f),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (LockStore.option(ctx, "music", 1) == 1) Player()
        if (notes != 0) Notes(repo, notes, onOpen)
        if (LockStore.option(ctx, "charging", 1) == 1) Charging()
        if (LockStore.option(ctx, "finger", 1) == 1) FingerButton(onUnlock)
    }
}
