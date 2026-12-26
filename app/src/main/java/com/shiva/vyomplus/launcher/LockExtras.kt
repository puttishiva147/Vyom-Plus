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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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

private class Status(
    val carrier: String, val bars: Int, val wifi: Int?, val data: Boolean, val bluetooth: Boolean, val airplane: Boolean, val ringer: Int,
)

/** Real readings: mobile signal and Wi-Fi strength are 0 to 4. */
private fun status(ctx: Context): Status {
    fun global(key: String) = Settings.Global.getInt(ctx.contentResolver, key, 0) != 0
    val net = ctx.getSystemService(ConnectivityManager::class.java)
    val caps = net.activeNetwork?.let { net.getNetworkCapabilities(it) }
    val phone = ctx.getSystemService(TelephonyManager::class.java)
    val carrier = phone?.networkOperatorName.orEmpty()
    val bars = if (carrier.isBlank()) 0 else try {
        if (android.os.Build.VERSION.SDK_INT >= 28) phone?.signalStrength?.level ?: 0 else 4
    } catch (e: SecurityException) { 4 }
    val wifi = if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) null else try {
        @Suppress("DEPRECATION")
        android.net.wifi.WifiManager.calculateSignalLevel(
            (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager).connectionInfo.rssi, 5)
    } catch (e: SecurityException) { 4 }
    return Status(
        carrier, bars, wifi, caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true,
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
    LaunchedEffect(Unit) { while (true) { delay(1500); now = status(ctx) } }
    Row(modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (showTime) java.text.SimpleDateFormat(if (LP.h24) "HH:mm" else "h:mm", java.util.Locale.getDefault()).format(java.util.Date())
            else if (now.airplane) "Airplane mode" else now.carrier.ifBlank { "No SIM" }, color = ink, fontSize = 12.sp,
            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (now.ringer == AudioManager.RINGER_MODE_SILENT) LockIcon("silent", ink, 15.dp)
            if (now.ringer == AudioManager.RINGER_MODE_VIBRATE) LockIcon("vibrate", ink, 15.dp)
            if (now.airplane) LockIcon("airplane", ink, 15.dp)
            if (now.bluetooth) LockIcon("bluetooth", ink, 14.dp)
            now.wifi?.let { WifiLevel(it, ink) }
            if (!now.airplane) SignalBars(now.bars, ink)
            Battery(level, charging, ink)
        }
    }
}

@Composable
private fun SignalBars(level: Int, ink: Color) = Canvas(Modifier.size(15.dp, 12.dp)) {
    for (i in 0..3) {
        val h = size.height * (.34f + .22f * i)
        drawRoundRect(if (i < level) ink else ink.copy(alpha = .3f), Offset(size.width * .265f * i, size.height - h),
            Size(size.width * .19f, h), androidx.compose.ui.geometry.CornerRadius(size.width * .07f))
    }
}

/** A dot and three arcs, lit up to the strength of the network. */
@Composable
private fun WifiLevel(level: Int, ink: Color) = Canvas(Modifier.size(16.dp, 12.dp)) {
    val base = Offset(size.width / 2, size.height * .9f)
    drawCircle(ink, size.height * .12f, base)
    for (i in 1..3) {
        val r = size.height * .28f * i
        drawArc(if (level > i) ink else ink.copy(alpha = .3f), 225f, 90f, false, base - Offset(r, r), Size(r * 2, r * 2),
            style = Stroke(size.height * .15f, cap = StrokeCap.Round))
    }
}

@Composable
private fun Battery(level: Int, charging: Boolean, ink: Color) {
    val fill = if (charging) Color(0xFF5EE27A) else if (level <= 15) Color(0xFFFF6B5E) else ink
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (charging) LockIcon("bolt", fill, 12.dp)
        Canvas(Modifier.size(23.dp, 12.dp)) {
            val body = size.width * .89f
            val radius = androidx.compose.ui.geometry.CornerRadius(size.height * .3f)
            val edge = size.height * .1f
            drawRoundRect(ink.copy(alpha = .55f), Offset(edge / 2, edge / 2), Size(body - edge, size.height - edge), radius, style = Stroke(edge))
            drawRoundRect(fill, Offset(edge * 2, edge * 2), Size((body - edge * 4) * level.coerceIn(0, 100) / 100f, size.height - edge * 4),
                androidx.compose.ui.geometry.CornerRadius(size.height * .14f))
            drawRoundRect(ink.copy(alpha = .55f), Offset(size.width * .92f, size.height * .3f), Size(size.width * .08f, size.height * .4f), radius)
        }
        Text(" $level%", color = ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
private fun rememberTrack(): Track? {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(track(ctx)) }
    LaunchedEffect(Unit) { while (true) { delay(800); now = track(ctx) } }
    return now
}

@Composable
private fun Player(t: Track) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xD9101014)).border(1.dp, Color.White.copy(alpha = .14f), RoundedCornerShape(30.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (t.art != null) Image(t.art.asImageBitmap(), null, Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f).padding(start = if (t.art != null) 14.dp else 0.dp)) {
                Text(t.title, color = Color.White, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(t.artist, color = Color.White.copy(alpha = .7f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            MediaButton("previous") { t.controller.transportControls.skipToPrevious() }
            MediaButton(if (t.playing) "pause" else "play") { if (t.playing) t.controller.transportControls.pause() else t.controller.transportControls.play() }
            MediaButton("next") { t.controller.transportControls.skipToNext() }
        }
    }
}

@Composable
private fun MediaButton(kind: String, onClick: () -> Unit) {
    Box(Modifier.size(52.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp)) {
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
private fun Notes(repo: AppRepo, mode: Int, room: androidx.compose.ui.unit.Dp, onOpen: (String, PendingIntent?) -> Unit) {
    val all by NotifCounts.notes.collectAsState()
    val apps by repo.apps.collectAsState()
    val shown = all.filter { it.pkg !in LP.hidden }
    var expanded by remember { mutableStateOf<String?>(null) }
    if (shown.isEmpty()) return
    val list = rememberLazyListState()
    // Newest first, at the top; a new arrival brings the list back up.
    LaunchedEffect(shown.first().key) { list.scrollToItem(0) }
    if (shown.size > 2) Text("${shown.size} notifications", color = Color.White.copy(alpha = .85f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    LazyColumn(
        Modifier.fillMaxWidth().heightIn(max = room), state = list, verticalArrangement = Arrangement.spacedBy(6.dp),
        // With everything already in view, a swipe here still unlocks.
        userScrollEnabled = list.canScrollForward || list.canScrollBackward,
    ) { items(shown, key = { it.key }) { note ->
        val name = apps.firstOrNull { it.pkg == note.pkg }?.let { repo.label(it) } ?: note.app
        val private = mode == 1 || note.private || note.pkg in LP.lockedApps
        val open = expanded == note.key
        var slid by remember { mutableFloatStateOf(0f) }
        // Swipe sideways to clear it; tap to read it here, so the phone's own lock is not brought up by accident.
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer { translationX = slid; alpha = 1f - (kotlin.math.abs(slid) / size.width.coerceAtLeast(1f)).coerceIn(0f, .85f) }
                .clip(RoundedCornerShape(16.dp)).background(Glass)
                .pointerInput(note.key) {
                    detectHorizontalDragGestures(
                        onDragEnd = { if (kotlin.math.abs(slid) > size.width * .3f) NotifListener.dismiss(note.key) else slid = 0f },
                        onDragCancel = { slid = 0f },
                    ) { change, amount -> change.consume(); slid += amount }
                }
                .clickable { expanded = if (open) null else note.key }.padding(horizontal = 12.dp, vertical = 8.dp),
        ) { Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(repo, note.pkg, 28.dp)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(if (private || note.title.isBlank()) name else note.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (private) "New notification" else note.text, color = Color.White.copy(alpha = .78f), fontSize = 12.sp, maxLines = if (open) 8 else 1, overflow = TextOverflow.Ellipsis)
            }
        }
            if (open) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                NoteAction("Clear") { NotifListener.dismiss(note.key) }
                NoteAction("Open (unlock)") { onOpen(note.pkg, note.open) }
            }
        }
    } }
}

@Composable
private fun NoteAction(label: String, onClick: () -> Unit) {
    Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .16f)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp))
}

/** A large liquid ring that fills to the battery level while the phone is on charge. */
@Composable
private fun Charging(across: androidx.compose.ui.unit.Dp) {
    val (level, plugged) = rememberPower()
    if (!plugged) return
    // Driven by the frame clock, so it moves even when the phone has animations turned down.
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) withFrameMillis { time = it } }
    val green = Color(0xFF7CF58A)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(across), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.width / 2
                val beat = (time % 1800) / 1800f
                drawCircle(green.copy(alpha = (1f - beat) * .45f), r * (.82f + beat * .18f), style = Stroke(r * .04f))
                val inner = r * .78f
                val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, inner)) }
                drawPath(circle, Color(0xB3101014))
                clipPath(circle) {
                    val surface = center.y + inner - inner * 2 * level / 100f
                    for (layer in 0..1) {
                        val wave = Path().apply {
                            moveTo(0f, size.height)
                            var x = 0f
                            while (x <= size.width + 8f) {
                                val turn = x / size.width * 2f * Math.PI.toFloat() * 1.4f + time / (if (layer == 0) 320f else 210f) + layer * 2f
                                lineTo(x, surface + kotlin.math.sin(turn) * r * .055f)
                                x += 8f
                            }
                            lineTo(size.width, size.height); close()
                        }
                        drawPath(wave, green.copy(alpha = if (layer == 0) .45f else .7f))
                    }
                    // Bubbles rising through the charge.
                    for (i in 0 until 7) {
                        val rise = ((time + i * 430) % 2600) / 2600f
                        val y = center.y + inner - (center.y + inner - surface) * rise
                        drawCircle(Color.White.copy(alpha = .7f * (1f - rise)), r * (.018f + .006f * (i % 3)), Offset(r + inner * .65f * kotlin.math.sin(i * 2.1f), y))
                    }
                }
                drawCircle(Color.White.copy(alpha = .35f), inner, style = Stroke(r * .025f))
            }
            Text("$level%", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        Text(if (level >= 100) "Fully charged" else "Charging", color = Color.White, fontSize = 13.sp)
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
    val playing = if (LockStore.option(ctx, "music", 1) == 1) rememberTrack() else null
    val (_, plugged) = rememberPower()
    val charging = plugged && LockStore.option(ctx, "charging", 1) == 1
    // The list gets what the player and the charging ring leave free, so nothing is pushed off or squeezed.
    val room = height * (.36f - (if (playing != null) .12f else 0f) - (if (charging) .08f else 0f))
    Column(
        Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp).padding(bottom = height * .14f),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        playing?.let { Player(it) }
        if (notes != 0) Notes(repo, notes, room, onOpen)
        if (charging) Charging(if (playing != null || notes != 0 && NotifCounts.notes.collectAsState().value.isNotEmpty()) 88.dp else 132.dp)
        if (LockStore.option(ctx, "finger", 0) == 1) FingerButton(onUnlock)
    }
}
