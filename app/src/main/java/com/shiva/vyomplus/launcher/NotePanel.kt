package com.shiva.vyomplus.launcher

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ui.*

private fun picture(drawable: Drawable) = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also {
    val old = drawable.copyBounds()
    drawable.setBounds(0, 0, 96, 96)
    drawable.draw(android.graphics.Canvas(it))
    drawable.bounds = old
}.asImageBitmap()

@Composable
private fun Line(text: String, color: Color, size: Int, lines: Int, modifier: Modifier = Modifier, bold: Boolean = false) =
    Text(text, modifier, color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, maxLines = lines, overflow = TextOverflow.Ellipsis)

/** A round button with a drawn cross. */
@Composable
private fun Round(label: String, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0xFF1C1C20)).clickable(onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(18.dp)) {
            val w = size.width
            fun line(a: Float, b: Float, c: Float, d: Float) = drawLine(Color.White, Offset(a * w, b * w), Offset(c * w, d * w), w * .1f, StrokeCap.Round)
            line(.15f, .15f, .85f, .85f); line(.85f, .15f, .15f, .85f)
        }
    }
}

/** The notifications, grouped by app: tap to open, swipe sideways to clear. */
@Composable
fun NotePanel(onClose: () -> Unit, top: Dp = 0.dp) {
    val ctx = LocalContext.current
    val all by NotifCounts.notes.collectAsState()
    val notes = all.filter { it.pkg !in LP.hidden && (LP.noteOngoing || !it.ongoing) }
    val card = Color(0xFF1C1C21).copy(alpha = (LP.glass / 100f + .15f).coerceAtMost(.92f))
    val soft = Color(0xFF9A9AA3)
    // Android 14 and later drop a start from a background app unless it is allowed here.
    fun send(intent: PendingIntent?, pkg: String) {
        var sent = false
        try {
            if (intent != null) {
                if (Build.VERSION.SDK_INT >= 34) intent.send(android.app.ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle())
                else intent.send()
                sent = true
            }
        } catch (e: PendingIntent.CanceledException) {}
        if (!sent) ctx.packageManager.getLaunchIntentForPackage(pkg)?.let { open(ctx, it) }
        onClose()
    }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(top = top).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Line("Notifications", Color.White, 28, 1, bold = true)
                    Line(if (notes.isEmpty()) "All caught up" else "${notes.size} waiting", soft, 13, 1)
                }
                Round("Close", onClose)
            }
            if (notes.isNotEmpty()) Box(
                Modifier.align(Alignment.End).clip(CircleShape).background(Color(0x2EFFFFFF)).clickable {
                    val clearable = notes.filter { !it.ongoing }
                    if (clearable.isEmpty()) toast(ctx, "These are still running and cannot be cleared") else clearable.forEach { NotifListener.dismiss(it.key) }
                }.padding(horizontal = 20.dp, vertical = 11.dp),
            ) { Line("Clear all", Color.White, 14, 1, bold = true) }
            // A listener that an update disconnected is asked to come back.
            LaunchedEffect(Unit) { try { android.service.notification.NotificationListenerService.requestRebind(android.content.ComponentName(ctx, NotifListener::class.java)) } catch (e: Exception) {} }
            if (notes.isEmpty() && !notificationListenerOn(ctx)) Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(card)
                    .clickable { open(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); onClose() }.padding(20.dp),
            ) { Line("Tap here to allow notification access.", soft, 14, 3) }
            notes.groupBy { if (LP.noteGroup) it.pkg else it.key }.forEach { (groupKey, group) ->
                val pkg = group.first().pkg
                key(groupKey) {
                    val app = remember { try { picture(ctx.packageManager.getApplicationIcon(pkg)) } catch (e: Exception) { null } }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(card).padding(vertical = 8.dp)) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            app?.let { Image(it, null, Modifier.size(24.dp)) }
                            Spacer(Modifier.width(10.dp))
                            Line(group.first().app, soft, 12, 1, Modifier.weight(1f), bold = true)
                            if (group.size > 1) Line("${group.size}", soft, 12, 1)
                        }
                        group.forEachIndexed { index, n ->
                            key(n.key) {
                                var moved by remember { mutableFloatStateOf(0f) }
                                val secret = n.pkg in LP.lockedApps
                                val face = remember { if (secret) null else n.face?.let { picture(it) } }
                                if (index > 0) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))
                                Row(
                                    Modifier.fillMaxWidth().graphicsLayer { translationX = moved; alpha = (1f - kotlin.math.abs(moved) / size.width).coerceIn(0f, 1f) }
                                        .pointerInput(n.ongoing) {
                                            if (!n.ongoing) detectHorizontalDragGestures(
                                                onDragEnd = { if (kotlin.math.abs(moved) > size.width / 3f) NotifListener.dismiss(n.key) else moved = 0f },
                                                onDragCancel = { moved = 0f },
                                            ) { change, amount -> change.consume(); moved += amount }
                                        }
                                        .clickable { send(n.open, n.pkg) }.padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        if (!secret && n.title.isNotBlank()) Line(n.title, Color.White, 15, 1, bold = true)
                                        Line(if (secret) "New notification" else n.text, Color(0xFFC9C9CF), 13, 2)
                                        if (LP.noteActions && !secret && (n.canReply || n.buttons.isNotEmpty())) Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                            val tint = LocalAccent.current
                                            if (n.canReply) Line("Reply", tint, 13, 1, Modifier.clickable {
                                                VyomPlusA11y.instance?.let { ReplyBox.show(it, n.key, n.title.ifBlank { n.app }, n.text); onClose() }
                                            }.padding(vertical = 8.dp), bold = true)
                                            n.buttons.take(2).forEach { b -> Line(b.label, tint, 13, 1, Modifier.clickable { send(b.intent, n.pkg) }.padding(vertical = 8.dp), bold = true) }
                                        }
                                    }
                                    face?.let { Image(it, null, Modifier.size(42.dp).clip(CircleShape)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
