package com.shiva.vyomplus.launcher

/* The live parts of the lock screen: status icons, music, notifications, charging and the unlock button. */

import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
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
import androidx.compose.ui.graphics.ColorFilter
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
    val fill = if (charging) Color(0xFF5EE27A) else if (level <= 20) Color(0xFFFF453A) else ink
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
    val sessions = ctx.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(ctx, NotifListener::class.java)).filter { it.alive() }
    // A TV or speaker session counts even when it says little about what is playing.
    fun remote(m: MediaController) = m.playbackInfo?.playbackType == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE
    val c = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        ?: sessions.firstOrNull { remote(it) && it.playbackState != null } ?: sessions.firstOrNull { it.metadata != null }
    val data = c?.metadata
    val title = data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: data?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
    if (c == null || title.isNullOrBlank() && !remote(c) && c.playbackState?.state != PlaybackState.STATE_PLAYING) null else Track(
        title?.ifBlank { null } ?: if (remote(c)) "Playing on TV" else "Playing", data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
        data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART),
        c.playbackState?.state == PlaybackState.STATE_PLAYING, c,
    )
} catch (e: SecurityException) { null } // notification access has not been given

@Composable
private fun rememberTrack(): Track? {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(track(ctx)) }
    LaunchedEffect(Unit) { while (true) { delay(1500); now = track(ctx) } }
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
            MediaButton("previous") { pressedHere.add(t.controller.packageName); t.controller.transportControls.skipToPrevious() }
            MediaButton(if (t.playing) "pause" else "play") { pressedHere.add(t.controller.packageName); if (t.playing) t.controller.transportControls.pause() else t.controller.transportControls.play() }
            MediaButton("next") { pressedHere.add(t.controller.packageName); t.controller.transportControls.skipToNext() }
        }
    }
}

/** Which of our own icons stands for a player's button, judged by its name; null keeps the player's icon. */
private fun mediaKind(label: String): String? {
    val l = label.lowercase()
    return when {
        "remote" in l -> "remote"
        "previous" in l || "rewind" in l -> "previous"
        "pause" in l -> "pause"
        l.startsWith("play") || l == "resume" -> "play"
        "next" in l || "forward" in l || "skip" in l -> "next"
        "stop" in l || "disconnect" in l -> "stop"
        else -> null
    }
}

@Composable
private fun MediaButton(kind: String, label: String = kind, onClick: () -> Unit) {
    // Play and pause stand out, as on the phone's own player.
    val main = kind == "play" || kind == "pause"
    val ink = if (main) Color.Black else Color.White
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(if (main) Color.White else Color.Transparent)
            .semantics { contentDescription = label }.clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(if (main) 20.dp else 22.dp)) {
            val s = size.width
            fun triangle(from: Float, to: Float) = drawPath(Path().apply { moveTo(from, s * .1f); lineTo(to, s / 2); lineTo(from, s * .9f); close() }, ink)
            fun bar(x: Float) = drawRect(ink, Offset(x, s * .1f), Size(s * .18f, s * .8f))
            when (kind) {
                "stop" -> drawRect(ink, Offset(s * .15f, s * .15f), Size(s * .7f, s * .7f))
                "remote" -> {
                    drawRoundRect(ink, Offset(s * .27f, 0f), Size(s * .46f, s), androidx.compose.ui.geometry.CornerRadius(s * .18f), style = Stroke(s * .1f))
                    drawCircle(ink, s * .11f, Offset(s / 2, s * .3f))
                    drawCircle(ink, s * .05f, Offset(s / 2, s * .58f))
                    drawCircle(ink, s * .05f, Offset(s / 2, s * .76f))
                }
                "play" -> triangle(s * .15f, s * .95f)
                "pause" -> { bar(s * .18f); bar(s * .64f) }
                "next" -> { triangle(s * .05f, s * .75f); bar(s * .78f) }
                else -> { triangle(s * .95f, s * .25f); bar(s * .04f) }
            }
        }
    }
}

/** Players paused or played from the lock screen since it appeared; only these stay while not playing. */
private val pressedHere = mutableSetOf<String>()

/** Runs a notification's button, going through the unlock first when it needs one. */
private fun press(button: NoteButton, pkg: String, onOpen: (String, PendingIntent?) -> Unit) {
    pressedHere.add(pkg)
    if (button.locked || pkg in LP.lockedApps) onOpen(pkg, button.intent)
    else try { button.intent.send() } catch (e: PendingIntent.CanceledException) {}
}

/** A player with the notification's own buttons: phone apps, and Cast or TV sessions. */
@Composable
private fun MediaCard(repo: AppRepo, m: LockMedia, playing: Boolean, onOpen: (String, PendingIntent?) -> Unit) {
    // Shows the new state the moment it is pressed; the player confirms a little later.
    var wanted by remember(m.key, playing) { mutableStateOf(playing) }
    LaunchedEffect(m.key, wanted) { if (wanted != playing) { delay(2500); wanted = playing } }
    fun toggle(c: MediaController) {
        pressedHere.add(m.pkg)
        if (wanted) c.transportControls.pause() else c.transportControls.play()
        wanted = !wanted
    }
    val apps by repo.apps.collectAsState()
    val private = m.pkg in LP.lockedApps
    val app = apps.firstOrNull { it.pkg == m.pkg }?.let { repo.label(it) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color(0xD9101014)).border(1.dp, Color.White.copy(alpha = .14f), RoundedCornerShape(26.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(Modifier.clickable { onOpen(m.pkg, m.open) }, verticalAlignment = Alignment.CenterVertically) {
            val onTv = m.controller?.playbackInfo?.playbackType == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE
            if (m.art != null && !private) Image(m.art.asImageBitmap(), null, Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
            // Cast sessions come from a system service whose own icon says nothing; a screen does.
            else if (onTv) Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(28.dp, 22.dp)) {
                    drawRoundRect(Color.White, Offset.Zero, Size(size.width, size.height * .76f), androidx.compose.ui.geometry.CornerRadius(size.height * .1f), style = Stroke(size.height * .1f))
                    drawLine(Color.White, Offset(size.width * .28f, size.height * .95f), Offset(size.width * .72f, size.height * .95f), size.height * .1f, StrokeCap.Round)
                }
            } else AppIcon(repo, m.pkg, 40.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(if (private || m.title.isBlank()) app ?: "Playing" else m.title, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                if (!private && m.sub.isNotBlank()) Text(m.sub, color = Color.White.copy(alpha = .7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            m.buttons.forEach { button ->
                val kind = mediaKind(button.label)
                val session = m.controller
                if ((kind == "play" || kind == "pause") && session != null) MediaButton(if (wanted) "pause" else "play") { toggle(session) }
                else if (kind != null) MediaButton(kind, button.label) { press(button, m.pkg, onOpen) }
                else Box(Modifier.size(46.dp).clip(CircleShape).clickable { press(button, m.pkg, onOpen) }, contentAlignment = Alignment.Center) {
                    if (button.icon != null) Image(button.icon.asImageBitmap(), button.label, Modifier.size(24.dp), colorFilter = ColorFilter.tint(Color.White))
                    else Text(button.label.take(8), color = Color.White, fontSize = 11.sp, maxLines = 1)
                }
            }
            // Some players list no buttons; the session itself can still be controlled.
            if (m.buttons.isEmpty()) m.controller?.let { c ->
                MediaButton("previous") { pressedHere.add(m.pkg); c.transportControls.skipToPrevious() }
                MediaButton(if (wanted) "pause" else "play") { toggle(c) }
                MediaButton("next") { pressedHere.add(m.pkg); c.transportControls.skipToNext() }
            }
        }
    }
}

/** @param mode 1 shows only which app, 2 shows the message too. Hidden apps never appear; locked apps never show text. */
@Composable
private fun Notes(repo: AppRepo, mode: Int, full: Int, onOpen: (String, PendingIntent?) -> Unit) {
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
        Modifier.fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(6.dp),
        // With everything already in view, a swipe here still unlocks.
        userScrollEnabled = list.canScrollForward || list.canScrollBackward,
    ) { itemsIndexed(shown, key = { _, it -> it.key }) { index, note ->
        val name = apps.firstOrNull { it.pkg == note.pkg }?.let { repo.label(it) } ?: note.app
        val private = mode == 1 || note.private || note.pkg in LP.lockedApps
        val open = expanded == note.key
        var slid by remember { mutableFloatStateOf(0f) }
        // Older ones shrink to a single quiet line, so more of them fit; a tap opens one up again.
        val small = index >= full && !open && !note.ongoing && note.buttons.isEmpty()
        // Something still going on cannot be cleared, so it does not slide.
        // Swipe sideways to clear it; tap to read it here, so the phone's own lock is not brought up by accident.
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer { translationX = slid; alpha = 1f - (kotlin.math.abs(slid) / size.width.coerceAtLeast(1f)).coerceIn(0f, .85f) }
                .padding(horizontal = if (small) 10.dp else 0.dp)
                .clip(RoundedCornerShape(if (small) 14.dp else 16.dp)).background(if (small) Glass.copy(alpha = Glass.alpha * .75f) else Glass)
                .pointerInput(note.key, note.ongoing) {
                    if (note.ongoing) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = { if (kotlin.math.abs(slid) > size.width * .3f) NotifListener.dismiss(note.key) else slid = 0f },
                        onDragCancel = { slid = 0f },
                    ) { change, amount -> change.consume(); slid += amount }
                }
                .clickable { expanded = if (open) null else note.key }.padding(horizontal = 12.dp, vertical = if (small) 6.dp else 8.dp),
        ) { if (small) Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(repo, note.pkg, 18.dp)
            val who = if (private || note.title.isBlank()) name else note.title
            Text(who, color = Color.White.copy(alpha = .9f), fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp).widthIn(max = 130.dp))
            Text(if (private) "New notification" else note.text, color = Color.White.copy(alpha = .6f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 8.dp))
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(repo, note.pkg, 28.dp)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(if (private || note.title.isBlank()) name else note.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (private) "New notification" else note.text, color = Color.White.copy(alpha = .78f), fontSize = 12.sp, maxLines = if (open) 8 else 1, overflow = TextOverflow.Ellipsis)
            }
        }
            if (!private) note.progress?.let { done ->
                Box(Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp).background(Color.White.copy(alpha = .2f))) {
                    Box(Modifier.fillMaxWidth(done).fillMaxHeight().background(Color.White))
                }
            }
            // Buttons of things in progress (a timer, a call, directions) show at once; others after a tap.
            if (!private && note.buttons.isNotEmpty() && (open || note.ongoing)) Row(
                Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) { note.buttons.forEach { button -> NoteAction(button.label) { press(button, note.pkg, onOpen) } } }
            if (open) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                if (!note.ongoing) NoteAction("Clear") { NotifListener.dismiss(note.key) }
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
                // A glowing arc shows the charge, with a spark running along it.
                val arc = r * .9f
                val corner = Offset(center.x - arc, center.y - arc)
                val box = Size(arc * 2, arc * 2)
                val sweep = 360f * level.coerceIn(0, 100) / 100f
                drawArc(Color.White.copy(alpha = .12f), 0f, 360f, false, corner, box, style = Stroke(r * .05f))
                drawArc(green.copy(alpha = .25f), -90f, sweep, false, corner, box, style = Stroke(r * .14f, cap = StrokeCap.Round))
                drawArc(green, -90f, sweep, false, corner, box, style = Stroke(r * .055f, cap = StrokeCap.Round))
                val turn = Math.toRadians((-90.0 + sweep * ((time % 1500) / 1500.0)))
                val spark = Offset(center.x + arc * kotlin.math.cos(turn).toFloat(), center.y + arc * kotlin.math.sin(turn).toFloat())
                drawCircle(Color.White.copy(alpha = .35f), r * .09f, spark)
                drawCircle(Color.White, r * .04f, spark)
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

/** Light over the whole lock screen: green while charging, red when the battery is low. It takes no touches. */
@Composable
private fun BoxScope.BatteryGlow(level: Int, plugged: Boolean) {
    val low = !plugged && level in 1..20
    if (!plugged && !low) return
    var time by remember { mutableLongStateOf(0L) }
    var since by remember(plugged) { mutableLongStateOf(0L) }
    LaunchedEffect(plugged) { while (true) withFrameMillis { if (since == 0L) since = it; time = it } }
    val colour = if (low) Color(0xFFFF453A) else Color(0xFF5EF27C)
    Canvas(Modifier.matchParentSize()) {
        val w = size.width
        val h = size.height
        val beat = (kotlin.math.sin(time / (if (low) 260.0 else 620.0)).toFloat() + 1f) / 2f
        val strength = if (low) .18f + .42f * beat else .16f + .2f * beat
        val edge = w * .22f
        drawRect(Brush.horizontalGradient(listOf(colour.copy(alpha = strength), Color.Transparent), 0f, edge), size = Size(edge, h))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, colour.copy(alpha = strength)), w - edge, w), Offset(w - edge, 0f), Size(edge, h))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, colour.copy(alpha = strength + .1f)), h * .78f, h), Offset(0f, h * .78f), Size(w, h * .22f))
        if (plugged) {
            // A ring opens from the charging port when the cable goes in, then sparks keep rising.
            val start = (time - since) / 900f
            if (start < 1f) drawCircle(colour.copy(alpha = (1f - start) * .7f), h * start, Offset(w / 2, h), style = Stroke(w * .05f * (1f - start) + 2f))
            for (i in 0 until 26) {
                val life = ((time + i * 397L) % (2600 + i * 53)) / (2600f + i * 53)
                val x = w * ((i * 0.6180339f) % 1f) + kotlin.math.sin(time / 500f + i) * w * .02f
                drawCircle(colour.copy(alpha = (1f - life) * .85f), w * (.004f + .003f * (i % 3)), Offset(x, h - h * .55f * life))
            }
        }
    }
    if (low) Text(
        "Low battery $level% · plug in", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 44.dp).clip(CircleShape).background(Color(0xE6D93025)).padding(horizontal = 18.dp, vertical = 9.dp),
    )
}

/** Everything that sits in the lower half, above the shortcuts. */
@Composable
fun BoxScope.LockLive(repo: AppRepo, height: androidx.compose.ui.unit.Dp, top: Float, onOpen: (String, PendingIntent?) -> Unit, onUnlock: () -> Unit) {
    val ctx = LocalContext.current
    val notes = LockStore.option(ctx, "notes", 2)
    val music = LockStore.option(ctx, "music", 1) == 1
    val all by NotifCounts.media.collectAsState()
    // The system may have dropped the notification connection while the phone slept; ask for it again.
    LaunchedEffect(Unit) { NotifListener.reconnect(ctx) }
    // A player shows only while something is playing, so one stopped elsewhere (Bluetooth or earphones gone,
    // another app) disappears. One paused from this screen stays, so it can be resumed.
    remember { pressedHere.clear() }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(800); tick++ } }
    // A player can open a new session when the sound moves to another speaker; the newest one is asked.
    fun running(pkg: String, state: Int?): Boolean {
        val live = try {
            ctx.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(ctx, NotifListener::class.java))
                .filter { it.packageName == pkg }.map { it.playbackState?.state }
        } catch (e: SecurityException) { emptyList() }
        val playingNow = (live + state).any {
            it == PlaybackState.STATE_PLAYING || it == PlaybackState.STATE_BUFFERING || it == PlaybackState.STATE_CONNECTING ||
                it == PlaybackState.STATE_SKIPPING_TO_NEXT || it == PlaybackState.STATE_SKIPPING_TO_PREVIOUS
        }
        return playingNow || pkg in pressedHere
    }
    // Reading the tick makes the players be checked again; their state is not observable by itself.
    val cards = if (music && tick >= 0) all.filter { it.pkg !in LP.hidden && (it.controller == null || running(it.pkg, it.controller.playbackState?.state)) }.take(2) else emptyList()
    // A player without a media notification is still found through its session.
    val playing = if (music && cards.isEmpty()) rememberTrack()?.takeIf { running(it.controller.packageName, it.controller.playbackState?.state) } else null
    val (level, plugged) = rememberPower()
    if (LockStore.option(ctx, "charging", 1) == 1 || !plugged) BatteryGlow(level, plugged)
    val charging = plugged && LockStore.option(ctx, "charging", 1) == 1
    // The list gets what the player and the charging ring leave free, so nothing is pushed off or squeezed.
    val players = if (cards.isNotEmpty()) cards.size else if (playing != null) 1 else 0
    val finger = LockStore.option(ctx, "finger", 0) == 1
    // Everything here lives between the clock or date and the shortcuts. Notifications get what the rest leaves,
    // so the player can never be pushed up over the date.
    val space = height * (.86f - top - .035f).coerceAtLeast(.3f)
    Column(
        Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp).padding(bottom = height * .14f).height(space),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
    ) {
        cards.take(if (charging) 1 else 2).forEach { MediaCard(repo, it, tick >= 0 && it.controller?.playbackState?.state == PlaybackState.STATE_PLAYING, onOpen) }
        playing?.let { Player(it) }
        if (notes != 0) Column(
            Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { Notes(repo, notes, if (players > 0) 1 else 3, onOpen) }
        if (charging) Charging(if (players > 0 || notes != 0 && NotifCounts.notes.collectAsState().value.isNotEmpty()) 88.dp else 132.dp)
        if (finger) FingerButton(onUnlock)
    }
}
